package com.gymlog.app.data.records

import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

// Cases after openGym's set-trend.test.js and finish-compare.test.js (AGPL-3.0).
class SetTrendTest {
    private val before = Locale.getDefault()

    @Before
    fun chinese() = Locale.setDefault(Locale.SIMPLIFIED_CHINESE)

    @After
    fun back() = Locale.setDefault(before)

    private fun set(w: Double, r: Int, n: Int = 1, status: SetStatus = SetStatus.EASY, sec: Int? = null) =
        ExerciseSet(sessionId = 1, exerciseId = 1, setNumber = n, weightKg = w, repsCompleted = r, status = status, durationSec = sec)

    @Test
    fun `weight first, then reps`() {
        assertEquals(SetTrend(TrendDir.UP, TrendBy.WEIGHT, 2.5), setTrend(set(62.5, 8), set(60.0, 8)))
        assertEquals(SetTrend(TrendDir.DOWN, TrendBy.REPS, -1.0), setTrend(set(60.0, 7), set(60.0, 8)))
        assertEquals(SetTrend(TrendDir.SAME, TrendBy.WEIGHT, 0.0), setTrend(set(60.0, 8), set(60.0, 8)))
        // More weight and more reps: up, by the weight.
        assertEquals(TrendDir.UP, setTrend(set(62.5, 9), set(60.0, 8))!!.dir)
    }

    @Test
    fun `heavier for fewer reps goes by the estimated 1RM`() {
        val t = setTrend(set(70.0, 6), set(60.0, 8))!!
        assertEquals(TrendBy.E1RM, t.by)
        assertEquals(TrendDir.UP, t.dir)
        assertEquals(TrendDir.DOWN, setTrend(set(62.5, 3), set(60.0, 8))!!.dir)
    }

    @Test
    fun `on an assisted machine less help is better`() {
        val t = setTrend(set(20.0, 8), set(25.0, 8), assisted = true)!!
        assertEquals(TrendDir.UP, t.dir)
        assertEquals("比上次少借力 5 kg", trendLabel(t))
        // Less help for fewer reps: the help decides, there is no max to estimate.
        assertEquals(SetTrend(TrendDir.UP, TrendBy.WEIGHT, -5.0), setTrend(set(20.0, 6), set(25.0, 8), assisted = true))
    }

    @Test
    fun `holds go by their seconds`() {
        assertEquals(SetTrend(TrendDir.UP, TrendBy.SECONDS, 5.0), setTrend(set(0.0, 0, sec = 50), set(0.0, 0, sec = 45), timed = true))
        assertNull(setTrend(set(0.0, 0, sec = 50), set(0.0, 0), timed = true))
    }

    @Test
    fun `set N against the N-th set done last time, nothing for sets not done or with no counterpart`() {
        val last = listOf(set(60.0, 8, 1), set(60.0, 8, 2, SetStatus.PENDING), set(60.0, 6, 3))
        val today = listOf(set(60.0, 8, 1), set(60.0, 8, 2), set(60.0, 8, 3), set(60.0, 8, 4, SetStatus.PENDING))
        val t = setTrends(today, last)
        assertEquals(TrendDir.SAME, t[0]!!.dir)
        // Last time's second done set was its third, 6 reps.
        assertEquals(TrendDir.UP, t[1]!!.dir)
        assertNull(t[2])
        assertNull(t[3])
    }

    @Test
    fun `the labels`() {
        assertEquals("比上次重 2.5 kg", trendLabel(SetTrend(TrendDir.UP, TrendBy.WEIGHT, 2.5)))
        assertEquals("比上次少 1 次", trendLabel(SetTrend(TrendDir.DOWN, TrendBy.REPS, -1.0)))
        assertEquals("和上次一样", trendLabel(SetTrend(TrendDir.SAME, TrendBy.WEIGHT, 0.0)))
        assertEquals("↑", trendGlyph(SetTrend(TrendDir.UP, TrendBy.E1RM, 1.0)))
    }

    @Test
    fun `a lift in short, by weight`() {
        assertEquals("45 kg × 8 · 8 · 7", liftText(listOf(set(45.0, 8, 1), set(45.0, 8, 2), set(45.0, 7, 3))))
        assertEquals("40 kg × 10 · 45 kg × 8", liftText(listOf(set(40.0, 10, 1), set(45.0, 8, 2), set(50.0, 8, 3, SetStatus.PENDING))))
        assertEquals("自重 × 12", liftText(listOf(set(0.0, 12))))
        assertNull(liftText(listOf(set(40.0, 10, status = SetStatus.PENDING))))
    }

    @Test
    fun `a lift against last time, heaviest set first, then all the reps`() {
        assertEquals(TrendDir.UP, liftTrend(listOf(set(45.0, 5)), listOf(set(42.5, 8), set(42.5, 8))))
        assertEquals(TrendDir.DOWN, liftTrend(listOf(set(45.0, 8), set(45.0, 6)), listOf(set(45.0, 8), set(45.0, 8))))
        assertEquals(TrendDir.SAME, liftTrend(listOf(set(45.0, 8)), listOf(set(45.0, 8))))
        assertNull(liftTrend(listOf(set(45.0, 8)), emptyList()))
    }
}
