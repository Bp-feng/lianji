package com.gymlog.app.ui.workout

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.SetStatus
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ActiveWorkoutStateTest {

    private lateinit var state: ActiveWorkoutState

    private val squat = Exercise(id = 1L, name = "Squat", type = ExerciseType.WEIGHT)
    private val rowing = Exercise(
        id = 2L,
        name = "Rowing",
        type = ExerciseType.CARDIO,
        cardioFixedDimension = CardioFixedDimension.TIME,
        fixedValue = 1800
    )

    private fun weightSet(id: Long, exerciseId: Long, setNumber: Int, weight: Double, reps: Int) =
        ExerciseSet(
            id = id,
            sessionId = 1L,
            exerciseId = exerciseId,
            setNumber = setNumber,
            weightKg = weight,
            repsCompleted = reps,
            status = SetStatus.PENDING
        )

    private fun cardioSet(id: Long, exerciseId: Long, setNumber: Int, distance: Int) =
        ExerciseSet(
            id = id,
            sessionId = 1L,
            exerciseId = exerciseId,
            setNumber = setNumber,
            distanceM = distance,
            status = SetStatus.PENDING
        )

    @Before
    fun setUp() {
        state = ActiveWorkoutState()
        state.addExercise(
            squat,
            listOf(
                weightSet(1L, 1L, 1, 60.0, 8),
                weightSet(2L, 1L, 2, 60.0, 8)
            )
        )
        state.addExercise(
            rowing,
            listOf(cardioSet(3L, 2L, 1, 8500))
        )
    }

    @Test
    fun `updating set status returns new snapshot with change applied`() {
        val original = state.getExerciseSets(squat.id)!!
        val updated = original[0].copy(status = SetStatus.EASY)

        state.updateSet(squat.id, 0, updated)

        val afterUpdate = state.getExerciseSets(squat.id)!!
        assertEquals(SetStatus.EASY, afterUpdate[0].status)
    }

    @Test
    fun `updating set status does not affect other sets`() {
        val original = state.getExerciseSets(squat.id)!!
        val updated = original[0].copy(status = SetStatus.FAILED)

        state.updateSet(squat.id, 0, updated)

        val afterUpdate = state.getExerciseSets(squat.id)!!
        assertEquals(SetStatus.PENDING, afterUpdate[1].status)
    }

    @Test
    fun `updating weight returns new snapshot with weight changed`() {
        val original = state.getExerciseSets(squat.id)!!
        val updated = original[0].copy(weightKg = 65.0)

        state.updateSet(squat.id, 0, updated)

        val afterUpdate = state.getExerciseSets(squat.id)!!
        assertEquals(65.0, afterUpdate[0].weightKg!!, 0.01)
    }

    @Test
    fun `updating reps returns new snapshot with reps changed`() {
        val original = state.getExerciseSets(squat.id)!!
        val updated = original[0].copy(repsCompleted = 10)

        state.updateSet(squat.id, 0, updated)

        val afterUpdate = state.getExerciseSets(squat.id)!!
        assertEquals(10, afterUpdate[0].repsCompleted)
    }

    @Test
    fun `adding a set increases set count`() {
        val countBefore = state.getExerciseSets(squat.id)!!.size

        state.addSet(squat.id, weightSet(10L, 1L, 3, 60.0, 8))

        val countAfter = state.getExerciseSets(squat.id)!!.size
        assertEquals(countBefore + 1, countAfter)
    }

    @Test
    fun `state version increments on update`() {
        val versionBefore = state.version

        val sets = state.getExerciseSets(squat.id)!!
        state.updateSet(squat.id, 0, sets[0].copy(status = SetStatus.EASY))

        assertEquals(versionBefore + 1, state.version)
    }

    @Test
    fun `state version increments on add set`() {
        val versionBefore = state.version

        state.addSet(squat.id, weightSet(10L, 1L, 3, 60.0, 8))

        assertEquals(versionBefore + 1, state.version)
    }

    @Test
    fun `exercises list returns all exercises in order`() {
        val exercises = state.exercises
        assertEquals(2, exercises.size)
        assertEquals("Squat", exercises[0].name)
        assertEquals("Rowing", exercises[1].name)
    }

    private val press = Exercise(id = 3L, name = "Leg press", type = ExerciseType.WEIGHT)

    @Test
    fun `swapping an exercise with nothing done takes its place`() {
        val pressSets = listOf(weightSet(1L, 3L, 1, 100.0, 10), weightSet(2L, 3L, 2, 100.0, 10))

        state.replacePending(squat.id, press, pressSets)

        assertEquals(listOf("Leg press", "Rowing"), state.exercises.map { it.name })
        assertEquals(pressSets, state.getExerciseSets(press.id)!!.toList())
        assertEquals(null, state.getExerciseSets(squat.id))
    }

    @Test
    fun `swapping keeps the finished sets and goes right after them`() {
        val done = state.getExerciseSets(squat.id)!![0].copy(status = SetStatus.EASY)
        state.updateSet(squat.id, 0, done)

        state.replacePending(squat.id, press, listOf(weightSet(2L, 3L, 1, 100.0, 10)))

        assertEquals(listOf("Squat", "Leg press", "Rowing"), state.exercises.map { it.name })
        assertEquals(listOf(done), state.getExerciseSets(squat.id)!!.toList())
        assertEquals(1, state.getExerciseSets(press.id)!!.size)
    }

    @Test
    fun `removing an exercise with nothing done takes it out of the workout`() {
        state.removePending(squat.id)

        assertEquals(listOf("Rowing"), state.exercises.map { it.name })
        assertEquals(null, state.getExerciseSets(squat.id))
    }

    @Test
    fun `removing keeps an exercise with finished sets, without the rest`() {
        val done = state.getExerciseSets(squat.id)!![0].copy(status = SetStatus.HARD)
        state.updateSet(squat.id, 0, done)

        state.removePending(squat.id)

        assertEquals(listOf("Squat", "Rowing"), state.exercises.map { it.name })
        assertEquals(listOf(done), state.getExerciseSets(squat.id)!!.toList())
    }

    @Test
    fun `exercises move up and down, sets going with them`() {
        state = ActiveWorkoutState()
        val bench = Exercise(id = 3L, name = "Bench", type = ExerciseType.WEIGHT)
        state.addExercise(squat, listOf(weightSet(1, squat.id, 1, 100.0, 5)))
        state.addExercise(rowing, listOf(cardioSet(2, rowing.id, 1, 5000)))
        state.addExercise(bench, listOf(weightSet(3, bench.id, 1, 80.0, 8)))

        state.move(2, 0)
        assertEquals(listOf("Bench", "Squat", "Rowing"), state.exercises.map { it.name })
        assertEquals(80.0, state.getExerciseSets(bench.id)!!.single().weightKg)
        state.move(0, 1)
        assertEquals(listOf("Squat", "Bench", "Rowing"), state.exercises.map { it.name })
        state.move(0, 5) // out of range: nothing
        state.move(-1, 0)
        assertEquals(listOf("Squat", "Bench", "Rowing"), state.exercises.map { it.name })
    }
}
