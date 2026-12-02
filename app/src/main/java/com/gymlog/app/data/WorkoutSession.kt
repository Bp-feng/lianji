package com.gymlog.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = Workout::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("workoutId"), Index("date")]
)
data class WorkoutSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long?,
    val date: LocalDate,
    val status: SessionStatus,
    val startedAt: Instant,
    val completedAt: Instant? = null,
    /** Free text about the session; shared with 练迹. */
    val notes: String? = null,
    /** How hard the whole session felt, 1–10 (session RPE); optional, shared with 练迹. */
    val rpe: Double? = null,
    /** The title 练迹 gave a workout logged on the web; workouts from this app go by their plan's name. */
    val title: String? = null,
    /** Where it was logged: "fit" (this app) or "web" (练迹); null for one made here. Sent back as it is. */
    val source: String? = null,
)

/** Longest a workout can be set to last: a day. */
const val MAX_SESSION_MINUTES = 1440

/**
 * Whole minutes from start to finish, rounded down the way 练迹 counts a workout's length; null
 * for one without an end (in progress, or logged on the web without a length).
 */
val WorkoutSession.durationMin: Int?
    get() = completedAt?.let { ((it.toEpochMilli() - startedAt.toEpochMilli()) / 60_000).toInt() }?.takeIf { it >= 0 }

/** [this] set to have lasted [minutes]: the start stays, the end moves. */
fun WorkoutSession.withDuration(minutes: Int): WorkoutSession =
    copy(completedAt = startedAt.plusSeconds(minutes.coerceIn(0, MAX_SESSION_MINUTES) * 60L))
