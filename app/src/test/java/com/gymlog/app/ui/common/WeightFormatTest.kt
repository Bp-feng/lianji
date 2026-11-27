package com.gymlog.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class WeightFormatTest {

    @Test
    fun `weights print without trailing zeros`() {
        data class Case(val kg: Double, val expected: String)
        val cases = listOf(
            Case(0.0, "0"), Case(60.0, "60"), Case(42.5, "42.5"), Case(1.25, "1.25"),
            Case(100.10, "100.1"), Case(0.1 + 0.2, "0.3"),
        )
        for (c in cases) assertEquals("${c.kg}", c.expected, formatKg(c.kg))
    }

    @Test
    fun `stepping weight does not drift or go negative`() {
        var w = 0.0
        repeat(3) { w = stepWeight(w, 0.1) }
        assertEquals(0.3, w, 0.0)
        assertEquals(62.5, stepWeight(60.0, 2.5), 0.0)
        assertEquals(0.0, stepWeight(1.0, -2.5), 0.0)
    }
}
