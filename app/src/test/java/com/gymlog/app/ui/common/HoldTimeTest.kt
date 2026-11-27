package com.gymlog.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class HoldTimeTest {

    @Test
    fun `stepping moves by the step and stays in range`() {
        assertEquals(35, stepHold(30, HOLD_STEP_SECONDS))
        assertEquals(25, stepHold(30, -HOLD_STEP_SECONDS))
        assertEquals(MIN_HOLD_SECONDS, stepHold(5, -HOLD_STEP_SECONDS))
        assertEquals(MAX_HOLD_SECONDS, stepHold(MAX_HOLD_SECONDS, HOLD_STEP_SECONDS))
    }

    @Test
    fun `seconds left round up until the time is really over`() {
        assertEquals(30, holdSecondsLeft(30, 0))
        assertEquals(30, holdSecondsLeft(30, 1))
        assertEquals(29, holdSecondsLeft(30, 1000))
        assertEquals(1, holdSecondsLeft(30, 29_999))
        assertEquals(0, holdSecondsLeft(30, 30_000))
        assertEquals(0, holdSecondsLeft(30, 45_000))
    }

    @Test
    fun `held seconds are whole and capped at the target`() {
        assertEquals(0, heldSeconds(30, 900))
        assertEquals(12, heldSeconds(30, 12_700))
        assertEquals(30, heldSeconds(30, 30_000))
        assertEquals(30, heldSeconds(30, 31_500))
    }
}
