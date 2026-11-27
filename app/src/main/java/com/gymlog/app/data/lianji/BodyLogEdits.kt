package com.gymlog.app.data.lianji

import java.time.LocalDate

// The user's own edits to a day of the body log. Each is newer than any version of that day so far
// (so it wins over the server's) and due for upload. Null: nothing to write.

/** [date]'s weight set to [kg], keeping the day's other measurements; null clears the weight. */
fun weightEdit(old: BodyLog?, date: LocalDate, kg: Double?, now: Long): BodyLog? {
    val day = old?.takeUnless { it.deleted }
    if (day == null) return kg?.let { BodyLog(date, weightKg = it, modifiedAt = newer(old, now), dirty = true) }
    if (day.weightKg == kg) return null
    return day.copy(weightKg = kg, modifiedAt = newer(old, now), dirty = true)
}

/** [kg] for [date] unless that day already has a weight. */
fun weightIfMissing(old: BodyLog?, date: LocalDate, kg: Double, modifiedAt: Long): BodyLog? {
    val day = old?.takeUnless { it.deleted }
    if (day?.weightKg != null) return null
    return (day ?: BodyLog(date, modifiedAt = 0, dirty = true)).copy(weightKg = kg, modifiedAt = newer(old, modifiedAt), dirty = true)
}

private fun newer(old: BodyLog?, at: Long) = if (old == null) at else maxOf(at, old.modifiedAt + 1)
