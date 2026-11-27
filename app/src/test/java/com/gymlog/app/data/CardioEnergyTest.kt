package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardioEnergyTest {

    private val inclineWalk30 = Exercise(
        id = 1, name = "跑步机坡度走", type = ExerciseType.CARDIO,
        cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1800, libraryId = "treadmill-incline-walk",
    )
    private val run5k = Exercise(
        id = 2, name = "跑步机跑步", type = ExerciseType.CARDIO,
        cardioFixedDimension = CardioFixedDimension.DISTANCE, fixedValue = 5000, libraryId = "treadmill-run",
    )
    private val elliptical = Exercise(id = 3, name = "椭圆机", type = ExerciseType.CARDIO, libraryId = "elliptical")
    private fun set(exerciseId: Long) = ExerciseSet(sessionId = 1, exerciseId = exerciseId, setNumber = 1, status = SetStatus.EASY)

    private fun assertNear(expected: Int, actual: Int?) =
        assertTrue("expected about $expected, got $actual", actual != null && kotlin.math.abs(actual - expected) <= 1)

    @Test
    fun `incline walk uses the ACSM walking equation`() {
        // 4.5 km/h at 13% for 30 min, 81 kg: VO2 = 0.1*75 + 1.8*75*0.13 + 3.5 = 28.55 ml/kg/min.
        val e = CardioEnergy.estimate(inclineWalk30, set(1).copy(speedKmh = 4.5, inclinePct = 13.0), 81.0)
        assertEquals(KcalSource.WALK_EQUATION, e?.source)
        assertNear(330, e?.kcal)
    }

    @Test
    fun `running speed comes from the fixed distance and the time`() {
        // 5 km in 28 min = 178.6 m/min: VO2 = 0.2*178.6 + 3.5 = 39.2 ml/kg/min.
        val e = CardioEnergy.estimate(run5k, set(2).copy(durationSec = 1680), 81.0)
        assertEquals(KcalSource.RUN_EQUATION, e?.source)
        assertNear(424, e?.kcal)
    }

    @Test
    fun `other machines use a MET, a typed number wins, and nothing without weight or time`() {
        assertNear(203, CardioEnergy.estimate(elliptical, set(3).copy(durationSec = 1800), 81.0)?.kcal)
        assertEquals(
            KcalEstimate(300, KcalSource.MEASURED),
            CardioEnergy.estimate(inclineWalk30, set(1).copy(kcal = 300), null),
        )
        assertNull(CardioEnergy.estimate(inclineWalk30, set(1), null))
        assertNull(CardioEnergy.estimate(elliptical, set(3), 81.0))
    }

    @Test
    fun `an incline walk with no incline entered assumes 10 percent`() {
        val none = CardioEnergy.estimate(inclineWalk30, set(1).copy(speedKmh = 4.5), 81.0)!!.kcal
        val ten = CardioEnergy.estimate(inclineWalk30, set(1).copy(speedKmh = 4.5, inclinePct = 10.0), 81.0)!!.kcal
        assertEquals(ten, none)
    }

    @Test
    fun `custom cardio names are classified sensibly`() {
        fun named(n: String) = Exercise(name = n, type = ExerciseType.CARDIO)
        assertEquals(CardioEnergy.Mode.RUN, CardioEnergy.mode(named("户外跑")))
        assertEquals(CardioEnergy.Mode.WALK, CardioEnergy.mode(named("爬坡")))
        assertEquals(CardioEnergy.Mode.OTHER, CardioEnergy.mode(named("游泳")))
        assertEquals(6.0, CardioEnergy.met(named("游泳")), 0.0)
    }

    @Test
    fun `details fill the distance from speed and time, and drop implausible values`() {
        val s = withCardioDetails(inclineWalk30, set(1), speedKmh = 4.5, inclinePct = 13.0, avgHr = 300, kcal = 0)
        assertEquals(2250, s.distanceM)
        assertEquals(13.0, s.inclinePct!!, 0.0)
        assertNull(s.avgHr)
        assertNull(s.kcal)
        // A fixed-distance run keeps the distance as it is.
        assertNull(withCardioDetails(run5k, set(2).copy(durationSec = 1680), 10.7, null, 150, null).distanceM)
    }

    @Test
    fun `estimates are rounded to 5 for display`() {
        assertEquals(listOf(330, 330, 335, 0), listOf(roundKcal(330), roundKcal(332), roundKcal(333), roundKcal(2)))
    }
}
