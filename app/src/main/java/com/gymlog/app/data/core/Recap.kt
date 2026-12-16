package com.gymlog.app.data.core

import java.time.LocalDate

/*
 * 「上周小结」 and 「上月小结」: a card on the first day of a week about the week before, and on the
 * 1st about the month before (a 1st that is a Monday shows the month), after openGym's recap.js and
 * recap-period.ts (AGPL-3.0; see NOTICE.md). A stretch with no workout gets no card.
 */

enum class RecapKind { WEEK, MONTH }

/** [key] is what the card's × remembers: 「m:2026-11」, 「w:2026-12-07」. */
data class RecapPeriod(val kind: RecapKind, val from: LocalDate, val to: LocalDate, val key: String) {
    /** The stretch before, as long: the week before, or the month before. */
    val previous: Pair<LocalDate, LocalDate>
        get() = if (kind == RecapKind.WEEK) from.minusWeeks(1) to to.minusWeeks(1)
        else from.minusMonths(1).let { it to it.plusMonths(1).minusDays(1) }
}

fun recapPeriod(today: LocalDate): RecapPeriod? {
    if (today.dayOfMonth == 1) {
        val to = today.minusDays(1)
        val from = to.withDayOfMonth(1)
        return RecapPeriod(RecapKind.MONTH, from, to, "m:" + from.toString().take(7))
    }
    if (today.dayOfWeek.value == 1) {
        val from = today.minusDays(7)
        return RecapPeriod(RecapKind.WEEK, from, today.minusDays(1), "w:$from")
    }
    return null
}

data class Recap(
    val period: RecapPeriod,
    val workouts: Int,
    val volumeKg: Double,
    val sets: Int,
    val minutes: Int,
    /** Exercises whose best estimated 1RM went past everything before the stretch. */
    val records: Int,
    /** The muscle group with the most sets, and how many. */
    val topGroup: Pair<String, Int>?,
    val workoutsBefore: Int,
)

fun CoreSource.recapOf(p: RecapPeriod): Recap {
    val inside = workouts.filter { it.date >= p.from && it.date <= p.to }
    val (pf, pt) = p.previous
    val groups = LinkedHashMap<String, Int>()
    inside.forEach { w -> w.exercises.forEach { e -> groups[names.group(e)] = (groups[names.group(e)] ?: 0) + validSets(e).size } }
    fun best(list: List<CoreWorkout>): Map<String, Double> {
        val m = HashMap<String, Double>()
        list.forEach { w -> w.exercises.forEach { e -> validSets(e).forEach { s -> val v = e1rm(s.w, s.r); if (v > (m[e.name] ?: 0.0)) m[e.name] = v } } }
        return m
    }
    val before = best(workouts.filter { it.date < p.from })
    val records = best(inside).count { (name, v) -> before[name]?.let { v > it + 1e-9 } == true }
    return Recap(
        period = p,
        workouts = inside.size,
        volumeKg = inside.sumOf { wVol(it) },
        sets = inside.sumOf { w -> w.exercises.sumOf { validSets(it).size } },
        minutes = inside.sumOf { (it.duration ?: 0.0).coerceAtLeast(0.0) }.toInt(),
        records = records,
        topGroup = groups.filterValues { it > 0 }.maxByOrNull { it.value }?.toPair(),
        workoutsBefore = workouts.count { it.date >= pf && it.date <= pt },
    )
}

/** The recap the 日历 shows today: null when none is due, it was put away, or the stretch had no workout. */
fun CoreSource.recapDue(seenKey: String?): Recap? {
    val p = recapPeriod(today) ?: return null
    if (p.key == seenKey) return null
    return recapOf(p).takeIf { it.workouts > 0 }
}
