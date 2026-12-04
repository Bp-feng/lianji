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

    private val run = Exercise(id = 1, name = "跑步", type = ExerciseType.CARDIO)
    private val climb = Exercise(
        id = 2, name = "爬坡", type = ExerciseType.CARDIO, cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1800
    )
    private val row = Exercise(id = 3, name = "高位下拉", type = ExerciseType.WEIGHT)
    private fun set(e: Exercise, status: SetStatus, sec: Int? = null) =
        ExerciseSet(sessionId = 1, exerciseId = e.id, setNumber = 1, status = status, durationSec = sec)

    @Test
    fun `cardio minutes are those of the done sets, fixed times included`() {
        assertEquals(26, cardioMinutes(listOf(run to listOf(set(run, SetStatus.EASY, 1560)))))
        assertEquals(30, cardioMinutes(listOf(climb to listOf(set(climb, SetStatus.HARD)))))
        assertEquals(0, cardioMinutes(listOf(run to listOf(set(run, SetStatus.PENDING, 1560)), row to listOf(set(row, SetStatus.EASY)))))
    }

    @Test
    fun `a run typed in afterwards lasts as long as the run`() {
        // Entered in 54 seconds, as on 2026-12-04, when the calendar said 0 minutes.
        val typed = session(start.plusSeconds(54))
        assertEquals(0, typed.durationMin)
        val fixed = typed.lastingAtLeast(26)
        assertEquals(26, fixed.durationMin)
        assertEquals("it was over when it was typed in", typed.completedAt, fixed.completedAt)
    }

    @Test
    fun `a workout longer than its cardio keeps its times`() {
        val s = session(start.plusSeconds(134 * 60L))
        assertEquals(s, s.lastingAtLeast(30))
        assertEquals(session(null), session(null).lastingAtLeast(30))
    }
}
