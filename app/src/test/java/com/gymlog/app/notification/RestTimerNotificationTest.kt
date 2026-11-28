package com.gymlog.app.notification

import com.gymlog.app.service.secondsLeft
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
