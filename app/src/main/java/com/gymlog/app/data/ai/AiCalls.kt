package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.core.AiTurn
import com.gymlog.app.data.tr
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

/** Asking one AI company with the user's own key, straight from the phone. Blocking: call from Dispatchers.IO. */
interface AiCall {
    /**
     * Streams the answer and returns all of it: [onText] sees the answer so far, [stopped] is checked
     * between pieces, and [abort] stops it at once. Fails with a CoachError naming the company;
     * stopped, with CoachError("cancelled").
     */
    fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String

    /** Checks [key] (and [model], where the company can) without asking the AI, so it costs nothing. Throws a CoachError when it doesn't work. */
    fun check(key: String, model: String)
}

/** The notes the coach function adds under an answer that didn't end normally; here in the app's language. */
internal object AiNotes {
    fun truncated() = tr("\n\n（回答太长，被截断了。）", "\n\n(The answer was too long and got cut off.)", "\n\n(La risposta era troppo lunga ed è stata troncata.)")
    fun declined() = tr("\n\n（这个请求没有得到回答，换个说法试试。）", "\n\n(This request got no answer. Try asking in another way.)", "\n\n(Questa richiesta non ha avuto risposta. Prova a chiedere in un altro modo.)")
    fun busy(provider: String) = tr(
        "\n\n（$provider 服务繁忙，回答没写完，稍后再试。）",
        "\n\n($provider is busy and the answer is unfinished. Try again later.)",
        "\n\n($provider è sovraccarico e la risposta è incompleta. Riprova più tardi.)",
    )
}

/**
 * DeepSeek and OpenRouter: both take OpenAI's chat-completions format and stream server-sent events.
 * DeepSeek is asked exactly as the coach function asks it (viaDeepSeek in supabase/functions/coach/index.ts):
 * the same models per tier and the same notes. OpenRouter gets the model the user chose, and the tier as
 * its reasoning effort.
 */
class ChatCompletionsCall internal constructor(
    private val provider: AiProvider,
    private val url: String,
    private val checkUrl: String,
) : AiCall {
    init {
        require(provider != AiProvider.CLAUDE) { "Claude has its own call" }
    }

    override fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String {
        if (stopped()) throw CoachError("cancelled")
        val body = if (provider == AiProvider.DEEPSEEK) deepSeekBody(req) else openRouterBody(req, model)
        val conn = connect(url, key, abort, stopped, body)
        try {
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                throw failed(e, stopped)
            }
            if (code !in 200..299) throw statusError(provider, code, conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
            val out = try {
                readStream(conn.inputStream, provider, onText, stopped)
            } catch (e: IOException) {
                throw failed(e, stopped)
            }
            if (stopped()) throw CoachError("cancelled")
            if (out.isBlank()) throw CoachError("empty_completion", provider = provider.label)
            return out
        } finally {
            conn.disconnect()
        }
    }

    override fun check(key: String, model: String) {
        val stopped = { false }
        val conn = connect(checkUrl, key, null, stopped, null)
        try {
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                throw failed(e, stopped)
            }
            if (code !in 200..299) throw statusError(provider, code, conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
            if (provider == AiProvider.DEEPSEEK) {
                // /user/balance: is_available is false when there is no balance left to use.
                val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                val available = runCatching { (json.parseToJsonElement(text).jsonObject["is_available"] as? JsonPrimitive)?.booleanOrNull }.getOrNull()
                if (available == false) throw CoachError("no_balance", provider = provider.label)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun connect(to: String, key: String, abort: CoachApi.Abort?, stopped: () -> Boolean, body: JsonObject?): HttpURLConnection = try {
        (URL(to).openConnection() as HttpURLConnection).apply {
            abort?.attach(this)
            connectTimeout = 15_000
            readTimeout = 180_000 // deep thinking can take a while before the first words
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
        throw failed(e, stopped)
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
         * are the model's thinking, not shown); ": ..." keep-alive lines and "data: [DONE]" are skipped. An
         * error in the stream fails the request. A cut-off, declined or unfinished answer gets the coach
         * function's note under it.
         */
        internal fun readStream(input: InputStream, provider: AiProvider, onText: (String) -> Unit, stopped: () -> Boolean): String {
            val out = StringBuilder()
            var finish: String? = null
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                while (!stopped()) {
                    val line = r.readLine()?.trim() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") continue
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
            val note = when (finish) {
                "length" -> AiNotes.truncated()
                "content_filter" -> AiNotes.declined()
                "insufficient_system_resource" -> AiNotes.busy(provider.label)
                else -> null
            }
            if (note != null) {
                out.append(note)
                onText(out.toString())
            }
            return out.toString()
        }
    }
}
