package com.gymlog.app.data.ai

import android.content.Context
import com.gymlog.app.data.ai.ChatGptAuth.Callback
import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.sync.DataSpace
import com.gymlog.app.data.sync.dataSpace
import com.gymlog.app.data.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** A model the user's ChatGPT plan has: [slug] is what it is asked by, [name] what the user sees. */
data class ChatGptModel(val slug: String, val name: String)

/** What this phone knows of the user's ChatGPT account besides the tokens. It stays after signing out, to sign in to the same account again. */
data class ChatGptProfile(
    /** This app's client ID with that account, given at the first sign-in. */
    val clientId: String? = null,
    /** OpenAI's name for the account, and its e-mail address for the user to know it by. */
    val subject: String? = null,
    val email: String? = null,
    /** The user let the app use their plan, and didn't only say who they are. */
    val planUse: Boolean = false,
    /** The models to choose from, in OpenAI's order. */
    val models: List<ChatGptModel> = emptyList(),
    /** They have been told once that the AI now runs on their plan. */
    val told: Boolean = false,
) {
    /** The model [chosen] in the settings while the plan has it, or else the first. Null when no list is there yet. */
    fun modelFor(chosen: String): ChatGptModel? = models.firstOrNull { it.slug == chosen } ?: models.firstOrNull()
}

/** Where [ChatGptProfile] is kept. */
interface ChatGptStore {
    /** Stands for this installation at OpenAI: made up once, before the first sign-in, and the same ever after. */
    val hostId: String
    fun load(): ChatGptProfile
    fun save(p: ChatGptProfile)
}

/** In the app's private SharedPreferences: on this phone only, not synced, not in backups (android:allowBackup is off). */
internal class SharedChatGptStore(context: Context, space: DataSpace = context.dataSpace()) : ChatGptStore {
    private val app = context.applicationContext
    private val sp = app.getSharedPreferences("chatgpt" + space.suffix, Context.MODE_PRIVATE)

    // The installation is the same whichever data is open.
    override val hostId: String
        get() = synchronized(HOST) {
            val host = app.getSharedPreferences("chatgpt_host", Context.MODE_PRIVATE)
            host.getString("id", null) ?: "urn:uuid:${UUID.randomUUID()}".also { host.edit().putString("id", it).commit() }
        }

    override fun load() = ChatGptProfile(
        clientId = sp.getString("client_id", null),
        subject = sp.getString("subject", null),
        email = sp.getString("email", null),
        planUse = sp.getBoolean("plan_use", false),
        models = runCatching {
            (Json.parseToJsonElement(sp.getString("models", null)!!) as JsonArray).map { m ->
                (m as JsonArray).let { ChatGptModel(it[0].jsonPrimitive.content, it[1].jsonPrimitive.content) }
            }
        }.getOrDefault(emptyList()),
        told = sp.getBoolean("told", false),
    )

    override fun save(p: ChatGptProfile) {
        sp.edit()
            .putString("client_id", p.clientId)
            .putString("subject", p.subject)
            .putString("email", p.email)
            .putBoolean("plan_use", p.planUse)
            .putString("models", buildJsonArray { p.models.forEach { m -> addJsonArray { add(m.slug); add(m.name) } } }.toString())
            .putBoolean("told", p.told)
            .commit()
    }

    private companion object {
        val HOST = Any()
    }
}

/**
 * The ChatGPT account the user signed in with, one at a time. Its tokens are sealed in [vault], in the place of a
 * company's key; the rest is in [store]. [changed] is called when either is different from before. Blocking: call from
 * Dispatchers.IO.
 */
class ChatGptAccount internal constructor(
    private val vault: KeyVault,
    private val store: ChatGptStore,
    private val auth: ChatGptAuth,
    private val now: () -> Instant = Instant::now,
    private val changed: () -> Unit = {},
) {
    /**
     * Runs [send] with a token to ask with. When OpenAI turns it down ("key_rejected"), once more with a new one: that says
     * whether the sign-in still stands.
     */
    internal fun <T> withToken(send: (String) -> T): T {
        val token = token(null)
        return try {
            send(token)
        } catch (e: CoachError) {
            if (e.code != "key_rejected") throw e
            send(token(refused = token))
        }
    }

    /**
     * The token as it is, or the next one when it is about to run out or was [refused]. A refresh token works once, so
     * only one may be used at a time, and what it brings is kept whether or not the question is still wanted.
     */
    private fun token(refused: String?): String = synchronized(LOCK) {
        val t = tokens() ?: throw CoachError("no_key", provider = LABEL, unsent = true)
        if (!t.planUse) throw CoachError("chatgpt_no_plan_use", provider = LABEL, unsent = true)
        val at = now()
        val good = at < t.expiresAt && (at < t.expiresAt.minusSeconds(60) || (t.renewFrom != null && at < t.renewFrom))
        if (if (refused == null) good else t.access != refused) return t.access
        val next = try {
            auth.refresh(store.load().clientId.orEmpty(), t)
        } catch (e: CoachError) {
            val gone = e.code == ChatGptAuth.CLIENT_GONE
            val over = gone || e.code == "chatgpt_signed_out"
            // Only when OpenAI says so: with the network down the sign-in is as good as before.
            if (over) keep(null) { if (gone) ChatGptProfile(told = it.told) else it }
            throw CoachError(if (over) "chatgpt_signed_out" else e.code, e.message, LABEL, unsent = true)
        }
        keep(next) { it.copy(planUse = next.planUse) }
        if (!next.planUse) throw CoachError("chatgpt_no_plan_use", provider = LABEL, unsent = true)
        return next.access
    }

    /**
     * Signs in: [open] shows OpenAI's page in the browser, and [back] is called when the browser has come back from it,
     * with a yes or a no. It is the account from last time again, or, with [anew], one that this app isn't known to yet.
     * Whoever is signed in stays so until it is certain who comes next.
     */
    internal suspend fun signIn(anew: Boolean, limit: Duration = 10.minutes, open: suspend (String) -> Unit, back: suspend () -> Unit) {
        val known = if (anew) ChatGptProfile() else store.load()
        val attempt: ChatGptAuth.Attempt
        val answer = LoopbackListener().use { listener ->
            attempt = ChatGptAuth.Attempt(known.clientId, listener.redirectUri)
            open(auth.authorizeUrl(attempt, store.hostId, known.email, askAgain = known.subject != null && !known.planUse))
            withTimeoutOrNull(limit) { listener.await({ auth.readCallback(attempt, it) }, ::page) }
        } ?: throw CoachError("chatgpt_timeout", provider = LABEL)
        back()
        val yes = when (answer) {
            is Callback.Yes -> answer
            is Callback.No -> throw CoachError(if (answer.error == "access_denied") "chatgpt_declined" else "chatgpt_not_signed_in", answer.error, LABEL)
        }
        val new = yes.clientId != known.clientId
        // Kept before the code is used: if that fails, the account knows this app all the same, and the next try goes on from there.
        if (new) synchronized(LOCK) { if (tokens() == null) keep(null) { ChatGptProfile(clientId = yes.clientId, told = it.told) } }
        val (tokens, who) = try {
            // The keys first: the code is good for one time, so nothing may be left to go wrong after it.
            val keys = online { auth.keys() }
            online { auth.exchange(attempt, yes, keys) }
        } catch (e: CoachError) {
            if (e.code != ChatGptAuth.CLIENT_GONE) throw e
            synchronized(LOCK) { if (store.load().clientId == yes.clientId) keep(null) { ChatGptProfile(told = it.told) } }
            throw CoachError("chatgpt_not_signed_in", e.message, LABEL)
        }
        if (!new && known.subject != null && known.subject != who.subject) {
            tokens.refresh?.let { auth.revoke(yes.clientId, it) }
            throw CoachError("chatgpt_other_account", provider = LABEL)
        }
        val (before, client) = synchronized(LOCK) {
            (tokens() to store.load().clientId).also {
                keep(tokens) { p ->
                    (if (p.clientId == yes.clientId) p else ChatGptProfile(clientId = yes.clientId, told = p.told))
                        .copy(subject = who.subject, email = who.email, planUse = tokens.planUse)
                }
            }
        }
        // The account before, given up for another one. (With the same client ID that might end the new sign-in as well.)
        if (client != null && client != yes.clientId) before?.refresh?.let { auth.revoke(client, it) }
    }

    /** Runs [call], and again for up to a minute while there is no connection: the phone may only just be back from the browser. */
    private suspend fun <T> online(call: () -> T): T {
        val until = System.nanoTime() + 60_000_000_000
        while (true) {
            try {
                return call()
            } catch (e: CoachError) {
                if (e.code != "unreachable" || System.nanoTime() > until) throw e
            }
            delay(1000)
        }
    }

    /** What the browser shows when it comes back to the phone. */
    private fun page(c: Callback?): LoopbackListener.Page {
        val back = tr("回到练迹", "Back to Lianji", "Torna a Lianji")
        return when {
            c is Callback.Yes -> LoopbackListener.Page(
                tr("马上就好", "Almost done", "Quasi fatto"),
                tr("练迹正在完成登录。这个页面可以关掉了。", "Lianji is finishing the sign-in. You can close this page.", "Lianji sta completando l'accesso. Puoi chiudere questa pagina."), back,
            )
            c is Callback.No && c.error == "access_denied" -> LoopbackListener.Page(
                tr("没有登录", "Not signed in", "Accesso non effettuato"),
                tr("你没有同意，练迹什么权限也没拿到。这个页面可以关掉了。", "You didn't agree, so Lianji got no access. You can close this page.", "Non hai accettato, quindi Lianji non ha ottenuto alcun accesso. Puoi chiudere questa pagina."), back,
            )
            else -> LoopbackListener.Page(
                tr("登录没有完成", "The sign-in wasn't completed", "Accesso non completato"),
                tr("回到练迹，再登录一次。", "Go back to Lianji and sign in again.", "Torna a Lianji e accedi di nuovo."), back,
                status = "400 Bad Request",
            )
        }
    }

    /** Signs out here, and at OpenAI's end first. False when OpenAI couldn't be told. */
    fun signOut(): Boolean = synchronized(LOCK) {
        val told = tokens()?.refresh?.let { auth.revoke(store.load().clientId.orEmpty(), it) } ?: true
        keep(null) { it }
        told
    }

    /** See [ChatGptProfile.modelFor]. */
    internal fun model(chosen: String): String? = store.load().modelFor(chosen)?.slug

    /** The models the plan has. Empty: to be looked up again. */
    internal fun saveModels(models: List<ChatGptModel>) = synchronized(LOCK) { keep { it.copy(models = models) } }

    /** The user has read that the AI now runs on their plan. */
    fun told() = synchronized(LOCK) { keep { it.copy(told = true) } }

    private fun tokens(): ChatGptTokens? = vault.load(AiProvider.CHATGPT)?.let(ChatGptTokens::of)

    /** Keeps [tokens] (null: none any more) and what [change] makes of the rest. Only under [LOCK], like the next. */
    private fun keep(tokens: ChatGptTokens?, change: (ChatGptProfile) -> ChatGptProfile) {
        if (tokens == null) vault.delete(AiProvider.CHATGPT) else vault.save(AiProvider.CHATGPT, tokens.toJson())
        keep(change)
    }

    private fun keep(change: (ChatGptProfile) -> ChatGptProfile) {
        store.save(change(store.load()))
        changed()
    }

    companion object {
        private val LOCK = Any()
        private val LABEL = AiProvider.CHATGPT.label

        internal fun of(context: Context, space: DataSpace = context.dataSpace()): ChatGptAccount {
            val app = context.applicationContext
            return ChatGptAccount(
                KeyVault.of(app, space), SharedChatGptStore(app, space), Ai.debugBase(app)?.let { ChatGptAuth(it) } ?: ChatGptAuth(),
                changed = { AiState.refresh(app) },
            )
        }
    }
}
