package com.gymlog.app.data.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.food.MyFood
import com.gymlog.app.data.progression.ExerciseProgression
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile

@Dao
abstract class BackupDao : BackupStore {
    @Query("SELECT * FROM exercises ORDER BY id") abstract suspend fun allExercises(): List<Exercise>
    @Query("SELECT * FROM workouts ORDER BY id") abstract suspend fun allWorkouts(): List<Workout>
    @Query("SELECT * FROM workout_exercises ORDER BY id") abstract suspend fun allWorkoutExercises(): List<WorkoutExercise>
    @Query("SELECT * FROM workout_sessions ORDER BY id") abstract suspend fun allSessions(): List<WorkoutSession>
    @Query("SELECT * FROM exercise_sets ORDER BY id") abstract suspend fun allSets(): List<ExerciseSet>

    @Query("SELECT * FROM meal_items ORDER BY id") abstract suspend fun allMeals(): List<MealItem>
    @Query("SELECT * FROM body_logs WHERE deleted = 0 ORDER BY date") abstract suspend fun allBodyLogs(): List<BodyLog>
    @Query("SELECT * FROM profile WHERE id = 1") abstract suspend fun profileRow(): Profile?
    @Query("SELECT * FROM coach_notes ORDER BY id") abstract suspend fun allCoachNotes(): List<CoachNote>

    @Query("DELETE FROM meal_items") abstract suspend fun deleteAllMeals()
    @Query("SELECT * FROM my_foods ORDER BY id") abstract suspend fun allMyFoods(): List<MyFood>
    @Query("DELETE FROM my_foods") abstract suspend fun deleteAllMyFoods()
    @Insert abstract suspend fun insertMyFoods(items: List<MyFood>)
    @Query("SELECT * FROM exercise_progression ORDER BY exerciseId") abstract suspend fun allProgression(): List<ExerciseProgression>
    @Query("DELETE FROM exercise_progression") abstract suspend fun deleteAllProgression()
    @Insert abstract suspend fun insertProgression(items: List<ExerciseProgression>)
    @Query("DELETE FROM coach_notes") abstract suspend fun deleteAllCoachNotes()

    /** Every day goes (its deletion uploads); the file's days come back on top. */
    @Query("UPDATE body_logs SET deleted = 1, dirty = 1, modifiedAt = MAX(modifiedAt + 1, :now)")
    abstract suspend fun markAllBodyLogsDeleted(now: Long)

    @Insert abstract suspend fun insertMeals(items: List<MealItem>)
    @Insert abstract suspend fun insertCoachNotes(items: List<CoachNote>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putBodyLogs(items: List<BodyLog>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putProfile(item: Profile)

    @Query("DELETE FROM exercise_sets") abstract suspend fun deleteAllSets()
    @Query("DELETE FROM workout_sessions") abstract suspend fun deleteAllSessions()
    @Query("DELETE FROM workout_exercises") abstract suspend fun deleteAllWorkoutExercises()
    @Query("DELETE FROM workouts") abstract suspend fun deleteAllWorkouts()
    @Query("DELETE FROM exercises") abstract suspend fun deleteAllExercises()

    @Insert abstract suspend fun insertExercises(items: List<Exercise>)
    @Insert abstract suspend fun insertWorkouts(items: List<Workout>)
    @Insert abstract suspend fun insertWorkoutExercises(items: List<WorkoutExercise>)
    @Insert abstract suspend fun insertSessions(items: List<WorkoutSession>)
    @Insert abstract suspend fun insertSets(items: List<ExerciseSet>)

    @Query("SELECT COUNT(*) FROM workout_sessions")
    abstract override suspend fun countSessions(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sessions WHERE status = 'IN_PROGRESS')")
    abstract override suspend fun hasWorkoutInProgress(): Boolean

    @Transaction
    override suspend fun readAll() = BackupData(
        allExercises(), allWorkouts(), allWorkoutExercises(), allSessions(), allSets(),
        LianjiBackup(allMeals(), allBodyLogs(), profileRow(), allCoachNotes()),
        allMyFoods(),
        allProgression(),
    )

    // Children deleted before parents and parents inserted before children, so foreign keys
    // hold at every step. Explicit ids advance SQLite's autoincrement past the imported maximum.
    @Transaction
    override suspend fun replaceAll(data: BackupData) {
        // Checked inside the transaction so nothing can start a workout between check and wipe.
        if (hasWorkoutInProgress()) throw BackupException.WorkoutInProgress()
        // Deleting the exercises takes their rules with them: a file from before the rules keeps the
        // phone's, each only for an exercise of the same id and name in the file (another phone's ids differ).
        val keptRules = if (data.progression == null) allProgression() else emptyList()
        val namesBefore = if (data.progression == null) allExercises().associate { it.id to it.name } else emptyMap()
        deleteAllSets()
        deleteAllSessions()
        deleteAllWorkoutExercises()
        deleteAllWorkouts()
        deleteAllExercises()
        insertExercises(data.exercises)
        insertWorkouts(data.workouts)
        insertWorkoutExercises(data.workoutExercises)
        insertSessions(data.sessions)
        insertSets(data.sets)
        // 练迹's data only when the file has it (version 2); a version 1 file leaves it alone.
        data.lianji?.let { l ->
            val now = System.currentTimeMillis()
            deleteAllMeals()
            insertMeals(l.meals)
            deleteAllCoachNotes()
            insertCoachNotes(l.coachNotes)
            markAllBodyLogsDeleted(now)
            putBodyLogs(l.bodyLogs.map { it.copy(modifiedAt = now + 1, dirty = true, deleted = false) })
            l.profile?.let { putProfile(it.copy(id = 1, modifiedAt = now, dirty = true)) }
        }
        // The user's foods only when the file has them; an older file leaves them alone.
        data.myFoods?.let {
            deleteAllMyFoods()
            insertMyFoods(it)
        }
        val fileNames = data.exercises.associate { it.id to it.name }
        deleteAllProgression()
        insertProgression(
            data.progression ?: keptRules.filter { r -> fileNames[r.exerciseId]?.let { it == namesBefore[r.exerciseId] } == true }
        )
    }
}
