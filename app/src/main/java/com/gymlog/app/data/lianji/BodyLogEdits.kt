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

/**
 * The body data form saved for [date], as the web page's saveBody: a blank field keeps what that day
 * already had, steps are rounded, notes are at most 200 characters. Null if none of the four
 * measurements is given (the form needs at least one).
 */
fun bodyFormSave(
    old: BodyLog?, date: LocalDate, weight: Double?, bodyFat: Double?, waist: Double?, steps: Double?, notes: String, now: Long,
): BodyLog? {
    if (weight == null && bodyFat == null && waist == null && steps == null) return null
    val prev = old?.takeUnless { it.deleted }
    return BodyLog(
        date = date,
        weightKg = weight ?: prev?.weightKg,
        bodyFatPct = bodyFat ?: prev?.bodyFatPct,
        waistCm = waist ?: prev?.waistCm,
        steps = steps?.let { Math.round(it).toInt() } ?: prev?.steps,
        notes = notes.trim().take(200).ifEmpty { prev?.notes.orEmpty() }.ifEmpty { null },
        modifiedAt = newer(old, now),
        dirty = true,
    )
}

/** [date] taken out of the body log; kept as a deletion until the server has it. */
fun bodyDelete(old: BodyLog?, now: Long): BodyLog? =
    old?.takeUnless { it.deleted }?.copy(deleted = true, dirty = true, modifiedAt = newer(old, now))

private fun newer(old: BodyLog?, at: Long) = if (old == null) at else maxOf(at, old.modifiedAt + 1)
