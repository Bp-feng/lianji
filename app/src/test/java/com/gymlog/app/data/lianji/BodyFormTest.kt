package com.gymlog.app.data.lianji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The 记身体数据 form, saved as the web page's saveBody saves it. */
class BodyFormTest {
    private val day = LocalDate.parse("2026-11-28")

    @Test
    fun `blank fields keep what the day had, and at least one measurement is needed`() {
        assertNull(bodyFormSave(null, day, null, null, null, null, "只写备注", 100))
        val first = bodyFormSave(null, day, 80.6, null, null, 8123.6, "  晨起空腹  ", 100)!!
        assertEquals(BodyLog(day, weightKg = 80.6, steps = 8124, notes = "晨起空腹", modifiedAt = 100, dirty = true), first)
        // Later the same day: only the waist; the rest stays, the notes too.
        val second = bodyFormSave(first.copy(dirty = false), day, null, null, 82.0, null, "", 50)!!
        assertEquals(80.6, second.weightKg!!, 0.0)
        assertEquals(82.0, second.waistCm!!, 0.0)
        assertEquals("晨起空腹", second.notes)
        assertTrue(second.dirty)
        assertEquals(101L, second.modifiedAt) // newer than what it replaces, whatever the clock says
        assertEquals("x".repeat(200), bodyFormSave(null, day, 80.0, null, null, null, "x".repeat(300), 1)!!.notes)
    }

    @Test
    fun `a deleted day stays as a deletion until it is sent`() {
        val d = bodyDelete(BodyLog(day, weightKg = 80.0, modifiedAt = 5, dirty = false), 3)!!
        assertTrue(d.deleted)
        assertTrue(d.dirty)
        assertEquals(6L, d.modifiedAt)
        assertNull(bodyDelete(null, 3))
        assertNull(bodyDelete(d, 9)) // already deleted
        // Saving again after a deletion starts the day afresh.
        assertEquals(BodyLog(day, weightKg = 79.0, modifiedAt = 7, dirty = true), bodyFormSave(d, day, 79.0, null, null, null, "", 1))
    }
}
