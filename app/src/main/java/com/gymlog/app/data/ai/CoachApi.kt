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
import kotlin.concurrent.thread

/**
 * The AI, through the coach Edge Function (supabase/functions/coach): the app sends only the task
 * and the function builds the prompt from the user's cloud data, exactly as for the web page. The
 * answer streams back as plain text. Blocking: call from Dispatchers.IO.
 */
class CoachApi(
    private val url: String = SyncConfig.URL + "/functions/v1/coach",
    private val apiKey: String = SyncConfig.PUBLISHABLE_KEY,
) {
    /**
     * Why a request failed, with the same codes (and messages) as the web page. [provider] names the
     * AI company when the user's own key was used, for the messages about their key and credit. [unsent]: the question
     * never got out to the company, so it isn't one of the day's.
     */
    class CoachError(
        val code: String,
        message: String? = null,
        val provider: String? = null,
        val unsent: Boolean = code == "unreachable",
    ) : Exception(message ?: code) {
        /** Of the user's ChatGPT plan: the place to go is its usage settings. */
        val atLimit: Boolean get() = code == "chatgpt_limit"
    }

    /**
     * Stops a request from another thread: closes its connection, so a read still waiting for the
     * first words ends at once (and the function stops writing the answer) instead of at the next chunk.
     */
    class Abort {
        @Volatile var aborted = false
            private set
        @Volatile private var close: (() -> Unit)? = null

        internal fun attach(c: HttpURLConnection) = attach { c.disconnect() }

        /** [stop] ends the request in flight (closes its connection or stream); it may run twice. */
        internal fun attach(stop: () -> Unit) {
            close = stop
            if (aborted) stop()
        }

        /** Safe on the main thread: closing can write to the connection, so it gets a thread of its own. */
        fun abort() {
            aborted = true
            close?.let { thread(isDaemon = true, name = "ai-stop") { runCatching(it) } }
        }
    }

    /**
     * Sends [body] (see [CoachTasks]) with [images] (base64 JPEG) and returns the answer when it is whole.
     * [onText] sees the answer so far as it arrives; [abort] can stop it at any moment, and it then
     * throws CoachError("cancelled").
     */
    fun ask(
        body: JsonObject,
        images: List<String>,
        token: String,
        onText: (String) -> Unit = {},
        abort: Abort? = null,
    ): String {
        val stopped = { abort?.aborted == true }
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
            val code = conn.responseCode
            if (code !in 200..299) {
                val said = conn.errorText()
                throw if (stopped()) CoachError("cancelled") else errorFor(code, said)
            }
            val out = StringBuilder()
            InputStreamReader(conn.inputStream, Charsets.UTF_8).use { r ->
                val buf = CharArray(1024)
                while (!stopped()) {
                    val n = r.read(buf)
                    if (n < 0) break
                    out.append(buf, 0, n)
                    onText(out.toString())
                }
            }
            if (stopped()) throw CoachError("cancelled")
            val answer = out.toString()
            NOTES.entries.firstOrNull { (note, _) -> answer.endsWith(note) }?.let { (note, code) ->
                onText(answer.removeSuffix(note))
                throw CoachError(code)
            }
            if (answer.isBlank()) throw CoachError("empty_completion")
            return answer
        } catch (e: IOException) {
            throw failed(e)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * What the function writes under an answer that didn't end normally (by then it has already replied
         * 200), and the code for it here: the note is no part of the answer.
         */
        internal val NOTES = mapOf(
            "\n\n（回答太长，被截断了。）" to "truncated",
            "\n\n（这个请求没有得到回答，换个说法试试。）" to "refused",
            "\n\n（DeepSeek 服务繁忙，回答没写完，稍后再试。）" to "unfinished",
        )

        /** The web page's mapping (cloud.js callAI) of an HTTP error to a code. */
        fun errorFor(status: Int, body: String): CoachError {
            val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            fun str(k: String) = (o?.get(k) as? JsonPrimitive)?.contentOrNull
            val code = when (status) {
                401 -> "session_expired"
                429 -> "rate_limited"
                413 -> "prompt_too_large"
                404 -> "not_declared"
                // "network" from the function: it couldn't reach the AI company. The phone's own network works.
                else -> str("error")?.takeIf { it != "network" } ?: "upstream_error"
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

        /** What to tell the user about [e]. */
        fun message(e: CoachError): String = message(e.code, e.provider)

        /**
         * What to tell the user, in the web page's words (its aiErr). signed_out: the request couldn't start.
         * With [provider] (the own-key mode), the messages about the key and the credit name the user's AI company.
         */
        fun message(code: String?, provider: String? = null): String = when {
            code == "no_balance" && provider != null -> tr(
                "你的 $provider 账户余额用完了，到 $provider 网站充值后再试。",
                "Your $provider account is out of credit. Top it up on the $provider website and try again.",
                "Il credito del tuo account $provider è esaurito. Ricaricalo sul sito di $provider e riprova.",
            )
            provider == AiProvider.CHATGPT.label -> chatGptMessage(code) ?: commonMessage(code, provider)
            else -> commonMessage(code, provider)
        }

        /** ChatGPT is signed in to and has a plan, where the others have a key and a balance. Null: nothing of its own to say. */
        private fun chatGptMessage(code: String?): String? = when (code) {
            "no_consent" -> tr(
                "用 ChatGPT 之前，要先在设置里同意把数据发给 OpenAI。",
                "Before using ChatGPT, agree in Settings to send your data to OpenAI.",
                "Prima di usare ChatGPT, accetta nelle Impostazioni di inviare i tuoi dati a OpenAI.",
            )
            "no_key" -> tr("还没有登录 ChatGPT，到设置里登录。", "You aren't signed in to ChatGPT yet. Sign in in Settings.", "Non hai ancora effettuato l'accesso a ChatGPT. Accedi nelle Impostazioni.")
            "key_rejected" -> tr(
                "ChatGPT 没有接受你的登录。到设置里退出，再重新登录。",
                "ChatGPT didn't accept your sign-in. Sign out in Settings, then sign in again.",
                "ChatGPT non ha accettato il tuo accesso. Esci nelle Impostazioni e accedi di nuovo.",
            )
            "forbidden" -> tr(
                "OpenAI 拒绝了这个请求，可能是你现在所在的地区不支持。",
                "OpenAI refused this request. It may not support the region you are in now.",
                "OpenAI ha rifiutato la richiesta. Forse non supporta la zona in cui ti trovi ora.",
            )
            "chatgpt_signed_out" -> tr("ChatGPT 的登录失效了，到设置里重新登录。", "Your ChatGPT sign-in has ended. Sign in again in Settings.", "L'accesso a ChatGPT non è più valido. Accedi di nuovo nelle Impostazioni.")
            "chatgpt_no_plan_use" -> tr(
                "你登录了 ChatGPT，但没有允许练迹用你的会员额度。到设置里允许。",
                "You signed in to ChatGPT but didn't let Lianji use your plan. Allow it in Settings.",
                "Hai effettuato l'accesso a ChatGPT ma non hai permesso a Lianji di usare il tuo piano. Consentilo nelle Impostazioni.",
            )
            "chatgpt_limit" -> tr(
                "ChatGPT 的额度用到上限了，可能是会员额度，也可能是你给练迹设的上限。可以在 ChatGPT 的用量设置里查看。",
                "You've reached a ChatGPT usage limit: your plan's, or the one you set for Lianji. See ChatGPT's usage settings.",
                "Hai raggiunto un limite di utilizzo di ChatGPT: quello del tuo piano o quello che hai impostato per Lianji. Guarda le impostazioni di utilizzo di ChatGPT.",
            )
            "chatgpt_not_eligible" -> tr(
                "这个 ChatGPT 账号不能在别的应用里用会员额度，可能是方案或工作区不支持。",
                "This ChatGPT account can't use its plan in other apps. Its plan or workspace may not allow it.",
                "Questo account ChatGPT non può usare il suo piano in altre app. Forse il piano o lo spazio di lavoro non lo permette.",
            )
            "chatgpt_not_signed_in" -> tr("登录没有完成，再登录一次。", "The sign-in wasn't completed. Sign in again.", "L'accesso non è stato completato. Accedi di nuovo.")
            "chatgpt_declined" -> tr("你在 ChatGPT 的页面上没有同意，所以没有登录。", "You didn't agree on ChatGPT's page, so you aren't signed in.", "Non hai accettato sulla pagina di ChatGPT, quindi l'accesso non è avvenuto.")
            "chatgpt_other_account" -> tr(
                "你登录的是另一个 ChatGPT 账号，和上次的不一样。要换账号，点“换个账号登录”。",
                "That is another ChatGPT account than last time. To change accounts, tap “Use another account”.",
                "È un account ChatGPT diverso dall'ultima volta. Per cambiare account, tocca “Usa un altro account”.",
            )
            "chatgpt_clock" -> tr(
                "手机的时间不对，没法确认登录。在手机设置里打开自动设置时间，再登录一次。",
                "The phone's clock is wrong, so the sign-in couldn't be checked. Set the time automatically in the phone's settings, then sign in again.",
                "L'orologio del telefono è sbagliato e l'accesso non si può verificare. Imposta l'ora automatica nelle impostazioni del telefono, poi accedi di nuovo.",
            )
            "chatgpt_timeout" -> tr("等了 10 分钟没有等到登录结果，已经停了。要用的话再登录一次。", "No sign-in came within 10 minutes, so the wait has ended. Sign in again if you want to.", "In 10 minuti non è arrivato alcun accesso e l'attesa è finita. Accedi di nuovo se vuoi.")
            "chatgpt_no_browser" -> tr("没有找到能打开登录页的浏览器。装一个浏览器再试。", "There is no browser to open the sign-in page with. Install one and try again.", "Non c'è un browser per aprire la pagina di accesso. Installane uno e riprova.")
            else -> null
        }

        private fun commonMessage(code: String?, provider: String?): String = when (code) {
            "key_rejected" -> tr(
                "${provider ?: "AI 服务"} 不接受这个 Key。在设置里检查一下，或重新粘贴。",
                "${provider ?: "The AI service"} doesn't accept this key. Check it in Settings, or paste it again.",
                "${provider ?: "Il servizio IA"} non accetta questa chiave. Controllala nelle Impostazioni o incollala di nuovo.",
            )
            "no_key" -> tr(
                "还没有 ${provider ?: "AI"} 的 Key：在设置里粘贴你自己的 Key。",
                "There's no ${provider ?: "AI"} key yet. Paste your own key in Settings.",
                "Manca la chiave ${provider ?: "IA"}. Incolla la tua chiave nelle Impostazioni.",
            )
            "no_consent" -> tr(
                "用自己的 Key 之前，要先在设置里同意把数据发给 ${provider ?: "这家 AI 公司"}。",
                "Before using your own key, agree in Settings to send your data to ${provider ?: "that AI company"}.",
                "Prima di usare la tua chiave, accetta nelle Impostazioni di inviare i tuoi dati a ${provider ?: "quell'azienda IA"}.",
            )
            "daily_limit" -> tr(
                "今天的 AI 次数用完了。明天再来，或在设置里调高每天的上限。",
                "Today's AI requests are used up. Come back tomorrow, or raise the daily limit in Settings.",
                "Le richieste IA di oggi sono esaurite. Torna domani o alza il limite giornaliero nelle Impostazioni.",
            )
            "owner_only" -> tr(
                "服务器 AI 只对本人开放，请在设置里填自己的 Key。",
                "The server AI is only for its owner. Add your own key in Settings.",
                "L'IA del server è riservata al proprietario. Aggiungi la tua chiave nelle Impostazioni.",
            )
            "ai_off" -> tr("AI 已关闭，可以在设置里打开。", "The AI is turned off. You can turn it on in Settings.", "L'IA è disattivata. Puoi attivarla nelle Impostazioni.")
            // Claude, OpenRouter and ChatGPT have a model to pick; DeepSeek's goes by the tier and the server's is its own.
            "bad_request" -> if (provider != null && provider != AiProvider.DEEPSEEK.label) tr(
                "$provider 不接受这个请求，看看设置里的型号对不对。",
                "$provider didn't accept this request. Check the model in Settings.",
                "$provider non ha accettato la richiesta. Controlla il modello nelle Impostazioni.",
            ) else tr(
                "${provider?.let { "$it " } ?: "AI 服务"}不接受这个请求。再试一次，一直不行的话可能要更新 App。",
                "${provider ?: "The AI service"} didn't accept this request. Try again. If it keeps happening, the app may need an update.",
                "${provider ?: "Il servizio IA"} non ha accettato la richiesta. Riprova. Se continua a succedere, forse l'app va aggiornata.",
            )
            "upstream_error" -> tr(
                "${provider ?: "AI"} 服务繁忙或出了故障，稍后再试。",
                "${provider ?: "The AI service"} is busy or has a problem. Try again later.",
                "${provider ?: "Il servizio IA"} è sovraccarico o ha un problema. Riprova più tardi.",
            )
            "forbidden" -> tr(
                "AI 服务拒绝了这个请求（内容审核，或者 Key 设了额度上限）。",
                "The AI service refused this request (a content check, or a spending limit on the key).",
                "Il servizio IA ha rifiutato la richiesta (un controllo dei contenuti, o un limite di spesa sulla chiave).",
            )
            "signed_out" -> tr(
                "在设置里打开 AI：登录账号用练迹的服务器，用 ChatGPT 登录，或者填你自己的 Key。",
                "Turn on the AI in Settings: sign in to use the Lianji server, sign in with ChatGPT, or add your own key.",
                "Attiva l'IA nelle Impostazioni: accedi per usare il server di Lianji, accedi con ChatGPT, o aggiungi la tua chiave.",
            )
            "set_up_ai" -> tr(
                "在设置里打开 AI：用 ChatGPT 登录，或者填你自己的 Key。",
                "Turn on the AI in Settings: sign in with ChatGPT, or add your own key.",
                "Attiva l'IA nelle Impostazioni: accedi con ChatGPT, o aggiungi la tua chiave.",
            )
            "not_declared" -> tr("AI 功能当前不可用。", "The AI isn't available right now.", "L'IA non è disponibile al momento.")
            "rate_limited" -> tr("请求太频繁或已经用到额度上限，稍后再试。", "Too many requests, or the limit is used up. Try again later.", "Troppe richieste, o il limite è esaurito. Riprova più tardi.")
            "session_expired" -> tr("登录已过期，请在设置里重新登录。", "Your sign-in expired. Sign in again in Settings.", "L'accesso è scaduto. Accedi di nuovo nelle Impostazioni.")
            "refused" -> tr("AI 没有回答这个请求，换个说法或稍后再试。", "The AI didn't answer this request. Try other words, or try again later.", "L'IA non ha risposto a questa richiesta. Prova con altre parole o riprova più tardi.")
            "truncated" -> tr("回答太长，被截断了。可以再试一次。", "The answer was too long and got cut off. You can try again.", "La risposta era troppo lunga ed è stata troncata. Puoi riprovare.")
            "unfinished" -> tr(
                "${provider ?: "AI"} 服务繁忙，回答没写完，稍后再试。",
                "${provider ?: "The AI service"} is busy and the answer is unfinished. Try again later.",
                "${provider ?: "Il servizio IA"} è sovraccarico e la risposta è incompleta. Riprova più tardi.",
            )
            "empty_completion" -> tr("AI 没有给出回答，换个问法试试。", "The AI gave no answer. Try asking in another way.", "L'IA non ha risposto. Prova a chiedere in un altro modo.")
            "invalid_json" -> tr("没能解析成结构化的结果，换个说法再试一次。", "Couldn't read the answer. Try again in other words.", "Impossibile leggere la risposta. Riprova con altre parole.")
            "prompt_too_large" -> tr("数据太多，超出 AI 一次能读的长度。", "That's more data than the AI can read at once.", "Sono più dati di quanti l'IA ne possa leggere in una volta.")
            "image_rejected" -> tr("这张图片用不了，换一张 JPG 或 PNG 试试。", "That picture doesn't work. Try a JPG or PNG.", "Questa immagine non va bene. Prova con un JPG o un PNG.")
            "no_balance" -> tr("AI 的余额用完了，要在 DeepSeek（或 Anthropic）后台充值。", "The AI account is out of credit. Top it up with DeepSeek (or Anthropic).", "Il credito dell'account IA è esaurito. Ricaricalo su DeepSeek (o Anthropic).")
            "network", "unreachable" -> tr("网络连不上，检查一下网络再试。", "No connection. Check your network and try again.", "Nessuna connessione. Controlla la rete e riprova.")
            "data_unavailable" -> tr("读取你的数据时出错了，稍后再试。", "Couldn't read your data. Try again later.", "Impossibile leggere i tuoi dati. Riprova più tardi.")
            else -> tr("连接中断了，请再试一次。", "The connection broke off. Try again.", "La connessione si è interrotta. Riprova.")
        }
    }
}

/** What an error reply says, or "" when it says nothing or breaks off halfway: its status still tells what went wrong. */
internal fun HttpURLConnection.errorText(): String =
    try {
        errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
    } catch (_: IOException) {
        ""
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
