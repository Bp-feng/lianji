package com.gymlog.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "exercise_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("exerciseId")]
)
data class ExerciseSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val setNumber: Int,
    val weightKg: Double? = null,
    val repsCompleted: Int? = null,
    val distanceM: Int? = null,
    val durationSec: Int? = null,
    val status: SetStatus = SetStatus.PENDING,
    /** Cardio: treadmill or average speed. */
    val speedKmh: Double? = null,
    /** Cardio: treadmill incline. */
    val inclinePct: Double? = null,
    /** Cardio: average heart rate. */
    val avgHr: Int? = null,
    /** Cardio: kcal shown by the machine or a watch; null means Fit estimates it. */
    val kcal: Int? = null,
    /** How hard the set was, 5–10 (10 = nothing left, 8 = two reps left); optional. Shared with 练迹. */
    val rpe: Double? = null
)
