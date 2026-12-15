package com.gymlog.app.ui.workout

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SetStatus
import com.gymlog.app.ui.workouts.DEFAULT_HOLD_SECONDS
import java.time.LocalDate

/** An exercise's most recent session before this one: what the workout card shows as "last time". */
data class LastPerformance(val date: LocalDate, val sets: List<ExerciseSet>)

/** Consecutive sets that read the same, e.g. 3 sets of 60 kg × 8. */
data class SetRun(
    val weightKg: Double?,
    val reps: Int?,
    val distanceM: Int?,
    val durationSec: Int?,
    val count: Int
)

/** The sets actually done, grouped into runs. Sets skipped or failed say nothing about what was lifted. */
fun lastPerformanceRuns(sets: List<ExerciseSet>): List<SetRun> {
    val runs = mutableListOf<SetRun>()
    for (set in sets) {
        if (set.status != SetStatus.EASY && set.status != SetStatus.HARD && set.status != SetStatus.PARTIAL) continue
        val last = runs.lastOrNull()
        if (last != null &&
            last.weightKg == set.weightKg &&
            last.reps == set.repsCompleted &&
            last.distanceM == set.distanceM &&
            last.durationSec == set.durationSec
        ) {
            runs[runs.lastIndex] = last.copy(count = last.count + 1)
        } else {
            runs += SetRun(set.weightKg, set.repsCompleted, set.distanceM, set.durationSec, 1)
        }
    }
    return runs
}

/** What an exercise's sets start from in a workout. */
data class SetTargets(
    val count: Int,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val distanceM: Int? = null,
    val durationSec: Int? = null,
    /** Cardio: from a plan; otherwise last time's carry over. */
    val speedKmh: Double? = null,
    val inclinePct: Double? = null
)

private const val DEFAULT_SET_COUNT = 3
private const val DEFAULT_REPS = 8
private const val DEFAULT_LEGACY_CARDIO_DISTANCE_M = 2000
private const val DEFAULT_LEGACY_CARDIO_DURATION_SEC = 600

/**
 * Targets for an exercise added to a workout with no plan to say what to do: repeat last time
 * (at [suggestedWeightKg] and [suggestedReps], if the progression rule suggests them), or sensible
 * defaults if it's the first time.
 */
fun targetsWithoutPlan(exercise: Exercise, lastSets: List<ExerciseSet>, suggestedWeightKg: Double?, suggestedReps: Int? = null): SetTargets {
    val done = lastSets.filter { it.status != SetStatus.PENDING }
    return when (exercise.type) {
        ExerciseType.WEIGHT -> SetTargets(
            count = done.size.takeIf { it > 0 } ?: DEFAULT_SET_COUNT,
            // The best set, since a set cut short says less about the target than a full one.
            reps = suggestedReps ?: done.mapNotNull { it.repsCompleted }.maxOrNull() ?: DEFAULT_REPS,
            weightKg = suggestedWeightKg
        )
        ExerciseType.TIMED -> SetTargets(
            count = done.size.takeIf { it > 0 } ?: DEFAULT_SET_COUNT,
            durationSec = done.mapNotNull { it.durationSec }.maxOrNull() ?: DEFAULT_HOLD_SECONDS
        )
        ExerciseType.CARDIO -> SetTargets(
            count = 1,
            distanceM = DEFAULT_LEGACY_CARDIO_DISTANCE_M,
            durationSec = DEFAULT_LEGACY_CARDIO_DURATION_SEC
        )
    }
}

/** The pending sets to start [exercise] with, numbered from 1. [lastSet] is its last completed set. */
fun newSets(exercise: Exercise, sessionId: Long, targets: SetTargets, lastSet: ExerciseSet?): List<ExerciseSet> =
    (1..targets.count).map { setNumber ->
        val blank = ExerciseSet(
            sessionId = sessionId,
            exerciseId = exercise.id,
            setNumber = setNumber,
            status = SetStatus.PENDING
        )
        when {
            exercise.type == ExerciseType.TIMED -> blank.copy(
                durationSec = targets.durationSec ?: lastSet?.durationSec ?: DEFAULT_HOLD_SECONDS
            )
            exercise.type == ExerciseType.WEIGHT -> blank.copy(
                weightKg = targets.weightKg,
                repsCompleted = targets.reps
            )
            // New-style cardio: only pre-fill the variable dimension
            exercise.cardioFixedDimension == CardioFixedDimension.DISTANCE -> blank.copy(
                durationSec = lastSet?.durationSec,
                speedKmh = targets.speedKmh ?: lastSet?.speedKmh,
                inclinePct = targets.inclinePct ?: lastSet?.inclinePct
            )
            // A new speed from the plan makes last time's distance stale; it follows from the speed.
            exercise.cardioFixedDimension == CardioFixedDimension.TIME -> blank.copy(
                distanceM = if (targets.speedKmh != null) null else lastSet?.distanceM,
                speedKmh = targets.speedKmh ?: lastSet?.speedKmh,
                inclinePct = targets.inclinePct ?: lastSet?.inclinePct
            )
            // Legacy cardio
            else -> blank.copy(
                distanceM = lastSet?.distanceM ?: targets.distanceM,
                durationSec = lastSet?.durationSec ?: targets.durationSec,
                speedKmh = targets.speedKmh ?: lastSet?.speedKmh,
                inclinePct = targets.inclinePct ?: lastSet?.inclinePct
            )
        }
    }
