package com.gymlog.app.data.plan

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.Workout
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.LJ2FIT_CARDIO
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.PlanSpec

// The AI's plans written straight into the phone's plans, by the rules the web page uses to write
// them to the cloud (savePlans and ensureExercise in 网页版/lianji-web/cloud.js), so a plan comes out
// the same whichever side saved it. Worked out here without the database; LianjiDao.savePlans
// applies it in one transaction.

/** The exercise a plan entry uses: one already on the phone, or one the save adds. */
sealed interface ExerciseRef {
    data class Existing(val id: Long) : ExerciseRef
    data class New(val index: Int) : ExerciseRef
}

/** One entry of a saved plan, with its targets as the web page would store them. */
data class PlanRow(
    val exercise: ExerciseRef,
    val sets: Int,
    val reps: Int?,
    val weightKg: Double?,
    val durationSec: Int?,
    val restSeconds: Int?,
    val speedKmh: Double?,
    val inclinePct: Double?,
)

/** A plan to write: a new one, or [existingId]'s entries replaced. */
data class ResolvedPlan(val name: String, val existingId: Long?, val rows: List<PlanRow>)

data class ResolvedSave(val newExercises: List<Exercise>, val plans: List<ResolvedPlan>)

private fun within(v: Double?, lo: Double, hi: Double): Double? = v?.takeIf { it.isFinite() && it >= lo && it <= hi }
private fun int(v: Number?, lo: Int, hi: Int): Int? = within(v?.toDouble(), lo.toDouble(), hi.toDouble())?.let { jsRound(it).toInt() }
private fun norm(s: String) = s.trim().lowercase()

/**
 * What saving [plans] does to the phone's [exercises] and [workouts] (plans):
 * - a plan with the same name (trimmed) gets its entries replaced, others are added; plans
 *   without entries are skipped, the history is never touched;
 * - each entry uses an exercise of the same kind (lift, timed hold, cardio of the same fixed
 *   minutes) from the same library entry, or without one and with the same name ignoring case
 *   (cardio falls back to that too); otherwise a new one under the library's name (卧推 -> 杠铃卧推);
 * - targets out of range are dropped, as on the web.
 * One difference from the web: the App opens each exercise once in a workout, so two entries of a
 * plan that come out as the same exercise become one with their sets added.
 */
fun resolvePlans(plans: List<PlanSpec>, exercises: List<Exercise>, workouts: List<Workout>, names: LianjiNames): ResolvedSave {
    val added = mutableListOf<Exercise>()

    fun ensureExercise(kind: ExerciseType, given: String, libraryId: String?, fixedSec: Int?): ExerciseRef {
        val name = if (kind != ExerciseType.CARDIO) names.canon(given) else given
        val lib = libraryId ?: (if (kind == ExerciseType.CARDIO) LJ2FIT_CARDIO else names.libId)[name]
        fun same(x: Exercise) = x.type == kind &&
            (if (fixedSec != null) x.cardioFixedDimension == CardioFixedDimension.TIME && x.fixedValue == fixedSec else x.cardioFixedDimension == null)
        fun named(x: Exercise) = same(x) && x.libraryId == null && norm(x.name) == norm(name)
        fun fits(x: Exercise) = if (lib != null) same(x) && x.libraryId == lib else named(x)
        exercises.firstOrNull(::fits)?.let { return ExerciseRef.Existing(it.id) }
        // Cardio saved before the library had an entry for it (跑步) has only its name.
        if (kind == ExerciseType.CARDIO) exercises.firstOrNull(::named)?.let { return ExerciseRef.Existing(it.id) }
        added.indexOfFirst(::fits).takeIf { it >= 0 }?.let { return ExerciseRef.New(it) }
        added += Exercise(
            name = name.take(80),
            type = kind,
            libraryId = lib,
            cardioFixedDimension = if (fixedSec != null) CardioFixedDimension.TIME else null,
            fixedValue = fixedSec,
        )
        return ExerciseRef.New(added.size - 1)
    }

    val out = plans.mapNotNull { p ->
        val name = p.name.trim().take(80)
        if (name.isEmpty() || p.items.isEmpty()) return@mapNotNull null
        val rows = mutableListOf<PlanRow>()
        for (e in p.items) {
            val cardio = e.cardioMin != null
            val timed = !cardio && e.durationSec != null
            val ref = when {
                cardio -> ensureExercise(ExerciseType.CARDIO, e.name, e.libraryId, jsRound(e.cardioMin!! * 60.0).toInt())
                timed -> ensureExercise(ExerciseType.TIMED, e.name, e.libraryId, null)
                else -> ensureExercise(ExerciseType.WEIGHT, e.name, e.libraryId, null)
            }
            val row = PlanRow(
                exercise = ref,
                sets = int(e.sets, 1, 50) ?: 1,
                reps = if (cardio || timed) null else int(e.reps, 1, 200),
                weightKg = if (cardio || timed) null else within(e.weightKg, 0.0, 1000.0),
                durationSec = if (timed) int(e.durationSec, 1, 3600) else null,
                restSeconds = int(e.restSeconds, 0, 3600),
                speedKmh = if (cardio) within(e.speedKmh, 0.1, 40.0) else null,
                inclinePct = if (cardio) within(e.inclinePct, -10.0, 40.0) else null,
            )
            val at = rows.indexOfFirst { it.exercise == ref }
            if (at >= 0) rows[at] = rows[at].copy(sets = minOf(50, rows[at].sets + row.sets)) else rows += row
        }
        ResolvedPlan(name, workouts.firstOrNull { it.name.trim() == name }?.id, rows)
    }
    return ResolvedSave(added, out)
}
