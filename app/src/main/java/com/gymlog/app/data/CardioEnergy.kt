package com.gymlog.app.data

import kotlin.math.roundToInt

/** Where a cardio set's kcal comes from. */
enum class KcalSource { MEASURED, RUN_EQUATION, WALK_EQUATION, MET }

data class KcalEstimate(val kcal: Int, val source: KcalSource)

/**
 * Energy for one cardio set. A number the user typed in (from the machine or a watch) wins;
 * otherwise running and walking — on a treadmill or outdoors — use the ACSM metabolic equations
 * from speed and incline, and other machines a typical MET. Results are gross kcal for the whole
 * time, the way a watch shows them.
 */
object CardioEnergy {
    enum class Mode { RUN, WALK, OTHER }

    private const val RUN_ID = "treadmill-run"
    private const val INCLINE_WALK_ID = "treadmill-incline-walk"
    private val MET_BY_LIBRARY_ID = mapOf(
        "elliptical" to 5.0,
        "stationary-bike" to 8.5,
        "rowing-machine" to 7.0,
        "ski-machine" to 6.8,
        "stair-climber" to 9.0,
        "air-bike" to 8.5,
    ) + com.gymlog.app.data.core.NATIVE_CARDIO.mapValues { (_, activity) ->
        com.gymlog.app.data.core.EnergyTables.MET.getValue(activity)
    }

    /** Walking pace assumed when none is known: a brisk incline walk (4.8 km/h) or a flat one (6 km/h). */
    private const val DEFAULT_INCLINE_WALK_M_PER_MIN = 80.0
    private const val DEFAULT_WALK_M_PER_MIN = 100.0
    /** Above this pace (8 km/h) the walking equation no longer fits; people are running. */
    private const val WALK_LIMIT_M_PER_MIN = 134.0

    fun mode(exercise: Exercise): Mode {
        when (exercise.libraryId) {
            RUN_ID, "outdoor-run" -> return Mode.RUN
            INCLINE_WALK_ID, "brisk-walk", "hiking" -> return Mode.WALK
            in MET_BY_LIBRARY_ID.keys -> return Mode.OTHER
        }
        val n = exercise.name.lowercase()
        return when {
            n.contains("跑") || n.contains("run") || n.contains("jog") -> Mode.RUN
            listOf("走", "坡", "徒步", "walk", "hike").any { n.contains(it) } -> Mode.WALK
            else -> Mode.OTHER
        }
    }

    /** Typical MET for a machine or sport that isn't running or walking. */
    fun met(exercise: Exercise): Double {
        exercise.libraryId?.let { MET_BY_LIBRARY_ID[it] }?.let { return it }
        val n = exercise.name.lowercase()
        return when {
            listOf("单车", "骑", "bike", "cycl", "spin").any { n.contains(it) } -> 7.5
            n.contains("泳") || n.contains("swim") -> 6.0
            n.contains("椭圆") || n.contains("ellip") -> 5.0
            n.contains("划船") || n.contains("row") -> 7.0
            n.contains("跳绳") || n.contains("rope") -> 11.0
            listOf("楼", "台阶", "stair", "step").any { n.contains(it) } -> 9.0
            else -> 5.0
        }
    }

    /** Seconds done: the set's own time, or the exercise's fixed time. */
    fun durationSec(exercise: Exercise, set: ExerciseSet): Int? =
        set.durationSec?.takeIf { it > 0 }
            ?: exercise.fixedValue?.takeIf { exercise.cardioFixedDimension == CardioFixedDimension.TIME && it > 0 }

    /** Metres covered: the set's own distance, or the exercise's fixed distance. */
    fun distanceM(exercise: Exercise, set: ExerciseSet): Int? =
        set.distanceM?.takeIf { it > 0 }
            ?: exercise.fixedValue?.takeIf { exercise.cardioFixedDimension == CardioFixedDimension.DISTANCE && it > 0 }

    fun estimate(exercise: Exercise, set: ExerciseSet, weightKg: Double?): KcalEstimate? {
        set.kcal?.takeIf { it > 0 }?.let { return KcalEstimate(it, KcalSource.MEASURED) }
        if (weightKg == null || weightKg <= 0.0) return null
        val distance = distanceM(exercise, set)
        val speed = set.speedKmh?.takeIf { it > 0.0 }
        val seconds = durationSec(exercise, set)
            ?: if (distance != null && speed != null) (distance / (speed / 3.6)).roundToInt() else null
        if (seconds == null || seconds <= 0) return null
        val minutes = seconds / 60.0
        val v: Double? = when { // metres per minute
            distance != null -> distance / minutes
            speed != null -> speed * 1000.0 / 60.0
            else -> null
        }
        val grade = (set.inclinePct ?: 0.0) / 100.0
        val (met, source) = when (mode(exercise)) {
            Mode.RUN ->
                if (v != null) running(v, grade) to KcalSource.RUN_EQUATION else 9.0 to KcalSource.MET
            Mode.WALK -> {
                val inclineWalk = exercise.libraryId == INCLINE_WALK_ID
                // An incline walk with no incline entered is assumed to be at a moderate 10%.
                val g = if (set.inclinePct == null && inclineWalk) 0.10 else grade
                val pace = v ?: if (inclineWalk || g > 0) DEFAULT_INCLINE_WALK_M_PER_MIN else DEFAULT_WALK_M_PER_MIN
                (if (pace > WALK_LIMIT_M_PER_MIN) running(pace, g) else walking(pace, g)) to KcalSource.WALK_EQUATION
            }
            Mode.OTHER -> met(exercise) to KcalSource.MET
        }
        return KcalEstimate((met * weightKg * minutes / 60.0).roundToInt(), source)
    }

    private fun running(v: Double, grade: Double) = (0.2 * v + 0.9 * v * grade + 3.5) / 3.5
    private fun walking(v: Double, grade: Double) = (0.1 * v + 1.8 * v * grade + 3.5) / 3.5
}

/**
 * [set] with the extra cardio fields applied, each dropped if it's outside a plausible range.
 * With a speed and a time the distance follows (it isn't typed on a treadmill), except for an
 * exercise whose distance is the fixed part.
 */
fun withCardioDetails(
    exercise: Exercise,
    set: ExerciseSet,
    speedKmh: Double?,
    inclinePct: Double?,
    avgHr: Int?,
    kcal: Int?,
): ExerciseSet {
    val s = set.copy(
        speedKmh = speedKmh?.takeIf { it > 0.0 && it <= 40.0 },
        inclinePct = inclinePct?.takeIf { it >= -10.0 && it <= 40.0 },
        avgHr = avgHr?.takeIf { it in 40..230 },
        kcal = kcal?.takeIf { it in 1..5000 },
    )
    val speed = s.speedKmh
    if (exercise.cardioFixedDimension != CardioFixedDimension.DISTANCE && speed != null &&
        (set.distanceM == null || set.speedKmh != speed)
    ) {
        val seconds = CardioEnergy.durationSec(exercise, s)
        if (seconds != null) return s.copy(distanceM = (speed / 3.6 * seconds).roundToInt())
    }
    return s
}

/** Rounded to 5, for an estimate that shouldn't look more precise than it is. */
fun roundKcal(kcal: Int): Int = ((kcal + 2) / 5) * 5
