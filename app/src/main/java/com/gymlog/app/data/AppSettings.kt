package com.gymlog.app.data

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import androidx.core.content.edit
import com.gymlog.app.data.progression.ProgressionRule
import com.gymlog.app.data.warmup.WarmupAuto

/**
 * Small user preferences in SharedPreferences. They are device settings, not training data,
 * so backups don't include them. (The body weight used to live here too; since database version
 * 13 it is the body log's, see BodyWeights.)
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME + context.dataSpace().suffix, Context.MODE_PRIVATE)

    /** Rest after a set when the workout gives the exercise no rest time of its own. */
    var defaultRestSeconds: Int
        get() = clampRestSeconds(prefs.getInt(KEY_DEFAULT_REST, DEFAULT_REST_SECONDS))
        set(value) = prefs.edit { putInt(KEY_DEFAULT_REST, clampRestSeconds(value)) }

    /** What the "+" on the rest bar adds to the rest still to go. */
    var restExtendSeconds: Int
        get() = clampRestExtendSeconds(prefs.getInt(KEY_REST_EXTEND, DEFAULT_REST_EXTEND_SECONDS))
        set(value) = prefs.edit { putInt(KEY_REST_EXTEND, clampRestExtendSeconds(value)) }

    /**
     * Show a countdown in the phone's island (Fluid Cloud). Off by default: over a fullscreen app the
     * capsule stays up and brings the status bar back with it, and an app can't tell when that is.
     */
    var restCapsule: Boolean
        get() = prefs.getBoolean(KEY_REST_CAPSULE, false)
        set(value) = prefs.edit { putBoolean(KEY_REST_CAPSULE, value) }

    /** Play a sound (as well as vibrating) when a countdown ends. */
    var restSound: Boolean
        get() = prefs.getBoolean(KEY_REST_SOUND, true)
        set(value) = prefs.edit { putBoolean(KEY_REST_SOUND, value) }

    /** Which sound that is. */
    var alertSound: AlertSound
        get() = AlertSound.fromStored(prefs.getString(KEY_ALERT_SOUND, null))
        set(value) = prefs.edit { putString(KEY_ALERT_SOUND, value.name) }

    /** Play it even with the phone on silent or vibrate, at alarm volume. */
    var soundInSilentMode: Boolean
        get() = prefs.getBoolean(KEY_SOUND_IN_SILENT_MODE, false)
        set(value) = prefs.edit { putBoolean(KEY_SOUND_IN_SILENT_MODE, value) }

    /** The app's colour (an Accent's name); null for 练迹 blue. */
    var accent: String?
        get() = prefs.getString(KEY_ACCENT, null)
        set(value) = prefs.edit { putString(KEY_ACCENT, value) }

    /** Keep the screen from turning off while the active workout is open. */
    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit { putBoolean(KEY_KEEP_SCREEN_ON, value) }

    /** Mark a set that beats a record when it is ticked (and in finished workouts). */
    var recordMarks: Boolean
        get() = prefs.getBoolean(KEY_RECORD_MARKS, true)
        set(value) = prefs.edit { putBoolean(KEY_RECORD_MARKS, value) }

    /** The progression rule of an exercise without one of its own (Progression.kt). */
    var defaultProgression: ProgressionRule
        get() = ProgressionRule.fromStored(prefs.getString(KEY_DEFAULT_PROGRESSION, null)) ?: ProgressionRule.FEEL
        set(value) = prefs.edit { putString(KEY_DEFAULT_PROGRESSION, value.name) }

    /** Mark each done set against the same set last time (SetTrend.kt). */
    var setTrend: Boolean
        get() = prefs.getBoolean(KEY_SET_TREND, true)
        set(value) = prefs.edit { putBoolean(KEY_SET_TREND, value) }

    /** Ask whether a workout still runs after this many minutes with no sign of it; 0: never (ForgottenWorkouts.kt). */
    var forgottenAskMinutes: Int
        get() = prefs.getInt(KEY_FORGOTTEN_ASK, FORGOTTEN_ASK_DEFAULT)
        set(value) = prefs.edit { putInt(KEY_FORGOTTEN_ASK, value) }

    /** Which exercises get a warm-up block by themselves when they are put in a workout (Warmups.kt). */
    var warmupAuto: WarmupAuto
        get() = WarmupAuto.fromStored(prefs.getString(KEY_WARMUP_AUTO, null))
        set(value) = prefs.edit { putString(KEY_WARMUP_AUTO, value.name) }

    /** Light or dark for the whole app (it was for the workout screen only, under its old key). */
    var look: AppLook
        get() = AppLook.fromStored(prefs.getString(KEY_LOOK, null) ?: prefs.getString(KEY_WORKOUT_LOOK, null))
        set(value) = prefs.edit { putString(KEY_LOOK, value.name); remove(KEY_WORKOUT_LOOK) }

    /** A card on the 日历 on a Monday about last week, and on the 1st about last month (Recap.kt). */
    var recapCards: Boolean
        get() = prefs.getBoolean(KEY_RECAP, true)
        set(value) = prefs.edit { putBoolean(KEY_RECAP, value) }

    /** The recap whose card was put away (its key, 「w:2026-12-07」). */
    var recapSeen: String?
        get() = prefs.getString(KEY_RECAP_SEEN, null)
        set(value) = prefs.edit { putString(KEY_RECAP_SEEN, value) }

    /** The deload weeks (Deload.kt). */
    var deload: DeloadCycle
        get() = DeloadCycle(
            every = prefs.getInt(KEY_DELOAD_EVERY, 0),
            from = prefs.getString(KEY_DELOAD_FROM, null)?.let(::parseDay),
            auto = prefs.getBoolean(KEY_DELOAD_AUTO, true),
            shift = days(KEY_DELOAD_SHIFT),
            extra = days(KEY_DELOAD_EXTRA),
            skip = days(KEY_DELOAD_SKIP),
            dismissed = prefs.getString(KEY_DELOAD_DISMISSED, null)?.let(::parseDay),
        )
        set(c) = prefs.edit {
            putInt(KEY_DELOAD_EVERY, c.every)
            putString(KEY_DELOAD_FROM, c.from?.toString())
            putBoolean(KEY_DELOAD_AUTO, c.auto)
            putString(KEY_DELOAD_SHIFT, c.shift.sorted().joinToString(","))
            putString(KEY_DELOAD_EXTRA, c.extra.sorted().joinToString(","))
            putString(KEY_DELOAD_SKIP, c.skip.sorted().joinToString(","))
            putString(KEY_DELOAD_DISMISSED, c.dismissed?.toString())
        }

    private fun days(key: String): Set<java.time.LocalDate> =
        prefs.getString(key, null).orEmpty().split(',').mapNotNull(::parseDay).toSet()

    private fun parseDay(s: String): java.time.LocalDate? = runCatching { java.time.LocalDate.parse(s.trim()) }.getOrNull()

    /** Before a set, say how close it is to a record. */
    var recordHints: Boolean
        get() = prefs.getBoolean(KEY_RECORD_HINTS, true)
        set(value) = prefs.edit { putBoolean(KEY_RECORD_HINTS, value) }

    private companion object {
        const val PREFS_NAME = "fit_settings"
        const val KEY_DEFAULT_REST = "default_rest_seconds"
        const val KEY_REST_EXTEND = "rest_extend_seconds"
        const val KEY_REST_CAPSULE = "rest_capsule"
        const val KEY_REST_SOUND = "rest_sound"
        const val KEY_ALERT_SOUND = "alert_sound"
        const val KEY_SOUND_IN_SILENT_MODE = "sound_in_silent_mode"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_ACCENT = "accent"
        const val KEY_RECORD_MARKS = "record_marks"
        const val KEY_RECORD_HINTS = "record_hints"
        const val KEY_DEFAULT_PROGRESSION = "default_progression"
        const val KEY_WARMUP_AUTO = "warmup_auto"
        const val KEY_SET_TREND = "set_trend"
        const val KEY_FORGOTTEN_ASK = "forgotten_ask_minutes"
        const val KEY_RECAP = "recap_cards"
        const val KEY_RECAP_SEEN = "recap_seen"
        const val KEY_DELOAD_EVERY = "deload_every"
        const val KEY_DELOAD_FROM = "deload_from"
        const val KEY_DELOAD_AUTO = "deload_auto"
        const val KEY_DELOAD_SHIFT = "deload_shift"
        const val KEY_DELOAD_EXTRA = "deload_extra"
        const val KEY_DELOAD_SKIP = "deload_skip"
        const val KEY_DELOAD_DISMISSED = "deload_dismissed"
        const val KEY_WORKOUT_LOOK = "workout_look"
        const val KEY_LOOK = "look"
    }
}
