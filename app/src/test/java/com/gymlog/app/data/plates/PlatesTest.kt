package com.gymlog.app.data.plates

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

// Cases after openGym's plates.test.js (AGPL-3.0), for kilogram plates.
class PlatesTest {
    private val before = Locale.getDefault()

    @Before
    fun chinese() = Locale.setDefault(Locale.SIMPLIFIED_CHINESE)

    @After
    fun back() = Locale.setDefault(before)

    @Test
    fun `the fewest plates a side, heaviest first`() {
        assertEquals(listOf(25.0, 15.0, 2.5), platesFor(105.0, 20.0)!!.perSide)
        assertEquals(listOf(10.0, 2.5), platesFor(45.0, 20.0)!!.perSide)
        assertEquals(listOf(1.25), platesFor(22.5, 20.0)!!.perSide)
    }

    @Test
    fun `the bar alone, and less than the bar or no bar at all`() {
        assertEquals(emptyList<Double>(), platesFor(20.0, 20.0)!!.perSide)
        assertNull(platesFor(15.0, 20.0))
        assertNull(platesFor(60.0, 0.0))
    }

    @Test
    fun `what the plates can't make is said`() {
        val load = platesFor(61.0, 20.0)!!
        assertEquals(listOf(20.0), load.perSide)
        assertEquals(1.0, load.leftOverKg, 1e-9)
        assertEquals("每边 20（还差 1 kg）", plateText(load))
    }

    @Test
    fun `the words`() {
        assertEquals("每边 20 + 2.5", plateText(platesFor(65.0, 20.0)!!))
        assertEquals("空杆 20 kg", plateText(platesFor(20.0, 20.0)!!))
    }
}
