package com.gymlog.app.data

import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.core.e1rm
import com.gymlog.app.data.core.mondayOf
import com.gymlog.app.data.core.validSets
import com.gymlog.app.data.progression.DatedSet
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Deload weeks without a programme, after openGym's deload-cycle.js (AGPL-3.0; see NOTICE.md):
 * every N weeks one lighter week, or one suggested when the numbers say so.
 *
 * A deload week trains each exercise of a plan with about 60% of its sets (at least one), the
 * weight where the plan has it, and its workouts stay out of the progression rules, so the lighter
 * week neither raises nor lowers anything. The 日历 says so in that week, with 推迟一周 and 这周不减.
 *
 * The suggestion reads the best estimated 1RM of each exercise over the last two weeks against the
 * two before: when most of those logged in both went down, it asks whether next week should be one.
 * Never when one is coming within two weeks, never within 3 weeks of the last, never twice a week.
 */

val DELOAD_EVERY_CHOICES = listOf(0, 4, 5, 6, 8)
const val DELOAD_SET_SHARE = 0.6
const val DELOAD_MIN_GAP_WEEKS = 3
private const val LIST_MAX = 24

/**
 * The setting: a deload every [every] weeks counted from the week [from] (the deloads are weeks
 * from + N−1, from + 2N−1, …); [shift]: scheduled weeks pushed back a week; [extra]: weeks made a
 * deload by a yes to the suggestion or a push; [skip]: weeks taken back out; [dismissed]: the week
 * a suggestion was waved off. Weeks are their Mondays.
 */
data class DeloadCycle(
    val every: Int = 0,
    val from: LocalDate? = null,
    val auto: Boolean = true,
    val shift: Set<LocalDate> = emptySet(),
    val extra: Set<LocalDate> = emptySet(),
    val skip: Set<LocalDate> = emptySet(),
    val dismissed: LocalDate? = null,
)

enum class DeloadWhy { CYCLE, EXTRA }

private fun weeksBetween(a: LocalDate, b: LocalDate) = ChronoUnit.WEEKS.between(a, b)

private fun Set<LocalDate>.capped() = toSortedSet().toList().takeLast(LIST_MAX).toSet()

private fun scheduled(c: DeloadCycle, wk: LocalDate): Boolean {
    val from = c.from ?: return false
    if (c.every <= 0 || wk < from) return false
    return (weeksBetween(from, wk) + 1) % c.every == 0L
}

/** Whether the week starting [wk] is a deload week, and why. */
fun deloadWhy(c: DeloadCycle, wk: LocalDate): DeloadWhy? {
    if (wk in c.skip) return null
    if (wk in c.extra) return DeloadWhy.EXTRA
    if (scheduled(c, wk) && wk !in c.shift) return DeloadWhy.CYCLE
    val prev = wk.minusWeeks(1)
    if (scheduled(c, prev) && prev in c.shift) return DeloadWhy.CYCLE
    return null
}

fun isDeloadDay(c: DeloadCycle, day: LocalDate): Boolean = deloadWhy(c, mondayOf(day)) != null

/** Every N weeks from this week on (0 turns it off); the first deload is N−1 weeks out. */
fun DeloadCycle.withEvery(n: Int, today: LocalDate): DeloadCycle {
    val every = if (n in 3..12) n else 0
    return copy(every = every, from = if (every > 0) mondayOf(today) else null, shift = emptySet())
}

/** The next deload week from this one on (this one included), within a year. */
fun nextDeloadWeek(c: DeloadCycle, today: LocalDate): LocalDate? {
    val cur = mondayOf(today)
    return (0..53).map { cur.plusWeeks(it.toLong()) }.firstOrNull { deloadWhy(c, it) != null }
}

/** The last deload week before this one, within half a year. */
fun lastDeloadWeek(c: DeloadCycle, today: LocalDate): LocalDate? {
    val cur = mondayOf(today)
    return (1..26).map { cur.minusWeeks(it.toLong()) }.firstOrNull { deloadWhy(c, it) != null }
}

/** 推迟一周: the deload week [wk] moves to the week after. */
fun DeloadCycle.pushedBack(wk: LocalDate): DeloadCycle {
    val why = deloadWhy(this, wk) ?: return this
    return when {
        wk in extra -> copy(extra = (extra - wk + wk.plusWeeks(1)).capped())
        why == DeloadWhy.CYCLE && scheduled(this, wk) -> copy(shift = (shift + wk).capped())
        // The week after a pushed one: push again by making the next week an extra.
        else -> copy(skip = (skip + wk).capped(), extra = (extra + wk.plusWeeks(1)).capped())
    }
}

/** 这周不减: [wk] trains as usual, the schedule after it stays. */
fun DeloadCycle.skipped(wk: LocalDate): DeloadCycle = copy(skip = (skip + wk).capped(), extra = extra - wk)

/** A yes to the suggestion: [wk] is a deload week. */
fun DeloadCycle.added(wk: LocalDate): DeloadCycle = copy(extra = (extra + wk).capped(), skip = skip - wk, dismissed = null)

fun DeloadCycle.dismissedFor(today: LocalDate): DeloadCycle = copy(dismissed = mondayOf(today))

/**
 * The history the progression rules read, without the workouts of deload weeks ([deloadIds]): they
 * were lighter on purpose and say nothing about what comes next. A deload week is not a break,
 * though: the last workout kept is dated to the latest deload workout after it, so the rules that
 * ease off after days away (按感觉's "隔了 N 天") don't.
 */
fun withoutDeloads(rows: List<DatedSet>, deloadIds: Set<Long>): List<DatedSet> {
    if (deloadIds.isEmpty()) return rows
    val (light, kept) = rows.partition { it.set.sessionId in deloadIds }
    val lastLight = light.maxOfOrNull { it.date } ?: return kept
    val lastKept = kept.maxWithOrNull(compareBy<DatedSet>({ it.date }, { it.startedAt }))?.set?.sessionId ?: return kept
    return kept.map { if (it.set.sessionId == lastKept && it.date < lastLight) it.copy(date = lastLight) else it }
}

/** How many sets of [sets] a deload week keeps. */
fun deloadSets(sets: Int): Int = max(1, (max(1, sets) * DELOAD_SET_SHARE).roundToInt())

enum class PerfTrend { FALLING, FLAT, RISING }

data class Performance(val trend: PerfTrend?, val down: Int, val up: Int, val compared: Int)

/**
 * The best estimated 1RM of each exercise over the last 14 days against the 14 before: falling when
 * at least 60% of those in both went down by 2% or more, rising when half went up as much. No trend
 * with fewer than 2 exercises in both. [skipDates]: days of deload workouts, left out.
 */
fun performanceTrend(workouts: List<CoreWorkout>, today: LocalDate, skipDates: Set<LocalDate> = emptySet()): Performance {
    val recent = HashMap<String, Double>()
    val before = HashMap<String, Double>()
    for (w in workouts) {
        if (w.date in skipDates) continue
        val age = ChronoUnit.DAYS.between(w.date, today)
        if (age < 0 || age >= 28) continue
        val into = if (age < 14) recent else before
        for (e in w.exercises) {
            val v = validSets(e).maxOfOrNull { e1rm(it.w, it.r) } ?: 0.0
            if (v > (into[e.name] ?: 0.0)) into[e.name] = v
        }
    }
    var down = 0
    var up = 0
    var compared = 0
    for ((name, now) in recent) {
        val then = before[name]?.takeIf { it > 0 } ?: continue
        if (now <= 0) continue
        compared++
        val d = (now - then) / then
        if (d <= -0.02) down++ else if (d >= 0.02) up++
    }
    if (compared < 2) return Performance(null, down, up, compared)
    val trend = when {
        down.toDouble() / compared >= 0.6 -> PerfTrend.FALLING
        up.toDouble() / compared >= 0.5 -> PerfTrend.RISING
        else -> PerfTrend.FLAT
    }
    return Performance(trend, down, up, compared)
}

/** The week to suggest as a deload (next week), or null. */
fun deloadSuggestion(c: DeloadCycle, workouts: List<CoreWorkout>, today: LocalDate, skipDates: Set<LocalDate> = emptySet()): LocalDate? {
    if (!c.auto) return null
    val cur = mondayOf(today)
    if (c.dismissed == cur) return null
    if (deloadWhy(c, cur) != null) return null
    nextDeloadWeek(c, today)?.let { if (weeksBetween(cur, it) <= 1) return null }
    lastDeloadWeek(c, today)?.let { if (weeksBetween(it, cur) < DELOAD_MIN_GAP_WEEKS) return null }
    return if (performanceTrend(workouts, today, skipDates).trend == PerfTrend.FALLING) cur.plusWeeks(1) else null
}
