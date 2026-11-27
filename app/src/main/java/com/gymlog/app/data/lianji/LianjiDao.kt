package com.gymlog.app.data.lianji

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import java.time.LocalDate

/** What the app reads and writes of 练迹's data. The sync's own access is in SyncDao. */
@Dao
abstract class LianjiDao {
    /** The weight of the latest day in the body log that has one. */
    @Query("SELECT weightKg FROM body_logs WHERE deleted = 0 AND weightKg IS NOT NULL ORDER BY date DESC LIMIT 1")
    abstract suspend fun latestWeightKg(): Double?

    @Query("SELECT * FROM body_logs WHERE date = :date")
    abstract suspend fun bodyLog(date: LocalDate): BodyLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putBodyLog(row: BodyLog)

    /** [date]'s weight, keeping that day's other measurements; null clears it (see [weightEdit]). */
    @Transaction
    open suspend fun setWeight(date: LocalDate, kg: Double?, now: Long) {
        weightEdit(bodyLog(date), date, kg, now)?.let { putBodyLog(it) }
    }

    /** A weight for [date] unless that day already has one: the settings weight moving into the log. */
    @Transaction
    open suspend fun addWeightIfMissing(date: LocalDate, kg: Double, modifiedAt: Long) {
        weightIfMissing(bodyLog(date), date, kg, modifiedAt)?.let { putBodyLog(it) }
    }

    /** [date]'s food in the order it was logged (as on the web: by when each item last changed). */
    @Query(
        "SELECT m.* FROM meal_items m LEFT JOIN sync_ids s ON s.tbl = 'meal_items' AND s.localId = m.id " +
            "WHERE m.date = :date ORDER BY s.modifiedAt, m.id",
    )
    abstract suspend fun mealsOn(date: LocalDate): List<MealItem>

    @Query("SELECT * FROM coach_notes ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun latestCoachNote(): CoachNote?

    @Query("SELECT * FROM profile WHERE id = 1")
    abstract suspend fun profile(): Profile?

    /** Row counts, for the sync log: compare with the cloud after a sync. */
    @Query(
        "SELECT 'meals ' || (SELECT COUNT(*) FROM meal_items) || ', body logs ' || (SELECT COUNT(*) FROM body_logs WHERE deleted = 0) || " +
            "', coach notes ' || (SELECT COUNT(*) FROM coach_notes) || ', profile ' || (SELECT COUNT(*) FROM profile)",
    )
    abstract suspend fun counts(): String
}
