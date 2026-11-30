package com.gymlog.app.data.lianji

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.PlanSpec
import com.gymlog.app.data.plan.ExerciseRef
import com.gymlog.app.data.plan.ResolvedSave
import com.gymlog.app.data.plan.resolvePlans
import androidx.room.Embedded
import kotlinx.coroutines.flow.Flow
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

    /** [mealsOn], kept up to date: it emits again whenever the food (or its sync order) changes. */
    @Query(
        "SELECT m.* FROM meal_items m LEFT JOIN sync_ids s ON s.tbl = 'meal_items' AND s.localId = m.id " +
            "WHERE m.date = :date ORDER BY s.modifiedAt, m.id",
    )
    abstract fun mealsOnFlow(date: LocalDate): Flow<List<MealItem>>

    /** All food, by day and within a day in the order logged: what 练迹's rules read. */
    @Query(
        "SELECT m.* FROM meal_items m LEFT JOIN sync_ids s ON s.tbl = 'meal_items' AND s.localId = m.id " +
            "ORDER BY m.date, s.modifiedAt, m.id",
    )
    abstract suspend fun allMeals(): List<MealItem>

    @Query("SELECT * FROM meal_items WHERE id = :id")
    abstract suspend fun meal(id: Long): MealItem?

    @Insert
    abstract suspend fun insertMeals(items: List<MealItem>): List<Long>

    @Update
    abstract suspend fun updateMeal(item: MealItem)

    @Query("DELETE FROM meal_items WHERE id = :id")
    abstract suspend fun deleteMeal(id: Long)

    @Query("SELECT * FROM body_logs WHERE deleted = 0 ORDER BY date")
    abstract suspend fun bodyLogs(): List<BodyLog>

    // The workouts as 练迹's rules see them (CoreRows): finished ones, their done sets, the exercises.
    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED'")
    abstract suspend fun finishedSessions(): List<WorkoutSession>

    /** Done sets with when each last changed (its sync_ids time), the order the web lists exercises in. */
    @Query(
        "SELECT es.*, s.modifiedAt AS changedAt FROM exercise_sets es " +
            "LEFT JOIN sync_ids s ON s.tbl = 'exercise_sets' AND s.localId = es.id WHERE es.status != 'PENDING'",
    )
    abstract suspend fun doneSets(): List<TimedSet>

    @Query("SELECT * FROM workouts")
    abstract suspend fun plans(): List<Workout>

    /** One workout's sets with when each last changed. */
    @Query(
        "SELECT es.*, s.modifiedAt AS changedAt FROM exercise_sets es " +
            "LEFT JOIN sync_ids s ON s.tbl = 'exercise_sets' AND s.localId = es.id WHERE es.sessionId = :sessionId",
    )
    abstract suspend fun timedSetsOf(sessionId: Long): List<TimedSet>

    @Query("SELECT * FROM exercises")
    abstract suspend fun exercises(): List<Exercise>

    // The AI's plans, written straight into the plans (see data/plan/PlanSave.kt).
    @Query("SELECT * FROM exercises ORDER BY id")
    abstract suspend fun exercisesById(): List<Exercise>

    @Query("SELECT * FROM workouts ORDER BY id")
    abstract suspend fun plansById(): List<Workout>

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sessions WHERE status = 'IN_PROGRESS')")
    abstract suspend fun workoutInProgress(): Boolean

    @Insert
    abstract suspend fun insertExercise(exercise: Exercise): Long

    @Insert
    abstract suspend fun insertPlan(plan: Workout): Long

    @Insert
    abstract suspend fun insertPlanEntries(entries: List<WorkoutExercise>)

    @Query("DELETE FROM workout_exercises WHERE workoutId = :planId")
    abstract suspend fun deletePlanEntries(planId: Long)

    /**
     * Saves the AI's [plans] as the web page would (resolvePlans), in one transaction: same-named
     * plans get the new entries, the rest are added, missing exercises are created. Sessions and
     * sets are never touched. Refused while a workout is in progress, so its plan can't change
     * underneath it.
     */
    @Transaction
    open suspend fun savePlans(plans: List<PlanSpec>, names: LianjiNames): ResolvedSave {
        if (workoutInProgress()) throw PlanSaveBlocked()
        val r = resolvePlans(plans, exercisesById(), plansById(), names)
        val newIds = r.newExercises.map { insertExercise(it) }
        for (p in r.plans) {
            val planId = p.existingId?.also { deletePlanEntries(it) } ?: insertPlan(Workout(name = p.name))
            insertPlanEntries(p.rows.mapIndexed { i, row ->
                WorkoutExercise(
                    workoutId = planId,
                    exerciseId = when (val ref = row.exercise) {
                        is ExerciseRef.Existing -> ref.id
                        is ExerciseRef.New -> newIds[ref.index]
                    },
                    targetSets = row.sets,
                    targetReps = row.reps,
                    targetWeightKg = row.weightKg,
                    targetDurationSec = row.durationSec,
                    sortOrder = i,
                    restSeconds = row.restSeconds,
                    targetSpeedKmh = row.speedKmh,
                    targetInclinePct = row.inclinePct,
                )
            })
        }
        return r
    }

    /** A new weekly review; it syncs like the food (sync_ids), so the web page shows it too. */
    @Insert
    abstract suspend fun insertCoachNote(note: CoachNote): Long

    @Query("SELECT * FROM coach_notes ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun latestCoachNote(): CoachNote?

    @Query("SELECT * FROM profile WHERE id = 1")
    abstract suspend fun profile(): Profile?

    /** [profile], kept up to date (also when the sync brings one from the web). */
    @Query("SELECT * FROM profile WHERE id = 1")
    abstract fun profileFlow(): Flow<Profile?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putProfile(row: Profile)

    /** Row counts, for the sync log: compare with the cloud after a sync. */
    @Query(
        "SELECT 'meals ' || (SELECT COUNT(*) FROM meal_items) || ', body logs ' || (SELECT COUNT(*) FROM body_logs WHERE deleted = 0) || " +
            "', coach notes ' || (SELECT COUNT(*) FROM coach_notes) || ', profile ' || (SELECT COUNT(*) FROM profile)",
    )
    abstract suspend fun counts(): String
}

/** A workout is in progress: the plans wait until it is finished. */
class PlanSaveBlocked : Exception("a workout is in progress")

/** A set and when it last changed on this phone or the server (null if never tracked). */
data class TimedSet(@Embedded val set: ExerciseSet, val changedAt: Long?)
