package com.gymlog.app.data.records

import com.gymlog.app.data.core.CoreBody
import com.gymlog.app.data.core.CoreExercise
import com.gymlog.app.data.core.CoreProfile
import com.gymlog.app.data.core.CoreSet
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.core.LianjiNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

// Cases after openGym's strength-level.test.js and bodyweight.test.js (AGPL-3.0).
class StrengthLevelTest {
    private val d = LocalDate.of(2026, 12, 1)

    @Test
    fun `levels by ratio, eased from 40`() {
        assertEquals(0, levelAt(0.6, thresholdsFor(StandardLift.BENCH, false, 30)))
        assertEquals(2, levelAt(1.0, thresholdsFor(StandardLift.BENCH, false, 30)))
        assertEquals(4, levelAt(2.1, thresholdsFor(StandardLift.BENCH, false, null)))
        assertEquals(1.13, ageCoefficient(50), 1e-9)
        assertEquals(1.0, ageCoefficient(35), 0.0)
        assertEquals(1.246, ageCoefficient(57), 1e-3)
        // A 60-year-old's 1.3 × squat is graded like a 40-year-old's 1.69 ×.
        assertEquals(1.731, thresholdsFor(StandardLift.SQUAT, false, 60)[3], 1e-3)
        assertEquals(listOf(0.25, 0.5, 0.75, 1.0, 1.5), thresholdsFor(StandardLift.BENCH, true, null))
    }

    @Test
    fun `body weight between weigh-ins, else the nearest within 30 days`() {
        val log = listOf(CoreBody(d, 80.0), CoreBody(d.plusDays(10), 78.0))
        assertEquals(79.0, bodyweightAt(log, d.plusDays(5))!!, 1e-9)
        assertEquals(78.0, bodyweightAt(log, d.plusDays(30))!!, 1e-9)
        assertNull(bodyweightAt(log, d.plusDays(60)))
        assertEquals(78.0, bodyweightAt(log, d.plusDays(60), null)!!, 1e-9)
    }

    @Test
    fun `the workout with the best ratio sets the level, the next one for today's weight`() {
        val log = listOf(CoreBody(d, 80.0), CoreBody(d.plusDays(20), 70.0))
        val pts = listOf(LiftBest(d, 84.0, 70.0, 6), LiftBest(d.plusDays(20), 80.0, 70.0, 4))
        val lv = strengthLevel(StandardLift.BENCH, pts, log, female = false, age = 30, today = d.plusDays(21))!!
        // 80 / 70 = 1.14 beats 84 / 80 = 1.05: 中级.
        assertEquals(2, lv.level)
        assertEquals(1.14, lv.ratio, 1e-9)
        assertEquals(LocalDate.of(2026, 12, 21), lv.point.date)
        assertEquals(3, lv.next!!.level)
        assertEquals(105.0, lv.next!!.e1rmKg, 1e-9)
        assertTrue(!lv.approx)
    }

    @Test
    fun `high-bar and low-bar squats count as the squat`() {
        val names = LianjiNames.parse(File("src/main/assets/lianji-names.json").readText())
        fun day(n: Long, name: String, kg: Double) =
            CoreWorkout(d.plusDays(n), exercises = listOf(CoreExercise(name, sets = listOf(CoreSet(kg, 5.0)))))
        val src = CoreSource(
            workouts = listOf(day(0, "杠铃深蹲", 100.0), day(2, "低杠深蹲", 130.0), day(4, "高杠深蹲", 120.0), day(6, "前蹲", 140.0)),
            body = listOf(CoreBody(d, 80.0)), meals = emptyList(), profile = CoreProfile(), today = d.plusDays(7), names = names,
        )
        assertEquals(listOf(100.0, 130.0, 120.0), src.liftPoints(StandardLift.SQUAT).map { it.w })
        val squat = src.strengthLevels().single { it.lift == StandardLift.SQUAT }
        assertEquals(130.0, squat.point.w, 0.0)
        assertEquals(StandardLift.SQUAT, StandardLift.of("low-bar-squat"))
        assertEquals(StandardLift.SQUAT, StandardLift.of("high-bar-squat"))
    }

    @Test
    fun `nothing without a weigh-in, an approximation when none is near`() {
        val pts = listOf(LiftBest(d, 100.0, 90.0, 3))
        assertNull(strengthLevel(StandardLift.SQUAT, pts, emptyList(), false, null, d))
        val far = strengthLevel(StandardLift.SQUAT, pts, listOf(CoreBody(d.minusDays(90), 80.0)), false, null, d)!!
        assertTrue(far.approx)
        assertEquals(1, far.level)
        assertEquals(StandardLift.DB_CURL, StandardLift.of("biceps-curl"))
        assertNull(StandardLift.of("cable-crossover"))
    }
}
