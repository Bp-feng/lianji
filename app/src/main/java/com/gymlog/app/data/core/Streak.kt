package com.gymlog.app.data.core

import java.time.LocalDate

/*
 * The week streak and what is left of this week, after openGym's streak.ts / api/coach/core/streak.js
 * and week-left.js (AGPL-3.0; see NOTICE.md), in Monday-to-Sunday weeks as the 总览 counts them.
 *
 * A week with a workout adds one to the streak, and every 4th of them in the run banks a "skip"
 * (at most 2). A week gone by without one uses a skip if there is one: the streak carries on and
 * the week adds nothing. Without one the streak and the skips start over. This week, still without
 * a workout, is open: it neither counts nor breaks anything yet. Nothing is stored: it is read off
 * the workouts every time, so the phone, the web and a restored backup agree.
 */

const val SKIP_EVERY = 4
const val SKIP_MAX = 2

data class StreakInfo(
    /** Weeks in the running streak, this week counted once trained. */
    val current: Int,
    val best: Int,
    /** Skips banked now. */
    val skips: Int,
    val thisWeekDone: Boolean,
    /** Mondays of the weeks a skip covered in the running streak. */
    val skipped: List<LocalDate>,
)

fun streakOf(days: Collection<LocalDate>, today: LocalDate): StreakInfo {
    val thisWeek = mondayOf(today)
    val weeks = days.filter { it <= today }.map(::mondayOf).toSortedSet()
    if (weeks.isEmpty()) return StreakInfo(0, 0, 0, false, emptyList())
    var run = 0
    var bank = 0
    var trainedInRun = 0
    var best = 0
    val skipped = mutableListOf<LocalDate>()
    var wk = weeks.first()
    while (wk <= thisWeek) {
        when {
            wk in weeks -> {
                run++
                trainedInRun++
                if (trainedInRun % SKIP_EVERY == 0 && bank < SKIP_MAX) bank++
                best = maxOf(best, run)
            }
            wk == thisWeek -> Unit
            bank > 0 -> {
                bank--
                skipped += wk
            }
            else -> {
                run = 0
                bank = 0
                trainedInRun = 0
                skipped.clear()
            }
        }
        wk = wk.plusWeeks(1)
    }
    return StreakInfo(run, best, bank, thisWeek in weeks, skipped.toList())
}

/** This week's workouts against the target (the profile's days a week, else 3, as the 总览 has it). */
data class WeekLeft(val done: Int, val of: Int) {
    val left: Int get() = maxOf(0, of - done)
}

fun CoreSource.weekLeft(): WeekLeft {
    val mon = mondayOf(today)
    val done = workouts.count { it.date >= mon && it.date <= today }
    return WeekLeft(done, profile.days?.takeIf { it != 0.0 }?.toInt() ?: 3)
}

fun CoreSource.streak(): StreakInfo = streakOf(workouts.map { it.date }, today)
