package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
