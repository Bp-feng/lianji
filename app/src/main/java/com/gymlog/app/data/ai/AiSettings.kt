package com.gymlog.app.data.ai

import android.content.Context
import com.gymlog.app.data.sync.DataSpace
import com.gymlog.app.data.sync.dataSpace
import java.time.LocalDate

/** Where the AI runs: off, the 练迹 coach function (signed in, its owner's key), or the user's own key or ChatGPT plan from the phone. */
enum class AiMode(val id: String) {
    OFF("off"), SERVER("server"), OWN_KEY("own");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** An AI company the phone can ask itself: with the user's own key, or for ChatGPT with their sign-in, on the plan they have there. */
enum class AiProvider(val id: String, val label: String) {
    DEEPSEEK("deepseek", "DeepSeek"),
    CLAUDE("claude", "Claude (Anthropic)"),
    OPENROUTER("openrouter", "OpenRouter"),
    CHATGPT("chatgpt", "ChatGPT");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/**
 * The AI settings, kept on this phone only (not synced, not in backups): the mode, the company and
 * model for the own-key mode, the daily limit, which companies the user agreed to send data to, and
 * today's count. The keys themselves are in [KeyVault].
 */
data class AiPrefs(
    /** null until the user picks one: see [modeFor]. */
    val mode: AiMode? = null,
    val provider: AiProvider = AiProvider.DEEPSEEK,
    val claudeModel: String = DEFAULT_CLAUDE_MODEL,
    val openRouterModel: String = DEFAULT_OPENROUTER_MODEL,
    /** One of the models of the user's plan; "" for the first of them ([ChatGptAccount.model]). */
    val chatGptModel: String = "",
    /** Requests a day in the own-key mode; 0 = no limit. */
    val dailyLimit: Int = DEFAULT_DAILY_LIMIT,
    /** Companies (ids) the user agreed to send their data to, after the consent sheet. */
    val consented: Set<String> = emptySet(),
    val usedOn: LocalDate? = null,
    val usedCount: Int = 0,
) {
    /**
     * The mode in effect: the one picked, or else the 练迹 server when signed in and off when not. [server]:
     * this build has a server (SyncConfig.enabled); without one, the server mode counts as off.
     */
    fun modeFor(signedIn: Boolean, server: Boolean = true): AiMode =
        when (val m = mode ?: if (signedIn && server) AiMode.SERVER else AiMode.OFF) {
            AiMode.SERVER -> if (server) m else AiMode.OFF
            else -> m
        }

    /** Why the AI is off, as an error code for [CoachApi.message]: turned off, or never set up (sign in or add a key; with no server, add a key). */
    fun offReason(server: Boolean = true): String = when {
        mode != null -> "ai_off"
        server -> "signed_out"
        else -> "set_up_ai"
    }

    /** Why nothing may be sent to [provider], as an error code: the user hasn't agreed to it yet, or hasn't picked any company so far. */
    fun notAgreed(): String? = when {
        provider.id in consented -> null
        consented.isEmpty() -> "set_up_ai"
        else -> "no_consent"
    }

    /** The model asked in the own-key mode ("" for DeepSeek, whose model goes by the tier). */
    val model: String
        get() = when (provider) {
            AiProvider.CLAUDE -> claudeModel
            AiProvider.OPENROUTER -> openRouterModel
            AiProvider.CHATGPT -> chatGptModel
            AiProvider.DEEPSEEK -> ""
        }

    /** Requests sent today. */
    fun usedToday(today: LocalDate) = if (usedOn == today) usedCount else 0

    /**
     * One more request today, or CoachError("daily_limit") when [dailyLimit] is used up. Counted when a
     * request is sent, not when it ends: a stopped or failed request has still been paid for.
     */
    fun take(today: LocalDate): AiPrefs {
        val used = usedToday(today)
        if (dailyLimit in 1..used) throw CoachApi.CoachError("daily_limit")
        return copy(usedOn = today, usedCount = used + 1)
    }

    /** Takes back one of today's requests: it never reached the company. */
    fun giveBack(today: LocalDate): AiPrefs = if (usedToday(today) > 0) copy(usedCount = usedCount - 1) else this

    companion object {
        const val DEFAULT_CLAUDE_MODEL = "claude-opus-5-5"
        /** OpenRouter picks a model for each question. */
        const val DEFAULT_OPENROUTER_MODEL = "openrouter/auto"
        const val DEFAULT_DAILY_LIMIT = 30
        const val MAX_DAILY_LIMIT = 200

        fun clampLimit(n: Int) = n.coerceIn(0, MAX_DAILY_LIMIT)
    }
}

/** Where [AiPrefs] are kept. */
interface AiPrefsStore {
    fun load(): AiPrefs
    fun save(prefs: AiPrefs)
}

/** [AiPrefs] in the app's private SharedPreferences (android:allowBackup is off). */
internal class SharedAiPrefs(context: Context, private val space: DataSpace = context.dataSpace()) : AiPrefsStore {
    private val sp = context.applicationContext.getSharedPreferences("ai_settings" + space.suffix, Context.MODE_PRIVATE)

    @Synchronized
    override fun load(): AiPrefs = AiPrefs(
        mode = AiMode.of(sp.getString("mode", null)),
        provider = AiProvider.of(sp.getString("provider", null)) ?: AiProvider.DEEPSEEK,
        claudeModel = sp.getString("claude_model", null)?.takeIf { it.isNotBlank() } ?: AiPrefs.DEFAULT_CLAUDE_MODEL,
        openRouterModel = sp.getString("openrouter_model", null)?.takeIf { it.isNotBlank() } ?: AiPrefs.DEFAULT_OPENROUTER_MODEL,
        chatGptModel = sp.getString("chatgpt_model", null).orEmpty(),
        dailyLimit = AiPrefs.clampLimit(sp.getInt("daily_limit", AiPrefs.DEFAULT_DAILY_LIMIT)),
        consented = sp.getStringSet("consented", emptySet()).orEmpty().toSet(),
        usedOn = sp.getString("used_on", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        usedCount = sp.getInt("used_count", 0),
    )

    @Synchronized
    override fun save(prefs: AiPrefs) {
        sp.edit()
            .putString("mode", prefs.mode?.id)
            .putString("provider", prefs.provider.id)
            .putString("claude_model", prefs.claudeModel)
            .putString("openrouter_model", prefs.openRouterModel)
            .putString("chatgpt_model", prefs.chatGptModel)
            .putInt("daily_limit", AiPrefs.clampLimit(prefs.dailyLimit))
            .putStringSet("consented", prefs.consented)
            .putString("used_on", prefs.usedOn?.toString())
            .putInt("used_count", prefs.usedCount)
            .commit()
        AiState.saved(space.suffix, prefs)
    }
}
