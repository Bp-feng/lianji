package com.gymlog.app.data.core

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.lianji.MealItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** The phone's rows as the rules read them: the same conversion as the web's rowsToDocs. */
class CoreRowsTest {
    private val day = LocalDate.parse("2026-11-26")

    @Test
    fun `the cardio names are the CORE block's`() {
        val core = File("../supabase/functions/coach/lianji-core.js").readText()
        val obj = Regex("const FIT_CARDIO=\\{([^}]*)\\}").find(core)!!.groupValues[1]
        val fromCore = Regex("'([^']+)':'([^']+)'").findAll(obj).associate { it.groupValues[1] to it.groupValues[2] }
        assertEquals(fromCore, FIT_CARDIO)
    }

    @Test
    fun `a finished workout becomes the page's document`() {
        val bench = Exercise(id = 1, name = "上斜哑铃卧推", type = ExerciseType.WEIGHT, libraryId = "incline-dumbbell-press")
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
        val w = coreWorkout(session, sets, listOf(bench, run, row, plank).associateBy { it.id })

        assertEquals(day, w.date)
        assertEquals(89.0, w.duration!!, 0.0) // whole minutes, as the app sends duration_min
        assertEquals(8.0, w.rpe!!, 0.0)
        assertEquals(Instant.parse("2026-11-26T17:00:00Z").toEpochMilli(), w.createdAt)
        val ex = w.exercises.single()
        assertEquals(listOf(CoreSet(0.0, 12.0), CoreSet(37.5, 10.0, 8.5)), ex.sets) // by set number; no weight is 0
        assertEquals(2, w.cardio.size)
        // The machine's 练迹 name, its fixed 20 minutes.
        assertEquals(CoreCardio("跑步机", min = 20.0, speed = 9.0, km = null, incline = 1.0, hr = 150.0, kcal = 210.0), w.cardio[0])
        // Its own name; 545 s is 9.08 min; the fixed 2000 m.
        assertEquals(CoreCardio("我的划船", min = 9.1, km = 2.0), w.cardio[1])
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
