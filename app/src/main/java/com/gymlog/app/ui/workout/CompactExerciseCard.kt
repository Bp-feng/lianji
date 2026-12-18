package com.gymlog.app.ui.workout

import com.gymlog.app.data.plates.plateText
import com.gymlog.app.data.plates.platesFor
import com.gymlog.app.data.records.SetTrend
import com.gymlog.app.data.records.TrendDir
import com.gymlog.app.data.records.trendGlyph
import com.gymlog.app.data.records.trendLabel
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.FitnessCenter
import com.gymlog.app.ui.theme.LocalLianjiColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Edit
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.Section
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.ui.common.CompactField
import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.tr
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.progression.Prescription
import com.gymlog.app.data.records.RecordKind
import com.gymlog.app.data.records.recordName
import com.gymlog.app.data.warmup.WarmupKind
import com.gymlog.app.data.warmup.WarmupSet
import com.gymlog.app.data.warmup.warmupLabel
import com.gymlog.app.data.displayName
import com.gymlog.app.ui.calendar.rememberDateFormatter
import com.gymlog.app.ui.common.HOLD_STEP_SECONDS
import com.gymlog.app.ui.common.MIN_HOLD_SECONDS
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.common.holdText
import com.gymlog.app.ui.common.parseMMSS
import com.gymlog.app.ui.common.stepHold
import com.gymlog.app.ui.common.stepWeight
import com.gymlog.app.ui.theme.SetEasyColor
import com.gymlog.app.ui.theme.SetFailedColor
import com.gymlog.app.ui.theme.SetHardColor
import com.gymlog.app.ui.theme.SetPartialColor
import com.gymlog.app.ui.workouts.DEFAULT_HOLD_SECONDS

/** An exercise's place in its superset, e.g. the 2nd of 3 in superset A; [isNext] when it's its turn. */
data class SupersetTag(val letter: Char, val position: Int, val size: Int, val isNext: Boolean)

// The set rows' columns: number, weight, reps, the circle that logs the set.
private val NUMBER_SIZE = 24.dp
private val TICK_SIZE = 36.dp
private val SET_GAP = 6.dp
/** The weight takes a little more room than the reps: "102.5" against "12". */
private const val WEIGHT_SHARE = 1.15f

@Composable
fun CompactExerciseCard(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    onSetTapped: (Int, ExerciseSet) -> Unit,
    /** Weight exercises: a new weight for set [index] and the sets still to do after it. */
    onWeightChangedFrom: (index: Int, kg: Double) -> Unit,
    onSetUpdated: (Int, ExerciseSet) -> Unit,
    onAddSet: () -> Unit,
    /** Weight exercises: new reps for set [index] and the sets still to do after it. */
    onRepsChangedFrom: (index: Int, reps: Int) -> Unit = { _, _ -> },
    /** Opens the how-to guide; null when the exercise has none. */
    onShowGuide: (() -> Unit)? = null,
    /** Opens the exercise's follow-along videos (and adding one); null leaves them out of the menu. */
    onShowVideos: (() -> Unit)? = null,
    /** Whether it has videos, which puts a tag on the card to open them. */
    hasVideos: Boolean = false,
    /** Timed exercises: new hold time for the sets still to do. */
    onDurationChangedForRemaining: (Int) -> Unit = {},
    /** The exercise's previous session, if any. */
    lastPerformance: LastPerformance? = null,
    /** Swap what's left to do of this exercise for another one. */
    onSwap: () -> Unit = {},
    /** Drop what's left to do of this exercise. */
    onRemove: () -> Unit = {},
    /** From Settings, for cardio kcal estimates. */
    bodyWeightKg: Double? = null,
    /** Weight exercises: what the progression rule suggests (Progression.kt), offered when it differs from what is set. */
    prescription: Prescription? = null,
    /** Puts the suggestion's weight and reps on the sets still to do. */
    onApplyPrescription: (Prescription) -> Unit = {},
    /** Weight exercises: opens the exercise's progression rule; null hides it. */
    onEditRule: (() -> Unit)? = null,
    /** Weight exercises: the records each set beat (SetRecords.kt), by index; empty for none. */
    records: List<List<RecordKind>> = emptyList(),
    /** Weight exercises: how close the next set is to a record, or null. */
    recordHint: String? = null,
    /** Weight exercises: each set against the same set last time (SetTrend.kt), by index; empty for none. */
    trends: List<SetTrend?> = emptyList(),
    /** Weight exercises: the warm-up sets before the work sets (Warmups.kt). */
    warmups: List<WarmupSet> = emptyList(),
    warmupKind: WarmupKind? = null,
    /** Ticks a warm-up done, or back. */
    onWarmupTapped: (WarmupSet) -> Unit = {},
    /** Opens the warm-ups to add or change them; null hides them. */
    onEditWarmups: (() -> Unit)? = null,
    /** With none, offer a button to add them before the first set (else they're only in the menu). */
    offerWarmups: Boolean = false,
    /** Set when it's done in turn with other exercises. */
    superset: SupersetTag? = null,
    /** Whether it's in a superset with the exercise after it; null when there is none after it. */
    joinedToNext: Boolean? = null,
    onToggleJoin: () -> Unit = {},
    /** Weight exercises: the heaviest it was done with before this workout, shown as a tag. */
    bestKg: Double? = null,
    /** Folded to one line (the name, the plan, the sets done), for the exercises not being done now; a tap opens it. */
    collapsed: Boolean = false,
    onExpand: () -> Unit = {},
) {
    val c = LocalLianjiColors.current
    val supersetText = superset?.let {
        val place = stringResource(R.string.superset_place, it.letter.toString(), it.position, it.size)
        if (it.isNext) stringResource(R.string.superset_turn, place) else place
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = c.card,
        contentColor = c.label,
        // The one whose turn it is in a superset.
        border = if (superset?.isNext == true) BorderStroke(2.dp, c.accent) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (collapsed) {
            CollapsedExercise(exercise, sets, collapsedSummary(exercise, sets, bodyWeightKg), supersetText, onExpand)
            return@Surface
        }
        val header: @Composable (String?) -> Unit = { summary ->
            ExerciseHeader(
                exercise, sets, summary, supersetText, bestKg, lastPerformance, onShowGuide, onShowVideos, hasVideos,
                onSwap, onRemove, joinedToNext, onToggleJoin, onEditRule, onEditWarmups
            )
        }
        Column(modifier = Modifier.padding(14.dp)) {
            if (exercise.type == ExerciseType.TIMED) {
                TimedExerciseContent(
                    exercise = exercise,
                    sets = sets,
                    onSetTapped = onSetTapped,
                    onDurationChangedForRemaining = onDurationChangedForRemaining,
                    onAddSet = onAddSet,
                    header = header
                )
            } else if (exercise.type == ExerciseType.WEIGHT) {
                WeightExerciseContent(
                    exercise = exercise,
                    sets = sets,
                    onSetTapped = onSetTapped,
                    onWeightChangedFrom = onWeightChangedFrom,
                    onRepsChangedFrom = onRepsChangedFrom,
                    onAddSet = onAddSet,
                    header = header,
                    prescription = prescription,
                    onApplyPrescription = onApplyPrescription,
                    onEditRule = onEditRule,
                    records = records,
                    recordHint = recordHint,
                    trends = trends,
                    warmups = warmups,
                    warmupKind = warmupKind,
                    onWarmupTapped = onWarmupTapped,
                    onEditWarmups = onEditWarmups,
                    offerWarmups = offerWarmups
                )
            } else if (exercise.cardioFixedDimension != null) {
                NewCardioExerciseContent(
                    exercise = exercise,
                    sets = sets,
                    fixedDimension = exercise.cardioFixedDimension,
                    weightKg = bodyWeightKg,
                    onSetUpdated = onSetUpdated,
                    onAddSet = onAddSet,
                    header = header
                )
            } else {
                LegacyCardioExerciseContent(
                    exercise = exercise,
                    sets = sets,
                    weightKg = bodyWeightKg,
                    onSetUpdated = onSetUpdated,
                    onAddSet = onAddSet,
                    header = header
                )
            }
        }
    }
}

/** The plan in a few words for a folded card: "3×5 · 100 kg", "3×45秒", a cardio total. */
@Composable
private fun collapsedSummary(exercise: Exercise, sets: List<ExerciseSet>, bodyWeightKg: Double?): String? {
    val reference = sets.firstOrNull { it.status == SetStatus.PENDING } ?: sets.lastOrNull()
    return when (exercise.type) {
        ExerciseType.WEIGHT -> {
            val reps = reference?.repsCompleted ?: 0
            val kg = reference?.weightKg ?: 0.0
            if (kg > 0.0) "${sets.size}×$reps · ${stringResource(R.string.weight_kg, formatKg(kg))}" else "${sets.size}×$reps"
        }
        ExerciseType.TIMED -> "${sets.size}×${holdText(reference?.durationSec ?: DEFAULT_HOLD_SECONDS)}"
        else -> cardioSummary(exercise, sets, bodyWeightKg)
    }
}

/** A folded card: name, plan, the sets done (a tick once all are), and an arrow to open it. */
@Composable
private fun CollapsedExercise(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    summary: String?,
    superset: String?,
    onExpand: () -> Unit
) {
    val c = LocalLianjiColors.current
    val done = sets.count { it.status != SetStatus.PENDING }
    val finished = sets.isNotEmpty() && done == sets.size
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = tr("展开", "Open", "Apri"), onClick = onExpand)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                exercise.displayName(),
                color = c.label,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val line = listOfNotNull(superset, summary).joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(line, color = c.label2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (finished) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(c.accent)
            ) {
                Icon(Icons.Default.Check, contentDescription = tr("做完了", "Done", "Fatto"), tint = c.onAccent, modifier = Modifier.size(16.dp))
            }
        } else if (sets.isNotEmpty()) {
            Text("$done/${sets.size}", color = c.label2, fontSize = 13.sp)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = c.label3, modifier = Modifier.size(20.dp))
    }
}

/** The top of an open card: name and menu, tags (superset, plan, best, videos), and how it went last time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseHeader(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    summary: String?,
    superset: String?,
    bestKg: Double?,
    lastPerformance: LastPerformance?,
    onShowGuide: (() -> Unit)?,
    onShowVideos: (() -> Unit)?,
    hasVideos: Boolean,
    onSwap: () -> Unit,
    onRemove: () -> Unit,
    joinedToNext: Boolean?,
    onToggleJoin: () -> Unit,
    onEditRule: (() -> Unit)?,
    onEditWarmups: (() -> Unit)?
) {
    val c = LocalLianjiColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            exercise.displayName(),
            color = c.label,
            fontSize = 20.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .weight(1f)
                .padding(top = 4.dp, end = 8.dp)
        )
        ExerciseMenu(
            title = exercise.displayName(),
            pending = sets.any { it.status == SetStatus.PENDING },
            hasFinishedSets = sets.any { it.status != SetStatus.PENDING },
            onShowGuide, onShowVideos, onSwap, onRemove, joinedToNext, onToggleJoin, onEditRule, onEditWarmups
        )
    }
    val best = bestKg?.takeIf { it > 0.0 }
    val videos = onShowVideos?.takeIf { hasVideos }
    if (superset != null || summary != null || best != null || videos != null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            if (superset != null) Tag(superset, accent = true)
            if (summary != null) Tag(summary)
            if (best != null) Tag(tr("最佳 ", "Best ", "Migliore ") + stringResource(R.string.weight_kg, formatKg(best)))
            if (videos != null) Tag(tr("跟练视频", "Videos", "Video"), accent = true, icon = Icons.Default.PlayArrow, onClick = videos)
        }
    }
    if (lastPerformance != null) {
        LastPerformanceLine(exercise, lastPerformance)
    }
}

/** A small rounded label; [accent] for the ones that stand out, [onClick] for one that opens something. */
@Composable
private fun Tag(text: String, accent: Boolean = false, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val c = LocalLianjiColors.current
    val color = if (accent) c.accent else c.label2
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) c.accentSoft else c.fill)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = 2.dp).size(14.dp))
        }
        Text(text, color = color, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

/** One thing the "···" sheet can do. */
private class MenuAction(val label: String, val icon: ImageVector, val action: () -> Unit, val danger: Boolean = false)

/**
 * "···": a sheet from the bottom, as openGym's menus, with the guide and videos always; while sets
 * are still to do, what can change about them, and removing it on a card of its own.
 */
@Composable
private fun ExerciseMenu(
    title: String,
    pending: Boolean,
    hasFinishedSets: Boolean,
    onShowGuide: (() -> Unit)?,
    onShowVideos: (() -> Unit)?,
    onSwap: () -> Unit,
    onRemove: () -> Unit,
    joinedToNext: Boolean?,
    onToggleJoin: () -> Unit,
    onEditRule: (() -> Unit)?,
    onEditWarmups: (() -> Unit)?
) {
    val guide = stringResource(R.string.guide_title)
    val join = joinedToNext?.let { stringResource(if (it) R.string.superset_split else R.string.superset_join) }
    val swap = stringResource(R.string.card_swap)
    val remove = stringResource(if (hasFinishedSets) R.string.card_remove_rest else R.string.card_remove)
    val items = buildList {
        if (onShowGuide != null) add(MenuAction(guide, Icons.AutoMirrored.Outlined.MenuBook, onShowGuide))
        if (onShowVideos != null) add(MenuAction(tr("跟练视频", "Follow-along videos", "Video guida"), Icons.Outlined.PlayCircle, onShowVideos))
        // Finished sets are the record of what was done, so only what's still to do can change.
        if (pending) {
            if (join != null) add(MenuAction(join, if (joinedToNext == true) Icons.Default.LinkOff else Icons.Default.Link, onToggleJoin))
            if (onEditRule != null) add(MenuAction(tr("进阶规则", "Progression rule", "Regola di progressione"), Icons.AutoMirrored.Filled.TrendingUp, onEditRule))
            if (onEditWarmups != null) add(MenuAction(tr("热身组", "Warm-up sets", "Serie di riscaldamento"), Icons.Default.Whatshot, onEditWarmups))
            add(MenuAction(swap, Icons.Default.SwapHoriz, onSwap))
            add(MenuAction(remove, Icons.Default.Delete, onRemove, danger = true))
        }
    }
    if (items.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    WorkoutRoundButton(Icons.Default.MoreHoriz, stringResource(R.string.card_menu), { open = true })
    if (open) {
        LianjiSheet(onDismissRequest = { open = false }, title = title) {
            val (danger, plain) = items.partition { it.danger }
            if (plain.isNotEmpty()) {
                Section {
                    plain.forEachIndexed { i, m ->
                        MenuRow(m.label, { open = false; m.action() }, icon = m.icon, divider = i > 0)
                    }
                }
            }
            if (danger.isNotEmpty()) {
                Section {
                    danger.forEachIndexed { i, m ->
                        MenuRow(m.label, { open = false; m.action() }, icon = m.icon, danger = true, divider = i > 0)
                    }
                }
            }
            QuietButton(tr("取消", "Cancel", "Annulla"), { open = false })
        }
    }
}

@Composable
private fun LastPerformanceLine(exercise: Exercise, last: LastPerformance) {
    val runs = lastPerformanceRuns(last.sets)
    if (runs.isEmpty()) return
    val date = last.date.format(rememberDateFormatter(R.string.pattern_short_date))
    val parts = runs.map { setRunText(exercise, it) }
    Text(
        stringResource(R.string.last_time, date, parts.joinToString(stringResource(R.string.last_separator))),
        color = LocalLianjiColors.current.label2,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier.padding(top = 6.dp)
    )
}

/** e.g. "60 kg × 8 × 3组", "45秒 × 3组", "25:30". */
@Composable
private fun setRunText(exercise: Exercise, run: SetRun): String {
    val distance = run.distanceM?.let { stringResource(R.string.distance_m, it.toString()) } ?: "-"
    val what = when {
        exercise.type == ExerciseType.TIMED -> holdText(run.durationSec)
        exercise.type == ExerciseType.WEIGHT -> {
            val reps = run.reps ?: 0
            // No weight: a bodyweight exercise, where the reps are what counts.
            if ((run.weightKg ?: 0.0) > 0.0) {
                "${stringResource(R.string.weight_kg, formatKg(run.weightKg ?: 0.0))} × $reps"
            } else {
                stringResource(R.string.last_reps_only, reps)
            }
        }
        exercise.cardioFixedDimension == CardioFixedDimension.DISTANCE -> formatMMSS(run.durationSec)
        exercise.cardioFixedDimension == CardioFixedDimension.TIME -> distance
        else -> "$distance · ${formatMMSS(run.durationSec)}"
    }
    return if (run.count > 1) "$what × ${stringResource(R.string.last_set_count, run.count)}" else what
}

/** Most reps the +/- buttons go up to. */
private const val MAX_PLANNED_REPS = 100

@Composable
private fun WeightExerciseContent(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    onSetTapped: (Int, ExerciseSet) -> Unit,
    onWeightChangedFrom: (Int, Double) -> Unit,
    onRepsChangedFrom: (Int, Int) -> Unit,
    onAddSet: () -> Unit,
    header: @Composable (summary: String?) -> Unit,
    prescription: Prescription?,
    onApplyPrescription: (Prescription) -> Unit,
    onEditRule: (() -> Unit)?,
    records: List<List<RecordKind>>,
    recordHint: String?,
    trends: List<SetTrend?>,
    warmups: List<WarmupSet>,
    warmupKind: WarmupKind?,
    onWarmupTapped: (WarmupSet) -> Unit,
    onEditWarmups: (() -> Unit)?,
    offerWarmups: Boolean
) {
    val c = LocalLianjiColors.current
    // The next set to do: the suggestion is held against it, and the record hint goes under it.
    val next = sets.indexOfFirst { it.status == SetStatus.PENDING }
    val reference = sets.getOrNull(next) ?: sets.lastOrNull()
    val currentWeight = reference?.weightKg ?: 0.0
    val targetReps = reference?.repsCompleted ?: 0

    header("${sets.size}×$targetReps")

    // The progression rule's reason, always there (a tap opens the rule), and its suggestion, only
    // offered: the weight and reps stay as set until it is tapped.
    if (prescription != null && next >= 0) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .padding(top = 6.dp)
                .then(
                    if (onEditRule != null) Modifier.clickable(onClickLabel = tr("改进阶规则", "Change the rule", "Cambia la regola"), onClick = onEditRule)
                    else Modifier
                )
        ) {
            Icon(
                Icons.Outlined.AutoGraph,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier
                    .padding(top = 1.dp, end = 5.dp)
                    .size(15.dp)
            )
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(prescription.rule.label) }
                    append(" · ")
                    append(prescription.why)
                },
                color = c.accent,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        val weight = prescription.weightKg?.takeIf { it != currentWeight }
        val reps = prescription.reps?.takeIf { it != targetReps }
        if (weight != null || reps != null) {
            val what = when {
                weight != null && reps != null -> tr("${formatKg(weight)} kg × $reps 次", "${formatKg(weight)} kg × $reps", "${formatKg(weight)} kg × $reps")
                weight != null -> "${formatKg(weight)} kg"
                else -> tr("每组 $reps 次", "$reps reps", "$reps ripetizioni")
            }
            Text(
                tr("用建议：$what", "Use $what", "Usa $what"),
                color = c.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.accentSoft)
                    .clickable(role = Role.Button) { onApplyPrescription(prescription) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }

    // The warm-ups, before the work sets: ticked apart from them and counted nowhere. With warm-ups on
    // in Settings an exercise without any offers them until its first work set; else they're in the menu.
    if (onEditWarmups != null && (warmups.isNotEmpty() || (offerWarmups && sets.none { it.status != SetStatus.PENDING }))) {
        WarmupRow(warmups, warmupKind, onWarmupTapped, onEditWarmups)
    }

    // A row a set: its number, weight and reps (-/+ while it's still to do, carrying on to the sets
    // after it), and the circle that logs it.
    Row(
        horizontalArrangement = Arrangement.spacedBy(SET_GAP),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Spacer(Modifier.width(NUMBER_SIZE))
        Text(
            tr("重量 kg", "Weight kg", "Peso kg"),
            color = c.label2,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(WEIGHT_SHARE)
        )
        Text(tr("次数", "Reps", "Rip."), color = c.label2, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(TICK_SIZE))
    }
    sets.forEachIndexed { index, set ->
        SetRow(
            number = index + 1,
            set = set,
            isNext = index == next,
            stepKg = exercise.weightIncrementKg,
            trend = trends.getOrNull(index),
            onWeight = { onWeightChangedFrom(index, it) },
            onReps = { onRepsChangedFrom(index, it) },
            onTap = { onSetTapped(index, set) }
        )
        val kinds = records.getOrNull(index).orEmpty()
        if (kinds.isNotEmpty()) {
            RecordLine(kinds)
        } else if (index == next) {
            // A barbell's next set: what goes on each side of the bar.
            platesFor(set.weightKg ?: 0.0, warmupKind?.barKg ?: 0.0)?.let { PlateLine(plateText(it)) }
            if (recordHint != null) HintLine(recordHint)
        }
    }
    AddSetButton(onAddSet)
}

/** One work set. Tapping its figures or circle opens it to log (or correct) it. */
@Composable
private fun SetRow(
    number: Int,
    set: ExerciseSet,
    isNext: Boolean,
    stepKg: Double,
    trend: SetTrend?,
    onWeight: (Double) -> Unit,
    onReps: (Int) -> Unit,
    onTap: () -> Unit
) {
    val pending = set.status == SetStatus.PENDING
    val kg = set.weightKg ?: 0.0
    val reps = set.repsCompleted ?: 0
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SET_GAP),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        SetNumber(number, done = !pending, isNext = isNext, trend = trend)
        Stepper(
            value = formatKg(kg),
            editable = pending,
            canMinus = kg > 0.0,
            canPlus = true,
            onMinus = { onWeight(stepWeight(kg, -stepKg)) },
            onPlus = { onWeight(stepWeight(kg, stepKg)) },
            onTap = onTap,
            minusLabel = stringResource(R.string.card_decrease_weight),
            plusLabel = stringResource(R.string.card_increase_weight),
            modifier = Modifier.weight(WEIGHT_SHARE)
        )
        Stepper(
            value = reps.toString(),
            editable = pending,
            canMinus = reps > 1,
            canPlus = reps < MAX_PLANNED_REPS,
            onMinus = { onReps(reps - 1) },
            onPlus = { onReps(reps + 1) },
            onTap = onTap,
            minusLabel = stringResource(R.string.modal_decrease_reps),
            plusLabel = stringResource(R.string.modal_increase_reps),
            modifier = Modifier.weight(1f)
        )
        SetTick(number, set.status, onTap)
    }
}

/** A grey field with the figure in the middle and, while the set is still to do, - and + either side. */
@Composable
private fun Stepper(
    value: String,
    editable: Boolean,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onTap: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier
) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.fill)
    ) {
        if (editable) StepButton(Icons.Default.Remove, minusLabel, canMinus, onMinus)
        Text(
            value,
            color = if (editable) c.label else c.label2,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(onClick = onTap)
                .wrapContentHeight()
        )
        if (editable) StepButton(Icons.Default.Add, plusLabel, canPlus, onPlus)
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalLianjiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxHeight()
            .width(32.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) c.label2 else c.label3, modifier = Modifier.size(18.dp))
    }
}

/**
 * The set's number: filled once done, ringed when it's the next one. A done set held against the
 * same set last time gets a small ↑, = or ↓ on its corner, after openGym's (set-trend.js).
 */
@Composable
private fun SetNumber(number: Int, done: Boolean, isNext: Boolean, trend: SetTrend? = null) {
    val c = LocalLianjiColors.current
    Box(Modifier.size(NUMBER_SIZE)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (done) c.accent else c.fill)
                .then(if (isNext) Modifier.border(1.5.dp, c.accent, CircleShape) else Modifier)
        ) {
            Text(
                "$number",
                color = when {
                    done -> c.onAccent
                    isNext -> c.accent
                    else -> c.label2
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (trend != null) {
            val label = trendLabel(trend)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 5.dp, y = 5.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(c.card)
                    .semantics { contentDescription = label }
            ) {
                Text(
                    trendGlyph(trend),
                    color = when (trend.dir) {
                        TrendDir.UP -> SetEasyColor
                        TrendDir.DOWN -> TrendDownColor
                        TrendDir.SAME -> c.label2
                    },
                    fontSize = 11.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private val TrendDownColor = Color(0xFFFF453A)

/** The circle that logs a set: an empty ring to do, then filled in the colour of how it went. */
@Composable
private fun SetTick(number: Int, status: SetStatus, onClick: () -> Unit) {
    val c = LocalLianjiColors.current
    val fill = when (status) {
        SetStatus.PENDING -> Color.Transparent
        SetStatus.EASY -> SetEasyColor
        SetStatus.HARD -> SetHardColor
        SetStatus.PARTIAL -> SetPartialColor
        SetStatus.FAILED -> SetFailedColor
    }
    val state = when (status) {
        SetStatus.PENDING -> stringResource(R.string.status_pending)
        SetStatus.EASY -> stringResource(R.string.status_easy)
        SetStatus.HARD -> stringResource(R.string.status_hard)
        SetStatus.PARTIAL -> stringResource(R.string.status_partial)
        SetStatus.FAILED -> stringResource(R.string.status_failed)
    }
    val label = if (status == SetStatus.PENDING) tr("记下第 $number 组", "Log set $number", "Registra la serie $number") else tr("改第 $number 组", "Change set $number", "Modifica la serie $number")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(TICK_SIZE)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = state
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(fill)
                .then(if (status == SetStatus.PENDING) Modifier.border(2.dp, c.label3, CircleShape) else Modifier)
        ) {
            val icon = when (status) {
                SetStatus.PENDING -> null
                SetStatus.HARD -> Icons.Default.Whatshot
                SetStatus.FAILED -> Icons.Default.Close
                else -> Icons.Default.Check
            }
            if (icon != null) Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** Under a set that beat records: "新纪录 · 最大重量 · 预估 1RM". */
@Composable
private fun RecordLine(kinds: List<RecordKind>) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = NUMBER_SIZE + SET_GAP, top = 4.dp)
    ) {
        Icon(
            Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = if (c.dark) c.gold else RecordGold,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = c.gold, fontWeight = FontWeight.SemiBold)) { append(tr("新纪录", "New record", "Nuovo record")) }
                append(" · ")
                append(kinds.joinToString(" · ") { recordName(it) })
            },
            color = c.label2,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    }
}

/** Under the next set: how close it is to a record. */
/** The plates a side for the next set of a barbell lift: 「每边 20 + 2.5」. */
@Composable
private fun PlateLine(text: String) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = NUMBER_SIZE + SET_GAP, top = 4.dp)
    ) {
        Icon(Icons.Default.FitnessCenter, contentDescription = tr("杠铃片", "Plates", "Dischi"), tint = c.label2, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = c.label2, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun HintLine(text: String) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = NUMBER_SIZE + SET_GAP, top = 4.dp)
    ) {
        Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null, tint = c.label2, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = c.label2, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun AddSetButton(onAddSet: () -> Unit) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onAddSet)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Icon(Icons.Default.Add, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.card_add_set), color = c.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** "热身" and a chip for each warm-up, ticked by a tap; or, with none, a button to add them. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun WarmupRow(
    warmups: List<WarmupSet>,
    kind: WarmupKind?,
    onTapped: (WarmupSet) -> Unit,
    onEdit: () -> Unit
) {
    val c = LocalLianjiColors.current
    val change = tr("改热身组", "Change warm-ups", "Cambia il riscaldamento")
    if (warmups.isEmpty()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(50))
                .background(c.fill)
                .clickable(role = Role.Button, onClick = onEdit)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(tr("热身组", "Warm-ups", "Riscaldamento"), color = c.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
    ) {
        // The label opens them to change, as do a long press on a chip and the card's menu.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = change, onClick = onEdit)
                .padding(horizontal = 2.dp, vertical = 5.dp)
        ) {
            Text(tr("热身", "Warm-up", "Riscaldamento"), color = c.label2, fontSize = 13.sp)
            Icon(
                Icons.Outlined.Edit,
                contentDescription = change,
                tint = c.label3,
                modifier = Modifier
                    .padding(start = 3.dp)
                    .size(13.dp)
            )
        }
        // Done is the filled chip, with no tick that would widen it and push the row onto two lines.
        warmups.forEach { w ->
            Text(
                warmupLabel(w, kind),
                color = if (w.done) c.accent else c.label,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (w.done) c.accentSoft else c.fill)
                    .combinedClickable(onClick = { onTapped(w) }, onLongClick = onEdit, onLongClickLabel = change)
                    .semantics { stateDescription = if (w.done) tr("做完了", "Done", "Fatto") else tr("还没做", "Not done", "Non fatta") }
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }
    }
}

/** Like the weight card, but each set is a hold of some seconds instead of reps at a weight. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimedExerciseContent(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    onSetTapped: (Int, ExerciseSet) -> Unit,
    onDurationChangedForRemaining: (Int) -> Unit,
    onAddSet: () -> Unit,
    header: @Composable (summary: String?) -> Unit
) {
    val hasPending = sets.any { it.status == SetStatus.PENDING }
    val reference = sets.firstOrNull { it.status == SetStatus.PENDING } ?: sets.lastOrNull()
    val currentSeconds = reference?.durationSec ?: DEFAULT_HOLD_SECONDS
    val durationsDiffer = sets.map { it.durationSec }.distinct().size > 1

    header("${sets.size}×${holdText(currentSeconds)}")

    Spacer(modifier = Modifier.height(4.dp))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            stringResource(R.string.card_remaining_sets),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        IconButton(
            onClick = { onDurationChangedForRemaining(stepHold(currentSeconds, -HOLD_STEP_SECONDS)) },
            enabled = hasPending && currentSeconds > MIN_HOLD_SECONDS,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = stringResource(R.string.card_decrease_duration),
                modifier = Modifier.size(20.dp)
            )
        }
        Text(holdText(currentSeconds), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        IconButton(
            onClick = { onDurationChangedForRemaining(stepHold(currentSeconds, HOLD_STEP_SECONDS)) },
            enabled = hasPending,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.card_increase_duration),
                modifier = Modifier.size(20.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            sets.forEachIndexed { index, set ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // A finished set shows the seconds it was held, as a weight set shows its reps.
                    SetCircleIndicator(
                        setNumber = index + 1,
                        status = set.status,
                        repsCompleted = set.durationSec,
                        onClick = { onSetTapped(index, set) }
                    )
                    // Finished circles already show their seconds.
                    if (durationsDiffer && set.status == SetStatus.PENDING) {
                        Text(
                            holdText(set.durationSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        AddSetButton(onAddSet)
    }
}

@Composable
private fun NewCardioExerciseContent(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    fixedDimension: CardioFixedDimension,
    weightKg: Double?,
    onSetUpdated: (Int, ExerciseSet) -> Unit,
    onAddSet: () -> Unit,
    header: @Composable (summary: String?) -> Unit
) {
    header(cardioSummary(exercise, sets, weightKg))
    Spacer(modifier = Modifier.height(8.dp))

    sets.forEachIndexed { index, set ->
        NewCardioSetRow(
            set = set,
            setIndex = index + 1,
            fixedDimension = fixedDimension,
            onUpdate = { updated -> onSetUpdated(index, updated) }
        )
        CardioExtrasLine(exercise, set, weightKg) { updated -> onSetUpdated(index, updated) }
        if (index < sets.size - 1) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        }
    }

    AddSetButton(onAddSet)
}

@Composable
private fun LegacyCardioExerciseContent(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    weightKg: Double?,
    onSetUpdated: (Int, ExerciseSet) -> Unit,
    onAddSet: () -> Unit,
    header: @Composable (summary: String?) -> Unit
) {
    header(cardioSummary(exercise, sets, weightKg))
    Spacer(modifier = Modifier.height(8.dp))

    sets.forEachIndexed { index, set ->
        LegacyCardioSetRow(
            set = set,
            setIndex = index + 1,
            onUpdate = { updated -> onSetUpdated(index, updated) }
        )
        CardioExtrasLine(exercise, set, weightKg) { updated -> onSetUpdated(index, updated) }
        if (index < sets.size - 1) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        }
    }

    AddSetButton(onAddSet)
}

@Composable
private fun NewCardioSetRow(
    set: ExerciseSet,
    setIndex: Int,
    fixedDimension: CardioFixedDimension,
    onUpdate: (ExerciseSet) -> Unit
) {
    var timeText by remember { mutableStateOf(formatMMSS(set.durationSec)) }
    var distanceText by remember { mutableStateOf(set.distanceM?.toString() ?: "") }

    LaunchedEffect(set.durationSec) {
        val newFormatted = formatMMSS(set.durationSec)
        if (newFormatted != timeText) timeText = newFormatted
    }
    LaunchedEffect(set.distanceM) {
        val newText = set.distanceM?.toString() ?: ""
        if (newText != distanceText) distanceText = newText
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            "$setIndex",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(24.dp)
        )
        when (fixedDimension) {
            CardioFixedDimension.DISTANCE -> {
                CompactField(
                    value = timeText,
                    onValueChange = { newValue ->
                        timeText = newValue
                        val parsed = parseMMSS(newValue)
                        if (parsed != null) {
                            onUpdate(set.copy(durationSec = parsed))
                        }
                    },
                    label = stringResource(R.string.unit_mmss),
                    style = MaterialTheme.typography.bodyMedium,
                    keyboardType = KeyboardType.Text,
                    modifier = Modifier.weight(1f)
                )
            }
            CardioFixedDimension.TIME -> {
                CompactField(
                    value = distanceText,
                    onValueChange = { newValue ->
                        distanceText = newValue
                        val parsed = newValue.toIntOrNull()
                        if (parsed != null || newValue.isEmpty()) {
                            onUpdate(set.copy(distanceM = parsed))
                        }
                    },
                    label = stringResource(R.string.unit_m),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        CardioStatusButtons(
            status = set.status,
            onStatusChange = { status -> onUpdate(set.copy(status = status)) }
        )
    }
}

@Composable
private fun LegacyCardioSetRow(
    set: ExerciseSet,
    setIndex: Int,
    onUpdate: (ExerciseSet) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Just the number, as on the newer cardio rows: the two fields need the room.
        Text(
            "$setIndex",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(24.dp)
        )
        CompactField(
            value = set.distanceM?.toString() ?: "",
            onValueChange = { onUpdate(set.copy(distanceM = it.toIntOrNull())) },
            label = stringResource(R.string.unit_m),
                    style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        CompactField(
            value = set.durationSec?.toString() ?: "",
            onValueChange = { onUpdate(set.copy(durationSec = it.toIntOrNull())) },
            label = stringResource(R.string.unit_sec),
                    style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        CardioStatusButtons(
            status = set.status,
            onStatusChange = { status -> onUpdate(set.copy(status = status)) }
        )
    }
}

@Composable
private fun CardioStatusButtons(status: SetStatus, onStatusChange: (SetStatus) -> Unit) {
    // 40 dp touch targets instead of 48: three of them otherwise leave the fields beside them too
    // narrow to show a distance like 2250 (seen on a Find N3's outer screen).
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        CardioStatusChips(status, onStatusChange)
    }
}

@Composable
private fun CardioStatusChips(status: SetStatus, onStatusChange: (SetStatus) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        CardioStatusChip(
            selected = status == SetStatus.EASY,
            onClick = { onStatusChange(SetStatus.EASY) },
            icon = Icons.Default.ThumbUp,
            label = stringResource(R.string.status_easy),
            selectedColor = MaterialTheme.colorScheme.primary,
            selectedContentColor = MaterialTheme.colorScheme.onPrimary
        )
        CardioStatusChip(
            selected = status == SetStatus.HARD,
            onClick = { onStatusChange(SetStatus.HARD) },
            icon = Icons.Default.Whatshot,
            label = stringResource(R.string.status_hard),
            selectedColor = MaterialTheme.colorScheme.tertiary,
            selectedContentColor = MaterialTheme.colorScheme.onTertiary
        )
        CardioStatusChip(
            selected = status == SetStatus.FAILED,
            onClick = { onStatusChange(SetStatus.FAILED) },
            icon = Icons.Default.Close,
            label = stringResource(R.string.status_fail),
            selectedColor = MaterialTheme.colorScheme.error,
            selectedContentColor = MaterialTheme.colorScheme.onError
        )
    }
}

@Composable
private fun CardioStatusChip(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    selectedColor: Color,
    selectedContentColor: Color
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) selectedColor else Color.Transparent,
        contentColor = if (selected) selectedContentColor
            else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(14.dp))
            if (selected) {
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
