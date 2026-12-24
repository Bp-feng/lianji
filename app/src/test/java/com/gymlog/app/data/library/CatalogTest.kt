package com.gymlog.app.data.library

import com.gymlog.app.data.CardioEnergy
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.core.APP_CARDIO
import com.gymlog.app.data.core.APP_CARDIO_IDS
import com.gymlog.app.data.core.EnergyTables
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.NATIVE_CARDIO
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CatalogTest {
    private val dir = File("src/main/assets")
    private val catalog = ExerciseLibrary.parse(File(dir, "library/exercises.json").readText())

    @Test fun oldIdsStillResolveAndNewVariationsHaveIndependentLinks() {
        val web = LianjiNames.parse(File(dir, "lianji-names.json").readText())
        val names = web.withCatalog(File(dir, "library/names.txt").readText())
        web.libName.forEach { (id, name) ->
            assertEquals(id, name, catalog[id]?.name)
            assertEquals(id, name, names.libName[id])
        }
        assertEquals("squat", names.libId["深蹲"])
        assertEquals("high-bar-squat", names.libId["高杠深蹲"])
        assertEquals("low-bar-squat", names.libId["低杠深蹲"])
        assertEquals("squat", catalog.entryFor("低杠深蹲", "squat")?.id)
        for (e in catalog.entries) {
            if (e.category !in setOf("stretch", "cardio")) {
                assertEquals(e.name, names.libName[e.id])
                assertEquals(e.id, names.libId[e.name])
                e.aliases.forEach { assertEquals(it, e.id, names.libId[it]) }
            }
            assertNull(e.id, e.imageOf)
            assertTrue(e.id, e.images.all { it.startsWith("images/${e.id}/") })
        }
    }

    @Test fun illustratedVariantsKeepTheirOwnOrderedFrames() {
        val drawings = catalog.entries.filter { it.diagram }
        assertTrue(drawings.size >= 111)
        val hold = listOf("hold")
        val phases = listOf("start", "mid", "end")
        val pair = listOf("start", "end")
        for (e in drawings) {
            val frames = when (e.id) {
                "weighted-plank", "long-lever-plank" -> hold
                "alternating-dumbbell-press", "paused-deadlift",
                "paused-bench-press", "spoto-press", "jm-press", "paused-squat", "barbell-rollout",
                "walking-dumbbell-lunge", "walking-bodyweight-lunge" -> phases
                else -> pair
            }
            assertEquals(e.id, frames.map { "images/${e.id}/$it.webp" }, e.images)
            val files = e.images.map { File(dir, "library/$it") }
            files.forEach { assertTrue(it.path, it.length() > 0) }
            assertEquals(e.id, files.size, files.distinctBy { it.readBytes().contentHashCode() }.size)
        }
    }

    @Test fun cardioLinksRetainModeAndEnergyEvenAfterRename() {
        catalog.entries.filter { it.kind == LibraryKind.CARDIO }.forEach { e ->
            val activity = APP_CARDIO.getValue(e.id)
            assertTrue(e.id, activity in EnergyTables.MET)
            if (e.id in NATIVE_CARDIO) {
                assertEquals(e.id, APP_CARDIO_IDS[activity])
                val renamed = Exercise(id = 1, name = "test", type = ExerciseType.CARDIO, libraryId = e.id)
                val mode = when (activity) {
                    in EnergyTables.WALK -> CardioEnergy.Mode.WALK
                    in EnergyTables.RUN -> CardioEnergy.Mode.RUN
                    else -> CardioEnergy.Mode.OTHER
                }
                assertEquals(e.id, mode, CardioEnergy.mode(renamed))
                assertEquals(e.id, EnergyTables.MET.getValue(activity), CardioEnergy.met(renamed), 0.0)
            }
        }
    }
}
