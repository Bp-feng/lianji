package com.gymlog.app.data.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// Cases after openGym's streak.test.js, week-left.test.js and recap.test.js (AGPL-3.0).
class StreakRecapTest {
    // A Wednesday.
    private val today = LocalDate.of(2026, 12, 16)
    private fun weeksAgo(n: Long) = mondayOf(today).minusWeeks(n).plusDays(2)

    @Test
    fun `weeks in a row, this week open until trained`() {
        val s = streakOf(listOf(weeksAgo(3), weeksAgo(2), weeksAgo(1)), today)
        assertEquals(3, s.current)
        assertEquals(false, s.thisWeekDone)
        assertEquals(4, streakOf(listOf(weeksAgo(3), weeksAgo(2), weeksAgo(1), today), today).current)
        assertEquals(0, streakOf(emptyList(), today).current)
    }

    @Test
    fun `a missed week breaks the run without a skip, every 4th trained week banks one`() {
        val broken = streakOf(listOf(weeksAgo(4), weeksAgo(3), weeksAgo(1)), today)
        assertEquals(1, broken.current)
        assertEquals(2, broken.best)
        // Four trained weeks bank a skip, which covers the week missed after them.
        val covered = streakOf(listOf(weeksAgo(6), weeksAgo(5), weeksAgo(4), weeksAgo(3), weeksAgo(1)), today)
        assertEquals(5, covered.current)
        assertEquals(0, covered.skips)
        assertEquals(listOf(mondayOf(today).minusWeeks(2)), covered.skipped)
    }

    @Test
    fun `the recap is due on a Monday for the week, on the 1st for the month`() {
        val mon = LocalDate.of(2026, 12, 14)
        val p = recapPeriod(mon)!!
        assertEquals(RecapKind.WEEK, p.kind)
        assertEquals(LocalDate.of(2026, 12, 7), p.from)
        assertEquals(LocalDate.of(2026, 12, 13), p.to)
        assertEquals("w:2026-12-07", p.key)
        val first = recapPeriod(LocalDate.of(2027, 2, 1))!!
        assertEquals(RecapKind.MONTH, first.kind)
        assertEquals(LocalDate.of(2027, 1, 1), first.from)
        assertEquals(LocalDate.of(2027, 1, 31), first.to)
        assertNull(recapPeriod(today))
    }

    @Test
    fun `the recap's numbers`() {
        val mon = LocalDate.of(2026, 12, 14)
        fun w(d: LocalDate, kg: Double, reps: Double, min: Double) =
            CoreWorkout(d, exercises = listOf(CoreExercise("杠铃卧推", "胸部", listOf(CoreSet(kg, reps), CoreSet(kg, reps)))), duration = min)
        val src = CoreSource(
            workouts = listOf(w(LocalDate.of(2026, 12, 1), 60.0, 8.0, 50.0), w(LocalDate.of(2026, 12, 8), 62.5, 8.0, 55.0), w(LocalDate.of(2026, 12, 10), 60.0, 8.0, 45.0)),
            body = emptyList(), meals = emptyList(), profile = CoreProfile(), today = mon,
        )
        val r = src.recapDue(null)!!
        assertEquals(2, r.workouts)
        assertEquals(4, r.sets)
        assertEquals(100.0, r.minutes.toDouble(), 0.0)
        assertEquals(62.5 * 16 + 60.0 * 16, r.volumeKg, 1e-9)
        assertEquals(1, r.records)
        assertEquals(1, r.workoutsBefore)
        assertNull(src.recapDue("w:2026-12-07"))
        assertTrue(src.weekLeft().let { it.done == 0 && it.of == 3 && it.left == 3 })
    }
}
