package com.gymlog.app.data

const val DEFAULT_REST_SECONDS = 90
const val MIN_REST_SECONDS = 15
const val MAX_REST_SECONDS = 600
const val REST_STEP_SECONDS = 15

/** Longest rest a workout may give one exercise (typed in seconds). */
const val MAX_EXERCISE_REST_SECONDS = 3600

fun clampRestSeconds(seconds: Int): Int = seconds.coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)

/** What the "+" on the rest bar adds, set in Settings: 15 s to 5 min in [REST_STEP_SECONDS] steps. */
const val DEFAULT_REST_EXTEND_SECONDS = 90
const val MIN_REST_EXTEND_SECONDS = 15
const val MAX_REST_EXTEND_SECONDS = 300

fun clampRestExtendSeconds(seconds: Int): Int = seconds.coerceIn(MIN_REST_EXTEND_SECONDS, MAX_REST_EXTEND_SECONDS)

/** Parses the rest field of a workout exercise: blank, zero or junk means "use the default". */
fun parseExerciseRest(text: String): Int? =
    text.trim().toIntOrNull()?.takeIf { it > 0 }?.coerceAtMost(MAX_EXERCISE_REST_SECONDS)

/** Each exercise's own rest time from the workout (first entry wins if it appears twice). */
fun restTimesFor(workoutExercises: List<WorkoutExercise>): Map<Long, Int?> =
    workoutExercises.distinctBy { it.exerciseId }.associate { it.exerciseId to it.restSeconds }

/** Rest after a set of [exerciseId]: its own time from the workout, else [defaultSeconds]. */
fun restSecondsFor(exerciseId: Long, restByExercise: Map<Long, Int?>, defaultSeconds: Int): Int =
    restByExercise[exerciseId]?.takeIf { it > 0 } ?: defaultSeconds
