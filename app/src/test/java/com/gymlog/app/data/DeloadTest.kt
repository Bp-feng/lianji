package com.gymlog.app.data

import com.gymlog.app.data.core.CoreExercise
import com.gymlog.app.data.core.CoreSet
import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.progression.DatedSet
import com.gymlog.app.data.progression.sessionsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

// Cases after openGym's deload-cycle.test.js (AGPL-3.0).
class DeloadTest {
    private val mon = LocalDate.of(2026, 12, 14)
    private val c = DeloadCycle().withEvery(4, mon.plusDays(2))

    @Test
    fun `every N weeks from the week it was set, the first N-1 weeks out`() {
        assertEquals(mon, c.from)
        assertNull(deloadWhy(c, mon))
        assertEquals(DeloadWhy.CYCLE, deloadWhy(c, mon.plusWeeks(3)))
        assertEquals(DeloadWhy.CYCLE, deloadWhy(c, mon.plusWeeks(7)))
        assertEquals(mon.plusWeeks(3), nextDeloadWeek(c, mon))
        assertEquals(0, DeloadCycle().withEvery(2, mon).every)
    }

    @Test
    fun `pushed back a week, or skipped`() {
        val wk = mon.plusWeeks(3)
        val pushed = c.pushedBack(wk)
        assertNull(deloadWhy(pushed, wk))
        assertEquals(DeloadWhy.CYCLE, deloadWhy(pushed, wk.plusWeeks(1)))
        // Pushed again: the next week.
        val twice = pushed.pushedBack(wk.plusWeeks(1))
        assertNull(deloadWhy(twice, wk.plusWeeks(1)))
        assertEquals(DeloadWhy.EXTRA, deloadWhy(twice, wk.plusWeeks(2)))
        val skipped = c.skipped(wk)
        assertNull(deloadWhy(skipped, wk))
        assertEquals(DeloadWhy.CYCLE, deloadWhy(skipped, wk.plusWeeks(4)))
    }

    @Test
    fun `sets kept in a deload week`() {
        assertEquals(2, deloadSets(3))
        assertEquals(3, deloadSets(5))
        assertEquals(1, deloadSets(1))
        assertEquals(1, deloadSets(0))
    }

    private fun w(daysAgo: Long, name: String, kg: Double) =
        CoreWorkout(mon.minusDays(daysAgo), exercises = listOf(CoreExercise(name, null, listOf(CoreSet(kg, 5.0)))))

    @Test
    fun `falling numbers suggest next week, not when one is near`() {
        val falling = listOf(w(20, "卧推", 80.0), w(20, "深蹲", 100.0), w(3, "卧推", 75.0), w(3, "深蹲", 95.0))
        assertEquals(PerfTrend.FALLING, performanceTrend(falling, mon).trend)
        assertEquals(mon.plusWeeks(1), deloadSuggestion(DeloadCycle(), falling, mon))
        assertNull(deloadSuggestion(DeloadCycle(auto = false), falling, mon))
        assertNull(deloadSuggestion(DeloadCycle().dismissedFor(mon), falling, mon))
        // One coming next week already.
        assertNull(deloadSuggestion(DeloadCycle().added(mon.plusWeeks(1)), falling, mon))
        val rising = listOf(w(20, "卧推", 80.0), w(20, "深蹲", 100.0), w(3, "卧推", 85.0), w(3, "深蹲", 105.0))
        assertEquals(PerfTrend.RISING, performanceTrend(rising, mon).trend)
        assertNull(deloadSuggestion(DeloadCycle(), rising, mon))
        assertNull(performanceTrend(listOf(w(20, "卧推", 80.0), w(3, "卧推", 70.0)), mon).trend)
    }

    private fun row(sid: Long, day: LocalDate, kg: Double) = DatedSet(
        ExerciseSet(sessionId = sid, exerciseId = 1, setNumber = 1, weightKg = kg, repsCompleted = 8, status = SetStatus.EASY),
        day, day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(),
    )

    @Test
    fun `deload workouts leave the history, but count as the last time trained`() {
        val rows = listOf(row(1, mon.minusDays(14), 70.0), row(2, mon.minusDays(7), 60.0), row(3, mon.minusDays(3), 60.0))
        val kept = sessionsOf(withoutDeloads(rows, setOf(2L, 3L)))
        assertEquals(1, kept.size)
        assertEquals(70.0, kept.single().weightKg, 0.0)
        // Dated to the latest deload workout: three days ago, not a fortnight.
        assertEquals(mon.minusDays(3), kept.single().date)
        assertEquals(rows, withoutDeloads(rows, emptySet()))
    }
}
