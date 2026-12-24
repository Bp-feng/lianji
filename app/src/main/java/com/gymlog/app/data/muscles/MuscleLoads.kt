package com.gymlog.app.data.muscles

import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.APP_CARDIO
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import java.time.LocalTime

/** Read-only projection. A workout without a start time counts from local noon. */
fun CoreSource.muscleLoads(lib: ExerciseLibrary): List<MuscleLoad> {
    val cardioIds = APP_CARDIO.entries.groupBy({ it.value }, { it.key }).mapValues { it.value.first() }
    val byName = lib.entries.associateBy { it.name }
    val cache = mutableMapOf<String, PartWeights>()
    fun find(name: String) = lib[names.libId[name.trim()]] ?: byName[name.trim()]
    fun weights(entry: LibraryEntry?, group: String? = null): PartWeights =
        if (entry != null) cache.getOrPut(entry.id) { partWeights(entry) } else splitWeights(groupWeights(group))
    return workouts.map { w ->
        val at = w.createdAt ?: w.date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
        val strength = w.exercises.mapNotNull { e ->
            val entry = lib[e.libraryId] ?: find(e.name)
            if (entry?.category == "stretch") return@mapNotNull null
            val done = e.sets.filter { (it.r ?: 0.0) > 0 }
            ExerciseLoad(weights(entry, names.group(e)), done.size.toDouble(), done.sumOf { setEffort(it.rpe, it.fs) })
        }
        val holds = w.holds.mapNotNull { hold ->
            val entry = lib[hold.libraryId] ?: find(hold.name)
            if (entry?.category == "stretch") return@mapNotNull null
            ExerciseLoad(weights(entry, names.guessGroup(hold.name)), 1.0, setEffort(hold.rpe, hold.status))
        }
        val cardio = w.cardio.map { c ->
            val entry = lib[c.libraryId] ?: c.type?.let { lib[cardioIds[it]] ?: find(it) }
            val count = (c.min ?: 0.0) / CARDIO_MINUTES_PER_SET
            ExerciseLoad(weights(entry), count, count)
        }
        sessionLoad(at, strength + holds + cardio)
    }
}
