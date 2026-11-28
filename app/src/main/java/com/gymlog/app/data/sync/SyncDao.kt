package com.gymlog.app.data.sync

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
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile
import java.time.LocalDate

/** Everything the sync engine reads and writes locally. */
@Dao
abstract class SyncDao {
    // --- identities and change tracking ---

    @Query("SELECT * FROM sync_ids WHERE tbl = :tbl AND dirty = 1 ORDER BY localId")
    abstract suspend fun dirty(tbl: String): List<SyncId>

    @Query("SELECT * FROM sync_ids WHERE uid = :uid")
    abstract suspend fun byUid(uid: String): SyncId?

    @Query("SELECT * FROM sync_ids WHERE tbl = :tbl AND localId IN (:localIds)")
    abstract suspend fun byLocal(tbl: String, localIds: List<Long>): List<SyncId>

    @Query("SELECT * FROM sync_ids WHERE tbl = :tbl AND remote = 0")
    abstract suspend fun neverSynced(tbl: String): List<SyncId>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putId(id: SyncId)

    /** Pushed: clean, unless the row changed again while it was being sent. */
    @Query("UPDATE sync_ids SET dirty = 0, remote = 1 WHERE tbl = :tbl AND localId = :localId AND modifiedAt = :modifiedAt")
    abstract suspend fun markPushed(tbl: String, localId: Long, modifiedAt: Long)

    @Query("SELECT * FROM sync_tombstones ORDER BY deletedAt")
    abstract suspend fun tombstones(): List<SyncTombstone>

    /** When this phone deleted that row, if the deletion hasn't been sent yet. */
    @Query("SELECT deletedAt FROM sync_tombstones WHERE tbl = :tbl AND uid = :uid")
    abstract suspend fun tombstoneAt(tbl: String, uid: String): Long?

    @Query("DELETE FROM sync_tombstones WHERE tbl = :tbl AND uid IN (:uids)")
    abstract suspend fun clearTombstones(tbl: String, uids: List<String>)

    @Query("UPDATE sync_state SET applying = :on WHERE id = 1")
    abstract suspend fun setApplying(on: Boolean)

    @Query(
        "SELECT (SELECT COUNT(*) FROM sync_ids WHERE dirty = 1) + (SELECT COUNT(*) FROM sync_tombstones) + " +
            "(SELECT COUNT(*) FROM body_logs WHERE dirty = 1) + (SELECT COUNT(*) FROM profile WHERE dirty = 1)",
    )
    abstract suspend fun pendingCount(): Int

    @Query("UPDATE sync_ids SET dirty = 1, remote = 0")
    abstract suspend fun markAllForUpload()

    @Query("DELETE FROM body_logs WHERE deleted = 1") abstract suspend fun dropBodyLogDeletions()
    @Query("UPDATE body_logs SET dirty = 1") abstract suspend fun markBodyLogsForUpload()
    @Query("UPDATE profile SET dirty = 1") abstract suspend fun markProfileForUpload()

    /** Signed in to a different account (or the cloud data was deleted): everything uploads afresh. */
    @Transaction
    open suspend fun markEverythingForUpload() {
        markAllForUpload()
        dropBodyLogDeletions() // deletions mean nothing to the other account
        markBodyLogsForUpload()
        markProfileForUpload()
    }

    @Query("DELETE FROM sync_tombstones")
    abstract suspend fun clearAllTombstones()

    // --- rows by local id ---

    @Query("SELECT * FROM exercises WHERE id IN (:ids)") abstract suspend fun exercises(ids: List<Long>): List<Exercise>
    @Query("SELECT * FROM workouts WHERE id IN (:ids)") abstract suspend fun workouts(ids: List<Long>): List<Workout>
    @Query("SELECT * FROM workout_exercises WHERE id IN (:ids)") abstract suspend fun workoutExercises(ids: List<Long>): List<WorkoutExercise>
    @Query("SELECT * FROM workout_sessions WHERE id IN (:ids)") abstract suspend fun sessions(ids: List<Long>): List<WorkoutSession>
    @Query("SELECT * FROM exercise_sets WHERE id IN (:ids)") abstract suspend fun sets(ids: List<Long>): List<ExerciseSet>
    @Query("SELECT * FROM meal_items WHERE id IN (:ids)") abstract suspend fun meals(ids: List<Long>): List<MealItem>
    @Query("SELECT * FROM coach_notes WHERE id IN (:ids)") abstract suspend fun coachNotes(ids: List<Long>): List<CoachNote>

    @Query("SELECT * FROM exercises WHERE id = :id") abstract suspend fun exercise(id: Long): Exercise?
    @Query("SELECT * FROM workouts WHERE id = :id") abstract suspend fun workout(id: Long): Workout?
    @Query("SELECT * FROM workout_sessions WHERE id = :id") abstract suspend fun session(id: Long): WorkoutSession?

    // --- writes of pulled rows (made with sync_state.applying set) ---

    @Insert abstract suspend fun insertExercise(row: Exercise): Long
    @Insert abstract suspend fun insertWorkout(row: Workout): Long
    @Insert abstract suspend fun insertWorkoutExercise(row: WorkoutExercise): Long
    @Insert abstract suspend fun insertSession(row: WorkoutSession): Long
    @Insert abstract suspend fun insertSet(row: ExerciseSet): Long
    @Insert abstract suspend fun insertMeal(row: MealItem): Long
    @Insert abstract suspend fun insertCoachNote(row: CoachNote): Long

    @Update abstract suspend fun updateExercise(row: Exercise)
    @Update abstract suspend fun updateWorkout(row: Workout)
    @Update abstract suspend fun updateWorkoutExercise(row: WorkoutExercise)
    @Update abstract suspend fun updateSession(row: WorkoutSession)
    @Update abstract suspend fun updateSet(row: ExerciseSet)
    @Update abstract suspend fun updateMeal(row: MealItem)
    @Update abstract suspend fun updateCoachNote(row: CoachNote)

    @Query("DELETE FROM exercises WHERE id = :id") abstract suspend fun deleteExercise(id: Long)
    @Query("DELETE FROM workouts WHERE id = :id") abstract suspend fun deleteWorkout(id: Long)
    @Query("DELETE FROM workout_exercises WHERE id = :id") abstract suspend fun deleteWorkoutExercise(id: Long)
    @Query("DELETE FROM workout_sessions WHERE id = :id") abstract suspend fun deleteSession(id: Long)
    @Query("DELETE FROM exercise_sets WHERE id = :id") abstract suspend fun deleteSet(id: Long)
    @Query("DELETE FROM meal_items WHERE id = :id") abstract suspend fun deleteMeal(id: Long)
    @Query("DELETE FROM coach_notes WHERE id = :id") abstract suspend fun deleteCoachNote(id: Long)

    // --- body logs and the profile: rows that carry their own sync state ---

    @Query("SELECT * FROM body_logs WHERE date = :date") abstract suspend fun bodyLog(date: LocalDate): BodyLog?
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putBodyLog(row: BodyLog)
    @Query("DELETE FROM body_logs WHERE date = :date") abstract suspend fun deleteBodyLog(date: LocalDate)
    @Query("SELECT * FROM body_logs WHERE dirty = 1 ORDER BY date") abstract suspend fun dirtyBodyLogs(): List<BodyLog>

    /** Pushed: clean, unless the day changed again while it was being sent. */
    @Query("UPDATE body_logs SET dirty = 0 WHERE date = :date AND modifiedAt = :modifiedAt AND deleted = 0")
    abstract suspend fun markBodyLogPushed(date: LocalDate, modifiedAt: Long)

    /** A pushed deletion: the server has it now, so the local row can go. */
    @Query("DELETE FROM body_logs WHERE date = :date AND modifiedAt = :modifiedAt AND deleted = 1")
    abstract suspend fun dropPushedBodyLogDeletion(date: LocalDate, modifiedAt: Long)

    @Query("SELECT * FROM profile WHERE id = 1") abstract suspend fun profile(): Profile?
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putProfile(row: Profile)
    @Query("DELETE FROM profile") abstract suspend fun deleteProfile()

    @Query("UPDATE profile SET dirty = 0 WHERE id = 1 AND modifiedAt = :modifiedAt")
    abstract suspend fun markProfilePushed(modifiedAt: Long)
}
