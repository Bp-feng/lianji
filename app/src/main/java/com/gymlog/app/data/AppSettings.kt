package com.gymlog.app.data

import android.content.Context
import androidx.core.content.edit
import com.gymlog.app.data.sync.BodyWeightStore

/**
 * Small user preferences in SharedPreferences. They are device settings, not training data,
 * so backups don't include them.
 */
class AppSettings(context: Context) : BodyWeightStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Rest after a set when the workout gives the exercise no rest time of its own. */
    var defaultRestSeconds: Int
        get() = clampRestSeconds(prefs.getInt(KEY_DEFAULT_REST, DEFAULT_REST_SECONDS))
        set(value) = prefs.edit { putInt(KEY_DEFAULT_REST, clampRestSeconds(value)) }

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

    /** Keep the screen from turning off while the active workout is open. */
    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit { putBoolean(KEY_KEEP_SCREEN_ON, value) }

    /**
     * Body weight for cardio kcal estimates; null until entered here or synced from 练迹's body log.
     * Setting it here counts as the user's change: it goes up to the log as that day's weight.
     */
    override var bodyWeightKg: Double?
        get() = prefs.getFloat(KEY_BODY_WEIGHT, 0f).toDouble().takeIf { it in 30.0..250.0 }
        set(value) = prefs.edit {
            if (value != null && value in 30.0..250.0) putFloat(KEY_BODY_WEIGHT, value.toFloat()) else remove(KEY_BODY_WEIGHT)
            putLong(KEY_BODY_WEIGHT_AT, System.currentTimeMillis())
        }

    override val bodyWeightModifiedAt: Long get() = prefs.getLong(KEY_BODY_WEIGHT_AT, 0L)
    override val bodyWeightSyncedAt: Long get() = prefs.getLong(KEY_BODY_WEIGHT_SYNCED, 0L)

    override fun applyCloudBodyWeight(kg: Double, modifiedAt: Long) = prefs.edit {
        if (kg in 30.0..250.0) putFloat(KEY_BODY_WEIGHT, kg.toFloat())
        putLong(KEY_BODY_WEIGHT_AT, modifiedAt)
        putLong(KEY_BODY_WEIGHT_SYNCED, modifiedAt)
    }

    override fun markBodyWeightSynced(modifiedAt: Long) = prefs.edit { putLong(KEY_BODY_WEIGHT_SYNCED, modifiedAt) }

    private companion object {
        const val PREFS_NAME = "fit_settings"
        const val KEY_DEFAULT_REST = "default_rest_seconds"
        const val KEY_REST_SOUND = "rest_sound"
        const val KEY_ALERT_SOUND = "alert_sound"
        const val KEY_SOUND_IN_SILENT_MODE = "sound_in_silent_mode"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_BODY_WEIGHT = "body_weight_kg"
        const val KEY_BODY_WEIGHT_AT = "body_weight_modified_at"
        const val KEY_BODY_WEIGHT_SYNCED = "body_weight_synced_at"
    }
}
