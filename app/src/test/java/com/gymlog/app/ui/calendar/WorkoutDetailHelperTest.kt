package com.gymlog.app.ui.calendar

import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutDetailHelperTest {

    private fun makeSet(
        exerciseId: Long,
        setNumber: Int,
        weight: Double? = null,
        reps: Int? = null,
        distance: Int? = null,
        duration: Int? = null,
        status: SetStatus = SetStatus.EASY
    ) = ExerciseSet(
        id = 0L,
        sessionId = 1L,
        exerciseId = exerciseId,
        setNumber = setNumber,
        weightKg = weight,
        repsCompleted = reps,
        distanceM = distance,
        durationSec = duration,
        status = status
    )

    @Test
    fun `groupSetsByExercise groups sets by exerciseId preserving order`() {
        val sets = listOf(
            makeSet(exerciseId = 1L, setNumber = 1, weight = 60.0, reps = 8),
            makeSet(exerciseId = 1L, setNumber = 2, weight = 60.0, reps = 8),
            makeSet(exerciseId = 2L, setNumber = 1, distance = 2000, duration = 480)
        )

        val grouped = groupSetsByExercise(sets)

        assertEquals(2, grouped.size)
        assertEquals(1L, grouped[0].first)
        assertEquals(2, grouped[0].second.size)
        assertEquals(2L, grouped[1].first)
        assertEquals(1, grouped[1].second.size)
    }

    @Test
    fun `groupSetsByExercise returns empty list for no sets`() {
        val grouped = groupSetsByExercise(emptyList())
        assertEquals(0, grouped.size)
    }

    @Test
    fun `groupSetsByExercise preserves set order within exercise`() {
        val sets = listOf(
            makeSet(exerciseId = 1L, setNumber = 1, weight = 50.0, reps = 8),
            makeSet(exerciseId = 1L, setNumber = 2, weight = 55.0, reps = 6),
            makeSet(exerciseId = 1L, setNumber = 3, weight = 60.0, reps = 5)
        )

        val grouped = groupSetsByExercise(sets)

        assertEquals(1, grouped.size)
        assertEquals(3, grouped[0].second.size)
        assertEquals(50.0, grouped[0].second[0].weightKg!!, 0.01)
        assertEquals(55.0, grouped[0].second[1].weightKg!!, 0.01)
        assertEquals(60.0, grouped[0].second[2].weightKg!!, 0.01)
    }

    @Test
    fun `formatDuration returns dash for null`() {
        assertEquals("-", formatDuration(null))
    }

    @Test
    fun `formatDuration formats minutes and seconds`() {
        assertEquals("8:00", formatDuration(480))
    }

    @Test
    fun `formatDuration formats seconds only`() {
        assertEquals("0:45", formatDuration(45))
    }

    @Test
    fun `formatDuration formats mixed minutes and seconds`() {
        assertEquals("7:30", formatDuration(450))
    }

    @Test
    fun `groupSetsByExercise preserves exercise appearance order`() {
        val sets = listOf(
            makeSet(exerciseId = 3L, setNumber = 1, weight = 100.0, reps = 5),
            makeSet(exerciseId = 1L, setNumber = 1, weight = 60.0, reps = 8),
            makeSet(exerciseId = 3L, setNumber = 2, weight = 100.0, reps = 5)
        )

        val grouped = groupSetsByExercise(sets)

        assertEquals(2, grouped.size)
        assertEquals(3L, grouped[0].first)
        assertEquals(2, grouped[0].second.size)
        assertEquals(1L, grouped[1].first)
        assertEquals(1, grouped[1].second.size)
    }

    @Test
    fun `moving a workout to another day keeps its clock times and duration`() {
        val rome = ZoneId.of("Europe/Rome")
        val s = WorkoutSession(
            id = 7, workoutId = null, date = LocalDate.parse("2026-11-26"), status = SessionStatus.COMPLETED,
            startedAt = Instant.parse("2026-11-26T22:40:00Z"), // 23:40 in Rome
            completedAt = Instant.parse("2026-11-27T00:05:00Z")
        )
        val m = movedToDate(s, LocalDate.parse("2026-11-27"), rome)
        assertEquals(LocalDate.parse("2026-11-27"), m.date)
        assertEquals(Instant.parse("2026-11-27T22:40:00Z"), m.startedAt)
        assertEquals(Instant.parse("2026-11-28T00:05:00Z"), m.completedAt)
        assertEquals(s, movedToDate(s, s.date, rome))

        // Across the change to summer time the clock time stays (09:00 before and after).
        val winter = s.copy(date = LocalDate.parse("2026-03-28"), startedAt = Instant.parse("2026-03-28T08:00:00Z"), completedAt = null)
        val summer = movedToDate(winter, LocalDate.parse("2026-03-30"), rome)
        assertEquals(Instant.parse("2026-03-30T07:00:00Z"), summer.startedAt)
        assertEquals(null, summer.completedAt)
    }
}
