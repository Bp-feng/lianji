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
    fun `stored ids and rest times read back, junk skipped`() {
        assertEquals(listOf(3L, 1L, 2L), parseIds("3,1,2"))
        assertEquals(listOf(3L, 2L), parseIds("3,x,2,"))
        assertEquals(mapOf(5L to 120, 7L to 45), parseRests("5:120,7:45"))
        assertEquals(mapOf(5L to 120), parseRests("5:120,7:0,8,x:30,9:y,"))
        assertEquals(emptyMap<Long, Int>(), parseRests(""))
    }
}
