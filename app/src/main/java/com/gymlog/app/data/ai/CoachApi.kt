package com.gymlog.app.data.ai

import com.gymlog.app.data.core.NormFood
import com.gymlog.app.data.core.normFood
import com.gymlog.app.data.core.normMeal
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.sync.SyncConfig
import com.gymlog.app.data.tr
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

        /** What to tell the user, in the web page's words (its aiErr). signed_out: the request couldn't start. */
        fun message(code: String?): String = when (code) {
            "signed_out" -> tr("登录后才能用 AI：在设置里登录账号。", "Sign in under Settings to use the AI.", "Accedi nelle Impostazioni per usare l'IA.")
            "not_declared" -> tr("AI 功能当前不可用。", "The AI isn't available right now.", "L'IA non è disponibile al momento.")
            "rate_limited" -> tr("请求太频繁或已经用到额度上限，稍后再试。", "Too many requests, or the limit is used up. Try again later.", "Troppe richieste, o il limite è esaurito. Riprova più tardi.")
            "session_expired" -> tr("登录已过期，请在设置里重新登录。", "Your sign-in expired. Sign in again in Settings.", "L'accesso è scaduto. Accedi di nuovo nelle Impostazioni.")
            "refused" -> tr("这个问题 AI 没法回答，换个问法试试。", "The AI can't answer that. Try asking in another way.", "L'IA non può rispondere a questo. Prova a chiedere in un altro modo.")
            "empty_completion" -> tr("AI 没有给出回答，换个问法试试。", "The AI gave no answer. Try asking in another way.", "L'IA non ha risposto. Prova a chiedere in un altro modo.")
            "invalid_json" -> tr("没能解析成结构化的结果，换个说法再试一次。", "Couldn't read the answer. Try again in other words.", "Impossibile leggere la risposta. Riprova con altre parole.")
            "prompt_too_large" -> tr("数据太多，超出 AI 一次能读的长度。", "That's more data than the AI can read at once.", "Sono più dati di quanti l'IA ne possa leggere in una volta.")
            "image_rejected" -> tr("这张图片用不了，换一张 JPG 或 PNG 试试。", "That picture doesn't work. Try a JPG or PNG.", "Questa immagine non va bene. Prova con un JPG o un PNG.")
            "no_balance" -> tr("AI 的余额用完了，要在 DeepSeek（或 Anthropic）后台充值。", "The AI account is out of credit. Top it up with DeepSeek (or Anthropic).", "Il credito dell'account IA è esaurito. Ricaricalo su DeepSeek (o Anthropic).")
            "network" -> tr("网络连不上，检查一下网络再试。", "No connection. Check your network and try again.", "Nessuna connessione. Controlla la rete e riprova.")
            "data_unavailable" -> tr("读取你的数据时出错了，稍后再试。", "Couldn't read your data. Try again later.", "Impossibile leggere i tuoi dati. Riprova più tardi.")
            else -> tr("连接中断了，请再试一次。", "The connection broke off. Try again.", "La connessione si è interrotta. Riprova.")
        }
    }
}

/**
 * The request bodies, one per task (see supabase/functions/coach/index.ts). [today] is the user's own
 * date. The function asks the AI in Chinese; with the app in English or Italian, the words sent from here
 * ask for that language back. (The 7-day plan sends none, so it stays Chinese.)
 */
object CoachTasks {
    fun chat(history: List<Pair<String, String>>, tier: String, today: LocalDate) = buildJsonObject {
        put("task", "chat")
        put("history", buildJsonArray {
            history.forEachIndexed { i, (role, content) ->
                add(buildJsonObject { put("role", role); put("content", content + if (i == history.lastIndex) answerIn() else "") })
            }
        })
        put("tier", tier)
        put("today", today.toString())
    }

    fun review(today: LocalDate) =
        when (appLang) {
            Lang.ZH -> buildJsonObject { put("task", "review"); put("today", today.toString()) }
            Lang.EN -> chat(listOf("user" to ENGLISH_REVIEW), "default", today)
            Lang.IT -> chat(listOf("user" to ITALIAN_REVIEW), "default", today)
        }

    /** Asks for the answer in the app's language; nothing for Chinese, the function's own. */
    private fun answerIn(): String = when (appLang) {
        Lang.ZH -> ""
        Lang.EN -> "\n\n(Answer in English.)"
        Lang.IT -> "\n\n(Rispondi in italiano.)"
    }

    /** The function's own request for the review (reviewAsk). */
    private const val ENGLISH_REVIEW = "Write a review of my training this week in three parts: ### Going well, ### Watch out for, ### The next 7 days. " +
        "Go through the next 7 days day by day, with the main exercises, sets × reps and target weight or RPE. About 250 words."

    private const val ITALIAN_REVIEW = "Scrivi un'analisi del mio allenamento di questa settimana in tre parti: ### Cosa va bene, ### A cosa fare attenzione, ### I prossimi 7 giorni. " +
        "Descrivi i prossimi 7 giorni giorno per giorno, con gli esercizi principali, serie × ripetizioni e peso o RPE obiettivo. Circa 250 parole."

    fun plan(today: LocalDate) = buildJsonObject { put("task", "plan"); put("today", today.toString()) }

    fun food(text: String, today: LocalDate) = buildJsonObject {
        put("task", "food")
        put("text", text + when (appLang) {
            Lang.ZH -> ""
            Lang.EN -> "\n(Write name, unit and note in English.)"
            Lang.IT -> "\n(Scrivi nome, unità e nota in italiano.)"
        })
        put("today", today.toString())
    }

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
