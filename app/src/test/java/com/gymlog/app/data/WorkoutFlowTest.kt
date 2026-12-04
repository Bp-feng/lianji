package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutFlowTest {

    /** An exercise with [done] sets done of [of]. */
    private fun exercise(id: Long, done: Int, of: Int): Pair<Exercise, List<ExerciseSet>> =
        Exercise(id = id, name = "e$id", type = ExerciseType.WEIGHT) to (1..of).map {
            ExerciseSet(
                id = id * 100 + it, sessionId = 1, exerciseId = id, setNumber = it,
                status = if (it <= done) SetStatus.EASY else SetStatus.PENDING
            )
        }

    private fun next(flow: WorkoutFlow): String? = flow.next()?.let { "${it.exercise.name} ${it.number}/${it.of}" }

    @Test
    fun `the first set of the first exercise comes first`() {
        assertEquals("e1 1/4", next(WorkoutFlow(listOf(exercise(1, 0, 4), exercise(2, 0, 3)))))
    }

    @Test
    fun `an exercise is done to its end, then the one after it`() {
        assertEquals("e1 3/4", next(WorkoutFlow(listOf(exercise(1, 2, 4), exercise(2, 0, 3)), lastDone = 1)))
        assertEquals("e2 1/3", next(WorkoutFlow(listOf(exercise(1, 4, 4), exercise(2, 0, 3)), lastDone = 1)))
    }

    @Test
    fun `begun out of order, it goes on from there and comes back to what was left out`() {
        val third = listOf(exercise(1, 0, 4), exercise(2, 0, 3), exercise(3, 1, 3))
        assertEquals("e3 2/3", next(WorkoutFlow(third, lastDone = 3)))
        val after = listOf(exercise(1, 0, 4), exercise(2, 0, 3), exercise(3, 3, 3))
        assertEquals("e1 1/4", next(WorkoutFlow(after, lastDone = 3)))
        assertNull(next(WorkoutFlow(listOf(exercise(1, 4, 4)), lastDone = 1)))
    }

    @Test
    fun `a superset takes turns, and rests after the round`() {
        val groups = mapOf(1L to 1, 2L to 1, 3L to 1)
        val mid = WorkoutFlow(listOf(exercise(1, 1, 3), exercise(2, 1, 3), exercise(3, 0, 3), exercise(4, 0, 2)), groups, lastDone = 2)
        assertEquals("e3 1/3", next(mid))
        assertFalse("the round isn't over", mid.restsAfter(2))
        val round = WorkoutFlow(listOf(exercise(1, 1, 3), exercise(2, 1, 3), exercise(3, 1, 3), exercise(4, 0, 2)), groups, lastDone = 3)
        assertEquals("e1 2/3", next(round))
        assertTrue(round.restsAfter(3))
        val over = WorkoutFlow(listOf(exercise(1, 3, 3), exercise(2, 3, 3), exercise(3, 3, 3), exercise(4, 0, 2)), groups, lastDone = 3)
        assertEquals("e4 1/2", next(over))
        assertTrue("an exercise of its own always rests", over.restsAfter(4))
    }
}
