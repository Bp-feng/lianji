package com.gymlog.app.data

// Stored by name in the database and in backups, so never rename an entry.
enum class ExerciseType {
    /** Sets of reps at a weight. */
    WEIGHT,
    CARDIO,
    /** Sets held for a number of seconds (planks, wall sits, stretches), kept in ExerciseSet.durationSec. */
    TIMED
}
