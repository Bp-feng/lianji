package com.gymlog.app.data.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.food.MyFood
import com.gymlog.app.data.progression.ExerciseProgression
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.warmup.WarmupSet
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile

@Dao
abstract class BackupDao(private val database: GymLogDatabase) : BackupStore {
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
    @Query("SELECT * FROM warmup_sets ORDER BY id") abstract suspend fun allWarmups(): List<WarmupSet>
    @Insert abstract suspend fun insertWarmups(items: List<WarmupSet>)
    @Query("DELETE FROM warmup_sets") abstract suspend fun deleteAllWarmups()
    @Query("DELETE FROM coach_notes") abstract suspend fun deleteAllCoachNotes()

    @Query("DELETE FROM body_logs") abstract suspend fun deleteAllBodyLogs()
    @Query("DELETE FROM profile") abstract suspend fun deleteProfile()
    // Older app versions could leave orphan links after a remote deletion. Never export them.
    @Query("SELECT owner, platform, videoId, page, startSec, loopStartSec, loopEndSec, title, createdAt " +
        "FROM exercise_videos WHERE owner GLOB 'lib:?*' OR owner IN " +
        "(SELECT 'ex:' || id FROM exercises WHERE libraryId IS NULL) ORDER BY id")
    abstract suspend fun allVideos(): List<VideoDto>
    @Query("DELETE FROM exercise_videos") abstract suspend fun deleteCopyVideos()
    @Insert abstract suspend fun insertVideos(videos: List<ExerciseVideo>)

    @Query("SELECT EXISTS(SELECT 1 FROM sync_ids WHERE remote = 1) OR EXISTS(SELECT 1 FROM sync_tombstones)")
    abstract suspend fun hasCloudRows(): Boolean

    @Query("UPDATE sync_ids SET dirty = 0") abstract suspend fun finishLocalImport()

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
        allWarmups(),
        allVideos().map(VideoDto::forExport),
    )

    // Children deleted before parents and parents inserted before children, so foreign keys
    // hold at every step. Explicit ids advance SQLite's autoincrement past the imported maximum.
    @Transaction
    override suspend fun replaceAll(data: BackupData) {
        // Checked inside the transaction so nothing can start a workout between check and wipe.
        if (hasWorkoutInProgress()) throw BackupException.WorkoutInProgress()
        // Only a detached database is a restore target. Never turn synced rows into deletions.
        check(database.isRestore && !hasCloudRows())
        deleteCopyVideos()
        deleteAllWarmups()
        deleteAllSets()
        deleteAllSessions()
        deleteAllWorkoutExercises()
        deleteAllWorkouts()
        deleteAllExercises()
        insertExercises(data.exercises)
        insertVideos(data.videos.orEmpty().map { it.toVideo() })
        insertWorkouts(data.workouts)
        insertWorkoutExercises(data.workoutExercises)
        insertSessions(data.sessions)
        insertSets(data.sets)
        insertWarmups(data.warmups.orEmpty())
        data.lianji?.let { l ->
            deleteAllMeals()
            insertMeals(l.meals)
            deleteAllCoachNotes()
            insertCoachNotes(l.coachNotes)
            deleteAllBodyLogs()
            putBodyLogs(l.bodyLogs.map { it.copy(dirty = false, deleted = false) })
            deleteProfile()
            l.profile?.let { putProfile(it.copy(id = 1, dirty = false)) }
        }
        data.myFoods?.let {
            deleteAllMyFoods()
            insertMyFoods(it)
        }
        deleteAllProgression()
        insertProgression(data.progression.orEmpty())
        // Keep the ordering timestamps created by SQLite, without scheduling any uploads.
        finishLocalImport()
    }
}
