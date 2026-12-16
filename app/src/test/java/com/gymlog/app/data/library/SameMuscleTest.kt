package com.gymlog.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Cases after openGym's similar-exercises.test.js (AGPL-3.0).
class SameMuscleTest {
    private fun e(id: String, gear: String, vararg primary: String, kind: LibraryKind = LibraryKind.STRENGTH) =
        LibraryEntry(id, id, id, "chest", kind, listOf(gear), primary.toList(), steps = emptyList(), images = emptyList(), aliases = listOf("$id-alias"))

    private val lib = ExerciseLibrary(
        listOf(LibraryCategory("chest", "胸")),
        listOf(
            e("bench", "杠铃", "胸大肌", "肱三头肌"),
            e("db-press", "哑铃", "胸大肌"),
            e("incline", "杠铃", "胸大肌"),
            e("dips", "徒手", "肱三头肌", "胸大肌"),
            e("plank", "徒手", "胸大肌", kind = LibraryKind.TIMED),
        ),
    )

    @Test
    fun `same main muscle and kind, same equipment first, never itself`() {
        assertEquals(listOf("incline", "db-press"), lib.sameMuscle(lib["bench"]!!).map { it.id })
        assertEquals(emptyList<String>(), lib.sameMuscle(lib["dips"]!!).map { it.id })
    }

    @Test
    fun `an exercise found by its link, its name or an alias`() {
        assertEquals("bench", lib.entryFor("whatever", "bench")!!.id)
        assertEquals("incline", lib.entryFor(" incline ", null)!!.id)
        assertEquals("dips", lib.entryFor("dips-alias", null)!!.id)
        assertNull(lib.entryFor("卧推", null))
    }
}
