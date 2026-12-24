package com.gymlog.app.data.core

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.TimedSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** The phone's rows as the rules read them: the same conversion as the web's rowsToDocs. */
class CoreRowsTest {
    private val day = LocalDate.parse("2026-11-26")
    private val names = LianjiNames.parse(File("src/main/assets/lianji-names.json").readText())

    @Test
    fun `the cardio names and their MET are the CORE block's`() {
        val core = File("../supabase/functions/coach/lianji-core.js").readText()
        fun table(name: String) = Regex("const $name=\\{([^}]*)\\}").find(core)!!.groupValues[1]
        val fromCore = Regex("'([^']+)':'([^']+)'").findAll(table("FIT_CARDIO")).associate { it.groupValues[1] to it.groupValues[2] }
        assertEquals(fromCore, FIT_CARDIO)
        val met = Regex("'([^']+)':([0-9.]+)").findAll(table("MET")).associate { it.groupValues[1] to it.groupValues[2].toDouble() }
        assertEquals(met, EnergyTables.MET)
        assertEquals(emptyList<String>(), FIT_CARDIO.values.filter { it !in names.cardio })
    }

    @Test
    fun `a finished workout becomes the page's document`() {
        val bench = Exercise(id = 1, name = "Incline DB press", type = ExerciseType.WEIGHT, libraryId = "incline-dumbbell-press")
        val run = Exercise(
            id = 2, name = "Treadmill", type = ExerciseType.CARDIO, libraryId = "treadmill-run",
            cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1200,
        )
        val row = Exercise(
            id = 3, name = "我的划船", type = ExerciseType.CARDIO,
            cardioFixedDimension = CardioFixedDimension.DISTANCE, fixedValue = 2000,
        )
        val plank = Exercise(id = 4, name = "平板支撑", type = ExerciseType.TIMED)
        val session = WorkoutSession(
            id = 9, workoutId = null, date = day, status = SessionStatus.COMPLETED,
            startedAt = Instant.parse("2026-11-26T17:00:00Z"), completedAt = Instant.parse("2026-11-26T18:29:59Z"), rpe = 8.0,
        )
        fun set(
            id: Long, ex: Long, n: Int, status: SetStatus = SetStatus.EASY, w: Double? = null, r: Int? = null,
            dist: Int? = null, sec: Int? = null,
        ) = ExerciseSet(
            id = id, sessionId = 9, exerciseId = ex, setNumber = n, weightKg = w, repsCompleted = r,
            distanceM = dist, durationSec = sec, status = status,
        )
        val sets = listOf(
            set(1, 1, 2, w = 37.5, r = 10).copy(rpe = 8.5),
            set(2, 1, 1, status = SetStatus.HARD, w = null, r = 12),
            set(3, 1, 3, w = 37.5, r = 0), // no reps: not a set
            set(4, 1, 4, status = SetStatus.PENDING, w = 37.5, r = 12),
            set(5, 2, 1).copy(speedKmh = 9.0, inclinePct = 1.0, avgHr = 150, kcal = 210),
            set(6, 3, 1, sec = 545),
            set(7, 4, 1, sec = 60),
        )
        // Logged in this order: the row, then the bench sets, the run, the plank.
        val at = mapOf(6L to 1L, 2L to 2L, 1L to 3L, 3L to 3L, 4L to 3L, 5L to 4L, 7L to 5L)
        val w = coreWorkout(session, sets.map { TimedSet(it, at[it.id]) }, listOf(bench, run, row, plank).associateBy { it.id }, names, "推")

        assertEquals(day, w.date)
        assertEquals(89.0, w.duration!!, 0.0) // whole minutes, as the app sends duration_min
        assertEquals(8.0, w.rpe!!, 0.0)
        assertEquals(Instant.parse("2026-11-26T17:00:00Z").toEpochMilli(), w.createdAt)
        assertEquals("推", w.title) // the plan's name, as the web shows a workout from the App
        assertEquals("fit", w.src)
        assertEquals(9L, w.sessionId)
        val ex = w.exercises.single()
        assertEquals("上斜哑铃卧推", ex.name) // 练迹's name for the library id
        assertEquals("胸部", ex.group)
        // By set number; no weight is 0; the App's own marks.
        assertEquals(listOf(CoreSet(0.0, 12.0, fs = "HARD"), CoreSet(37.5, 10.0, 8.5, fs = "EASY")), ex.sets)
        assertEquals(2, w.cardio.size)
        // The row came first: its own name; 545 s is 9.08 min; the fixed 2000 m.
        assertEquals(CoreCardio("我的划船", min = 9.1, km = 2.0), w.cardio[0])
        // The machine's 练迹 name, its fixed 20 minutes.
        assertEquals(CoreCardio("跑步机", min = 20.0, speed = 9.0, km = null, incline = 1.0, hr = 150.0, kcal = 210.0, libraryId = "treadmill-run"), w.cardio[1])
        assertEquals(listOf(CoreHold("平板支撑", null, null, "EASY")), w.holds)
    }

    @Test
    fun `a workout logged on the web keeps its title and has no App marks`() {
        val bench = Exercise(id = 1, name = "卧推", type = ExerciseType.WEIGHT)
        val s = WorkoutSession(
            id = 3, workoutId = null, date = day, status = SessionStatus.COMPLETED, startedAt = Instant.EPOCH,
            title = "胸", source = "web",
        )
        val set = ExerciseSet(id = 1, sessionId = 3, exerciseId = 1, setNumber = 1, weightKg = 80.0, repsCompleted = 5, status = SetStatus.HARD)
        val w = coreWorkout(s, listOf(TimedSet(set, 1)), mapOf(1L to bench), names, "计划名")
        assertEquals("胸", w.title)
        assertNull(w.src)
        assertNull(w.exercises.single().sets.single().fs)
        assertEquals("胸部", w.exercises.single().group) // a name the library knows by another name
    }

    @Test
    fun `a workout without an end has no duration`() {
        val s = WorkoutSession(id = 1, workoutId = null, date = day, status = SessionStatus.COMPLETED, startedAt = Instant.EPOCH)
        assertNull(coreWorkout(s, emptyList(), emptyMap()).duration)
    }

    @Test
    fun `food is grouped by day, oldest first, in the order logged`() {
        fun m(d: String, name: String) = MealItem(date = LocalDate.parse(d), meal = "午餐", name = name, kcal = 100.0)
        val days = coreMealDays(listOf(m("2026-11-27", "b"), m("2026-11-25", "a"), m("2026-11-27", "c")))
        assertEquals(listOf("2026-11-25", "2026-11-27"), days.map { it.date.toString() })
        assertEquals(listOf("b", "c"), days[1].items.map { it.name })
    }
}
