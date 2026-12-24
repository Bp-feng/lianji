package com.gymlog.app.data.library

import com.gymlog.app.data.CardioEnergy
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.Lang
import com.gymlog.app.data.core.EnergyTables
import com.gymlog.app.data.core.FIT_CARDIO
import com.gymlog.app.data.core.LJ2FIT_CARDIO
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.inLanguage
import com.gymlog.app.data.muscles.MUSCLE_PARTS
import com.gymlog.app.data.muscles.partWeights
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CatalogTest {
    private val dir = File("src/main/assets")
    private val catalog = ExerciseLibrary.parse(File(dir, "library/exercises.json").readText())

    @Test fun allPartsAreReachableAndFiltersAgreeWithGuides() {
        for (part in MUSCLE_PARTS) {
            val main = catalog.search("", filter = LibraryFilter(part.slug, MuscleRole.PRIMARY))
            val assisting = catalog.search("", filter = LibraryFilter(part.slug, MuscleRole.SECONDARY))
            assertTrue(part.slug, main.isNotEmpty())
            assertTrue(main.intersect(assisting.toSet()).isEmpty())
            val hits = catalog.search("", filter = LibraryFilter(part.slug))
            assertEquals(hits.map { it.id }.toSet(), (main + assisting).map { it.id }.toSet())
            val name = inLanguage(Lang.ZH) { part.name }
            assertTrue(name, catalog.search(name).containsAll(hits))
            for (hit in hits) {
                val stimulus = partWeights(hit).stimulus.getValue(part.slug)
                assertEquals(hit.id, stimulus >= 0.65, hit in main)
            }
        }
    }

    /** Export the real app classifications for tools/standalone.py without maintaining a JS copy. */
    @Test fun previewUsesTheSamePartIdsAsTheApp() {
        val parts = inLanguage(Lang.ZH) { MUSCLE_PARTS.associate { it.slug to it.name } }
        val muscles = catalog.entries.associate { e -> e.id to e.roles.mapValues { it.value.name } }
        assertEquals(parts.keys, muscles.values.flatMap { it.keys }.toSet())
        File("build/reports/library").apply {
            mkdirs()
            resolve("parts.json").writeText(Json.encodeToString(parts))
            resolve("targets.json").writeText(Json.encodeToString(muscles))
        }
    }

    @Test fun commonSearchesAndProgramPickerUseTheSameIndex() {
        val test = mapOf(
            "上胸 哑铃" to "incline-dumbbell-press", "臀中肌" to "hip-abduction-machine",
            "三角肌中束" to "lateral-raises", "夹腿" to "hip-adduction-machine",
            "蝴蝶机反向飞鸟" to "reverse-pec-deck", "俯身飞鸟" to "rear-delt-fly",
            "TRX 划船" to "suspension-row", "单臂高位下拉" to "single-arm-cable-lat-pulldown",
            "绳索反向飞鸟" to "cable-rear-delt-fly", "单臂绳索下压" to "single-arm-cable-pushdown",
            "后肩 龙门架" to "cable-rear-delt-fly", "瑜伽球腿弯举" to "stability-ball-hamstring-curl",
        )
        test.forEach { (query, id) ->
            assertTrue(query, catalog.search(query).any { it.id == id })
            assertTrue(query, catalog.matches("renamed", id, query))
        }
        val filter = LibraryFilter("delt-rear", MuscleRole.PRIMARY, "龙门架")
        val results = catalog.search("飞鸟", "shoulders", filter)
        assertTrue(results.any { it.id == "cable-rear-delt-fly" })
        assertFalse(results.any { it.id == "lateral-raises" || it.id == "rear-delt-fly" })
        assertFalse(catalog.matches("personal", null, "", filter = filter))
        assertTrue(catalog.matches("renamed", "cable-rear-delt-fly", "", filter = filter))
        assertEquals(MuscleRole.PRIMARY, catalog["single-arm-cable-lat-pulldown"]!!.roles["lats"])
        assertEquals(MuscleRole.SECONDARY, catalog["single-arm-cable-lat-pulldown"]!!.roles["biceps-long"])
    }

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

    /**
     * What the web page and the coach function know (lianji-names.json comes from their rules) is this
     * library: a new exercise here needs 网页版/lianji-web/sync_library.py and the steps after it (see
     * exercise-library/README.md). The phone's own index gives the same without that.
     */
    @Test fun theWebRulesKnowEveryExerciseAndHowItIsLogged() {
        val web = LianjiNames.parse(File(dir, "lianji-names.json").readText())
        val phone = LianjiNames(groups = web.groups).withCatalog(File(dir, "library/names.txt").readText())
        val lifts = catalog.entries.filter { it.category !in setOf("stretch", "cardio") }
        val onBar = lifts.filter { e -> e.equipment.any { it == "杠铃" || it == "六角杠" } }.map { it.name }.toSet()
        val holds = lifts.filter { it.kind == LibraryKind.TIMED }.map { it.name }.toSet()
        for (names in listOf(web, phone)) {
            assertEquals(lifts.associate { it.id to it.name }, names.libName)
            assertEquals(emptyList<String>(), lifts.map { it.name }.filter { it !in names.lib })
            assertEquals(holds, names.timed.toSet())
            assertEquals(emptyList<String>(), onBar.filterNot(names::isBarbell))
            assertEquals(emptyList<String>(), names.barbell.filter { it in names.libId && it !in onBar })
        }
        assertEquals(web.lib, web.withCatalog(File(dir, "library/names.txt").readText()).lib)
        assertTrue(onBar.containsAll(listOf("高杠深蹲", "低杠深蹲", "六角杠硬拉")))
        assertTrue(holds.containsAll(listOf("平板支撑", "反向平板支撑", "推雪橇")))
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
            val activity = FIT_CARDIO.getValue(e.id)
            // Two machines share 动感单车: the name leads to the first one.
            assertEquals(e.id, if (e.id == "air-bike") "stationary-bike" else e.id, LJ2FIT_CARDIO[activity])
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
