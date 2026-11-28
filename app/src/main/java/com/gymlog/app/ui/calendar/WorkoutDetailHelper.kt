package com.gymlog.app.ui.calendar

import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.WorkoutSession
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

fun groupSetsByExercise(sets: List<ExerciseSet>): List<Pair<Long, List<ExerciseSet>>> {
    val grouped = linkedMapOf<Long, MutableList<ExerciseSet>>()
    for (set in sets) {
        grouped.getOrPut(set.exerciseId) { mutableListOf() }.add(set)
    }
    return grouped.map { (exerciseId, exerciseSets) -> exerciseId to exerciseSets.toList() }
}

/**
 * [session] moved to [date]: its start and end move by the same number of days at the same clock
 * time in [zone], so the duration and the time of day stay as they were (the web app shows both).
 */
fun movedToDate(session: WorkoutSession, date: LocalDate, zone: ZoneId): WorkoutSession {
    val days = ChronoUnit.DAYS.between(session.date, date)
    if (days == 0L) return session
    fun shift(t: java.time.Instant) = t.atZone(zone).plusDays(days).toInstant()
    return session.copy(date = date, startedAt = shift(session.startedAt), completedAt = session.completedAt?.let(::shift))
}
