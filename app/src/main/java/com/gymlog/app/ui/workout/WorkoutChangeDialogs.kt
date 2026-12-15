package com.gymlog.app.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.displayName
import com.gymlog.app.data.parseExerciseRest
import com.gymlog.app.ui.common.FieldRow
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.WideButton
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors

/**
 * The workout's exercises with up and down buttons, in a sheet from the bottom. Each move
 * applies at once, so there is nothing to confirm. [progress] is a short "2/4" per exercise id.
 */
@Composable
fun ReorderExercisesDialog(
    exercises: List<Exercise>,
    progress: Map<Long, String>,
    onMove: (from: Int, to: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalLianjiColors.current
    LianjiSheet(onDismissRequest = onDismiss, title = stringResource(R.string.reorder_title)) {
        Section {
            exercises.forEachIndexed { index, exercise ->
                key(exercise.id) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (index > 0) Modifier.hairlineTop(c.sep, 14.dp) else Modifier)
                            .heightIn(min = 54.dp)
                            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(exercise.displayName(), color = c.label, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            progress[exercise.id]?.let {
                                Text(it, color = c.label2, fontSize = 13.sp)
                            }
                        }
                        MoveButton(Icons.Default.KeyboardArrowUp, stringResource(R.string.edit_workout_move_up), index > 0) {
                            onMove(index, index - 1)
                        }
                        MoveButton(Icons.Default.KeyboardArrowDown, stringResource(R.string.edit_workout_move_down), index < exercises.lastIndex) {
                            onMove(index, index + 1)
                        }
                    }
                }
            }
        }
        WideButton(stringResource(R.string.action_finish), onDismiss)
    }
}

/** A round grey up or down button; faded when the exercise can't go further that way. */
@Composable
private fun MoveButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    RoundIconButton(icon, description, onClick, enabled = enabled, container = LocalLianjiColors.current.fill, modifier = Modifier.size(36.dp))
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

    LianjiSheet(
        onDismissRequest = onDismiss,
        title = exercise.displayName(),
        subtitle = stringResource(R.string.add_targets_hint)
    ) {
        Section {
            FieldRow(
                stringResource(R.string.field_sets), sets, { sets = it },
                keyboardType = KeyboardType.Number, isError = count == null
            )
            when (exercise.type) {
                ExerciseType.WEIGHT -> {
                    FieldRow(stringResource(R.string.field_reps), reps, { reps = it }, keyboardType = KeyboardType.Number, divider = true)
                    FieldRow(
                        stringResource(R.string.field_kg), weight, { weight = it },
                        keyboardType = KeyboardType.Decimal, divider = true
                    )
                }
                ExerciseType.TIMED ->
                    FieldRow(
                        stringResource(R.string.field_hold_seconds), hold, { hold = it },
                        keyboardType = KeyboardType.Number, divider = true, isError = holdSec == null
                    )
                ExerciseType.CARDIO -> Unit
            }
            FieldRow(
                stringResource(R.string.field_rest_seconds), rest, { rest = it },
                placeholder = formatMMSS(defaultRestSeconds),
                keyboardType = KeyboardType.Number,
                divider = true
            )
        }
        WideButton(
            stringResource(R.string.action_add),
            {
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
            },
            enabled = valid
        )
        QuietButton(stringResource(R.string.action_cancel), onDismiss)
    }
}

/** More sets than anyone does of one exercise: a typo, not a plan. */
private const val MAX_ADDED_SETS = 20

private fun formatKg(kg: Double): String = if (kg == kg.toLong().toDouble()) kg.toLong().toString() else kg.toString()
