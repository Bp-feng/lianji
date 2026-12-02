package com.gymlog.app.notification

import com.gymlog.app.service.TICK_MARGIN_MS
import com.gymlog.app.service.msToNextTick
import com.gymlog.app.service.secondsLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RestTimerNotificationTest {

    @Test
    fun `seconds left come from the end time, rounded up until the very end`() {
        val now = 1_000_000L
        assertEquals(90, secondsLeft(now + 90_000, now))
        assertEquals(60, secondsLeft(now + 59_500, now))
        assertEquals(1, secondsLeft(now + 200, now))
        assertEquals(0, secondsLeft(now, now))
        assertEquals(0, secondsLeft(now - 5_000, now))
        assertEquals(605, secondsLeft(now + 605_000, now))
    }

    @Test
    fun `the next tick comes just after the time left drops a second`() {
        val end = 1_090_000L
        assertEquals(1000 + TICK_MARGIN_MS, msToNextTick(end, end - 90_000))
        assertEquals(300 + TICK_MARGIN_MS, msToNextTick(end, end - 89_300))
        assertEquals(1 + TICK_MARGIN_MS, msToNextTick(end, end - 89_001))
        assertEquals(0L, msToNextTick(end, end))
        // Right after it, the number shown is one less.
        val now = end - 89_300
        assertEquals(secondsLeft(end, now) - 1, secondsLeft(end, now + msToNextTick(end, now)))
    }

    @Test
    fun `ticks that come late still count down one second at a time`() {
        // Each tick delivered up to 300 ms late (a busy screen, a pause): no number is skipped or shown twice.
        val random = Random(7)
        repeat(200) {
            val start = 5_000_000L + random.nextLong(1000)
            val end = start + 120_000
            var now = start + random.nextLong(50)
            val shown = mutableListOf(secondsLeft(end, now))
            while (true) {
                now += msToNextTick(end, now) + random.nextLong(300)
                if (now >= end) break
                shown += secondsLeft(end, now)
            }
            shown.zipWithNext().forEach { (a, b) -> assertTrue("$a then $b", a - b == 1) }
            assertEquals(1, shown.last())
        }
    }
}
