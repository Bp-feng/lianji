package com.gymlog.app.data.progression

import androidx.room.Embedded
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.suggestWeight
import com.gymlog.app.data.tr
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// The next weight (and, under double progression, reps) for an exercise, with the reason in words.
//
// Linear and double progression, the stall count and the Epley deload are ported from openGym's
// frontend/src/lib/progression.ts (Copyright (C) 2026 Duarte Santos, AGPL-3.0,
// https://github.com/DuarteSantos8/openGym): readSession, stallCount, selectDeloadCandidate and the
// linear and double branches of nextPrescription. Cut down to what 练迹 logs: no assistance
// machines, dumbbell racks, per-side rows or timed holds, and a session is read by the status of
// its sets (轻松 / 吃力 = done as planned; 没做完 / 失败 / not ticked = short), since 练迹 keeps no
// per-session target. "By feel" is the rule the app always had (WeightSuggestion.kt), with its reason.
//
// Like openGym's, everything here is a pure function of the history: nothing is stored, so a change
// of rule or a corrected set gives the right next target at once.

/** One past session of an exercise as the rules read it. */
data class SessionRead(
    val date: LocalDate,
    val sets: List<ExerciseSet>,
    /** The heaviest weight done (a failed set's only when nothing else was done). */
    val weightKg: Double,
    /**
     * The fewest and most reps of a set done at that weight. A set not ticked is not counted (in 练迹
     * it wasn't logged, not done with 0 reps, as openGym reads it), though it still makes [ok] false.
     */
    val low: Int,
    val high: Int,
    /** Every set done as planned: none left unticked, none 没做完 or 失败. */
    val ok: Boolean,
)

private val DONE_AS_PLANNED = setOf(SetStatus.EASY, SetStatus.HARD)

fun readSession(date: LocalDate, sets: List<ExerciseSet>): SessionRead {
    val done = sets.filter { it.status != SetStatus.PENDING }
    val weight = (done.filter { it.status != SetStatus.FAILED }.ifEmpty { done })
        .maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0
    fun reps(s: ExerciseSet) = s.repsCompleted ?: 0
    val atTop = done.filter { abs((it.weightKg ?: 0.0) - weight) < 0.01 }
    return SessionRead(
        date = date,
        sets = sets,
        weightKg = weight,
        low = atTop.minOfOrNull(::reps) ?: 0,
        high = atTop.maxOfOrNull(::reps) ?: 0,
        ok = sets.isNotEmpty() && sets.all { it.status in DONE_AS_PLANNED },
    )
}

/** Misses in a row before a deload. */
const val DELOAD_AFTER = 3
const val DELOAD_FACTOR = 0.9
/** Longer than this since the last session, and the weight doesn't go up. */
const val LONG_GAP_DAYS = 14

/**
 * How many sessions in a row ended short, counting back from the most recent. A change of weight
 * ends the streak (a deload is owed a fresh run of attempts), and so, under double progression, does
 * a session that beat the best of its run at that weight: climbing the range is progress.
 */
fun stallCount(sessions: List<SessionRead>, rule: ProgressionRule): Int {
    var n = 0
    for (i in sessions.indices.reversed()) {
        val s = sessions[i]
        if (s.ok) break
        if (i < sessions.lastIndex && s.weightKg != sessions[i + 1].weightKg) break
        if (rule == ProgressionRule.DOUBLE) {
            val run = mutableListOf<Int>()
            var j = i - 1
            while (j >= 0 && sessions[j].weightKg == s.weightKg) run += sessions[j--].low
            if (run.isNotEmpty() && s.low > run.max()) break
        }
        n++
    }
    return n
}

/** Double progression's range: [bottom, top] reps. */
data class RepRange(val bottom: Int, val top: Int)

/**
 * The range from the exercise's own bounds, else the plan's reps (or last time's best) as the top
 * and a few reps under it as the bottom (8–12 for 12).
 */
fun repRange(repsMin: Int?, repsMax: Int?, fallbackTop: Int?): RepRange {
    val top = (repsMax ?: fallbackTop ?: 12).coerceIn(1, 100)
    val bottom = (repsMin ?: (top - if (top >= 10) 4 else 2)).coerceIn(1, 100)
    return if (bottom >= top) RepRange(bottom, bottom + 1) else RepRange(bottom, top)
}

enum class PrescriptionKind { FIRST, UP, HOLD, DELOAD }

/** What the next session should aim for and why. A null weight or reps leaves what is set. */
data class Prescription(
    val rule: ProgressionRule,
    val kind: PrescriptionKind,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val why: String,
)

/** What a rule needs to know about the exercise beyond its history. */
data class ProgressionConfig(
    val rule: ProgressionRule,
    val repsMin: Int? = null,
    val repsMax: Int? = null,
    /** The reps the plan asks for, if it does. */
    val planReps: Int? = null,
    val incrementKg: Double = 2.5,
)

/**
 * The next prescription for an exercise from its past [sessions], oldest first; null when the rule
 * has nothing to say (off, or by feel with nothing to go on).
 */
fun nextPrescription(cfg: ProgressionConfig, sessions: List<SessionRead>, today: LocalDate = LocalDate.now()): Prescription? {
    val rule = cfg.rule
    if (rule == ProgressionRule.OFF) return null
    val last = sessions.lastOrNull()
    val inc = if (cfg.incrementKg > 0) cfg.incrementKg else 2.5
    val range = if (rule == ProgressionRule.DOUBLE) repRange(cfg.repsMin, cfg.repsMax, cfg.planReps ?: last?.high?.takeIf { it > 0 }) else null
    if (last == null) {
        return Prescription(rule, PrescriptionKind.FIRST, reps = range?.bottom, why = tr("还没有记录，这次定个基准", "Nothing logged yet, so this session sets the baseline.", "Ancora niente registrato, quindi questa seduta fa da base."))
    }
    if (rule == ProgressionRule.FEEL) return feelPrescription(last, inc, today)

    val w = last.weightKg
    // Bodyweight work has nothing to add or take off: progress in reps instead.
    if (w <= 0) return bodyweightPrescription(rule, last, range)

    val gap = ChronoUnit.DAYS.between(last.date, today)
    val stalls = stallCount(sessions, rule)
    fun held(why: String, reps: Int?) = Prescription(rule, PrescriptionKind.HOLD, w, reps, why)
    fun upOrHold(up: Prescription): Prescription =
        if (gap > LONG_GAP_DAYS) held(tr("隔了 $gap 天没练，先保持上次的重量", "$gap days since last time, so the same weight first.", "$gap giorni dall'ultima volta, quindi prima lo stesso peso."), up.reps?.let { range?.top ?: last.high }) else up

    if (rule == ProgressionRule.DOUBLE) {
        val (bottom, top) = range!!
        if (last.ok && last.low >= top) {
            val up = addStep(w, inc)
            return upOrHold(Prescription(rule, PrescriptionKind.UP, up, bottom, tr(
                "上次每组都做到 $top 次 → 加 ${kg(inc)} kg，回到 $bottom 次",
                "Top of the range in every set: ${kg(inc)} kg more, back to $bottom reps.",
                "In cima all'intervallo in ogni serie: ${kg(inc)} kg in più, si torna a $bottom ripetizioni.",
            )))
        }
        if (stalls >= DELOAD_AFTER) return deload(rule, w, top, bottom, inc, stalls)
        val aim = (last.low + 1).coerceIn(bottom, top)
        return held(tr("同样重量，这次争取每组 $aim 次（$bottom–$top 次）", "Same weight, aim for $aim reps in every set ($bottom–$top).", "Stesso peso, punta a $aim ripetizioni in ogni serie ($bottom–$top)."), aim)
    }

    // Linear.
    if (last.ok) {
        val up = addStep(w, inc)
        return upOrHold(Prescription(rule, PrescriptionKind.UP, up, null, tr("上次每组都做完 → 加 ${kg(inc)} kg", "Every set done last time: ${kg(inc)} kg more.", "Tutte le serie fatte l'ultima volta: ${kg(inc)} kg in più.")))
    }
    if (stalls >= DELOAD_AFTER) return deload(rule, w, cfg.planReps ?: last.high, null, inc, stalls)
    return held(tr(
        "上次有组没做完 → 同样重量再来（连续第 $stalls 次，$DELOAD_AFTER 次就减重）",
        "A set short last time: same weight again ($stalls of $DELOAD_AFTER before a deload).",
        "Una serie incompleta l'ultima volta: di nuovo lo stesso peso ($stalls su $DELOAD_AFTER prima dello scarico).",
    ), null)
}

private fun bodyweightPrescription(rule: ProgressionRule, last: SessionRead, range: RepRange?): Prescription {
    val goal = last.low.coerceAtLeast(1)
    if (!last.ok) return Prescription(rule, PrescriptionKind.HOLD, 0.0, goal, tr("自重：同样的次数，每组都做完再加", "Bodyweight: the same reps until every set is done.", "Corpo libero: stesse ripetizioni finché non completi tutte le serie."))
    if (range != null && last.low >= range.top) {
        return Prescription(rule, PrescriptionKind.HOLD, 0.0, range.top, tr(
            "每组都做到 ${range.top} 次了，可以加负重或换个更难的做法",
            "${range.top} reps in every set: time to add weight or try a harder variation.",
            "${range.top} ripetizioni in ogni serie: è ora di aggiungere peso o provare una variante più difficile.",
        ))
    }
    val next = goal + 1
    return Prescription(rule, PrescriptionKind.UP, 0.0, next, tr("自重：上次每组都做完，这次每组 $next 次", "Bodyweight: every set done last time, so go for $next.", "Corpo libero: tutte le serie fatte l'ultima volta, quindi punta a $next."))
}

private fun deload(rule: ProgressionRule, w: Double, targetReps: Int, bottom: Int?, inc: Double, stalls: Int): Prescription {
    val c = selectDeloadCandidate(w, targetReps, inc, DELOAD_FACTOR, bottom)
    val weight = c?.weight ?: deloadTo(w, inc)
    val reps = c?.reps ?: bottom
    val why = if (weight >= w) {
        tr("连续 $stalls 次没做完 → 保持 ${kg(weight)} kg，改做 $reps 次", "Stuck for $stalls sessions: hold ${kg(weight)} kg and use $reps reps.", "Bloccato da $stalls sedute: resta a ${kg(weight)} kg e fai $reps ripetizioni.")
    } else if (reps != null) {
        tr("连续 $stalls 次没做完 → 减到 ${kg(weight)} kg × $reps 次，再往上练", "Stuck for $stalls sessions: deload to ${kg(weight)} kg for $reps reps.", "Bloccato da $stalls sedute: scarico a ${kg(weight)} kg per $reps ripetizioni.")
    } else {
        tr("连续 $stalls 次没做完 → 减到 ${kg(weight)} kg，再往上练", "Stuck for $stalls sessions: deload to ${kg(weight)} kg.", "Bloccato da $stalls sedute: scarico a ${kg(weight)} kg.")
    }
    return Prescription(rule, PrescriptionKind.DELOAD, weight, reps, why)
}

// --- By feel: the rule the app always had (suggestWeight), with its reason ---------------------

private const val FEEL_STALE_DAYS = 10

private fun feelPrescription(last: SessionRead, inc: Double, today: LocalDate): Prescription? {
    val w = last.weightKg
    // Nothing to put on a bodyweight set: the old rule offered 2.5 kg there, which said nothing.
    if (w <= 0) return null
    val next = suggestWeight(last.sets, last.date, today, inc) ?: return null
    val done = last.sets.filter { it.status != SetStatus.PENDING }
    val days = ChronoUnit.DAYS.between(last.date, today)
    val failed = done.any { it.status == SetStatus.FAILED }
    val partial = done.any { it.status == SetStatus.PARTIAL }
    val hard = done.count { it.status == SetStatus.HARD || (it.rpe ?: 0.0) >= 9.0 }
    val why = if (days > FEEL_STALE_DAYS) {
        when {
            failed || partial -> tr("隔了 $days 天，上次还有组没做完 → 减到约 80%", "$days days off and a set short last time: about 80%.", "$days giorni di pausa e una serie incompleta l'ultima volta: circa l'80%.")
            hard > 0 -> tr("隔了 $days 天，上次有吃力的组 → 减到约 90%", "$days days off and hard sets last time: about 90%.", "$days giorni di pausa e serie dure l'ultima volta: circa il 90%.")
            else -> tr("隔了 $days 天，先保持上次的重量", "$days days off: the same weight first.", "$days giorni di pausa: prima lo stesso peso.")
        }
    } else {
        when {
            failed -> tr("上次有失败的组 → 减约 5%", "A failed set last time: about 5% less.", "Una serie fallita l'ultima volta: circa il 5% in meno.")
            partial -> tr("上次有组没做完 → 保持重量", "A set short last time: the same weight.", "Una serie incompleta l'ultima volta: lo stesso peso.")
            hard > 1 -> tr("上次 $hard 组吃力 → 保持重量", "$hard hard sets last time: the same weight.", "$hard serie dure l'ultima volta: lo stesso peso.")
            else -> tr("上次都做完、不吃力 → 加约 5%", "Every set done and not too hard: about 5% more.", "Tutte le serie fatte e non troppo dure: circa il 5% in più.")
        }
    }
    val kind = when {
        next > w + 1e-9 -> PrescriptionKind.UP
        next < w - 1e-9 -> PrescriptionKind.DELOAD
        else -> PrescriptionKind.HOLD
    }
    return Prescription(ProgressionRule.FEEL, kind, next, null, why)
}

// --- Weights on the grid, and the Epley deload ---------------------------------------------------

private fun round2(v: Double): Double = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toDouble()
private fun round1(v: Double): Double = BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).toDouble()

/** "2.5", "5". */
private fun kg(v: Double): String = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** The nearest multiple of [step]. */
fun snapWeight(v: Double, step: Double): Double = if (step > 0) round2((v / step).roundToInt() * step) else round2(v)

/** One step more. */
fun addStep(w: Double, step: Double): Double = round2(w + step)

/** Back off by [factor] onto the grid, always actually lighter and never under one step. */
fun deloadTo(cur: Double, step: Double, factor: Double = DELOAD_FACTOR): Double {
    var next = snapWeight(cur * factor, step)
    if (next >= cur) next = snapWeight(cur - step, step)
    return maxOf(step, next)
}

/** Epley's 1RM, to one decimal; null without a weight and reps. */
fun epley1RM(weight: Double, reps: Int): Double? {
    if (weight <= 0 || reps < 1) return null
    return round1(weight * (1 + reps / 30.0))
}

/** A deload's weight and reps, and the 1RM they aim at. */
data class DeloadCandidate(val weight: Double, val reps: Int, val target1RM: Double)

/**
 * The deload for a lift stuck at [current] kg going for [targetReps]: the estimated 1RM of that
 * target, cut by [factor], turned back into the load and reps (from [targetReps] down to
 * [repsMin], when there is a range) that come closest to it on the weight grid, never heavier than
 * [current]. Ties go to fewer rep changes, then the heavier load. A lift too light for a step below
 * holds its weight.
 */
fun selectDeloadCandidate(current: Double, targetReps: Int, step: Double, factor: Double = DELOAD_FACTOR, repsMin: Int? = null): DeloadCandidate? {
    val upper = targetReps.coerceAtLeast(1)
    val bottom = repsMin?.coerceIn(1, upper) ?: upper
    val target1RM = epley1RM(current, upper)?.let { round1(it * factor) } ?: return null
    if (current <= 0 || step <= 0) return null
    data class C(val weight: Double, val reps: Int, val error: Double, val repChange: Int)
    val candidates = mutableListOf<C>()
    for (r in upper downTo bottom) {
        val ideal = target1RM / (1 + r / 30.0)
        val allowCurrent = repsMin != null && r < upper
        val grid = gridAround(ideal, step, current, strictLower = !allowCurrent).toMutableList()
        if (allowCurrent && grid.none { abs(it - current) < 1e-9 }) grid += current
        for (g in grid) candidates += C(g, r, abs(epley1RM(g, r)!! - target1RM), abs(r - upper))
    }
    // Nothing below on the grid (a lift lighter than a step): hold what was lifted.
    if (candidates.isEmpty()) {
        for (r in upper downTo bottom) candidates += C(current, r, abs(epley1RM(current, r)!! - target1RM), abs(r - upper))
    }
    val best = candidates.sortedWith(
        compareBy<C> { it.error }.thenBy { it.repChange }.thenByDescending { it.weight }.thenByDescending { it.reps }
    ).first()
    return DeloadCandidate(best.weight, best.reps, target1RM)
}

private fun gridAround(ideal: Double, step: Double, max: Double, strictLower: Boolean): List<Double> {
    if (ideal <= 0 || step <= 0 || max <= 0) return emptyList()
    val low = snapWeight(floor(ideal / step) * step, step)
    val high = snapWeight(ceil(ideal / step) * step, step)
    return listOf(low, high).distinct()
        .filter { it > 0 && it <= max + 1e-9 && (!strictLower || it < max - 1e-9) }
        .sorted()
}

/** A set with the day and start of its workout, as the history query returns it. */
data class DatedSet(
    @Embedded val set: ExerciseSet,
    val date: LocalDate,
    val startedAt: Instant,
)

/** The sessions the rules read: an exercise's sets grouped by workout, oldest first, only workouts with a set done. */
fun sessionsOf(rows: List<DatedSet>): List<SessionRead> =
    rows.groupBy { it.set.sessionId }.values
        .filter { group -> group.any { it.set.status != SetStatus.PENDING } }
        .sortedWith(compareBy<List<DatedSet>>({ it.first().date }, { it.first().startedAt }))
        .map { group -> readSession(group.first().date, group.map { it.set }.sortedBy { it.setNumber }) }
