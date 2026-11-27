package com.gymlog.app.data.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.WorkoutSession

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

    @Query("DELETE FROM sync_tombstones WHERE tbl = :tbl AND uid IN (:uids)")
    abstract suspend fun clearTombstones(tbl: String, uids: List<String>)

    @Query("UPDATE sync_state SET applying = :on WHERE id = 1")
    abstract suspend fun setApplying(on: Boolean)

    @Query("SELECT (SELECT COUNT(*) FROM sync_ids WHERE dirty = 1) + (SELECT COUNT(*) FROM sync_tombstones)")
    abstract suspend fun pendingCount(): Int

    /** Signed in to a different account (or the cloud data was deleted): everything uploads afresh. */
    @Query("UPDATE sync_ids SET dirty = 1, remote = 0")
    abstract suspend fun markAllForUpload()

    @Query("DELETE FROM sync_tombstones")
    abstract suspend fun clearAllTombstones()

    // --- rows by local id ---

    @Query("SELECT * FROM exercises WHERE id IN (:ids)") abstract suspend fun exercises(ids: List<Long>): List<Exercise>
    @Query("SELECT * FROM workouts WHERE id IN (:ids)") abstract suspend fun workouts(ids: List<Long>): List<Workout>
    @Query("SELECT * FROM workout_exercises WHERE id IN (:ids)") abstract suspend fun workoutExercises(ids: List<Long>): List<WorkoutExercise>
    @Query("SELECT * FROM workout_sessions WHERE id IN (:ids)") abstract suspend fun sessions(ids: List<Long>): List<WorkoutSession>
    @Query("SELECT * FROM exercise_sets WHERE id IN (:ids)") abstract suspend fun sets(ids: List<Long>): List<ExerciseSet>

    @Query("SELECT * FROM exercises WHERE id = :id") abstract suspend fun exercise(id: Long): Exercise?
    @Query("SELECT * FROM workouts WHERE id = :id") abstract suspend fun workout(id: Long): Workout?
    @Query("SELECT * FROM workout_sessions WHERE id = :id") abstract suspend fun session(id: Long): WorkoutSession?

    // --- writes of pulled rows (made with sync_state.applying set) ---

    @Insert abstract suspend fun insertExercise(row: Exercise): Long
    @Insert abstract suspend fun insertWorkout(row: Workout): Long
    @Insert abstract suspend fun insertWorkoutExercise(row: WorkoutExercise): Long
    @Insert abstract suspend fun insertSession(row: WorkoutSession): Long
    @Insert abstract suspend fun insertSet(row: ExerciseSet): Long

    @Update abstract suspend fun updateExercise(row: Exercise)
    @Update abstract suspend fun updateWorkout(row: Workout)
    @Update abstract suspend fun updateWorkoutExercise(row: WorkoutExercise)
    @Update abstract suspend fun updateSession(row: WorkoutSession)
    @Update abstract suspend fun updateSet(row: ExerciseSet)

    @Query("DELETE FROM exercises WHERE id = :id") abstract suspend fun deleteExercise(id: Long)
    @Query("DELETE FROM workouts WHERE id = :id") abstract suspend fun deleteWorkout(id: Long)
    @Query("DELETE FROM workout_exercises WHERE id = :id") abstract suspend fun deleteWorkoutExercise(id: Long)
    @Query("DELETE FROM workout_sessions WHERE id = :id") abstract suspend fun deleteSession(id: Long)
    @Query("DELETE FROM exercise_sets WHERE id = :id") abstract suspend fun deleteSet(id: Long)
}
