package com.gymlog.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AccentTest {

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private val monday = LocalDate.of(2026, 11, 30)

    @Test
    fun `every colour keeps its text readable`() {
        val palettes = Accent.entries.filter { it != Accent.RAINBOW }.map { it.name to it.paletteOn(monday) } +
            RainbowWeek.mapIndexed { i, p -> "rainbow day ${i + 1}" to p }
        palettes.forEach { (name, p) ->
            // White on buttons and the rest bar's progress; dark text on the light highlight;
            // the main colour as text on white (links, the selected tab's label).
            assertTrue("$name: white on primary ${contrast(Color.White, p.primary)}", contrast(Color.White, p.primary) >= 4.5)
            assertTrue("$name: strong on soft ${contrast(p.strong, p.soft)}", contrast(p.strong, p.soft) >= 4.5)
            assertTrue("$name: primary on white", contrast(p.primary, Color.White) >= 4.5)
        }
    }

    @Test
    fun `the rainbow goes red to purple from Monday to Sunday, then round again`() {
        val week = (0L..6L).map { Accent.RAINBOW.paletteOn(monday.plusDays(it)) }
        assertEquals(RainbowWeek, week)
        assertEquals(7, week.toSet().size)
        assertEquals(Color(0xFFC62828), week.first().primary) // red on Monday
        assertEquals(Accent.PURPLE.paletteOn(monday), week.last()) // purple on Sunday
        assertEquals(week.first(), Accent.RAINBOW.paletteOn(monday.plusDays(7)))
        assertNotEquals(week[0], Accent.RAINBOW.paletteOn(monday.plusDays(8)))
    }

    @Test
    fun `the other colours stay the same every day`() {
        (0L..6L).forEach { assertEquals(Accent.TEAL.paletteOn(monday), Accent.TEAL.paletteOn(monday.plusDays(it))) }
    }

    @Test
    fun `an unknown or missing choice is 练迹 blue`() {
        assertEquals(Accent.BLUE, Accent.fromStored(null))
        assertEquals(Accent.BLUE, Accent.fromStored("WALLPAPER")) // the option this replaced
        assertEquals(Accent.RAINBOW, Accent.fromStored("RAINBOW"))
    }
}
