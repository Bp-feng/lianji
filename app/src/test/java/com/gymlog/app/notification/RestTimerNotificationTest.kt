package com.gymlog.app.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class RestTimerNotificationTest {

    @Test
    fun `time left reads m ss, rounded up until the very end`() {
        val now = 1_000_000L
        assertEquals("1:30", RestTimerNotification.timeLeft(now + 90_000, now))
        assertEquals("1:00", RestTimerNotification.timeLeft(now + 59_500, now))
        assertEquals("0:01", RestTimerNotification.timeLeft(now + 200, now))
        assertEquals("0:00", RestTimerNotification.timeLeft(now, now))
        assertEquals("0:00", RestTimerNotification.timeLeft(now - 5_000, now))
        assertEquals("10:05", RestTimerNotification.timeLeft(now + 605_000, now))
    }
}
