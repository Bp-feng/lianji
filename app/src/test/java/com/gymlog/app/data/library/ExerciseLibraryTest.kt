package com.gymlog.app.data.library

import com.gymlog.app.data.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExerciseLibraryTest {

    // Unit tests run from the app module directory.
    private val assetDir = File("src/main/assets/library")
    private val library = ExerciseLibrary.parse(File(assetDir, "exercises.json").readText())

    @Test
    fun `shipped library parses with every category used`() {
        assertTrue("expected 500 to 600 exercises, got ${library.entries.size}", library.entries.size in 500..600)
        val keys = library.categories.map { it.key }.toSet()
        library.entries.forEach { assertTrue("${it.id} has unknown category ${it.category}", it.category in keys) }
        keys.forEach { key -> assertTrue("category $key is empty", library.entries.any { it.category == key }) }
    }

    @Test
    fun `ids are unique and safe in a navigation route`() {
        val ids = library.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        ids.forEach { assertTrue("bad id $it", it.matches(Regex("[a-z0-9]+(-[a-z0-9]+)*"))) }
    }

    @Test
    fun `every entry has text and images that exist`() {
        library.entries.forEach { e ->
            assertTrue("${e.id} has no name", e.name.isNotBlank())
            assertTrue("${e.id} has no steps", e.steps.isNotEmpty())
            assertTrue("${e.id} has no muscles", e.primaryMuscles.isNotEmpty())
            assertTrue("${e.id} has no images", e.images.isNotEmpty())
            e.images.forEach { assertTrue("${e.id}: missing $it", File(assetDir, it).isFile) }
        }
    }

    @Test
    fun `each kind of entry becomes the matching exercise type`() {
        assertEquals(ExerciseType.CARDIO, library["rowing-machine"]!!.exerciseType())
        assertEquals(ExerciseType.WEIGHT, library["bench-press"]!!.exerciseType())
        assertEquals(ExerciseType.TIMED, library["plank"]!!.exerciseType())
        assertEquals(ExerciseType.TIMED, library["wall-sit"]!!.exerciseType())
    }

    @Test
    fun `aliases find the entry and never shadow another exercise's name`() {
        assertEquals("bench-press", library.search("平板卧推").single().id)
        assertTrue(library.search("停顿卧推").any { it.id == "paused-bench-press" })
        val names = library.entries.map { it.name }.toSet()
        val aliases = library.entries.flatMap { e -> e.aliases.map { it to e.id } }
        aliases.forEach { (alias, id) -> assertTrue("$id: alias $alias is an exercise name", alias !in names) }
        assertEquals("an alias is on two entries", aliases.size, aliases.map { it.first }.toSet().size)
    }

    @Test
    fun `free-weight additions and variants have their own illustrations`() {
        listOf("seal-row", "zottman-curl", "kettlebell-windmill", "barbell-rollout").forEach {
            assertTrue("missing $it", library[it] != null)
        }
        val variants = mapOf(
            "paused-bench-press" to "bench-press", "spoto-press" to "bench-press",
            "deficit-deadlift" to "deadlift", "seated-barbell-press" to "overhead-press",
            "incline-y-raise" to "dumbbell-scaption", "jm-press" to "close-grip-bench-press",
            "paused-squat" to "squat", "barbell-rollout" to "ab-wheel-rollout",
        )
        for ((id, base) in variants) {
            val entry = library[id]!!
            assertTrue(id, entry.diagram)
            assertTrue(id, entry.tips.none { "示意图为" in it })
            // A separate directory can still contain a copy of the base illustration.
            val originals = library[base]!!.images.map { File(assetDir, it).readBytes() }
            for (path in entry.images) {
                val frame = File(assetDir, path).readBytes()
                assertTrue(path, originals.none { it.contentEquals(frame) })
            }
        }
        assertEquals("legs", library["paused-squat"]!!.category)
    }

    @Test
    fun `get tolerates null and unknown ids`() {
        assertEquals(null, library[null])
        assertEquals(null, library["no-such-exercise"])
    }

    private fun entry(id: String, name: String, category: String, equipment: String, muscle: String) = LibraryEntry(
        id = id, name = name, nameEn = id.replace('-', ' '), category = category, kind = LibraryKind.STRENGTH,
        equipment = listOf(equipment), primaryMuscles = listOf(muscle), steps = listOf("x"), images = listOf("x.webp"),
    )

    private val small = ExerciseLibrary(
        categories = listOf(LibraryCategory("chest", "胸部"), LibraryCategory("legs", "腿部")),
        entries = listOf(
            entry("bench-press", "杠铃卧推", "chest", "杠铃", "胸大肌"),
            entry("dumbbell-chest-press", "哑铃卧推", "chest", "哑铃", "胸大肌"),
            entry("goblet-squat", "高脚杯深蹲", "legs", "哑铃", "股四头肌"),
        ),
    )

    @Test
    fun `search matches name, equipment, muscle and English name`() {
        assertEquals(listOf("bench-press", "dumbbell-chest-press"), small.search("卧推").map { it.id })
        assertEquals(listOf("dumbbell-chest-press", "goblet-squat"), small.search("哑铃").map { it.id })
        assertEquals(listOf("goblet-squat"), small.search("股四头").map { it.id })
        assertEquals(listOf("bench-press"), small.search("BENCH").map { it.id })
    }

    @Test
    fun `own exercises match on their name and on the library entry they came from`() {
        assertEquals(true, small.matches("我的卧推", null, "卧推"))
        assertEquals(false, small.matches("我的卧推", null, "哑铃"))
        // Renamed by the user, still found as what it is.
        assertEquals(true, small.matches("周一练胸", "bench-press", "杠铃"))
        assertEquals(true, small.matches("anything", "bench-press", "BENCH"))
        assertEquals(true, small.matches("anything", null, "  "))
    }

    @Test
    fun `own exercises only match a category through their library entry`() {
        assertEquals(true, small.matches("杠铃卧推", "bench-press", "", category = "chest"))
        assertEquals(false, small.matches("杠铃卧推", "bench-press", "", category = "legs"))
        assertEquals(false, small.matches("我的动作", null, "", category = "chest"))
        assertEquals(false, small.matches("我的动作", "no-such-entry", "", category = "chest"))
    }

    @Test
    fun `search requires every word and respects the category`() {
        assertEquals(listOf("dumbbell-chest-press"), small.search("哑铃 胸").map { it.id })
        assertEquals(listOf("goblet-squat"), small.search("哑铃", category = "legs").map { it.id })
        assertEquals(2, small.search("", category = "chest").size)
        assertEquals(3, small.search("   ").size)
        assertEquals(emptyList<LibraryEntry>(), small.search("引体"))
    }
}
