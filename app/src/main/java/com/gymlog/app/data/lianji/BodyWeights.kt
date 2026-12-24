package com.gymlog.app.data.lianji

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import androidx.core.content.edit
import com.gymlog.app.data.GymLogDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The body weight the app uses for cardio kcal: the latest day in the body log that has one.
 *
 * Before database version 13 the weight lived in the settings (AppSettings' preferences) and only
 * that number synced. It still counts while the log has no weight at all, and a weight typed there
 * that never reached the cloud moves into the log once, on the day it was typed.
 */
object BodyWeights {
    private const val PREFS = "fit_settings" // AppSettings' file
    private const val K_KG = "body_weight_kg"
    private const val K_AT = "body_weight_modified_at"
    private const val K_SYNCED = "body_weight_synced_at"
    private const val K_MOVED = "body_weight_moved_to_log"

    private val writes = Mutex() // keystrokes in Settings land in the order they were typed

    fun valid(kg: Double?): Boolean = kg != null && kg in 30.0..250.0

    suspend fun latestKg(context: Context): Double? = withContext(Dispatchers.IO) {
        GymLogDatabase.getDatabase(context).lianjiDao().latestWeightKg() ?: legacyKg(context)
    }

    /** Today's weight as typed in Settings; null clears today's. Uploaded with the next sync. */
    suspend fun setToday(dao: LianjiDao, kg: Double?) = writes.withLock {
        withContext(Dispatchers.IO) {
            dao.setWeight(LocalDate.now(), kg?.takeIf(::valid), System.currentTimeMillis())
        }
    }

    /** Once, before the first sync with version 13: an unsynced settings weight becomes that day's log entry. */
    suspend fun moveLegacyOnce(context: Context) = withContext(Dispatchers.IO) {
        val prefs = prefs(context)
        if (prefs.getBoolean(K_MOVED, false)) return@withContext
        val kg = legacyKg(context)
        val at = prefs.getLong(K_AT, 0L)
        if (kg != null && at > prefs.getLong(K_SYNCED, 0L)) {
            val date = if (at > 0) Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() else LocalDate.now()
            GymLogDatabase.getDatabase(context).lianjiDao().addWeightIfMissing(date, kg, at.takeIf { it > 0 } ?: System.currentTimeMillis())
        }
        prefs.edit { putBoolean(K_MOVED, true) }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS + context.dataSpace().suffix, Context.MODE_PRIVATE)

    private fun legacyKg(context: Context): Double? =
        // Stored as a float: 81.3 comes back as 81.30000305.
        (Math.round(prefs(context).getFloat(K_KG, 0f) * 10.0) / 10.0).takeIf(::valid)
}
