package com.gymlog.app.data.muscles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

// Cases after openGym's recovery.test.js and recovery-view.test.js (AGPL-3.0).
class RecoveryTest {
    private val h = 3_600_000L
    private val t0 = 1_800_000_000_000L

    @Test
    fun `library muscles land on the map, supporting ones at 0_4`() {
        val w = muscleWeights(listOf("胸大肌", "肱三头肌"), listOf("三角肌", "不认识的"))
        assertEquals(mapOf("chest" to 1.0, "triceps" to 1.0, "deltoids" to 0.4), w)
        // A muscle both primary and secondary keeps its primary weight.
        assertEquals(1.0, muscleWeights(listOf("背部", "背阔肌"), listOf("背阔肌"))["lats"]!!, 0.0)
    }

    @Test
    fun `effort from RPE or the set mark`() {
        assertEquals(1.0, setEffort(null, "EASY"), 0.0)
        assertEquals(1.0, setEffort(null, "HARD"), 0.0)
        assertEquals(1.0, setEffort(8.0, null), 0.0)
        assertEquals(0.3, setEffort(4.0, null), 1e-9)
        // 5 in reserve: two thirds of the way from 1 to 0.3.
        assertEquals(1 - 0.7 * 2 / 3, setEffort(5.0, "EASY"), 1e-9)
    }

    @Test
    fun `a session caps each muscle at 12 sets`() {
        val weights = mapOf("chest" to 1.0, "deltoids" to 0.4)
        val l = sessionLoad(t0, listOf(ExerciseLoad(PartWeights(weights, weights), 16.0, 16.0)))
        assertEquals(16.0, setsOver(listOf(l), t0)["chest"]!!, 0.0)
        assertEquals(12.0, l.sets["chest"]!!, 1e-9)
        assertEquals(6.4, l.sets["deltoids"]!!, 1e-9)
    }

    @Test
    fun `eight hard sets right after read as one unit on the saturation curve, then fade with the half-life`() {
        // A first session (no history) is scored up: (8 + 4) / (8 / 4 + 4) = 2.
        val loads = listOf(MuscleLoad(t0, mapOf("chest" to 8.0), emptyMap()))
        val now = fatigueOf(loads, t0)["chest"]!!
        assertEquals(1 - exp(-2.0), now, 1e-9)
        val later = fatigueOf(loads, t0 + 30 * h)["chest"]!!
        assertEquals(1 - exp(-1.0), later, 1e-9)
        // Untouched muscles are fresh.
        assertEquals(0.0, fatigueOf(loads, t0)["calves"]!!, 0.0)
    }

    @Test
    fun `states and when a tired muscle is ready`() {
        assertEquals(Fatigue.READY, fatigueState(0.2))
        assertEquals(Fatigue.RECOVERING, fatigueState(0.5))
        assertEquals(Fatigue.TIRED, fatigueState(0.51))
        assertNull(msUntilReady(0.2, "chest"))
        val ms = msUntilReady(1 - exp(-1.0), "chest")!!
        // From 1 unit down to −ln(0.75) ≈ 0.288 units: log2(1 / 0.288) half-lives of 30 h.
        assertEquals(30 * h * 1.796, ms.toDouble(), 30 * h * 0.01)
        val loads = listOf(MuscleLoad(t0, mapOf("quadriceps" to 10.0, "biceps" to 2.0), emptyMap()))
        val ready = readyTimes(fatigueOf(loads, t0 + h))
        assertTrue(ready.isNotEmpty())
        assertEquals("quadriceps", ready.last().slug)
    }

    @Test
    fun `old sessions and the week's sets`() {
        val loads = listOf(
            MuscleLoad(t0 - 40 * 24 * h, mapOf("chest" to 12.0), mapOf("chest" to 16.0)),
            MuscleLoad(t0 - 2 * 24 * h, mapOf("chest" to 2.0, "lats" to 3.0), mapOf("chest" to 3.0, "lats" to 4.0)),
        )
        assertEquals(mapOf("chest" to 3.0, "lats" to 4.0), setsOver(loads, t0))
        assertTrue(fatigueOf(loads, t0)["chest"]!! < 0.25)
    }
}
