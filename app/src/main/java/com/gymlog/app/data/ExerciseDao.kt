package com.gymlog.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** What goes with an exercise when it is deleted: all its logged sets, and its place in plans. */
data class ExerciseUse(val sets: Int, val plans: Int)

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY name ASC")
    fun getAll(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: Long): Exercise?

    @Query("SELECT * FROM exercises WHERE type = :type ORDER BY name ASC")
    fun getByType(type: ExerciseType): Flow<List<Exercise>>

    @Insert
    suspend fun insert(exercise: Exercise): Long

    @Update
    suspend fun update(exercise: Exercise)

    @Delete
    suspend fun delete(exercise: Exercise)

    @Query(
        "SELECT (SELECT COUNT(*) FROM exercise_sets WHERE exerciseId = :id) AS sets, " +
            "(SELECT COUNT(DISTINCT workoutId) FROM workout_exercises WHERE exerciseId = :id) AS plans"
    )
    suspend fun useOf(id: Long): ExerciseUse
}
