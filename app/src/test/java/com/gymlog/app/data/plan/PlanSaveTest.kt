package com.gymlog.app.data.plan

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.Workout
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.PlanItem
import com.gymlog.app.data.core.PlanSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** The AI's plans into the phone's plans, by the web page's savePlans rules (cloud.js). */
class PlanSaveTest {
    private val names = LianjiNames.parse(File("src/main/assets/lianji-names.json").readText())

    private fun lift(name: String, sets: Int = 3, reps: Int? = 8, kg: Double? = 60.0, rest: Int? = 90, lib: String? = null) =
        PlanItem(name, lib, sets, reps, kg, null, rest)

    private fun hold(name: String, sec: Int) = PlanItem(name, null, 3, null, null, sec, 60)

    private fun cardio(name: String, min: Int, speed: Double? = null, incline: Double? = null) =
        PlanItem(name, null, 1, null, null, null, null, min, speed, incline)

    @Test
    fun `exercises are reused by library entry, kind and fixed minutes, else created under the library's name`() {
        val have = listOf(
            Exercise(id = 1, name = "杠铃卧推", type = ExerciseType.WEIGHT, libraryId = "bench-press"),
            Exercise(id = 2, name = "平板支撑", type = ExerciseType.WEIGHT, libraryId = "plank"), // wrong kind for a hold
            Exercise(id = 3, name = "  自创动作 ", type = ExerciseType.WEIGHT),
            Exercise(id = 4, name = "爬坡", type = ExerciseType.CARDIO, libraryId = "treadmill-incline-walk",
                cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1200),
            Exercise(id = 5, name = "爬坡", type = ExerciseType.CARDIO, libraryId = "treadmill-incline-walk",
                cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1800),
            Exercise(id = 6, name = "深蹲", type = ExerciseType.WEIGHT), // no library id: not the library's squat
        )
        val r = resolvePlans(
            listOf(PlanSpec("周四 胸", listOf(lift("卧推"), hold("平板支撑", 60), lift("自创动作"), cardio("爬坡", 30, 4.5, 13.0), lift("深蹲")))),
            have, emptyList(), names,
        )
        val rows = r.plans.single().rows
        assertEquals(ExerciseRef.Existing(1), rows[0].exercise) // 卧推 -> 杠铃卧推 (bench-press)
        assertEquals(ExerciseRef.New(0), rows[1].exercise)
        assertEquals(ExerciseRef.Existing(3), rows[2].exercise) // same name, trimmed, no library
        assertEquals(ExerciseRef.Existing(5), rows[3].exercise) // 30 minutes, not the 20-minute one
        assertEquals(ExerciseRef.New(1), rows[4].exercise)
        assertEquals(
            listOf(
                Exercise(name = "平板支撑", type = ExerciseType.TIMED, libraryId = "plank"),
                Exercise(name = "杠铃深蹲", type = ExerciseType.WEIGHT, libraryId = "squat"),
            ),
            r.newExercises,
        )
        assertEquals(PlanRow(ExerciseRef.Existing(5), 1, null, null, null, null, 4.5, 13.0), rows[3])
        assertEquals(PlanRow(ExerciseRef.New(0), 3, null, null, 60, 60, null, null), rows[1])
    }

    @Test
    fun `new cardio gets the name the plan gave and fixed minutes, once for every plan that uses it`() {
        val r = resolvePlans(
            listOf(PlanSpec("周一", listOf(cardio("爬坡", 25))), PlanSpec("周三", listOf(cardio("爬坡", 25), cardio("椭圆机", 20)))),
            emptyList(), emptyList(), names,
        )
        assertEquals(
            listOf(
                Exercise(name = "爬坡", type = ExerciseType.CARDIO, libraryId = "treadmill-incline-walk",
                    cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1500),
                Exercise(name = "椭圆机", type = ExerciseType.CARDIO, libraryId = "elliptical",
                    cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1200),
            ),
            r.newExercises,
        )
        assertEquals(listOf(ExerciseRef.New(0)), r.plans[0].rows.map { it.exercise })
        assertEquals(listOf(ExerciseRef.New(0), ExerciseRef.New(1)), r.plans[1].rows.map { it.exercise })
    }

    @Test
    fun `cardio saved by name before the library had it is used again, the library's own first`() {
        fun run(id: Long, lib: String?, min: Int) = Exercise(id = id, name = "跑步", type = ExerciseType.CARDIO, libraryId = lib,
            cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = min * 60)
        fun saved(have: List<Exercise>) =
            resolvePlans(listOf(PlanSpec("周一", listOf(cardio("跑步", 30, 10.0)))), have, emptyList(), names)
        assertEquals(ExerciseRef.Existing(1), saved(listOf(run(1, null, 30))).plans.single().rows.single().exercise)
        assertEquals(ExerciseRef.Existing(2), saved(listOf(run(1, null, 30), run(2, "outdoor-run", 30))).plans.single().rows.single().exercise)
        // Another duration is another exercise.
        assertEquals(listOf(run(0, "outdoor-run", 30)), saved(listOf(run(1, null, 20))).newExercises)
    }

    @Test
    fun `a plan with the same name is replaced, empty plans are skipped`() {
        val plans = listOf(Workout(id = 7, name = "周四 腿 "), Workout(id = 8, name = "周五 背"))
        val r = resolvePlans(
            listOf(PlanSpec(" 周四 腿", listOf(lift("深蹲"))), PlanSpec("周六 休息", emptyList()), PlanSpec("  ", listOf(lift("深蹲"))), PlanSpec("周日 新", listOf(lift("深蹲")))),
            emptyList(), plans, names,
        )
        assertEquals(listOf("周四 腿" to 7L, "周日 新" to null), r.plans.map { it.name to it.existingId })
    }

    @Test
    fun `targets out of the web's ranges are dropped, sets default to one`() {
        val r = resolvePlans(
            listOf(PlanSpec("周一", listOf(
                PlanItem("高位下拉", null, 60, 250, 1200.0, null, 4000),
                PlanItem("坐姿划船", null, 4, 10, 52.5, null, 0),
                cardio("跑步机", 30, 0.05, -12.0),
            ))),
            emptyList(), emptyList(), names,
        )
        val (a, b, c) = r.plans.single().rows
        assertEquals(1, a.sets)
        assertNull(a.reps)
        assertNull(a.weightKg)
        assertNull(a.restSeconds)
        assertEquals(PlanRow(b.exercise, 4, 10, 52.5, null, 0, null, null), b)
        assertNull(c.speedKmh)
        assertNull(c.inclinePct)
    }

    @Test
    fun `two entries that are the same exercise become one, as the App opens each once`() {
        val r = resolvePlans(
            listOf(PlanSpec("周一", listOf(lift("卧推", sets = 3, kg = 80.0), lift("杠铃卧推", sets = 2, kg = 60.0), lift("高位下拉")))),
            emptyList(), emptyList(), names,
        )
        val rows = r.plans.single().rows
        assertEquals(2, rows.size)
        assertEquals(5, rows[0].sets)
        assertEquals(80.0, rows[0].weightKg)
        assertEquals(1, r.newExercises.count { it.libraryId == "bench-press" })
    }
}
