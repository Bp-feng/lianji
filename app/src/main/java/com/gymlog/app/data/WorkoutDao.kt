package com.gymlog.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts ORDER BY name ASC")
    fun getAll(): Flow<List<Workout>>

    /** Each plan with how many exercises it has and when it was last finished, for the 计划 page. */
    @Query(
        """
        SELECT w.id AS id, w.name AS name,
            (SELECT COUNT(*) FROM workout_exercises we WHERE we.workoutId = w.id) AS exerciseCount,
            (SELECT MAX(s.date) FROM workout_sessions s WHERE s.workoutId = w.id AND s.status = 'COMPLETED') AS lastDone
        FROM workouts w ORDER BY w.name ASC
        """
    )
    fun getAllWithStats(): Flow<List<WorkoutStats>>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun getById(id: Long): Workout?

    @Insert
    suspend fun insert(workout: Workout): Long

    @Update
    suspend fun update(workout: Workout)

    @Delete
    suspend fun delete(workout: Workout)

    @Query("SELECT * FROM workout_exercises WHERE workoutId = :workoutId ORDER BY sortOrder ASC")
    suspend fun getExercisesForWorkout(workoutId: Long): List<WorkoutExercise>

    @Insert
    suspend fun insertWorkoutExercise(workoutExercise: WorkoutExercise): Long

    @Query("DELETE FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun deleteAllExercisesForWorkout(workoutId: Long)
}

data class WorkoutStats(val id: Long, val name: String, val exerciseCount: Int, val lastDone: java.time.LocalDate?)
