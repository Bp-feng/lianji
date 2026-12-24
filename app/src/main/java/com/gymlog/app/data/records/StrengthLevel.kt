package com.gymlog.app.data.records

import com.gymlog.app.data.core.CoreBody
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.e1rm
import com.gymlog.app.data.core.validSets
import com.gymlog.app.data.tr
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.round

/*
 * How strong a lift is for your size: 入门, 初级, 中级, 高级 or 精英, from the best estimated 1RM
 * against the body weight of that day. After openGym's strength-level.js and bodyweight.js
 * (AGPL-3.0; see NOTICE.md), whose standards are bodyweight ratios rounded from the published
 * Strength Level tables (strengthlevel.com: 入门 is stronger than about 5% of lifters, 初级 20%,
 * 中级 50%, 高级 80%, 精英 95%). From 40 on each threshold is divided by McCulloch's masters
 * coefficient. Dumbbell lifts are per dumbbell. A rough map from one population, not a verdict.
 */

/** A lift with a standard: the library ids it covers and the ratios at the start of each level, for men and women. */
enum class StandardLift(val ids: List<String>, val perBell: Boolean, val men: List<Double>, val women: List<Double>) {
    SQUAT(listOf("squat", "high-bar-squat", "low-bar-squat"), false, listOf(0.75, 1.25, 1.5, 2.25, 2.75), listOf(0.5, 0.75, 1.25, 1.5, 2.0)),
    BENCH(listOf("bench-press"), false, listOf(0.5, 0.75, 1.0, 1.5, 2.0), listOf(0.25, 0.5, 0.75, 1.0, 1.5)),
    DEADLIFT(listOf("deadlift", "sumo-deadlift"), false, listOf(1.0, 1.5, 2.0, 2.5, 3.0), listOf(0.5, 1.0, 1.25, 1.75, 2.5)),
    PRESS(listOf("overhead-press"), false, listOf(0.35, 0.55, 0.8, 1.05, 1.35), listOf(0.2, 0.35, 0.5, 0.75, 1.0)),
    ROW(listOf("bent-over-row"), false, listOf(0.5, 0.75, 1.0, 1.5, 1.75), listOf(0.25, 0.4, 0.65, 0.9, 1.2)),
    FRONT_SQUAT(listOf("front-squat"), false, listOf(0.55, 0.8, 1.2, 1.6, 2.0), listOf(0.35, 0.55, 0.85, 1.15, 1.5)),
    INCLINE(listOf("incline-bench-press"), false, listOf(0.4, 0.65, 0.85, 1.2, 1.5), listOf(0.2, 0.4, 0.6, 0.85, 1.1)),
    RDL(listOf("romanian-deadlift"), false, listOf(0.6, 1.0, 1.4, 1.9, 2.4), listOf(0.4, 0.65, 1.0, 1.4, 1.8)),
    HIP_THRUST(listOf("hip-thrusts"), false, listOf(0.5, 1.0, 1.75, 2.5, 3.25), listOf(0.5, 1.0, 1.5, 2.25, 3.0)),
    CURL(listOf("barbell-curl"), false, listOf(0.2, 0.4, 0.6, 0.85, 1.15), listOf(0.1, 0.2, 0.4, 0.6, 0.85)),
    DB_BENCH(listOf("dumbbell-chest-press"), true, listOf(0.2, 0.35, 0.5, 0.75, 1.0), listOf(0.1, 0.2, 0.35, 0.5, 0.7)),
    DB_PRESS(listOf("dumbbell-shoulder-press"), true, listOf(0.15, 0.25, 0.4, 0.6, 0.8), listOf(0.1, 0.15, 0.25, 0.4, 0.55)),
    DB_CURL(listOf("biceps-curl"), true, listOf(0.1, 0.2, 0.3, 0.45, 0.6), listOf(0.05, 0.1, 0.2, 0.3, 0.4));

    companion object {
        private val BY_ID = entries.flatMap { l -> l.ids.map { it to l } }.toMap()
        fun of(libraryId: String?): StandardLift? = libraryId?.let(BY_ID::get)
    }
}

fun levelName(level: Int): String = when (level) {
    0 -> tr("入门", "Beginner", "Principiante")
    1 -> tr("初级", "Novice", "Novizio")
    2 -> tr("中级", "Intermediate", "Intermedio")
    3 -> tr("高级", "Advanced", "Avanzato")
    else -> tr("精英", "Elite", "Élite")
}

private val AGE_COEF = listOf(40 to 1.0, 45 to 1.06, 50 to 1.13, 55 to 1.21, 60 to 1.3, 65 to 1.43, 70 to 1.59, 75 to 1.79, 80 to 2.03)

/** McCulloch's masters coefficient: 1 up to 40, 2.03 from 80, straight lines in between. */
fun ageCoefficient(age: Int?): Double {
    if (age == null || age <= 40) return 1.0
    if (age >= 80) return 2.03
    for (i in 1 until AGE_COEF.size) {
        val (a1, c1) = AGE_COEF[i]
        if (age <= a1) {
            val (a0, c0) = AGE_COEF[i - 1]
            return c0 + (c1 - c0) * (age - a0) / (a1 - a0)
        }
    }
    return 1.0
}

/** The ratios a lifter is graded against: by sex (men's without one, as the tables do), eased for age. */
fun thresholdsFor(lift: StandardLift, female: Boolean, age: Int?): List<Double> {
    val k = ageCoefficient(age)
    return (if (female) lift.women else lift.men).map { round(it / k * 1000) / 1000 }
}

fun levelAt(ratio: Double, thresholds: List<Double>): Int {
    var lv = 0
    thresholds.forEachIndexed { i, t -> if (ratio >= t - 1e-9) lv = i }
    return lv
}

/** How far a weigh-in may be from a workout and still say what you weighed then. */
const val BW_REACH_DAYS = 30L

/**
 * Body weight on [day]: on the line between the weigh-ins either side, else the nearest one;
 * null when none is within [reachDays] (null: any distance).
 */
fun bodyweightAt(log: List<CoreBody>, day: LocalDate, reachDays: Long? = BW_REACH_DAYS): Double? {
    val pts = log.filter { (it.weight ?: 0.0) > 0 }.sortedBy { it.date }
    if (pts.isEmpty()) return null
    fun gap(b: CoreBody) = abs(ChronoUnit.DAYS.between(b.date, day))
    val before = pts.lastOrNull { !it.date.isAfter(day) }
    val after = pts.firstOrNull { !it.date.isBefore(day) }
    if (before != null && after != null && (reachDays == null || (gap(before) <= reachDays && gap(after) <= reachDays))) {
        if (before.date == after.date) return before.weight
        val span = ChronoUnit.DAYS.between(before.date, after.date).toDouble()
        val t = ChronoUnit.DAYS.between(before.date, day) / span
        return before.weight!! + (after.weight!! - before.weight) * t
    }
    val near = listOfNotNull(before, after).minByOrNull { gap(it) } ?: return null
    return near.weight.takeIf { reachDays == null || gap(near) <= reachDays }
}

/** A workout's best estimated 1RM for a lift, and the set it came from. */
data class LiftBest(val date: LocalDate, val e1rm: Double, val w: Double, val r: Int)

/** The level above and the estimated 1RM that reaches it at today's body weight. */
data class NextLevel(val level: Int, val ratio: Double, val e1rmKg: Double)

data class StrengthLevel(
    val lift: StandardLift,
    val level: Int,
    val ratio: Double,
    val point: LiftBest,
    val bodyweight: Double,
    /** No weigh-in near any workout: the best lift against the nearest weigh-in however far. */
    val approx: Boolean,
    val next: NextLevel?,
    val thresholds: List<Double>,
)

/**
 * The level from [points] (one per workout) and the weigh-ins: the workout with the best ratio to
 * that day's weight sets it. Null without a point or a weigh-in.
 */
fun strengthLevel(lift: StandardLift, points: List<LiftBest>, body: List<CoreBody>, female: Boolean, age: Int?, today: LocalDate): StrengthLevel? {
    val pts = points.filter { it.e1rm > 0 }
    if (pts.isEmpty()) return null
    var best: Triple<LiftBest, Double, Double>? = null
    for (p in pts) {
        val bw = bodyweightAt(body, p.date) ?: continue
        val ratio = p.e1rm / bw
        if (best == null || ratio > best.third || (ratio == best.third && p.date > best.first.date)) best = Triple(p, bw, ratio)
    }
    var approx = false
    if (best == null) {
        val top = pts.maxWith(compareBy<LiftBest> { it.e1rm }.thenBy { it.date })
        val bw = bodyweightAt(body, top.date, null) ?: return null
        best = Triple(top, bw, top.e1rm / bw)
        approx = true
    }
    val (p, bw, ratio) = best
    val th = thresholdsFor(lift, female, age)
    val level = levelAt(ratio, th)
    val nowBw = bodyweightAt(body, today, null) ?: bw
    val next = if (level < th.size - 1) NextLevel(level + 1, th[level + 1], ceil(th[level + 1] * nowBw * 2) / 2) else null
    return StrengthLevel(lift, level, round(ratio * 100) / 100, p, round(bw * 10) / 10, approx, next, th)
}

/** Each workout's best estimated 1RM for [lift], from every workout on the phone (web ones too). */
fun CoreSource.liftPoints(lift: StandardLift): List<LiftBest> = workouts.mapNotNull { w ->
    w.exercises.filter { e -> names.libId[e.name] in lift.ids }
        .flatMap { e -> validSets(e) }
        .mapNotNull { s ->
            val wt = s.w ?: return@mapNotNull null
            val r = s.r ?: return@mapNotNull null
            val est = e1rm(wt, r)
            if (est > 0) LiftBest(w.date, est, wt, r.toInt()) else null
        }
        .maxByOrNull { it.e1rm }
}.sortedBy { it.date }

/** Every lift with a level, strongest level first. */
fun CoreSource.strengthLevels(): List<StrengthLevel> {
    val female = profile.sex == "女"
    val age = profile.age?.toInt()
    return StandardLift.entries.mapNotNull { strengthLevel(it, liftPoints(it), body, female, age, today) }
        .sortedWith(compareByDescending<StrengthLevel> { it.level }.thenByDescending { it.ratio })
}
