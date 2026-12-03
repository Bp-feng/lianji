package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupersetsTest {

    private val order = listOf(1L, 2L, 3L, 4L)

    /** Does the whole group as the app guides it; "R" is a rest. */
    private fun run(sets: Map<Long, Int>): String {
        val left = sets.toMutableMap()
        val done = sets.mapValues { 0 }.toMutableMap()
        fun progress() = sets.keys.map { SupersetProgress(it, done.getValue(it), left.getValue(it)) }
        val log = StringBuilder()
        while (true) {
            val id = nextInSuperset(progress()) ?: break
            left[id] = left.getValue(id) - 1
            done[id] = done.getValue(id) + 1
            log.append(id)
            if (roundFinished(progress(), id)) log.append("R")
        }
        return log.toString()
    }

    @Test
    fun `an ab circuit goes round, resting after each round`() {
        assertEquals("123R123R123R", run(mapOf(1L to 3, 2L to 3, 3L to 3)))
        assertEquals("12R12R", run(mapOf(1L to 2, 2L to 2)))
    }

    @Test
    fun `exercises with fewer sets drop out of the later rounds`() {
        assertEquals("123R13R1R", run(mapOf(1L to 3, 2L to 1, 3L to 2)))
    }

    @Test
    fun `done out of order, the rest still waits for the round`() {
        // The second exercise first: the first one still owes its set.
        assertFalse(roundFinished(listOf(SupersetProgress(1, 0, 3), SupersetProgress(2, 1, 2)), 2))
        assertTrue(roundFinished(listOf(SupersetProgress(1, 1, 2), SupersetProgress(2, 1, 2)), 1))
    }

    @Test
    fun `joining adds the next exercise, and merges groups`() {
        val two = joinNext(order, emptyMap(), 1)
        assertEquals(listOf(listOf(1L, 2L)), supersets(order, two))
        assertEquals(listOf(listOf(1L, 2L, 3L)), supersets(order, joinNext(order, two, 2)))
        val pairs = joinNext(order, two, 3)
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), supersets(order, pairs))
        assertEquals(listOf(order), supersets(order, joinNext(order, pairs, 2)))
        assertEquals("nothing after the last", two, joinNext(order, two, 4))
    }

    @Test
    fun `splitting cuts the group after an exercise`() {
        val all = joinNext(order, joinNext(order, joinNext(order, emptyMap(), 1), 2), 3)
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), supersets(order, splitAfter(order, all, 2)))
        val three = splitAfter(order, all, 1)
        assertEquals("one left alone is no superset", listOf(listOf(2L, 3L, 4L)), supersets(order, three))
        assertFalse(isJoinedToNext(order, three, 1))
        assertTrue(isJoinedToNext(order, three, 2))
    }

    @Test
    fun `a group keeps its exercises when they move or leave`() {
        val all = joinNext(order, joinNext(order, emptyMap(), 1), 2)
        assertEquals(listOf(listOf(3L, 1L, 2L)), supersets(listOf(3L, 4L, 1L, 2L), all))
        assertEquals(listOf(listOf(1L, 2L)), supersets(listOf(1L, 2L, 4L), all))
    }

    @Test
    fun `stored and read back`() {
        val g = mapOf(1L to 1, 2L to 1, 7L to 2)
        assertEquals(g, parseRests(groupsText(g)))
    }
}
