package com.gymlog.app.data

import android.content.Context

/** The set whose turn it is: the [number]th of [of] of [exercise], with what is planned for it. */
data class NextSet(val exercise: Exercise, val set: ExerciseSet, val number: Int, val of: Int)

/**
 * A workout in progress as far as its course goes: its exercises in the order they are done, with
 * their sets, supersets and rest times. What the workout screen starts from, and what tells the
 * notifications which set comes next.
 */
class WorkoutFlow(
    val exercises: List<Pair<Exercise, List<ExerciseSet>>>,
    val groupOf: Map<Long, Int> = emptyMap(),
    val restByExercise: Map<Long, Int?> = emptyMap(),
    /** The exercise of the set done last; null before the first. */
    private val lastDone: Long? = null
) {
    private val order = exercises.map { it.first.id }
    private val groups = supersets(order, groupOf)

    private fun progress(ids: List<Long>): List<SupersetProgress> = ids.map { id ->
        val sets = exercises.first { it.first.id == id }.second
        val pending = sets.count { it.status == SetStatus.PENDING }
        SupersetProgress(id, sets.size - pending, pending)
    }

    /**
     * The next set to do: of the exercise done last (in a superset, the one whose turn it is) while it
     * has any left, then of those after it, and of any left out before. Null when all are done.
     */
    fun next(): NextSet? {
        val from = order.indexOf(lastDone).coerceAtLeast(0)
        for (id in order.drop(from) + order.take(from)) {
            val turn = nextInSuperset(progress(groups.firstOrNull { id in it } ?: listOf(id))) ?: continue
            val (exercise, sets) = exercises.first { it.first.id == turn }
            val index = sets.indexOfFirst { it.status == SetStatus.PENDING }
            return NextSet(exercise, sets[index], index + 1, sets.size)
        }
        return null
    }

    /** Whether rest follows the set of [exerciseId] just done: always, but in a superset only after the round. */
    fun restsAfter(exerciseId: Long): Boolean =
        groups.firstOrNull { exerciseId in it }?.let { roundFinished(progress(it), exerciseId) } ?: true
}

/** [session] as it is in the database, in the order and with the supersets and rests the user gave it. */
suspend fun GymLogDatabase.workoutFlow(context: Context, session: WorkoutSession): WorkoutFlow {
    val extras = SessionExtras(context)
    val timed = lianjiDao().timedSetsOf(session.id)
    // An exercise's place is its lowest set id, unless it was moved; a workout from the web, as the web lists it.
    val natural = timed.sortedBy { it.set.id }.map { it.set.exerciseId }.distinct()
    val saved = extras.order(session.id) ?: if (session.source == "web") loggedOrder(timed) else null
    val sets = timed.map { it.set }.groupBy { it.exerciseId }
    return WorkoutFlow(
        exercises = orderedExerciseIds(natural, saved).mapNotNull { id ->
            exerciseDao().getById(id)?.let { it to sets.getValue(id).sortedBy(ExerciseSet::setNumber) }
        },
        groupOf = extras.groups(session.id) ?: session.workoutId?.let { PlanSupersets(context).groups(it) } ?: emptyMap(),
        restByExercise = session.workoutId?.let { restTimesFor(workoutDao().getExercisesForWorkout(it)) }.orEmpty() + extras.rests(session.id),
        lastDone = timed.filter { it.set.status != SetStatus.PENDING }.maxByOrNull { it.changedAt ?: 0L }?.set?.exerciseId
    )
}
