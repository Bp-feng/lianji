package com.gymlog.app.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import com.gymlog.app.ui.workouts.DEFAULT_HOLD_SECONDS

/** An exercise's place in its superset, e.g. the 2nd of 3 in superset A; [isNext] when it's its turn. */
data class SupersetTag(val letter: Char, val position: Int, val size: Int, val isNext: Boolean)

@Composable
fun CompactExerciseCard(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    onSetTapped: (Int, ExerciseSet) -> Unit,
    onWeightChangedForRemaining: (Double) -> Unit,
    onSetUpdated: (Int, ExerciseSet) -> Unit,
    onAddSet: () -> Unit,
    /** Weight exercises: new reps for the sets still to do. */
    onRepsChangedForRemaining: (Int) -> Unit = {},
    /** Opens the how-to guide; null when the exercise has none. */
    onShowGuide: (() -> Unit)? = null,
    /** Opens the exercise's follow-along videos (and adding one); null hides the button. */
    onShowVideos: (() -> Unit)? = null,
    /** Whether it has videos, which shows the video button in full colour. */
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
    onToggleJoin: () -> Unit = {}
) {
    val header: @Composable (String?) -> Unit = { summary ->
        ExerciseHeader(exercise, sets, summary, lastPerformance, onShowGuide, onShowVideos, hasVideos, onSwap, onRemove, joinedToNext, onToggleJoin, onEditRule, onEditWarmups)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        // The one whose turn it is in a superset.
        border = if (superset?.isNext == true) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (superset != null) {
                val place = stringResource(R.string.superset_place, superset.letter.toString(), superset.position, superset.size)
                Text(
                    if (superset.isNext) stringResource(R.string.superset_turn, place) else place,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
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
                    onWeightChangedForRemaining = onWeightChangedForRemaining,
                    onRepsChangedForRemaining = onRepsChangedForRemaining,
                    onAddSet = onAddSet,
                    header = header,
                    prescription = prescription,
                    onApplyPrescription = onApplyPrescription,
                    onEditRule = onEditRule,
                    records = records,
                    recordHint = recordHint,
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

/** The top of every exercise card: name, optional summary, menu, and how it went last time. */
@Composable
private fun ExerciseHeader(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    summary: String?,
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
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ExerciseTitle(exercise, onShowGuide, onShowVideos, hasVideos, Modifier.weight(1f))
        if (summary != null) {
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // Finished sets are the record of what was done, so only what's still to do can change.
        if (sets.any { it.status == SetStatus.PENDING }) {
            ExerciseMenu(hasFinishedSets = sets.any { it.status != SetStatus.PENDING }, onSwap, onRemove, joinedToNext, onToggleJoin, onEditRule, onEditWarmups)
        }
    }
    if (lastPerformance != null) {
        LastPerformanceLine(exercise, lastPerformance)
    }
}

@Composable
private fun ExerciseMenu(
    hasFinishedSets: Boolean,
    onSwap: () -> Unit,
    onRemove: () -> Unit,
    joinedToNext: Boolean?,
    onToggleJoin: () -> Unit,
    onEditRule: (() -> Unit)?,
    onEditWarmups: (() -> Unit)?
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.card_menu),
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (joinedToNext != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (joinedToNext) R.string.superset_split else R.string.superset_join)) },
                    onClick = {
                        open = false
                        onToggleJoin()
                    }
                )
            }
            if (onEditRule != null) {
                DropdownMenuItem(
                    text = { Text(tr("进阶规则…", "Progression rule…")) },
                    onClick = {
                        open = false
                        onEditRule()
                    }
                )
            }
            if (onEditWarmups != null) {
                DropdownMenuItem(
                    text = { Text(tr("热身组…", "Warm-up sets…")) },
                    onClick = {
                        open = false
                        onEditWarmups()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.card_swap)) },
                onClick = {
                    open = false
                    onSwap()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(stringResource(if (hasFinishedSets) R.string.card_remove_rest else R.string.card_remove))
                },
                onClick = {
                    open = false
                    onRemove()
                }
            )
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
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun ExerciseTitle(
    exercise: Exercise,
    onShowGuide: (() -> Unit)?,
    onShowVideos: (() -> Unit)?,
    hasVideos: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            exercise.displayName(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (onShowGuide != null) {
            IconButton(onClick = onShowGuide, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.guide_title),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (onShowVideos != null) {
            IconButton(onClick = onShowVideos, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.SmartDisplay,
                    contentDescription = tr("跟练视频", "Follow-along videos"),
                    // Faint until it has a video, then like the guide button.
                    tint = if (hasVideos) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** Most reps the remaining-sets buttons go up to. */
private const val MAX_PLANNED_REPS = 100

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightExerciseContent(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    onSetTapped: (Int, ExerciseSet) -> Unit,
    onWeightChangedForRemaining: (Double) -> Unit,
    onRepsChangedForRemaining: (Int) -> Unit,
    onAddSet: () -> Unit,
    header: @Composable (summary: String?) -> Unit,
    prescription: Prescription?,
    onApplyPrescription: (Prescription) -> Unit,
    onEditRule: (() -> Unit)?,
    records: List<List<RecordKind>>,
    recordHint: String?,
    warmups: List<WarmupSet>,
    warmupKind: WarmupKind?,
    onWarmupTapped: (WarmupSet) -> Unit,
    onEditWarmups: (() -> Unit)?,
    offerWarmups: Boolean
) {
    // The +/- buttons move the sets still to do; show the reps and weight of the next one.
    val hasPending = sets.any { it.status == SetStatus.PENDING }
    val reference = sets.firstOrNull { it.status == SetStatus.PENDING } ?: sets.lastOrNull()
    val currentWeight = reference?.weightKg ?: 0.0
    val targetReps = reference?.repsCompleted ?: 0
    // Once sets differ (pyramid, drop set), label every circle with its own weight.
    val weightsDiffer = sets.map { it.weightKg ?: 0.0 }.distinct().size > 1

    // Row 1: exercise name + summary
    header("${sets.size}×$targetReps · ${stringResource(R.string.weight_kg, formatKg(currentWeight))}")

    // The progression rule's suggestion, only offered: the weight and reps stay as set until it is
    // tapped. Its reason is always there; tapping that opens the rule.
    if (prescription != null && hasPending) {
        val weight = prescription.weightKg?.takeIf { it != currentWeight }
        val reps = prescription.reps?.takeIf { it != targetReps }
        if (weight != null || reps != null) {
            val what = when {
                weight != null && reps != null -> tr("${formatKg(weight)} kg × $reps 次", "${formatKg(weight)} kg × $reps")
                weight != null -> "${formatKg(weight)} kg"
                else -> tr("每组 $reps 次", "$reps reps")
            }
            Text(
                // A space before a number in Chinese ("建议这次 15 kg"), none before 每组.
                tr("建议这次${if (weight != null) " " else ""}$what，点一下换上", "Try $what this time: tap to use it"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable { onApplyPrescription(prescription) }
                    .padding(top = 4.dp)
            )
        }
        Text(
            "${prescription.rule.label}：${prescription.why}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .then(if (onEditRule != null) Modifier.clickable(onClick = onEditRule) else Modifier)
                .padding(vertical = 2.dp)
        )
    }

    if (recordHint != null && hasPending) {
        Text(
            recordHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 2.dp)
        )
    }

    Spacer(modifier = Modifier.height(4.dp))

    // Row 2: reps and weight for the remaining sets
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
            onClick = { onRepsChangedForRemaining(targetReps - 1) },
            enabled = hasPending && targetReps > 1,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = stringResource(R.string.modal_decrease_reps),
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            stringResource(R.string.card_reps, targetReps),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold
        )
        IconButton(
            onClick = { onRepsChangedForRemaining(targetReps + 1) },
            enabled = hasPending && targetReps < MAX_PLANNED_REPS,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.modal_increase_reps),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        IconButton(
            onClick = { onWeightChangedForRemaining(stepWeight(currentWeight, -exercise.weightIncrementKg)) },
            enabled = hasPending && currentWeight > 0.0,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = stringResource(R.string.card_decrease_weight),
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            stringResource(R.string.weight_kg, formatKg(currentWeight)),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold
        )
        IconButton(
            onClick = { onWeightChangedForRemaining(stepWeight(currentWeight, exercise.weightIncrementKg)) },
            enabled = hasPending,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.card_increase_weight),
                modifier = Modifier.size(20.dp)
            )
        }
    }

    // The warm-ups, before the work sets: ticked apart from them and counted nowhere. With warm-ups on
    // in Settings an exercise without any offers them until its first work set; else they're in the menu.
    if (onEditWarmups != null && (warmups.isNotEmpty() || (offerWarmups && sets.none { it.status != SetStatus.PENDING }))) {
        WarmupRow(warmups, warmupKind, onWarmupTapped, onEditWarmups)
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Row 3: set circles + add set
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
                    SetCircleIndicator(
                        setNumber = index + 1,
                        status = set.status,
                        repsCompleted = set.repsCompleted,
                        onClick = { onSetTapped(index, set) },
                        record = records.getOrNull(index)?.isNotEmpty() == true
                    )
                    if (weightsDiffer) {
                        Text(
                            formatKg(set.weightKg ?: 0.0),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        TextButton(onClick = onAddSet) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.card_add_set))
        }
    }
}

/** "热身" and a chip for each warm-up, ticked by a tap; or, with none, a button to add them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WarmupRow(
    warmups: List<WarmupSet>,
    kind: WarmupKind?,
    onTapped: (WarmupSet) -> Unit,
    onEdit: () -> Unit
) {
    if (warmups.isEmpty()) {
        TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(tr("热身组", "Warm-ups"), style = MaterialTheme.typography.labelLarge)
        }
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        Text(
            tr("热身", "Warm-up"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Done is the filled chip: a tick beside it would widen the chip and send the row onto two lines.
        warmups.forEach { w ->
            FilterChip(
                selected = w.done,
                onClick = { onTapped(w) },
                label = { Text(warmupLabel(w, kind), style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier
                    .height(30.dp)
                    .semantics { stateDescription = if (w.done) tr("做完了", "Done") else tr("还没做", "Not done") }
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Default.Edit,
                contentDescription = tr("改热身组", "Change warm-ups"),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
        TextButton(onClick = onAddSet) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.card_add_set))
        }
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

    TextButton(onClick = onAddSet) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(stringResource(R.string.card_add_set))
    }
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

    TextButton(onClick = onAddSet) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(stringResource(R.string.card_add_set))
    }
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
