package com.gymlog.app.data.records

import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.core.e1rm
import com.gymlog.app.data.tr
import kotlin.math.roundToInt

// Records on the set itself: the trophy a set earns the moment it is ticked, the same mark on that
// set in a finished workout, and the line before a set that says how close it is to one.
//
// Ported from openGym's frontend/src/lib/set-records.js (Copyright (C) 2026 Duarte Santos,
// AGPL-3.0, https://github.com/DuarteSantos8/openGym), cut down to what 练迹 logs: no assistance
// machines, no per-side rows, no rest-pause or cluster sets. The 1RM is 总览's (Epley, 12 reps at most).
//
// Four kinds, kept apart because they are different claims:
//   WEIGHT  the heaviest load ever.
//   REPS    the most reps at this weight or heavier. Only once there is something at that weight to
//           beat: a weight never lifted before is a weight record, not a rep record.
//   E1RM    the best estimated 1RM.
//   VOLUME  the biggest single set, weight × reps.
// A set is held against the sets before its workout plus the sets before it in that workout, so set 3
// can beat set 2 and both keep the trophy they earned. An exercise logged for the first time sets no
// records: everything would be one, which says nothing. A set at 0 kg (bodyweight) has only the reps
// record, against other sets at 0 kg.

enum class RecordKind { WEIGHT, REPS, E1RM, VOLUME }

/** One done set as the records read it. */
data class LiftPoint(val weightKg: Double, val reps: Int)

/** What the history holds for one exercise. */
data class RecordBaseline(
    val weightKg: Double = 0.0,
    val e1rm: Double = 0.0,
    val volume: Double = 0.0,
    val points: List<LiftPoint> = emptyList(),
) {
    val any: Boolean get() = points.isNotEmpty()
}

private const val EPS = 1e-9
private val DONE = setOf(SetStatus.EASY, SetStatus.HARD, SetStatus.PARTIAL)

/** A set the records count: done (a failed one says nothing about what was lifted) and with reps. */
fun countsForRecords(set: ExerciseSet): Boolean = set.status in DONE && (set.repsCompleted ?: 0) > 0

private fun pointOf(set: ExerciseSet) = LiftPoint((set.weightKg ?: 0.0).coerceAtLeast(0.0), set.repsCompleted ?: 0)

/** The baseline from an exercise's earlier sets (any order); sets that don't count are skipped. */
fun recordBaseline(history: List<ExerciseSet>): RecordBaseline =
    history.filter(::countsForRecords).fold(RecordBaseline()) { base, set -> fold(base, pointOf(set)) }

/** The most reps the baseline holds at [weightKg] or heavier, or null when nothing was done there. */
fun repsRecordAt(base: RecordBaseline, weightKg: Double): Int? = base.points
    .filter { it.weightKg >= weightKg - EPS && (it.weightKg > 0) == (weightKg > 0) }
    .maxOfOrNull { it.reps }

/** The kinds of record [weightKg] × [reps] sets against [base], in [RecordKind] order. */
fun recordKindsOf(weightKg: Double, reps: Int, base: RecordBaseline): List<RecordKind> {
    if (!base.any || reps <= 0) return emptyList()
    val kinds = mutableListOf<RecordKind>()
    if (weightKg > 0 && base.weightKg > 0 && weightKg > base.weightKg + EPS) kinds += RecordKind.WEIGHT
    val rec = repsRecordAt(base, weightKg)
    if (rec != null && reps > rec) kinds += RecordKind.REPS
    if (weightKg > 0) {
        val est = e1rm(weightKg, reps.toDouble())
        if (est > 0 && base.e1rm > 0 && est > base.e1rm + EPS) kinds += RecordKind.E1RM
        if (base.volume > 0 && weightKg * reps > base.volume + EPS) kinds += RecordKind.VOLUME
    }
    return kinds
}

/** The baseline with one more done set folded in, for the sets after it. */
private fun fold(base: RecordBaseline, p: LiftPoint): RecordBaseline = base.copy(
    weightKg = maxOf(base.weightKg, p.weightKg),
    e1rm = maxOf(base.e1rm, e1rm(p.weightKg, p.reps.toDouble())),
    volume = maxOf(base.volume, p.weightKg * p.reps),
    points = base.points + p,
)

/** [base] with [sets]' done ones folded in: what the next set of a workout is held against. */
fun RecordBaseline.plus(sets: List<ExerciseSet>): RecordBaseline =
    sets.filter(::countsForRecords).fold(this) { b, set -> fold(b, pointOf(set)) }

/**
 * The record kinds of every set of one exercise in one workout, by index: as long as [sets], each
 * empty for none. The sets are taken in their order, each held against [base] and the done sets above it.
 */
fun entryRecords(sets: List<ExerciseSet>, base: RecordBaseline): List<List<RecordKind>> {
    if (!base.any) return sets.map { emptyList() }
    var running = base
    return sets.map { set ->
        if (!countsForRecords(set)) return@map emptyList()
        val p = pointOf(set)
        recordKindsOf(p.weightKg, p.reps, running).also { running = fold(running, p) }
    }
}

/** How a planned set stands against the records before it is done. */
data class RecordHint(
    /** Its estimated 1RM as a share of the best one, whole percent; null without one. */
    val pct: Int?,
    /** Reps beyond the planned ones that would make a rep record at this weight; null when there is none to beat. */
    val moreReps: Int?,
    /** The kinds it would set as planned. */
    val record: List<RecordKind>,
)

/** The line before a set planned at [weightKg] × [reps], or null when there is nothing honest to say. */
fun recordHint(weightKg: Double, reps: Int, base: RecordBaseline): RecordHint? {
    if (!base.any || reps <= 0) return null
    val record = recordKindsOf(weightKg, reps, base)
    val est = if (weightKg > 0) e1rm(weightKg, reps.toDouble()) else 0.0
    val pct = if (est > 0 && base.e1rm > 0) (est / base.e1rm * 100).roundToInt() else null
    val rec = repsRecordAt(base, weightKg)
    val moreReps = if (rec != null && reps <= rec) rec + 1 - reps else null
    if (pct == null && moreReps == null && record.isEmpty()) return null
    return RecordHint(pct, moreReps, record)
}

/** The hint in words, or null. */
fun recordHintText(hint: RecordHint?): String? {
    if (hint == null) return null
    val parts = mutableListOf<String>()
    when {
        RecordKind.WEIGHT in hint.record -> parts += tr("比以往都重，量力而行", "Heavier than ever. No pressure.", "Più pesante che mai. Nessuna pressione.")
        RecordKind.REPS in hint.record -> parts += tr("做到这些次数就是纪录", "These reps would be a record", "Queste ripetizioni sarebbero un record")
        hint.moreReps != null -> parts += tr(
            "这个重量再多 ${hint.moreReps} 次就破纪录",
            if (hint.moreReps == 1) "1 more rep for a record at this weight" else "${hint.moreReps} more reps for a record at this weight",
            if (hint.moreReps == 1) "1 ripetizione in più per un record a questo peso" else "${hint.moreReps} ripetizioni in più per un record a questo peso",
        )
    }
    if (hint.pct != null) {
        parts += if (hint.pct > 100) tr("超过最好的预估 1RM", "Beats your best e1RM", "Supera il tuo miglior 1RM stimato") else tr("最好预估 1RM 的 ${hint.pct}%", "${hint.pct}% of your best e1RM", "${hint.pct}% del tuo miglior 1RM stimato")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** A record kind's name. */
fun recordName(kind: RecordKind): String = when (kind) {
    RecordKind.WEIGHT -> tr("最大重量", "Heaviest", "Il più pesante")
    RecordKind.REPS -> tr("该重量最多次数", "Most reps at this weight", "Più ripetizioni a questo peso")
    RecordKind.E1RM -> tr("预估 1RM", "Best e1RM", "Miglior 1RM stimato")
    RecordKind.VOLUME -> tr("单组容量", "Biggest set", "Serie con più volume")
}

/** "新纪录：最大重量 · 预估 1RM". */
fun recordsLine(kinds: List<RecordKind>): String =
    tr("新纪录：", "New record: ", "Nuovo record: ") + kinds.joinToString(" · ") { recordName(it) }
