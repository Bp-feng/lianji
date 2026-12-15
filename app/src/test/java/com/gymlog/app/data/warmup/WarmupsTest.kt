package com.gymlog.app.data.warmup

import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.backup.BackupCodec
import com.gymlog.app.data.backup.BackupException
import com.gymlog.app.data.backup.sampleBackupData
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.library.LibraryKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

// The ramp's tiers and rounding as in openGym's warmup-ramp.js and warmup-snap.js (AGPL-3.0).
class WarmupsTest {
    private val barbellCompound = WarmupKind(compound = true, bodyweight = false, barKg = 20.0)
    private val machineCompound = WarmupKind(compound = true, bodyweight = false, barKg = 0.0)
    private val isolation = WarmupKind(compound = false, bodyweight = false, barKg = 0.0)
    private val bodyweight = WarmupKind(compound = true, bodyweight = true, barKg = 0.0)

    /** The block as "weight×reps" pairs. */
    private fun block(workKg: Double, kind: WarmupKind, step: Double = 2.5) =
        warmupBlock(workKg, kind, step).map { it.weightKg to it.reps }

    @Test
    fun `a heavy barbell lift climbs from the empty bar in three steps`() {
        assertEquals(listOf(20.0 to 10, 55.0 to 5, 82.5 to 3, 110.0 to 1), block(140.0, barbellCompound))
        assertTrue(warmupBlock(140.0, barbellCompound, 2.5).all { it.auto && !it.done })
        assertEquals(listOf(0, 1, 2, 3), warmupBlock(140.0, barbellCompound, 2.5).map { it.position })
    }

    @Test
    fun `a medium barbell lift gets the bar and one more, a light one just the bar`() {
        assertEquals(listOf(20.0 to 10, 35.0 to 3), block(50.0, barbellCompound))
        assertEquals(listOf(20.0 to 10), block(25.0, barbellCompound))
        // Working with the empty bar: nothing lighter to warm up with.
        assertEquals(emptyList<Pair<Double, Int>>(), block(20.0, barbellCompound))
    }

    @Test
    fun `without a bar the ramp starts at a share of the work weight`() {
        assertEquals(listOf(40.0 to 8, 60.0 to 4, 80.0 to 1), block(100.0, machineCompound))
        assertEquals(listOf(17.5 to 8, 27.5 to 3), block(37.5, machineCompound))
        assertEquals(listOf(12.5 to 8), block(25.0, machineCompound))
    }

    @Test
    fun `isolation lifts get two, one or no warm-ups`() {
        assertEquals(listOf(22.5 to 10, 32.5 to 4), block(45.0, isolation))
        assertEquals(listOf(10.0 to 10), block(20.0, isolation))
        assertEquals(emptyList<Pair<Double, Int>>(), block(7.5, isolation))
    }

    @Test
    fun `weighted bodyweight work starts with the body alone`() {
        assertEquals(listOf(0.0 to 5, 7.5 to 3), block(15.0, bodyweight))
        assertEquals(listOf(0.0 to 5), block(5.0, bodyweight))
        // Nothing added: the work sets are the body alone.
        assertEquals(emptyList<Pair<Double, Int>>(), block(0.0, bodyweight))
    }

    @Test
    fun `rungs round down to the step, and one that lands on another is dropped`() {
        assertEquals(32.5, snapDown(33.75, 2.5), 0.0)
        assertEquals(12.0, snapDown(12.9, 1.0), 0.0)
        assertEquals(30.0, snapDown(30.0, 2.5), 0.0)
        assertEquals(0.0, snapDown(-1.0, 2.5), 0.0)
        // 40% of 62 rounds to 20 with 10 kg steps, the bar again.
        assertEquals(listOf(20.0 to 10, 30.0 to 3, 40.0 to 1), block(62.0, barbellCompound, step = 10.0))
        // Never under the bar, never above the work weight.
        assertEquals(20.0, rungWeight(Rung(40, reps = 5), 30.0, 2.5, 20.0), 0.0)
        assertEquals(30.0, rungWeight(Rung(bar = true, reps = 10), 30.0, 2.5, 45.0), 0.0)
    }

    @Test
    fun `an assisted machine gets no ramp`() {
        assertEquals(emptyList<Pair<Double, Int>>(), block(40.0, machineCompound.copy(assisted = true)))
    }

    private fun entry(nameEn: String, vararg equipment: String) = LibraryEntry(
        id = nameEn.lowercase().replace(' ', '-'), name = nameEn, nameEn = nameEn, category = "x", kind = LibraryKind.STRENGTH,
        equipment = equipment.toList(), primaryMuscles = listOf("x"), steps = listOf("x"), images = emptyList(),
    )

    private fun exercise(name: String) = Exercise(id = 1, name = name, type = ExerciseType.WEIGHT)

    @Test
    fun `the library's English name and equipment say what kind of lift it is`() {
        fun kind(e: LibraryEntry) = warmupKind(exercise("whatever"), e)
        assertEquals(WarmupKind(true, false, 20.0), kind(entry("Barbell Back Squat", "杠铃")))
        assertEquals(WarmupKind(false, false, 20.0), kind(entry("Barbell Curl", "杠铃")))
        assertEquals(WarmupKind(false, false, 0.0), kind(entry("Leg Extension", "固定器械")))
        assertEquals(WarmupKind(true, true, 0.0), kind(entry("Dips", "双杠")))
        assertEquals(WarmupKind(true, true, 0.0), kind(entry("Wide Grip Pull Up", "单杠")))
        assertEquals(WarmupKind(true, false, 0.0), kind(entry("Lat Pulldown", "龙门架")))
        assertFalse(kind(entry("Pallof Press", "龙门架")).compound)
        assertTrue(kind(entry("Assisted Pull-Up", "固定器械")).assisted)
    }

    @Test
    fun `without the library the name decides`() {
        fun kind(name: String) = warmupKind(exercise(name), null)
        assertEquals(WarmupKind(true, false, 20.0), kind("杠铃深蹲"))
        assertEquals(WarmupKind(false, false, 0.0), kind("哑铃弯举"))
        assertEquals(WarmupKind(true, true, 0.0), kind("引体向上"))
        assertEquals(WarmupKind(true, true, 0.0), kind("双杠臂屈伸"))
        assertEquals(WarmupKind(false, false, 0.0), kind("绳索臂屈伸"))
        assertEquals(WarmupKind(true, false, 20.0), kind("Barbell Bench Press"))
        assertTrue(kind("辅助引体").assisted)
    }

    @Test
    fun `settings pick which lifts get warm-ups by themselves`() {
        assertFalse(autoWarmups(WarmupAuto.OFF, barbellCompound))
        assertTrue(autoWarmups(WarmupAuto.COMPOUNDS, barbellCompound))
        assertFalse(autoWarmups(WarmupAuto.COMPOUNDS, isolation))
        assertTrue(autoWarmups(WarmupAuto.ALL, isolation))
        assertEquals(WarmupAuto.OFF, WarmupAuto.fromStored(null))
        assertEquals(WarmupAuto.COMPOUNDS, WarmupAuto.fromStored("COMPOUNDS"))
    }

    @Test
    fun `labels name the bar and the body`() {
        fun row(w: Double, r: Int) = WarmupSet(sessionId = 1, exerciseId = 1, position = 0, weightKg = w, reps = r)
        assertEquals("空杆×10", warmupLabel(row(20.0, 10), barbellCompound))
        assertEquals("20×10", warmupLabel(row(20.0, 10), machineCompound))
        assertEquals("自重×5", warmupLabel(row(0.0, 5), bodyweight))
        assertEquals("+7.5×3", warmupLabel(row(7.5, 3), bodyweight))
        assertEquals("32.5×4", warmupLabel(row(32.5, 4), null))
        assertEquals("110×1", warmupLabel(row(110.0, 1), barbellCompound))
    }

    @Test
    fun `backups carry warm-ups, and an older file has none`() {
        val at = Instant.parse("2026-12-14T10:00:00Z")
        val data = sampleBackupData().copy(
            warmups = listOf(
                WarmupSet(id = 50, sessionId = 30, exerciseId = 1, position = 0, weightKg = 20.0, reps = 10, done = true, auto = true),
                WarmupSet(id = 51, sessionId = 30, exerciseId = 1, position = 1, weightKg = 30.0, reps = 5, done = false, auto = false),
            )
        )
        val json = BackupCodec.encode(data, at, "2.0")
        assertEquals(data, BackupCodec.decode(json))
        val older = JsonObject(Json.parseToJsonElement(json).jsonObject.filterKeys { it != "warmups" })
        assertNull(BackupCodec.decode(older.toString()).warmups)
        // A warm-up for a workout the file doesn't have, or two with one id, is a broken file.
        val orphan = data.copy(warmups = listOf(data.warmups!!.first().copy(sessionId = 999)))
        assertThrows(BackupException.Corrupt::class.java) { BackupCodec.decode(BackupCodec.encode(orphan, at, "2.0")) }
        val twice = data.copy(warmups = listOf(data.warmups!!.first(), data.warmups!!.first()))
        assertThrows(BackupException.Corrupt::class.java) { BackupCodec.decode(BackupCodec.encode(twice, at, "2.0")) }
    }

    /** The migration must create the table and its indices exactly as Room expects, or the app crashes on upgrade. */
    @Test
    fun `the migration matches room's schema for version 18`() {
        val schema = File("schemas/com.gymlog.app.data.GymLogDatabase/18.json")
        val db = Json.parseToJsonElement(schema.readText()).jsonObject["database"]!!.jsonObject
        assertEquals(18, db["version"]!!.jsonPrimitive.content.toInt())
        val table = db["entities"]!!.jsonArray.map { it.jsonObject }.first { it["tableName"]!!.jsonPrimitive.content == "warmup_sets" }
        fun sql(o: JsonObject) = o["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "warmup_sets")
        val expected = listOf(sql(table)) + table["indices"]!!.jsonArray.map { sql(it.jsonObject) }
        assertEquals(expected, WarmupSet.migration17to18)
    }
}
