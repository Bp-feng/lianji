package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionExtrasTest {

    @Test
    fun `a saved order rearranges the workout's exercises`() {
        val natural = listOf(10L, 20L, 30L)
        assertEquals(natural, orderedExerciseIds(natural, null))
        assertEquals(listOf(30L, 10L, 20L), orderedExerciseIds(natural, listOf(30L, 10L, 20L)))
        // Added since (not in the saved order): after the known ones, in their own order.
        assertEquals(listOf(30L, 10L, 20L, 40L), orderedExerciseIds(natural + 40L, listOf(30L, 10L, 20L)))
        // Swapped or removed since: ignored.
        assertEquals(listOf(20L, 10L, 30L), orderedExerciseIds(natural, listOf(99L, 20L, 10L, 20L)))
    }

    @Test
    fun `a web workout lists its exercises in the order logged`() {
        fun s(id: Long, ex: Long, n: Int, at: Long?) =
            com.gymlog.app.data.lianji.TimedSet(ExerciseSet(id = id, sessionId = 1, exerciseId = ex, setNumber = n, status = SetStatus.EASY), at)
        // Local ids say 30, 10, 20; the times say 10, 20, 30.
        assertEquals(listOf(10L, 20L, 30L), loggedOrder(listOf(s(1, 30, 1, 300), s(2, 10, 1, 100), s(3, 10, 2, 101), s(4, 20, 1, 200))))
        // Same time: by set number, then as listed (the web's sort is stable too).
        assertEquals(listOf(20L, 10L), loggedOrder(listOf(s(1, 10, 2, 5), s(2, 20, 1, 5), s(3, 10, 1, 6))))
    }

    @Test
    fun `stored ids and rest times read back, junk skipped`() {
        assertEquals(listOf(3L, 1L, 2L), parseIds("3,1,2"))
        assertEquals(listOf(3L, 2L), parseIds("3,x,2,"))
        assertEquals(mapOf(5L to 120, 7L to 45), parseRests("5:120,7:45"))
        assertEquals(mapOf(5L to 120), parseRests("5:120,7:0,8,x:30,9:y,"))
        assertEquals(emptyMap<Long, Int>(), parseRests(""))
    }
}
