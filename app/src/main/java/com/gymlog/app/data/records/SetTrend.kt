package com.gymlog.app.data.records

import com.gymlog.app.data.pluralIt
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.core.e1rm
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.formatKg
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Each set against the same set last time, and each lift of a finished workout against last time,
 * after openGym's (frontend/src/lib/set-trend.js and finish-compare.js, AGPL-3.0; see NOTICE.md).
 * Nothing is stored: it is read off the sets whenever it is shown.
 */

enum class TrendDir { UP, SAME, DOWN }

/** What decided a trend: the weight (on an assisted machine the help), the reps, the estimated 1RM or a hold's seconds. */
enum class TrendBy { WEIGHT, REPS, E1RM, SECONDS }

/** [delta] is today minus last time, in what [by] names. */
data class SetTrend(val dir: TrendDir, val by: TrendBy, val delta: Double)

private const val EPS = 1e-6

private fun dirOf(d: Double): TrendDir = when {
    d > EPS -> TrendDir.UP
    d < -EPS -> TrendDir.DOWN
    else -> TrendDir.SAME
}

private fun ExerciseSet.done() = status != SetStatus.PENDING

/**
 * [cur] against [prev], or null when there is nothing honest to say. Weight first, then reps:
 * more of one and no less of the other is up. When they pull apart (heavier for fewer reps) the
 * estimated 1RM decides, so 70 × 6 beats 60 × 8. On an [assisted] machine less help is more, and
 * the help decides. A [timed] set goes by its seconds.
 */
fun setTrend(cur: ExerciseSet, prev: ExerciseSet, timed: Boolean = false, assisted: Boolean = false): SetTrend? {
    if (timed) {
        val a = cur.durationSec ?: 0
        val b = prev.durationSec ?: 0
        if (a <= 0 || b <= 0) return null
        return SetTrend(dirOf((a - b).toDouble()), TrendBy.SECONDS, (a - b).toDouble())
    }
    val r = cur.repsCompleted ?: 0
    val pr = prev.repsCompleted ?: 0
    if (r <= 0 || pr <= 0) return null
    val w = cur.weightKg ?: 0.0
    val pw = prev.weightKg ?: 0.0
    val rawW = w - pw
    val dw = dirOf(if (assisted) -rawW else rawW)
    val dr = dirOf((r - pr).toDouble())
    return when {
        dw == TrendDir.SAME && dr == TrendDir.SAME -> SetTrend(TrendDir.SAME, TrendBy.WEIGHT, 0.0)
        dw == TrendDir.SAME -> SetTrend(dr, TrendBy.REPS, (r - pr).toDouble())
        dr == TrendDir.SAME || dw == dr -> SetTrend(dw, TrendBy.WEIGHT, rawW)
        // Heavier for fewer reps, or lighter for more. Not on an assisted machine: there the help decides.
        assisted || w <= 0 || pw <= 0 -> SetTrend(dw, TrendBy.WEIGHT, rawW)
        else -> {
            // The estimate stops at 12 reps (0 above): past that the weight decides.
            val a = e1rm(w, r.toDouble())
            val b = e1rm(pw, pr.toDouble())
            if (a <= 0 || b <= 0) return SetTrend(dw, TrendBy.WEIGHT, rawW)
            val de = a - b
            SetTrend(if (abs(de) < 0.05) TrendDir.SAME else dirOf(de), TrendBy.E1RM, de)
        }
    }
}

/**
 * Every set of [today] against [last] (the previous workout's sets of the exercise), aligned with
 * [today]: set N against the N-th set done last time; null for a set not done yet or with none to
 * be held against.
 */
fun setTrends(today: List<ExerciseSet>, last: List<ExerciseSet>, timed: Boolean = false, assisted: Boolean = false): List<SetTrend?> {
    val prev = last.filter { it.done() }.sortedBy { it.setNumber }
    return today.mapIndexed { i, s -> if (!s.done()) null else prev.getOrNull(i)?.let { setTrend(s, it, timed, assisted) } }
}

/** The mark beside a set: ↑, = or ↓. */
fun trendGlyph(t: SetTrend): String = when (t.dir) {
    TrendDir.UP -> "↑"
    TrendDir.DOWN -> "↓"
    TrendDir.SAME -> "="
}

/** What a mark says, for a screen reader: 「比上次重 2.5 kg」, 「比上次少 1 次」. */
fun trendLabel(t: SetTrend): String {
    if (t.dir == TrendDir.SAME) return tr("和上次一样", "Same as last time", "Come l'ultima volta")
    val up = t.dir == TrendDir.UP
    val d = abs(t.delta)
    return when (t.by) {
        TrendBy.WEIGHT -> {
            val kg = "${formatKg(d)} kg"
            when {
                t.delta < 0 && up -> tr("比上次少借力 $kg", "$kg less help than last time", "$kg di aiuto in meno dell'ultima volta")
                t.delta > 0 && !up -> tr("比上次多借力 $kg", "$kg more help than last time", "$kg di aiuto in più dell'ultima volta")
                up -> tr("比上次重 $kg", "$kg more than last time", "$kg in più dell'ultima volta")
                else -> tr("比上次轻 $kg", "$kg less than last time", "$kg in meno dell'ultima volta")
            }
        }
        TrendBy.REPS -> {
            val n = d.roundToInt()
            if (up) tr("比上次多 $n 次", "$n more reps than last time", "${pluralIt(n, "ripetizione", "ripetizioni")} in più dell'ultima volta") else tr("比上次少 $n 次", "$n fewer reps than last time", "${pluralIt(n, "ripetizione", "ripetizioni")} in meno dell'ultima volta")
        }
        TrendBy.E1RM -> if (up) tr("预估 1RM 比上次高", "Better estimated 1RM than last time", "1RM stimato migliore dell'ultima volta") else tr("预估 1RM 比上次低", "Lower estimated 1RM than last time", "1RM stimato più basso dell'ultima volta")
        TrendBy.SECONDS -> {
            val s = d.roundToInt()
            if (up) tr("比上次多坚持 $s 秒", "${s}s longer than last time", "${s}s in più dell'ultima volta") else tr("比上次少坚持 $s 秒", "${s}s shorter than last time", "${s}s in meno dell'ultima volta")
        }
    }
}

/** A lift's done sets in short, by weight: 「45 kg × 8 · 8 · 7」, 「40 kg × 10 · 45 kg × 8」; null for none. */
fun liftText(sets: List<ExerciseSet>): String? {
    val done = sets.filter { it.done() && (it.repsCompleted ?: 0) > 0 }.sortedBy { it.setNumber }
    if (done.isEmpty()) return null
    val runs = mutableListOf<Pair<Double, MutableList<Int>>>()
    for (s in done) {
        val w = s.weightKg ?: 0.0
        val reps = s.repsCompleted ?: 0
        if (runs.isNotEmpty() && abs(runs.last().first - w) < EPS) runs.last().second += reps else runs += w to mutableListOf(reps)
    }
    return runs.joinToString(" · ") { (w, reps) ->
        val r = reps.joinToString(" · ")
        if (w > 0) "${formatKg(w)} kg × $r" else tr("自重 × $r", "Body × $r", "Corpo × $r")
    }
}

/** A lift today against last time: by the heaviest set first, then by all the reps; null with nothing to compare. */
fun liftTrend(today: List<ExerciseSet>, last: List<ExerciseSet>): TrendDir? {
    val a = today.filter { it.done() && (it.repsCompleted ?: 0) > 0 }
    val b = last.filter { it.done() && (it.repsCompleted ?: 0) > 0 }
    if (a.isEmpty() || b.isEmpty()) return null
    val dw = a.maxOf { it.weightKg ?: 0.0 } - b.maxOf { it.weightKg ?: 0.0 }
    if (abs(dw) > EPS) return dirOf(dw)
    return dirOf((a.sumOf { it.repsCompleted ?: 0 } - b.sumOf { it.repsCompleted ?: 0 }).toDouble())
}
