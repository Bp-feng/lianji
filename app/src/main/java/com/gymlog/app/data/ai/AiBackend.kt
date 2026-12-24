package com.gymlog.app.data.ai

import android.content.Context
import android.content.pm.ApplicationInfo
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.core.AiTurn
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.core.taskInput
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.sync.dataSpace
import com.gymlog.app.data.sync.SyncConfig
import com.gymlog.app.data.sync.SyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Where the app's AI requests go. [body] is a task as [CoachTasks] writes it (chat, review, plan, food),
 * [images] base64 JPEG. [onText] sees the answer so far, on the request's own thread. Every failure is a
 * CoachError, and so is an answer that isn't whole (declined, cut off or unfinished): what is returned can
 * be kept. [abort] stops it with CoachError("cancelled"); cancelling the coroutine stops it as well, and
 * then nothing comes of it any more.
 */
interface AiBackend {
    suspend fun ask(
        body: JsonObject,
        images: List<String> = emptyList(),
        onText: (String) -> Unit = {},
        abort: CoachApi.Abort? = null,
    ): String
}

/**
 * Asks for a JSON answer and returns what [read] makes of it (null: not the JSON that was asked for). When there is
 * no such JSON in the answer, or nothing at all, it asks once more, which is one more request; if that is no
 * better, it fails with "invalid_json" or "empty_completion".
 */
suspend fun <T : Any> AiBackend.askJson(
    body: JsonObject,
    images: List<String> = emptyList(),
    abort: CoachApi.Abort? = null,
    read: (JsonObject) -> T?,
): T {
    suspend fun once() = read(CoachApi.parseJson(ask(body, images, abort = abort))) ?: throw CoachError("invalid_json")
    return try {
        once()
    } catch (e: CoachError) {
        if (e.code != "invalid_json" && e.code != "empty_completion") throw e
        once()
    }
}

/**
 * Runs the blocking [call] on an IO thread, in such a way that cancelling the coroutine ends it too: the
 * coroutine goes on at once, the call's connection is closed, and what it still returns or throws is dropped.
 */
private suspend fun stoppable(abort: CoachApi.Abort?, call: (CoachApi.Abort) -> String): String {
    val stop = abort ?: CoachApi.Abort()
    return suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { stop.abort() }
        Dispatchers.IO.asExecutor().execute { waiting.resumeWith(runCatching { call(stop) }) }
    }
}

/**
 * The 练迹 coach function: needs the user signed in, and builds the prompt from their cloud data, so
 * the phone's changes are sent first (except for a food estimate, which reads no data).
 */
class ServerAi(private val dataKey: String, private val api: CoachApi = CoachApi()) : AiBackend {
    override suspend fun ask(body: JsonObject, images: List<String>, onText: (String) -> Unit, abort: CoachApi.Abort?): String =
        withContext(Dispatchers.IO) {
            if (body.str("task") != "food") SyncManager.pushPending(dataKey)
            val token = SyncManager.freshSession(dataKey)?.accessToken ?: throw CoachError("signed_out")
            stoppable(abort) { stop -> api.ask(body, images, token, onText, stop) }
        }
}

/**
 * The user's own key (or ChatGPT sign-in), straight from the phone to their AI company: the coach function's work, done here.
 * The prompt is built from this phone's data (CorePrompts, word for word the function's), nothing goes
 * through the 练迹 server, and no sign-in is needed. Before anything is sent: the user must have agreed
 * to send their data to that company, have a key, and have requests left today ([AiPrefs.take]).
 */
class DirectAi(
    private val prefs: AiPrefsStore,
    private val keys: KeyVault,
    private val source: suspend (LocalDate) -> CoreSource,
    private val latestReview: suspend () -> String?,
    private val call: (AiProvider) -> AiCall,
    private val now: () -> LocalDate = LocalDate::now,
) : AiBackend {
    override suspend fun ask(body: JsonObject, images: List<String>, onText: (String) -> Unit, abort: CoachApi.Abort?): String =
        withContext(Dispatchers.IO) {
            val settings = prefs.load()
            val provider = settings.provider
            val label = provider.label
            settings.notAgreed()?.let { throw CoachError(it, provider = label) }
            val key = keys.load(provider) ?: throw CoachError("no_key", provider = label)
            // The coach function's checks on what it is sent.
            if (images.size > MAX_IMAGES || images.any { it.length > 7_000_000 }) throw CoachError("image_rejected")
            val task = body.str("task") ?: throw CoachError("bad_request", "no task")
            val text = body.str("text").orEmpty()
            val history = turnsOf(body["history"])
            if (text.length + history.sumOf { it.content.length + 30 } > MAX_INPUT_CHARS) throw CoachError("prompt_too_large")
            val today = body.str("today")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: now()
            val input = source(today).taskInput(
                task, text = text, history = history, tier = body.str("tier"), hasImg = images.isNotEmpty(),
                advice = if (task == "plan") latestReview() else null,
            ) ?: throw CoachError("bad_request", "unknown task")
            if (input.turns.sumOf { it.content.length + 30 } > MAX_INPUT_CHARS) throw CoachError("prompt_too_large")
            if (input.turns.lastOrNull()?.role != "user") throw CoachError("bad_request", "input must end with a user turn")
            ensureActive()
            if (abort?.aborted == true) throw CoachError("cancelled")
            // Counted when sent: a stopped or failed request has still been paid for, unless it never got out.
            val day = now()
            synchronized(COUNT_LOCK) { prefs.save(prefs.load().take(day)) }
            val req = AiRequest(input.turns, images, input.tier ?: "default", input.json)
            try {
                stoppable(abort) { stop -> call(provider).ask(req, key, settings.model, onText, { stop.aborted }, stop) }
            } catch (e: CoachError) {
                if (e.unsent) synchronized(COUNT_LOCK) { prefs.save(prefs.load().giveBack(day)) }
                throw e
            }
        }

    companion object {
        private const val MAX_IMAGES = 4
        private const val MAX_INPUT_CHARS = 400_000
        private val REVIEW_AGE: Duration = Duration.ofDays(10)
        private val COUNT_LOCK = Any()

        /** The words of [review] that go along when a plan is asked for: none once it is over 10 days old, they are no longer about now. */
        internal fun recentReview(review: CoachNote?, now: Instant): String? =
            review?.takeIf { Duration.between(it.createdAt, now) <= REVIEW_AGE }?.text

        /**
         * The call for [p]; [base] (debug builds only, see [Ai.debugBase]) sends every company's requests to one test
         * server instead, at the same paths. ChatGPT is asked for [account], the one signed in with.
         */
        fun callFor(p: AiProvider, base: String?, account: () -> ChatGptAccount): AiCall = when (p) {
            AiProvider.DEEPSEEK -> if (base == null) ChatCompletionsCall.deepSeek() else ChatCompletionsCall(p, "$base/chat/completions", "$base/user/balance")
            AiProvider.CLAUDE -> if (base == null) ClaudeCall() else ClaudeCall(base)
            AiProvider.OPENROUTER -> if (base == null) ChatCompletionsCall.openRouter() else ChatCompletionsCall(p, "$base/api/v1/chat/completions", "$base/api/v1/key")
            AiProvider.CHATGPT -> if (base == null) ChatGptCall(account()) else ChatGptCall(account(), "$base/v1")
        }

        /** The chat's turns as the function's toTurns reads them: only user and assistant turns with words. */
        internal fun turnsOf(e: Any?): List<AiTurn> = (e as? JsonArray).orEmpty().mapNotNull { t ->
            val o = t as? JsonObject ?: return@mapNotNull null
            val role = o.str("role")
            val content = (o["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if ((role == "user" || role == "assistant") && !content.isNullOrBlank()) AiTurn(role, content) else null
        }
    }
}

/**
 * The app's AI, the way the settings say: off, the 练迹 server, or the user's own key. With no mode
 * picked yet, the server when signed in and off when not ([AiPrefs.modeFor]).
 */
class Ai(
    private val prefs: AiPrefsStore,
    private val server: AiBackend,
    private val direct: AiBackend,
    private val signedIn: () -> Boolean = { SyncManager.status.value.signedIn },
    /** This build has a server (SyncConfig.enabled). */
    private val hasServer: Boolean = true,
) : AiBackend {
    override suspend fun ask(body: JsonObject, images: List<String>, onText: (String) -> Unit, abort: CoachApi.Abort?): String {
        val p = withContext(Dispatchers.IO) { prefs.load() }
        return when (p.modeFor(signedIn(), hasServer)) {
            AiMode.OFF -> throw CoachError(p.offReason(hasServer))
            AiMode.SERVER -> server.ask(body, images, onText, abort)
            AiMode.OWN_KEY -> direct.ask(body, images, onText, abort)
        }
    }

    companion object {
        fun of(context: Context): Ai {
            val app = context.applicationContext
            val space = app.dataSpace()
            val prefs = SharedAiPrefs(app, space)
            val dao = GymLogDatabase.forSpace(app, space).lianjiDao()
            val base = debugBase(app)
            val direct = DirectAi(
                prefs, KeyVault.of(app, space),
                source = { today -> dao.coreSource(LianjiNames.load(app), today) },
                latestReview = { DirectAi.recentReview(dao.latestCoachNote(), Instant.now()) },
                call = { p -> DirectAi.callFor(p, base) { ChatGptAccount.of(app, space) } },
            )
            return Ai(prefs, ServerAi(space.suffix), direct, hasServer = SyncConfig.enabled && !space.restored)
        }

        /**
         * Debug builds only: a test server for all the companies, from the file ai_debug_base.txt in the
         * app's private folder (written with adb run-as for the emulator check; cleartext is allowed only to
         * the emulator's host, 10.0.2.2, and only in debug builds). Release builds never read it.
         */
        fun debugBase(context: Context): String? {
            if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return null
            val f = File(context.filesDir, "ai_debug_base.txt")
            return f.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.startsWith("http://10.0.2.2:") }
        }
    }
}

private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
