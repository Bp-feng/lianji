package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection

/**
 * GPT on the user's ChatGPT plan: OpenAI's Responses API, asked with a token of their sign-in where others take a key
 * (https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference). Nothing is stored there for the next
 * question ("store": false), so each takes along all it needs. The plan's limits hold; the app can't set one on an answer's
 * length, and OpenAI names no JSON format for this way in, so a plan or food estimate goes by its prompt alone.
 */
class ChatGptCall internal constructor(private val account: ChatGptAccount, private val api: String = "https://api.openai.com/v1") : AiCall {
    /** [key] isn't used: the token is [account]'s, renewed when needed. [model]: see [ChatGptAccount.model]. */
    override fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String {
        val slug = account.model(model) ?: try {
            loadModels()
            account.model(model) ?: throw CoachError("bad_request", "no models", LABEL)
        } catch (e: CoachError) {
            throw CoachError(e.code, e.message, LABEL, unsent = true)
        }
        return account.withToken { token ->
            if (stopped()) throw CoachError("cancelled")
            val out = try {
                answer(connect("$api/responses", token, PROVIDER, body(req, slug), stopped, abort), stopped) { readStream(it, onText, stopped) }
            } catch (e: CoachError) {
                // Perhaps the model is gone: the list is looked up again before the next question.
                if (e.code == "bad_request") account.saveModels(emptyList())
                throw e
            }
            if (stopped()) throw CoachError("cancelled")
            out.ifBlank { throw CoachError("empty_completion", provider = LABEL) }
        }
    }

    /** Whether the sign-in works, told by loading the models: no AI is asked. */
    override fun check(key: String, model: String) {
        loadModels()
    }

    /** The models the plan has now, in OpenAI's order; kept for the settings and for the next questions. */
    internal fun loadModels(): List<ChatGptModel> = account.withToken { token ->
        val never = { false }
        answer(connect("$api/models", token, PROVIDER, null, never, null), never) { input ->
            val all = parse(input.use { it.readBytes().toString(Charsets.UTF_8) })?.get("models") as? JsonArray
                ?: throw CoachError("upstream_error", "no list of models", LABEL)
            all.mapNotNull { it as? JsonObject }.filter { it.text("visibility") == "list" }
                .mapNotNull { m -> m.text("slug")?.let { ChatGptModel(it, m.text("display_name") ?: it) } }
        }
    }.also(account::saveModels)

    private fun <T> answer(conn: HttpURLConnection, stopped: () -> Boolean, read: (InputStream) -> T): T {
        try {
            conn.instanceFollowRedirects = false // the token goes to OpenAI and nowhere else
            val status = conn.responseCode
            if (status in 200..299) return read(conn.inputStream)
            val said = conn.errorText()
            if (stopped()) throw CoachError("cancelled")
            val o = parse(said)
            throw named(o?.get("error") as? JsonObject ?: o?.get("detail") as? JsonObject) ?: ChatCompletionsCall.statusError(PROVIDER, status, said)
        } catch (e: IOException) {
            throw ChatCompletionsCall.failed(e, stopped)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val PROVIDER = AiProvider.CHATGPT
        private val LABEL = PROVIDER.label
        private val json = Json { ignoreUnknownKeys = true }

        private fun parse(s: String): JsonObject? = runCatching { json.parseToJsonElement(s) as? JsonObject }.getOrNull()

        /** The turns, the photos going with the last one before its words; the tier as the reasoning effort. */
        internal fun body(req: AiRequest, model: String) = buildJsonObject {
            put("model", model)
            put("input", buildJsonArray {
                req.turns.forEachIndexed { i, t ->
                    add(buildJsonObject {
                        put("role", t.role)
                        if (i == req.turns.lastIndex && req.images.isNotEmpty()) {
                            put("content", buildJsonArray {
                                req.images.forEach { img ->
                                    add(buildJsonObject {
                                        put("type", "input_image")
                                        put("image_url", "data:image/jpeg;base64,$img")
                                        put("detail", "auto")
                                    })
                                }
                                add(buildJsonObject { put("type", "input_text"); put("text", t.content) })
                            })
                        } else {
                            put("content", t.content)
                        }
                    })
                }
            })
            putJsonObject("reasoning") { put("effort", when (req.tier) { "quick" -> "low"; "complex" -> "high"; else -> "medium" }) }
            put("store", false)
            put("stream", true)
        }

        /**
         * OpenAI's own name for what went wrong ({"code": …}, in an error reply or in the stream) as a code the app has
         * words for. Null when it gives none that says more than the HTTP status.
         */
        private fun named(e: JsonObject?): CoachError? {
            // "subscription_sharing_v2_…" are older names of the same.
            val name = e?.text("code")?.replace("subscription_sharing_v2_", "subscription_sharing_") ?: return null
            val code = when {
                name == "subscription_sharing_usage_limit_exceeded" -> "chatgpt_limit"
                name == "subscription_sharing_user_not_eligible" -> "chatgpt_not_eligible"
                name == "subscription_sharing_invalid_user" -> "key_rejected"
                name == "chatpass_v2_scope_not_authorized" || name == "chatpass_v2_invalid_authorization_context" -> "chatgpt_no_plan_use"
                name == "subscription_sharing_unsupported_capability" || name == "subscription_sharing_route_not_supported" || name == "model_not_found" -> "bad_request"
                name == "context_length_exceeded" -> "prompt_too_large"
                name == "rate_limit_exceeded" || name == "slow_down" -> "rate_limited"
                name == "invalid_prompt" || name.contains("policy") -> "refused"
                name.contains("image") -> "image_rejected"
                name == "server_error" || name == "server_is_overloaded" || name.endsWith("_unavailable") -> "upstream_error"
                else -> return null
            }
            return CoachError(code, "$name: ${e.text("message")}", LABEL)
        }

        /**
         * Reads the event stream: the words are in "response.output_text.delta". The answer is only whole after
         * "response.completed"; it fails when that doesn't come, or something else does that ends it.
         */
        internal fun readStream(input: InputStream, onText: (String) -> Unit, stopped: () -> Boolean): String {
            val out = StringBuilder()
            var part: Any? = null
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                while (!stopped()) {
                    val line = r.readLine()?.trim() ?: throw CoachError("unfinished", "the stream just ended", LABEL)
                    if (!line.startsWith("data:")) continue
                    val event = parse(line.substring(5)) ?: continue
                    val response = event["response"] as? JsonObject
                    when (event.text("type")) {
                        "response.output_text.delta" -> {
                            val text = (event["delta"] as? JsonPrimitive)?.contentOrNull
                            if (text.isNullOrEmpty()) continue
                            // A second message, or part of one, is a paragraph of its own.
                            val from = event["output_index"] to event["content_index"]
                            if (part != null && part != from) out.append("\n\n")
                            part = from
                            out.append(text)
                            onText(out.toString())
                        }
                        "response.completed" -> return out.toString()
                        "response.refusal.delta", "response.refusal.done" -> throw CoachError("refused", provider = LABEL)
                        "response.incomplete" -> {
                            val why = (response?.get("incomplete_details") as? JsonObject)?.text("reason")
                            throw CoachError(when (why) { "max_output_tokens" -> "truncated"; "content_filter" -> "refused"; else -> "unfinished" }, why, LABEL)
                        }
                        "response.failed", "error" -> {
                            val e = response?.get("error") as? JsonObject ?: event["error"] as? JsonObject ?: event
                            throw named(e) ?: CoachError("upstream_error", "${e.text("code")}: ${e.text("message")}", LABEL)
                        }
                    }
                }
            }
            return out.toString()
        }
    }
}
