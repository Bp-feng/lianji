package com.gymlog.app.data.ai

import com.gymlog.app.BuildConfig
import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.core.AiTurn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * One question for an AI company: the turns (ending with the user's), photos as base64 JPEG (they go
 * with the last turn, before its words), the 快速 / 标准 / 深入 tier, and whether the answer is JSON.
 */
data class AiRequest(val turns: List<AiTurn>, val images: List<String> = emptyList(), val tier: String = "default", val json: Boolean = false)

/** Asking one AI company with the user's own key or sign-in, straight from the phone. Blocking: call from Dispatchers.IO. */
interface AiCall {
    /**
     * Streams the answer and returns all of it: [onText] sees the answer so far, [stopped] is checked
     * between pieces, and [abort] stops it at once. Fails with a CoachError naming the company;
     * stopped, with CoachError("cancelled"); when nothing was sent because there was no connection to the
     * company, with "unreachable". An answer that was declined ("refused"), cut off ("truncated") or left
     * unfinished ("unfinished") fails too, after [onText] saw its words.
     */
    fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String

    /** Checks [key] (and [model], where the company can) without asking the AI, so it costs nothing. Throws a CoachError when it doesn't work. */
    fun check(key: String, model: String)
}

/** Who is asking. Left alone, Android names the phone's model and system here, and the user is told that isn't sent. */
internal const val USER_AGENT = "Lianji/${BuildConfig.VERSION_NAME}"

/** A request to [to] with [key], sending [body] for an answer that streams or, without one, asking for what is there. */
internal fun connect(to: String, key: String, provider: AiProvider, body: JsonObject?, stopped: () -> Boolean, abort: CoachApi.Abort?): HttpURLConnection = try {
    (URL(to).openConnection() as HttpURLConnection).apply {
        abort?.attach(this)
        connectTimeout = 15_000
        readTimeout = 180_000 // deep thinking can take a while before the first words
        setRequestProperty("User-Agent", USER_AGENT)
        setRequestProperty("Authorization", "Bearer $key")
        setRequestProperty("Accept", if (body != null) "text/event-stream" else "application/json")
        if (body != null) {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
    }
} catch (e: IOException) {
    // What is written above is only sent once the answer is asked for: nothing has gone out yet.
    throw if (stopped()) CoachError("cancelled") else CoachError("unreachable", e.message)
} catch (_: IllegalArgumentException) {
    // A character in the key can't be sent, such as a line break pasted with it.
    throw CoachError("key_rejected", provider = provider.label)
}

/**
 * DeepSeek and OpenRouter: both take OpenAI's chat-completions format and stream server-sent events.
 * DeepSeek is asked as the coach function asks it (viaDeepSeek in supabase/functions/coach/index.ts), with the same
 * models per tier; only its JSON format, for a plan or a food estimate, is the app's own. OpenRouter gets the model
 * the user chose, and the tier as its reasoning effort.
 */
class ChatCompletionsCall internal constructor(
    private val provider: AiProvider,
    private val url: String,
    private val checkUrl: String,
) : AiCall {
    init {
        require(provider == AiProvider.DEEPSEEK || provider == AiProvider.OPENROUTER) { "$provider has its own call" }
    }

    override fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String {
        if (stopped()) throw CoachError("cancelled")
        val body = if (provider == AiProvider.DEEPSEEK) deepSeekBody(req) else openRouterBody(req, model)
        val conn = connect(url, key, provider, body, stopped, abort)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val said = conn.errorText()
                throw if (stopped()) CoachError("cancelled") else statusError(provider, code, said)
            }
            val out = readStream(conn.inputStream, provider, onText, stopped)
            if (stopped()) throw CoachError("cancelled")
            if (out.isBlank()) throw CoachError("empty_completion", provider = provider.label)
            return out
        } catch (e: IOException) {
            throw failed(e, stopped)
        } finally {
            conn.disconnect()
        }
    }

    override fun check(key: String, model: String) {
        val stopped = { false }
        val conn = connect(checkUrl, key, provider, null, stopped, null)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw statusError(provider, code, conn.errorText())
            if (provider == AiProvider.DEEPSEEK) {
                // /user/balance: is_available is false when there is no balance left to use.
                val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                val available = runCatching { (json.parseToJsonElement(text).jsonObject["is_available"] as? JsonPrimitive)?.booleanOrNull }.getOrNull()
                if (available == false) throw CoachError("no_balance", provider = provider.label)
            }
        } catch (e: IOException) {
            throw failed(e, stopped)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun deepSeek() = ChatCompletionsCall(AiProvider.DEEPSEEK, "https://api.deepseek.com/chat/completions", "https://api.deepseek.com/user/balance")
        fun openRouter() = ChatCompletionsCall(AiProvider.OPENROUTER, "https://openrouter.ai/api/v1/chat/completions", "https://openrouter.ai/api/v1/key")

        internal fun failed(e: IOException, stopped: () -> Boolean) = if (stopped()) CoachError("cancelled") else CoachError("network", e.message)

        /** The coach function's deepseekPlan: the model and thinking per tier (null = no thinking). Only deepseek-flash reads photos. */
        internal fun deepSeekPlan(tier: String, hasImages: Boolean): Pair<String, String?> = when (tier) {
            "quick" -> "deepseek-flash" to null
            "complex" -> (if (hasImages) "deepseek-flash" else "deepseek-v4-pro") to "high"
            else -> "deepseek-flash" to "low"
        }

        /** The turns, the photos (as data URLs) going with the last one before its words. */
        internal fun messages(req: AiRequest) = buildJsonArray {
            req.turns.forEachIndexed { i, t ->
                add(buildJsonObject {
                    put("role", t.role)
                    if (i == req.turns.lastIndex && req.images.isNotEmpty()) {
                        put("content", buildJsonArray {
                            req.images.forEach { img ->
                                add(buildJsonObject {
                                    put("type", "image_url")
                                    putJsonObject("image_url") { put("url", "data:image/jpeg;base64,$img") }
                                })
                            }
                            add(buildJsonObject { put("type", "text"); put("text", t.content) })
                        })
                    } else {
                        put("content", t.content)
                    }
                })
            }
        }

        internal fun deepSeekBody(req: AiRequest): JsonObject {
            val (model, effort) = deepSeekPlan(req.tier, req.images.isNotEmpty())
            return buildJsonObject {
                put("model", model)
                put("messages", messages(req))
                put("stream", true)
                put("max_tokens", if (effort != null) 64000 else 16000)
                putJsonObject("thinking") { put("type", if (effort != null) "enabled" else "disabled") }
                if (effort != null) put("reasoning_effort", effort)
                // The prompt has to ask for JSON too, and does. An answer can come back blank: askJson asks again.
                if (req.json) putJsonObject("response_format") { put("type", "json_object") }
            }
        }

        /** The tier as OpenRouter's reasoning effort; the reasoning itself is left out of the answer. No max_tokens: the model's own limit. */
        internal fun openRouterBody(req: AiRequest, model: String) = buildJsonObject {
            put("model", model)
            put("messages", messages(req))
            put("stream", true)
            putJsonObject("reasoning") {
                put("effort", when (req.tier) { "quick" -> "low"; "complex" -> "high"; else -> "medium" })
                put("exclude", true)
            }
        }

        /** An HTTP error from the company, as a code the app has words for. */
        internal fun statusError(provider: AiProvider, status: Int, body: String): CoachError {
            val code = when (status) {
                401 -> "key_rejected"
                402 -> "no_balance"
                403 -> "forbidden"
                400, 404, 422 -> "bad_request" // 404: OpenRouter has no such model
                413 -> "prompt_too_large"
                429 -> "rate_limited"
                else -> "upstream_error"
            }
            val error = runCatching { json.parseToJsonElement(body).jsonObject["error"] }.getOrNull()
            val said = ((error as? JsonObject)?.get("message") as? JsonPrimitive)?.contentOrNull ?: (error as? JsonPrimitive)?.contentOrNull
            return CoachError(code, "${provider.label} $status: ${said ?: body.take(200)}", provider.label)
        }

        /**
         * Reads the event stream: the words are choices[0].delta.content (reasoning_content and reasoning
         * are the model's thinking, not shown); ": ..." keep-alive lines are skipped. An error in the stream
         * fails the request, and so does an answer that isn't whole: its finish_reason says so, or the stream
         * just ends, with neither a finish_reason nor "data: [DONE]".
         */
        internal fun readStream(input: InputStream, provider: AiProvider, onText: (String) -> Unit, stopped: () -> Boolean): String {
            val out = StringBuilder()
            var finish: String? = null
            var done = false
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                while (!stopped()) {
                    val line = r.readLine()?.trim() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") {
                        done = true
                        continue
                    }
                    val chunk = runCatching { json.parseToJsonElement(data) as? JsonObject }.getOrNull() ?: continue
                    when (val error = chunk["error"]) {
                        is JsonObject -> throw CoachError("upstream_error", (error["message"] as? JsonPrimitive)?.contentOrNull, provider.label)
                        is JsonPrimitive -> if (error.isString) throw CoachError("upstream_error", error.content, provider.label)
                        else -> {}
                    }
                    val choice = (chunk["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: continue
                    val text = ((choice["delta"] as? JsonObject)?.get("content") as? JsonPrimitive)?.contentOrNull
                    if (!text.isNullOrEmpty()) {
                        out.append(text)
                        onText(out.toString())
                    }
                    (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull?.let { finish = it }
                }
            }
            if (stopped()) return out.toString()
            val code = when (finish) {
                "length" -> "truncated"
                "content_filter" -> "refused"
                "insufficient_system_resource", "aborted" -> "unfinished" // DeepSeek's: no room to go on, or broken off
                "error" -> "unfinished" // OpenRouter's
                null -> if (done) null else "unfinished"
                else -> null
            }
            if (code != null) throw CoachError(code, provider = provider.label)
            return out.toString()
        }
    }
}
