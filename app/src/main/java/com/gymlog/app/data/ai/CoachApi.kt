package com.gymlog.app.data.ai

import com.gymlog.app.data.core.NormFood
import com.gymlog.app.data.core.normFood
import com.gymlog.app.data.core.normMeal
import com.gymlog.app.data.sync.SyncConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * The AI, through the coach Edge Function (supabase/functions/coach): the app sends only the task
 * and the function builds the prompt from the user's cloud data, exactly as for the web page. The
 * answer streams back as plain text. Blocking: call from Dispatchers.IO.
 */
class CoachApi(
    private val url: String = SyncConfig.URL + "/functions/v1/coach",
    private val apiKey: String = SyncConfig.PUBLISHABLE_KEY,
) {
    /** Why a request failed, with the same codes (and messages) as the web page. */
    class CoachError(val code: String, message: String? = null) : Exception(message ?: code)

    /**
     * Stops a request from another thread: closes its connection, so a read still waiting for the
     * first words ends at once (and the function stops writing the answer) instead of at the next chunk.
     */
    class Abort {
        @Volatile var aborted = false
            private set
        @Volatile private var conn: HttpURLConnection? = null

        internal fun attach(c: HttpURLConnection) {
            conn = c
            if (aborted) c.disconnect()
        }

        fun abort() {
            aborted = true
            conn?.disconnect()
        }
    }

    /**
     * Sends [body] (see [CoachTasks]) with [images] (base64 JPEG) and returns the whole answer.
     * [onText] sees the answer so far as it arrives; [cancelled] is checked between chunks, and
     * [abort] can stop it at any moment. Stopped either way, it throws CoachError("cancelled").
     */
    fun ask(
        body: JsonObject,
        images: List<String>,
        token: String,
        onText: (String) -> Unit = {},
        cancelled: () -> Boolean = { false },
        abort: Abort? = null,
    ): String {
        val stopped = { cancelled() || abort?.aborted == true }
        fun failed(e: IOException) = if (stopped()) CoachError("cancelled") else CoachError("network", e.message)
        if (stopped()) throw CoachError("cancelled")
        val payload = JsonObject(body + ("images" to buildJsonArray { images.forEach { add(buildJsonObject { put("data", it) }) } }))
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                abort?.attach(this)
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 120_000 // deep thinking can take a while before the first words
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("apikey", apiKey)
                outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
        } catch (e: IOException) {
            throw failed(e)
        }
        try {
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                throw failed(e)
            }
            if (code !in 200..299) {
                val text = conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                throw errorFor(code, text)
            }
            val out = StringBuilder()
            try {
                InputStreamReader(conn.inputStream, Charsets.UTF_8).use { r ->
                    val buf = CharArray(1024)
                    while (!stopped()) {
                        val n = r.read(buf)
                        if (n < 0) break
                        out.append(buf, 0, n)
                        onText(out.toString())
                    }
                }
            } catch (e: IOException) {
                throw failed(e)
            }
            if (stopped()) throw CoachError("cancelled")
            if (out.isBlank()) throw CoachError("empty_completion")
            return out.toString()
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** The web page's mapping (cloud.js callAI) of an HTTP error to a code. */
        fun errorFor(status: Int, body: String): CoachError {
            val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            fun str(k: String) = (o?.get(k) as? JsonPrimitive)?.contentOrNull
            val code = when (status) {
                401 -> "session_expired"
                429 -> "rate_limited"
                413 -> "prompt_too_large"
                404 -> "not_declared"
                else -> str("error") ?: "upstream_error"
            }
            return CoachError(code, str("message"))
        }

        /** The one JSON object in an answer, even with a ``` fence or words around it (cloud.js parseJson). */
        fun parseJson(text: String): JsonObject {
            val t = text.trim().replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "").replace(Regex("```\\s*$"), "")
            val a = t.indexOf('{')
            val b = t.lastIndexOf('}')
            val s = if (a >= 0 && b > a) t.substring(a, b + 1) else t
            return runCatching { json.parseToJsonElement(s) as JsonObject }.getOrElse { throw CoachError("invalid_json") }
        }

        /** What to tell the user, in the web page's words (its aiErr). */
        fun message(code: String?): String = MESSAGES[code] ?: "连接中断了，请再试一次。"

        /** For a request that couldn't start because nobody is signed in. */
        const val SIGNED_OUT_MESSAGE = "登录后才能用 AI：在设置里登录账号。"

        private val MESSAGES = mapOf(
            "not_declared" to "AI 功能当前不可用。",
            "rate_limited" to "请求太频繁或已经用到额度上限，稍后再试。",
            "session_expired" to "登录已过期，请在设置里重新登录。",
            "refused" to "这个问题 AI 没法回答，换个问法试试。",
            "empty_completion" to "AI 没有给出回答，换个问法试试。",
            "invalid_json" to "没能解析成结构化的结果，换个说法再试一次。",
            "prompt_too_large" to "数据太多，超出 AI 一次能读的长度。",
            "image_rejected" to "这张图片用不了，换一张 JPG 或 PNG 试试。",
            "no_balance" to "AI 的余额用完了，要在 DeepSeek（或 Anthropic）后台充值。",
            "network" to "网络连不上，检查一下网络再试。",
            "data_unavailable" to "读取你的数据时出错了，稍后再试。",
        )
    }
}

/** The request bodies, one per task (see supabase/functions/coach/index.ts). [today] is the user's own date. */
object CoachTasks {
    fun chat(history: List<Pair<String, String>>, tier: String, today: LocalDate) = buildJsonObject {
        put("task", "chat")
        put("history", buildJsonArray {
            history.forEach { (role, content) -> add(buildJsonObject { put("role", role); put("content", content) }) }
        })
        put("tier", tier)
        put("today", today.toString())
    }

    fun review(today: LocalDate) = buildJsonObject { put("task", "review"); put("today", today.toString()) }

    fun plan(today: LocalDate) = buildJsonObject { put("task", "plan"); put("today", today.toString()) }

    fun food(text: String, today: LocalDate) = buildJsonObject { put("task", "food"); put("text", text); put("today", today.toString()) }

    fun parse(text: String, today: LocalDate) = buildJsonObject { put("task", "parse"); put("text", text); put("today", today.toString()) }
}

/** What a food estimate gave: the items, the meal and day when the AI read them from the words, and its note. */
data class FoodEstimate(val items: List<NormFood>, val meal: String?, val date: LocalDate?, val note: String)

/** The food task's answer, cleaned up as the web page does (foodEstimate): at most 30 items, each with a name and some kcal. */
fun foodEstimate(answer: JsonObject): FoodEstimate {
    fun value(e: JsonElement?): Any? = when {
        e == null || e is JsonNull -> null
        e is JsonPrimitive && e.isString -> e.content
        e is JsonPrimitive -> e.booleanOrNull ?: e.doubleOrNull
        else -> e.toString()
    }
    val items = ((answer["items"] as? JsonArray) ?: JsonArray(emptyList())).mapNotNull { it as? JsonObject }.map { o ->
        normFood(value(o["name"]), value(o["unit"]), value(o["kcal"]), value(o["p"]), value(o["c"]), value(o["f"]), value(o["meal"]))
    }.filter { it.name.isNotEmpty() && it.kcal > 0 }.take(30)
    val date = (answer["date"] as? JsonPrimitive)?.contentOrNull?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) }
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return FoodEstimate(
        items = items,
        meal = (answer["meal"] as? JsonPrimitive)?.contentOrNull?.let { normMeal(it) },
        date = date,
        note = ((answer["note"] as? JsonPrimitive)?.contentOrNull ?: "").take(200),
    )
}
