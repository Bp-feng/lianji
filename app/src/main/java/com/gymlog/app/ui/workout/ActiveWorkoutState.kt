package com.gymlog.app.ui.workout

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus

class ActiveWorkoutState {
    private val exerciseList = mutableStateListOf<Exercise>()
    private val setsByExercise = mutableMapOf<Long, SnapshotStateList<ExerciseSet>>()

    var version: Int = 0
        private set

    val exercises: List<Exercise> get() = exerciseList

    fun addExercise(exercise: Exercise, sets: List<ExerciseSet>) {
        exerciseList.add(exercise)
        val stateList = mutableStateListOf<ExerciseSet>()
        stateList.addAll(sets)
        setsByExercise[exercise.id] = stateList
        version++
    }

    fun getExerciseSets(exerciseId: Long): SnapshotStateList<ExerciseSet>? {
        return setsByExercise[exerciseId]
    }

    fun getExerciseSetsCopy(exerciseId: Long): List<ExerciseSet> {
        return setsByExercise[exerciseId]?.toList() ?: emptyList()
    }

    fun updateSet(exerciseId: Long, index: Int, updatedSet: ExerciseSet) {
        setsByExercise[exerciseId]?.let { sets ->
            sets[index] = updatedSet
            version++
        }
    }

    /** Reconcile in-place with an externally-updated set list (e.g. a completion made from the watch). */
    fun syncFrom(orderedSets: List<ExerciseSet>) {
        for (updated in orderedSets) {
            val sets = setsByExercise[updated.exerciseId] ?: continue
            val idx = sets.indexOfFirst { it.id == updated.id }
            if (idx >= 0 && sets[idx] != updated) {
                sets[idx] = updated
                version++
            }
        }
    }

    fun addSet(exerciseId: Long, set: ExerciseSet) {
        setsByExercise[exerciseId]?.let { sets ->
            sets.add(set)
            version++
        }
    }

    /**
     * Swaps what's left to do of [oldExerciseId] for [newSets] of [exercise], in the same place:
     * right after the old exercise if it has finished sets to keep, otherwise instead of it.
     */
    fun replacePending(oldExerciseId: Long, exercise: Exercise, newSets: List<ExerciseSet>) {
        val position = exerciseList.indexOfFirst { it.id == oldExerciseId }
        if (position < 0) return
        val stateList = mutableStateListOf<ExerciseSet>()
        stateList.addAll(newSets)
        setsByExercise[exercise.id] = stateList

        val oldSets = setsByExercise.getValue(oldExerciseId)
        oldSets.removeAll { it.status == SetStatus.PENDING }
        if (oldSets.isEmpty()) {
            exerciseList[position] = exercise
            setsByExercise.remove(oldExerciseId)
        } else {
            exerciseList.add(position + 1, exercise)
        }
        version++
    }

    /** Moves the exercise at [from] to [to] (indexes into [exercises]); out of range does nothing. */
    fun move(from: Int, to: Int) {
        if (from == to || from !in exerciseList.indices || to !in exerciseList.indices) return
        exerciseList.add(to, exerciseList.removeAt(from))
        version++
    }

    /** Drops what's left to do of an exercise. With nothing finished either, it leaves the workout. */
    fun removePending(exerciseId: Long) {
        val sets = setsByExercise[exerciseId] ?: return
        sets.removeAll { it.status == SetStatus.PENDING }
        if (sets.isEmpty()) {
            exerciseList.removeAll { it.id == exerciseId }
            setsByExercise.remove(exerciseId)
        }
        version++
    }
}
