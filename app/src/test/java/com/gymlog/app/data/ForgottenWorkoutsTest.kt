package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// After openGym's forgotten-workout.test.js (AGPL-3.0).
class ForgottenWorkoutsTest {
    private val start = 1_000_000_000L
    private val min = 60_000L

    @Test
    fun `asks the chosen minutes after the last sign of the workout, or never`() {
        assertEquals(start + 60 * min, forgottenAskAt(start, 60))
        assertNull(forgottenAskAt(start, 0))
    }

    @Test
    fun `disabled notifications or a failed post do not start a grace period`() {
        var sent = 0
        assertFalse(postIfAllowed({ false }) { sent++ })
        assertFalse(postIfAllowed({ throw SecurityException() }) { sent++ })
        assertFalse(postIfAllowed({ true }) { throw SecurityException() })
        assertFalse(postIfAllowed({ true }) { throw IllegalStateException() })
        assertEquals(0, sent)
        assertTrue(postIfAllowed({ true }) { sent++ })
        assertEquals(1, sent)
    }

    private val asked = start + 60 * min
    private val deadline = asked + FORGOTTEN_GRACE_MINUTES * min

    private fun autoFinish(
        visible: Long? = asked, now: Long = deadline, last: Long = start, minutes: Int = 60,
        running: Boolean = false, done: Boolean = true,
    ) = canAutoFinish(asked, visible, now, last, minutes, running, done)

    @Test
    fun `only the same still visible reminder can end a workout after the full grace period`() {
        assertFalse(autoFinish(visible = null))
        assertFalse(autoFinish(visible = asked - min))
        assertFalse(autoFinish(visible = asked + min))
        assertFalse(autoFinish(now = deadline - 1))
        assertTrue(autoFinish())
        assertTrue(autoFinish(now = deadline + min))
    }

    @Test
    fun `activity a timer no completed set or changed settings prevent automatic completion`() {
        assertFalse(autoFinish(last = asked + min))
        assertFalse(autoFinish(running = true))
        assertFalse(autoFinish(done = false))
        assertFalse(autoFinish(minutes = 0))
        assertFalse(autoFinish(minutes = 90))
    }

    @Test
    fun `ends at the last set and its rest, not at now`() {
        val lastSet = start + 52 * min
        assertEquals(lastSet + 90_000L, forgottenEnd(start, lastSet, 90, start + 300 * min))
    }

    @Test
    fun `without a set it ends at the start, and never after now`() {
        assertEquals(start + 90_000L, forgottenEnd(start, null, 90, start + 300 * min))
        val lastSet = start + 10 * min
        assertEquals(lastSet + 30_000L, forgottenEnd(start, lastSet, 90, lastSet + 30_000L))
    }
}
