package com.gymlog.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.gymlog.app.data.progression.DatedSet
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface WorkoutSessionDao {
    @Query("SELECT * FROM workout_sessions WHERE date = :date")
    suspend fun getSessionsForDate(date: LocalDate): List<WorkoutSession>

    @Query("SELECT * FROM workout_sessions WHERE status = 'IN_PROGRESS' LIMIT 1")
    suspend fun getInProgressSession(): WorkoutSession?

    /** The workout going on, if any, kept up to date (the tab bar's start button). */
    @Query("SELECT * FROM workout_sessions WHERE status = 'IN_PROGRESS' LIMIT 1")
    fun observeInProgressSession(): Flow<WorkoutSession?>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun getById(id: Long): WorkoutSession?

    @Query("SELECT DISTINCT date FROM workout_sessions WHERE date BETWEEN :start AND :end AND status = 'COMPLETED'")
    fun getWorkoutDatesInRange(start: LocalDate, end: LocalDate): Flow<List<LocalDate>>

    /** Finished workouts in a date range, for the calendar's training time per day. */
    @Query("SELECT * FROM workout_sessions WHERE date BETWEEN :start AND :end AND status = 'COMPLETED'")
    fun getCompletedSessionsInRange(start: LocalDate, end: LocalDate): Flow<List<WorkoutSession>>

    @Insert
    suspend fun insert(session: WorkoutSession): Long

    @Update
    suspend fun update(session: WorkoutSession)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)

    // Exercises in the order the session was created with (sets are inserted in workout order,
    // so each exercise's lowest set id is its position), then by set number within each.
    @Query("""
        SELECT es.* FROM exercise_sets es
        WHERE es.sessionId = :sessionId
        ORDER BY (
            SELECT MIN(f.id) FROM exercise_sets f
            WHERE f.sessionId = es.sessionId AND f.exerciseId = es.exerciseId
        ), es.setNumber
    """)
    suspend fun getSetsForSession(sessionId: Long): List<ExerciseSet>

    @Query("SELECT * FROM exercise_sets WHERE id = :id")
    suspend fun getSet(id: Long): ExerciseSet?

    /** Emits whenever a set of any workout changes. */
    @Query("SELECT * FROM exercise_sets WHERE sessionId = :sessionId")
    fun watchSets(sessionId: Long): Flow<List<ExerciseSet>>

    @Query("SELECT * FROM exercise_sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId ORDER BY setNumber")
    suspend fun getSetsForExercise(sessionId: Long, exerciseId: Long): List<ExerciseSet>

    @Insert
    suspend fun insertSet(set: ExerciseSet): Long

    @Insert
    suspend fun insertSets(sets: List<ExerciseSet>)

    @Update
    suspend fun updateSet(set: ExerciseSet)

    @Query("DELETE FROM exercise_sets WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("""
        SELECT es.* FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status != 'PENDING'
        ORDER BY ws.date DESC, ws.id DESC, es.setNumber ASC
        LIMIT 1
    """)
    suspend fun getLastCompletedSet(exerciseId: Long): ExerciseSet?

    @Query("""
        SELECT ws.* FROM workout_sessions ws
        INNER JOIN exercise_sets es ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status != 'PENDING'
        ORDER BY ws.date DESC, ws.id DESC
        LIMIT 1
    """)
    suspend fun getLastSessionForExercise(exerciseId: Long): WorkoutSession?

    /**
     * [exerciseId]'s sets from the finished workouts before the one with [sessionId] (an earlier day,
     * or started earlier that day): what its records are held against.
     */
    @Query("""
        SELECT es.* FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status != 'PENDING' AND ws.id != :sessionId
          AND ws.status = 'COMPLETED'
          AND (ws.date < :date OR (ws.date = :date AND ws.startedAt < :startedAt))
    """)
    suspend fun getSetsBefore(exerciseId: Long, sessionId: Long, date: LocalDate, startedAt: Instant): List<ExerciseSet>

    /**
     * Every set of [exerciseId], done or not, from the finished workouts before the one with
     * [sessionId], with each workout's day and start: what its progression rule reads (Progression.kt).
     */
    @Query("""
        SELECT es.*, ws.date AS date, ws.startedAt AS startedAt FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND ws.id != :sessionId AND ws.status = 'COMPLETED'
          AND (ws.date < :date OR (ws.date = :date AND ws.startedAt < :startedAt))
    """)
    suspend fun getDatedSetsBefore(exerciseId: Long, sessionId: Long, date: LocalDate, startedAt: Instant): List<DatedSet>

    /** Like [getLastSessionForExercise], ignoring the workout in progress, which may already have done sets. */
    @Query("""
        SELECT ws.* FROM workout_sessions ws
        INNER JOIN exercise_sets es ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status != 'PENDING' AND ws.id != :currentSessionId
        ORDER BY ws.date DESC, ws.id DESC
        LIMIT 1
    """)
    suspend fun getPreviousSessionForExercise(exerciseId: Long, currentSessionId: Long): WorkoutSession?

    @Query("""
        SELECT MAX(es.weightKg) as maxWeight, ws.date
        FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status IN ('EASY', 'HARD') AND es.weightKg IS NOT NULL
        GROUP BY ws.date
        ORDER BY ws.date ASC
    """)
    suspend fun getWeightProgressForExercise(exerciseId: Long): List<ProgressEntry>

    @Query("""
        SELECT MAX(es.distanceM) as maxDistance, es.durationSec as minDuration, ws.date
        FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status IN ('EASY', 'HARD') AND es.distanceM IS NOT NULL
        GROUP BY ws.date
        ORDER BY ws.date ASC
    """)
    suspend fun getCardioProgressForExercise(exerciseId: Long): List<CardioProgressEntry>

    @Query("""
        SELECT MIN(es.durationSec) as minDuration, ws.date
        FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status IN ('EASY', 'HARD') AND es.durationSec IS NOT NULL
        GROUP BY ws.date
        ORDER BY ws.date ASC
    """)
    suspend fun getTimeProgressForExercise(exerciseId: Long): List<TimeProgressEntry>

    @Query("""
        SELECT MAX(es.distanceM) as maxDistance, ws.date
        FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status IN ('EASY', 'HARD') AND es.distanceM IS NOT NULL
        GROUP BY ws.date
        ORDER BY ws.date ASC
    """)
    suspend fun getDistanceProgressForExercise(exerciseId: Long): List<DistanceProgressEntry>

    // A hold cut short (PARTIAL) still records how long it actually lasted, so it counts too.
    @Query("""
        SELECT MAX(es.durationSec) as maxDuration, ws.date
        FROM exercise_sets es
        INNER JOIN workout_sessions ws ON es.sessionId = ws.id
        WHERE es.exerciseId = :exerciseId AND es.status IN ('EASY', 'HARD', 'PARTIAL') AND es.durationSec IS NOT NULL
        GROUP BY ws.date
        ORDER BY ws.date ASC
    """)
    suspend fun getHoldProgressForExercise(exerciseId: Long): List<HoldProgressEntry>
}
