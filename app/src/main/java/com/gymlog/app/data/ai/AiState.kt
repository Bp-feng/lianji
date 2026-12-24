package com.gymlog.app.data.ai

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import com.gymlog.app.data.ai.CoachApi.CoachError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** The AI settings, which companies have a key stored (for ChatGPT: a sign-in), and the ChatGPT account, as the screens show them. */
data class AiSetup(val prefs: AiPrefs = AiPrefs(), val withKey: Set<AiProvider> = emptySet(), val chatGpt: ChatGptProfile = ChatGptProfile()) {
    /**
     * What keeps the AI from being asked now, as an error code for [CoachApi.message] (with
     * [AiPrefs.provider]'s label), or null when nothing does. Running out of requests today shows only
     * when it happens. [server]: this build has a server (SyncConfig.enabled).
     */
    fun blocker(signedIn: Boolean, server: Boolean = true): String? = when (prefs.modeFor(signedIn, server)) {
        AiMode.OFF -> prefs.offReason(server)
        AiMode.SERVER -> if (signedIn) null else "signed_out"
        AiMode.OWN_KEY -> prefs.notAgreed() ?: when {
            prefs.provider !in withKey -> "no_key"
            prefs.provider == AiProvider.CHATGPT && !chatGpt.planUse -> "chatgpt_no_plan_use"
            else -> null
        }
    }

    /** What is asked now runs on the user's ChatGPT plan. */
    val onChatGptPlan: Boolean get() = prefs.mode == AiMode.OWN_KEY && prefs.provider == AiProvider.CHATGPT && blocker(signedIn = false) == null
}

/**
 * The one place the AI settings and keys change, so every screen watching [flow] sees it (the daily
 * count too: [SharedAiPrefs.save] reports here). The keys never enter the flow, only which companies have one.
 */
object AiState {
    private val state = MutableStateFlow<AiSetup?>(null)

    fun flow(context: Context): StateFlow<AiSetup?> {
        if (state.value == null) refresh(context)
        return state.asStateFlow()
    }

    private var dataKey: String? = null

    @Synchronized
    fun refresh(context: Context) {
        val space = context.dataSpace()
        val vault = KeyVault.of(context, space)
        dataKey = space.suffix
        state.value = AiSetup(SharedAiPrefs(context, space).load(), AiProvider.entries.filter { vault.stored(it) }.toSet(), SharedChatGptStore(context, space).load())
    }

    @Synchronized
    internal fun saved(key: String, prefs: AiPrefs) {
        if (key == dataKey) state.update { it?.copy(prefs = prefs) }
    }

    /** Changes the settings (the daily count is never changed here). */
    fun update(context: Context, change: (AiPrefs) -> AiPrefs) {
        val store = SharedAiPrefs(context)
        synchronized(this) {
            val now = store.load()
            store.save(change(now).copy(usedOn = now.usedOn, usedCount = now.usedCount))
        }
        refresh(context)
    }

    /** The user agreed to send their data to [p]: it becomes the company used, in the own-key mode. */
    fun consent(context: Context, p: AiProvider) =
        update(context) { it.copy(mode = AiMode.OWN_KEY, provider = p, consented = it.consented + p.id) }

    /** The user no longer agrees to that. A sign-in that is still going on for it ends too. */
    fun withdraw(context: Context, p: AiProvider) {
        if (p == AiProvider.CHATGPT) ChatGptLogin.cancel()
        update(context) { it.copy(consented = it.consented - p.id) }
    }

    suspend fun saveKey(context: Context, p: AiProvider, key: String) = withContext(Dispatchers.IO) {
        KeyVault.of(context).save(p, key)
        refresh(context)
    }

    suspend fun deleteKey(context: Context, p: AiProvider) = withContext(Dispatchers.IO) {
        KeyVault.of(context).delete(p)
        refresh(context)
    }

    /** "…a1b2" for [p]'s stored key, or null. */
    suspend fun hint(context: Context, p: AiProvider): String? = withContext(Dispatchers.IO) { KeyVault.of(context).hint(p) }

    /**
     * Checks [p]'s stored key with [model] through the company's free endpoint (no AI is asked, nothing
     * counted). Null when it works, or the error.
     */
    suspend fun check(context: Context, p: AiProvider, model: String): CoachError? = withContext(Dispatchers.IO) {
        val key = KeyVault.of(context).load(p) ?: return@withContext CoachError("no_key", provider = p.label)
        try {
            DirectAi.callFor(p, Ai.debugBase(context)) { ChatGptAccount.of(context) }.check(key, model)
            null
        } catch (e: CoachError) {
            e
        } catch (e: Exception) {
            CoachError("upstream_error", e.message, p.label)
        }
    }
}
