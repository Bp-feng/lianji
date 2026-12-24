package com.gymlog.app.data.muscles

import com.gymlog.app.data.Lang
import com.gymlog.app.data.core.CoreCardio
import com.gymlog.app.data.core.CoreExercise
import com.gymlog.app.data.core.CoreHold
import com.gymlog.app.data.core.CoreProfile
import com.gymlog.app.data.core.CoreSet
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.inLanguage
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.ui.overview.muscleUi
import com.gymlog.app.ui.overview.weekLevel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.ZoneOffset

class MusclePartsTest {
    private val date = LocalDate.of(2026, 11, 20)
    private val now = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val hour = 3_600_000L

    private fun source(vararg workouts: CoreWorkout) = CoreSource(
        workouts.toList(), emptyList(), emptyList(), CoreProfile(), date, ZoneOffset.UTC, names,
    )

    private fun workout(id: String, rpe: Double, count: Int = 6, at: Long = now) =
        CoreWorkout(date, createdAt = at, exercises = listOf(
            CoreExercise(library[id]!!.name, sets = List(count) { CoreSet(10.0, 10.0, rpe) } + CoreSet(10.0, 0.0, 10.0)),
        ))

    @Test
    fun modelAndStatisticsCoverExactlyTheSameParts() {
        val buffer = ByteBuffer.wrap(File("src/main/assets/body/anatomy.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val header = Json.parseToJsonElement(String(ByteArray(buffer.int).also { buffer.get(it) })).jsonObject
        val ranges = header.getValue("regions").jsonObject
        val vertexBytes = header.getValue("vertexBytes").jsonPrimitive.int
        val vertexCount = vertexBytes / 10
        assertEquals(39, MUSCLE_PARTS.size)
        assertEquals(ranges.keys, MUSCLE_PARTS.map { it.slug }.toSet() + setOf("context", "bone"))
        assertTrue(ranges.size <= 48)
        assertEquals(0, vertexBytes % 10)
        fun centerY(key: String) = ranges.getValue(key).jsonArray[2].jsonPrimitive.double
        assertTrue(centerY("trap-upper") > centerY("trap-middle"))
        assertTrue(centerY("trap-middle") > centerY("trap-lower"))
        assertTrue(centerY("chest-upper") > centerY("chest-middle"))
        assertTrue(centerY("chest-middle") > centerY("chest-lower"))
        val start = buffer.position()
        buffer.position(start + vertexBytes)
        var index = 0
        ranges.entries.forEachIndexed { id, (_, range) ->
            val values = range.jsonArray
            assertEquals(index, values[0].jsonPrimitive.int)
            val count = values[1].jsonPrimitive.int
            assertTrue(count > 0 && count % 3 == 0)
            repeat(count) {
                val v = buffer.int
                require(v in 0 until vertexCount && buffer.get(start + v * 10 + 9).toInt() == id)
            }
            index += count
        }
        assertFalse(buffer.hasRemaining())
        Lang.entries.forEach { lang ->
            inLanguage(lang) {
                assertEquals(MUSCLE_PARTS.size, MUSCLE_PARTS.map { regionName(it.slug) }.distinct().size)
            }
        }
    }

    @Test
    fun everyLibraryEntryConservesVolumeAndHasAVisibleTarget() {
        val reached = mutableSetOf<String>()
        library.entries.forEach { entry ->
            val weights = partWeights(entry)
            assertEquals(weights.volume.keys, weights.stimulus.keys)
            assertTrue(entry.id, weights.stimulus.values.any { it == 1.0 })
            assertTrue(weights.stimulus.values.all { it > 0 && it <= 1.0 })
            val grouped = weights.volume.entries.groupBy { musclePart(it.key)!!.parent }
            val original = muscleWeights(entry)
            assertEquals(entry.id, original.keys, grouped.keys)
            original.forEach { (parent, value) ->
                assertEquals(entry.id, value, grouped.getValue(parent).sumOf { it.value }, 1e-9)
            }
            reached.addAll(weights.volume.keys)
        }
        assertEquals(MUSCLE_PARTS.map { it.slug }.toSet(), reached)
    }

    @Test
    fun shoulderHeadsAndChestAnglesHaveDifferentHistories() {
        val m = muscleUi(source(workout("lateral-raises", 9.0), workout("front-raises", 9.0, 2, now - 48 * hour)), library, now)
        assertEquals(mapOf("delt-side" to 6.0, "delt-front" to 2.0), m.weekSets)
        assertEquals(listOf("delt-side"), m.ready.map { it.slug })
        assertEquals(0.0, m.fatigue.getValue("delt-rear"), 0.0)
        assertTrue(m.fatigue.getValue("delt-front") < m.fatigue.getValue("delt-side"))
        assertFalse("deltoids" in m.fatigue)
        for ((id, target) in listOf(
            "incline-bench-press" to "chest-upper", "bench-press" to "chest-middle",
            "decline-bench-press" to "chest-lower", "decline-push-up" to "chest-upper",
            "face-pulls" to "delt-rear", "shrugs" to "trap-upper",
            "seated-calf-raise" to "soleus", "hip-adduction-machine" to "adductors",
        )) {
            val weights = partWeights(library[id]!!)
            assertEquals(id, 1.0, weights.stimulus.getValue(target), 0.0)
        }
    }

    @Test
    fun volumeIsUncappedAndUnaffectedByEffortOrTimeWithinTheWeek() {
        val easy = muscleUi(source(workout("lateral-raises", 4.0, 16)), library, now)
        val hardSource = source(workout("lateral-raises", 9.0, 16))
        val hard = muscleUi(hardSource, library, now)
        val later = muscleUi(hardSource, library, now + 5 * 24 * hour)
        assertEquals(mapOf("delt-side" to 16.0), easy.weekSets)
        assertEquals(easy.weekSets, hard.weekSets)
        assertEquals(hard.weekSets, later.weekSets)
        assertTrue(easy.fatigue.getValue("delt-side") < hard.fatigue.getValue("delt-side"))
        assertTrue(later.ready.isEmpty())
        assertEquals(12.0, hardSource.muscleLoads(library).single().sets.getValue("delt-side"), 0.0)
        assertEquals(24, regionOf("delt-rear")!!.halfLifeHours)
        assertEquals(48, regionOf("glute-med")!!.halfLifeHours)
    }

    @Test
    fun futureSessionsAreIgnoredAndOlderOnesCanStillAffectRecovery() {
        val future = workout("squat", 9.0, at = now + 1)
        val empty = muscleUi(source(future), library, now)
        assertFalse(empty.anyRecent)
        assertTrue(empty.weekSets.isEmpty())
        val old = muscleUi(source(future, workout("squat", 8.0, at = now - 7 * 24 * hour)), library, now)
        assertTrue(old.weekSets.isEmpty())
        assertTrue(old.fatigue.getValue("quad-medial") > 0)
        assertEquals(1, weekLevel(0.01))
        assertTrue(msUntilReady(READY_BELOW, "delt-front")!! > 0)
    }

    @Test
    fun cardioHoldsAliasesAndCustomMovementsUseOnlyCompletedWork() {
        val w = CoreWorkout(
            date, exercises = listOf(
                CoreExercise("卧推", sets = listOf(CoreSet(60.0, 8.0))),
                CoreExercise("自选肩部动作", "肩部", sets = listOf(CoreSet(5.0, 12.0))),
            ),
            holds = listOf(
                CoreHold("自定义名称", "plank", null, "HARD"),
                CoreHold("拉伸", "standing-quad-stretch", null, "EASY"),
            ),
            cardio = listOf(CoreCardio("动感单车", min = 15.0, libraryId = "air-bike"), CoreCardio("跑步机", min = -1.0)),
        )
        val m = muscleUi(source(w), library, now)
        fun sum(parent: String) = m.weekSets.filterKeys { musclePart(it)?.parent == parent }.values.sum()
        assertEquals(1.0, sum("abs"), 1e-9)
        assertEquals(0.5, sum("quadriceps"), 1e-9)
        assertEquals(1.2, sum("chest"), 1e-9)
        assertEquals(1.6, sum("deltoids"), 1e-9)
        assertEquals(0.0, sum("calves"), 1e-9)
    }

    companion object {
        private val library = ExerciseLibrary.parse(File("src/main/assets/library/exercises.json").readText())
        private val names = LianjiNames.parse(File("src/main/assets/lianji-names.json").readText())
    }
}
