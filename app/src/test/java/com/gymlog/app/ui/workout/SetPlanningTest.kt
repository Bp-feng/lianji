package com.gymlog.app.ui.workout

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SetStatus
import com.gymlog.app.ui.workouts.DEFAULT_HOLD_SECONDS
import org.junit.Assert.assertEquals
import org.junit.Test

class SetPlanningTest {

    private val bench = Exercise(id = 1, name = "Bench", type = ExerciseType.WEIGHT)
    private val plank = Exercise(id = 2, name = "Plank", type = ExerciseType.TIMED)
    private val run5k = Exercise(
        id = 3, name = "Run", type = ExerciseType.CARDIO,
        cardioFixedDimension = CardioFixedDimension.DISTANCE, fixedValue = 5000
    )
    private val row30 = Exercise(
        id = 4, name = "Row", type = ExerciseType.CARDIO,
        cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1800
    )
    private val legacy = Exercise(id = 5, name = "Old", type = ExerciseType.CARDIO)

    private fun set(
        n: Int,
        status: SetStatus = SetStatus.EASY,
        kg: Double? = null,
        reps: Int? = null,
        distance: Int? = null,
        seconds: Int? = null
    ) = ExerciseSet(
        sessionId = 9, exerciseId = 1, setNumber = n, weightKg = kg, repsCompleted = reps,
        distanceM = distance, durationSec = seconds, status = status
    )

    @Test
    fun `identical consecutive sets become one run`() {
        val runs = lastPerformanceRuns(listOf(set(1, kg = 60.0, reps = 8), set(2, kg = 60.0, reps = 8), set(3, kg = 60.0, reps = 8)))
        assertEquals(listOf(SetRun(60.0, 8, null, null, 3)), runs)
    }

    @Test
    fun `different sets stay apart and keep their order`() {
        val runs = lastPerformanceRuns(
            listOf(set(1, kg = 60.0, reps = 8), set(2, kg = 65.0, reps = 6), set(3, kg = 65.0, reps = 6), set(4, kg = 60.0, reps = 8))
        )
        assertEquals(
            listOf(SetRun(60.0, 8, null, null, 1), SetRun(65.0, 6, null, null, 2), SetRun(60.0, 8, null, null, 1)),
            runs
        )
    }

    @Test
    fun `only sets actually done count, and a set cut short counts as what it was`() {
        val runs = lastPerformanceRuns(
            listOf(
                set(1, SetStatus.HARD, kg = 60.0, reps = 8),
                set(2, SetStatus.PARTIAL, kg = 60.0, reps = 5),
                set(3, SetStatus.FAILED, kg = 60.0, reps = 0),
                set(4, SetStatus.PENDING, kg = 60.0, reps = 8)
            )
        )
        assertEquals(listOf(SetRun(60.0, 8, null, null, 1), SetRun(60.0, 5, null, null, 1)), runs)
    }

    @Test
    fun `no sets done gives no runs`() {
        assertEquals(emptyList<SetRun>(), lastPerformanceRuns(listOf(set(1, SetStatus.PENDING, kg = 60.0, reps = 8))))
    }

    @Test
    fun `first time without a plan uses defaults`() {
        assertEquals(SetTargets(count = 3, reps = 8, weightKg = null), targetsWithoutPlan(bench, emptyList(), null))
        assertEquals(SetTargets(count = 3, durationSec = DEFAULT_HOLD_SECONDS), targetsWithoutPlan(plank, emptyList(), null))
    }

    @Test
    fun `without a plan repeats last time's sets and takes the weight suggestion`() {
        val last = listOf(
            set(1, kg = 60.0, reps = 10),
            set(2, SetStatus.PARTIAL, kg = 60.0, reps = 6),
            set(3, SetStatus.PENDING, kg = 60.0, reps = 12)
        )
        assertEquals(SetTargets(count = 2, reps = 10, weightKg = 62.5), targetsWithoutPlan(bench, last, 62.5))
    }

    @Test
    fun `timed without a plan repeats the longest hold`() {
        val last = listOf(set(1, seconds = 40), set(2, SetStatus.PARTIAL, seconds = 25))
        assertEquals(SetTargets(count = 2, durationSec = 40), targetsWithoutPlan(plank, last, null))
    }

    @Test
    fun `new sets are pending, numbered from 1 and belong to the session`() {
        val sets = newSets(bench, 7, SetTargets(count = 3, reps = 8, weightKg = 60.0), null)
        assertEquals(listOf(1, 2, 3), sets.map { it.setNumber })
        sets.forEach {
            assertEquals(7L, it.sessionId)
            assertEquals(1L, it.exerciseId)
            assertEquals(SetStatus.PENDING, it.status)
            assertEquals(60.0, it.weightKg!!, 0.0)
            assertEquals(8, it.repsCompleted)
        }
    }

    @Test
    fun `new timed sets prefer the target, then last time, then the default`() {
        val last = set(1, seconds = 40)
        assertEquals(45, newSets(plank, 7, SetTargets(1, durationSec = 45), last).single().durationSec)
        assertEquals(40, newSets(plank, 7, SetTargets(1), last).single().durationSec)
        assertEquals(DEFAULT_HOLD_SECONDS, newSets(plank, 7, SetTargets(1), null).single().durationSec)
    }

    @Test
    fun `new cardio sets only fill the variable dimension`() {
        val last = set(1, distance = 7000, seconds = 1500)
        val fixedDistance = newSets(run5k, 7, SetTargets(1), last).single()
        assertEquals(1500, fixedDistance.durationSec)
        assertEquals(null, fixedDistance.distanceM)
        val fixedTime = newSets(row30, 7, SetTargets(1), last).single()
        assertEquals(7000, fixedTime.distanceM)
        assertEquals(null, fixedTime.durationSec)
    }

    @Test
    fun `legacy cardio prefers last time over the target`() {
        val targets = SetTargets(1, distanceM = 2000, durationSec = 600)
        val fresh = newSets(legacy, 7, targets, null).single()
        assertEquals(2000, fresh.distanceM)
        assertEquals(600, fresh.durationSec)
        val again = newSets(legacy, 7, targets, set(1, distance = 3000, seconds = 900)).single()
        assertEquals(3000, again.distanceM)
        assertEquals(900, again.durationSec)
    }
}
