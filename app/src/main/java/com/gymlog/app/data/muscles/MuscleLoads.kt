package com.gymlog.app.data.muscles

import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.FIT_CARDIO
import com.gymlog.app.data.library.ExerciseLibrary
import java.time.LocalTime

/**
 * Every workout on the phone (the web's too) as muscle loads: an exercise's muscles from the
 * library (by its name, as 练迹 names it), else spread over its muscle group; cardio by its
 * minutes. A workout counts from when it started; one with no start time from noon of its day.
 */
fun CoreSource.muscleLoads(lib: ExerciseLibrary): List<MuscleLoad> {
    val cardioIds = FIT_CARDIO.entries.groupBy({ it.value }, { it.key }).mapValues { it.value.first() }
    return workouts.map { w ->
        val at = w.createdAt ?: w.date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
        val strength = w.exercises.map { e ->
            val entry = names.libId[e.name]?.let { lib[it] }
            (entry?.let(::muscleWeights) ?: groupWeights(names.group(e))) to
                e.sets.filter { (it.r ?: 0.0) > 0 }.map { setEffort(it.rpe, it.fs) }
        }
        val cardio = w.cardio.map { c ->
            val entry = c.type?.let { t -> cardioIds[t] ?: names.libId[t] }?.let { lib[it] }
            (entry?.let(::muscleWeights) ?: emptyMap()) to listOf((c.min ?: 0.0).coerceAtLeast(0.0) / CARDIO_MINUTES_PER_SET)
        }
        sessionLoad(at, strength + cardio)
    }
}
