package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RestTimeTest {

    private fun we(exerciseId: Long, rest: Int?, order: Int = 0) =
        WorkoutExercise(workoutId = 1, exerciseId = exerciseId, targetSets = 3, sortOrder = order, restSeconds = rest)

    @Test
    fun `rest comes from the exercise, else the default`() {
        val rest = restTimesFor(listOf(we(1, 180), we(2, null), we(3, 0)))
        data class Case(val name: String, val exerciseId: Long, val expected: Int)
        val cases = listOf(
            Case("own rest time", 1, 180),
            Case("no rest time in the workout", 2, 90),
            Case("zero is treated as unset", 3, 90),
            Case("exercise not in the workout (freestyle or added later)", 42, 90),
        )
        for (c in cases) assertEquals(c.name, c.expected, restSecondsFor(c.exerciseId, rest, defaultSeconds = 90))
    }

    @Test
    fun `an exercise listed twice uses its first rest time`() {
        val rest = restTimesFor(listOf(we(1, 120, 0), we(2, 60, 1), we(1, 45, 2)))
        assertEquals(120, restSecondsFor(1, rest, 90))
    }

    @Test
    fun `rest field parsing`() {
        data class Case(val text: String, val expected: Int?)
        val cases = listOf(
            Case("", null), Case("  ", null), Case("0", null), Case("-5", null), Case("abc", null),
            Case("90", 90), Case(" 180 ", 180), Case("99999", MAX_EXERCISE_REST_SECONDS),
        )
        for (c in cases) assertEquals("'${c.text}'", c.expected, parseExerciseRest(c.text))
    }

    @Test
    fun `default rest is kept within range`() {
        data class Case(val input: Int, val expected: Int)
        val cases = listOf(Case(0, MIN_REST_SECONDS), Case(90, 90), Case(100000, MAX_REST_SECONDS))
        for (c in cases) assertEquals("${c.input}", c.expected, clampRestSeconds(c.input))
    }
}
