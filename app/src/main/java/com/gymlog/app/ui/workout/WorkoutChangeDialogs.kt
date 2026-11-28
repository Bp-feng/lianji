package com.gymlog.app.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.displayName
import com.gymlog.app.data.parseExerciseRest
import com.gymlog.app.ui.common.formatMMSS

/**
 * The workout's exercises with up and down buttons. Each move applies at once, so there is
 * nothing to confirm. [progress] is a short "2/4" per exercise id.
 */
@Composable
fun ReorderExercisesDialog(
    exercises: List<Exercise>,
    progress: Map<Long, String>,
    onMove: (from: Int, to: Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reorder_title)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 480.dp)) {
                itemsIndexed(exercises, key = { _, e -> e.id }) { index, exercise ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exercise.displayName(), style = MaterialTheme.typography.bodyLarge)
                            progress[exercise.id]?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { onMove(index, index - 1) }, enabled = index > 0) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.edit_workout_move_up))
                        }
                        IconButton(onClick = { onMove(index, index + 1) }, enabled = index < exercises.lastIndex) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.edit_workout_move_down))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_finish)) } }
    )
}

/**
 * Sets, reps (or seconds) and rest for an exercise being added to the workout, filled in from
 * [initial] (last time, or the defaults). A blank rest means the Settings default.
 */
@Composable
fun AddExerciseTargetsDialog(
    exercise: Exercise,
    initial: SetTargets,
    initialRestSeconds: Int?,
    defaultRestSeconds: Int,
    onConfirm: (targets: SetTargets, restSeconds: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var sets by remember { mutableStateOf(initial.count.toString()) }
    var reps by remember { mutableStateOf(initial.reps?.toString() ?: "") }
    var weight by remember { mutableStateOf(initial.weightKg?.let(::formatKg) ?: "") }
    var hold by remember { mutableStateOf(initial.durationSec?.toString() ?: "") }
    var rest by remember { mutableStateOf(initialRestSeconds?.toString() ?: "") }

    val count = sets.trim().toIntOrNull()?.takeIf { it in 1..MAX_ADDED_SETS }
    val holdSec = hold.trim().toIntOrNull()?.takeIf { it > 0 }
    val valid = count != null && (exercise.type != ExerciseType.TIMED || holdSec != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exercise.displayName()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.add_targets_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(sets, { sets = it }, stringResource(R.string.field_sets), Modifier.weight(1f))
                    when (exercise.type) {
                        ExerciseType.WEIGHT -> {
                            NumberField(reps, { reps = it }, stringResource(R.string.field_reps), Modifier.weight(1f))
                            NumberField(
                                weight, { weight = it }, stringResource(R.string.field_kg), Modifier.weight(1f),
                                decimal = true
                            )
                        }
                        ExerciseType.TIMED ->
                            NumberField(hold, { hold = it }, stringResource(R.string.field_hold_seconds), Modifier.weight(1f))
                        ExerciseType.CARDIO -> Unit
                    }
                }
                OutlinedTextField(
                    value = rest,
                    onValueChange = { rest = it },
                    label = { Text(stringResource(R.string.field_rest_seconds)) },
                    placeholder = { Text(stringResource(R.string.field_rest_default, formatMMSS(defaultRestSeconds))) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val targets = when (exercise.type) {
                        ExerciseType.WEIGHT -> initial.copy(
                            count = count!!,
                            reps = reps.trim().toIntOrNull()?.takeIf { it > 0 },
                            weightKg = weight.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }
                        )
                        ExerciseType.TIMED -> initial.copy(count = count!!, durationSec = holdSec)
                        ExerciseType.CARDIO -> initial.copy(count = count!!)
                    }
                    onConfirm(targets, parseExerciseRest(rest))
                }
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/** More sets than anyone does of one exercise: a typo, not a plan. */
private const val MAX_ADDED_SETS = 20

private fun formatKg(kg: Double): String = if (kg == kg.toLong().toDouble()) kg.toLong().toString() else kg.toString()

@Composable
private fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    decimal: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
        singleLine = true
    )
}
