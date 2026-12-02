package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WorkoutSessionDurationTest {

    private val start = Instant.parse("2026-11-30T16:00:00Z")
    private fun session(end: Instant?) =
        WorkoutSession(workoutId = null, date = LocalDate.of(2026, 11, 30), status = SessionStatus.COMPLETED, startedAt = start, completedAt = end)

    @Test
    fun `length is whole minutes rounded down`() {
        assertEquals(144, session(start.plusSeconds(144 * 60L + 59)).durationMin)
        assertEquals(0, session(start.plusSeconds(30)).durationMin)
    }

    @Test
    fun `no length without an end or with an end before the start`() {
        assertNull(session(null).durationMin)
        assertNull(session(start.minusSeconds(60)).durationMin)
    }

    @Test
    fun `setting the length moves the end and keeps the start`() {
        val fixed = session(start.plusSeconds(866 * 60L)).withDuration(150)
        assertEquals(start, fixed.startedAt)
        assertEquals(150, fixed.durationMin)
        assertEquals(MAX_SESSION_MINUTES, session(null).withDuration(5000).durationMin)
    }
}
