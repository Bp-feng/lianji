package com.gymlog.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SetStatus
import com.gymlog.app.ui.common.RpeChips
import com.gymlog.app.ui.common.SET_RPE_VALUES
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.stepWeight
import com.gymlog.app.ui.theme.SetEasyColor
import com.gymlog.app.ui.theme.SetHardColor
import com.gymlog.app.ui.theme.SetPartialColor

data class SelectedSetInfo(
    val exerciseId: Long,
    val setIndex: Int,
    val set: ExerciseSet,
    val exerciseName: String,
    val targetReps: Int?,
    val weightIncrementKg: Double = 2.5,
    /** Decides which dialog records the set: timed sets get the hold timer. */
    val exerciseType: ExerciseType = ExerciseType.WEIGHT
)

/**
 * Records one set of a weight exercise. Weight and reps start from the set's plan and can be
 * changed for just this set (pyramids, drop sets, an extra rep) before choosing how it went.
 */
@Composable
fun SetCompletionModal(
    info: SelectedSetInfo,
    onComplete: (status: SetStatus, reps: Int?, weightKg: Double?, rpe: Double?) -> Unit,
    onDismiss: () -> Unit
) {
    var showRepEntry by remember { mutableStateOf(false) }
    // Both stay null (no weight / no rep target planned) until the user actually sets them.
    var weightKg by remember { mutableStateOf(info.set.weightKg) }
    var reps by remember { mutableStateOf(info.targetReps) }
    var rpe by remember { mutableStateOf(info.set.rpe) }
    var customReps by remember { mutableIntStateOf(((info.targetReps ?: 5) - 1).coerceAtLeast(0)) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* consume click */ }
        ) {
            if (!showRepEntry) {
                StatusSelectionPage(
                    info = info,
                    weightKg = weightKg,
                    onWeightChange = { weightKg = it },
                    reps = reps,
                    onRepsChange = { reps = it },
                    rpe = rpe,
                    onRpeChange = { rpe = it },
                    onEasy = { onComplete(SetStatus.EASY, reps, weightKg, rpe) },
                    onHard = { onComplete(SetStatus.HARD, reps, weightKg, rpe) },
                    onIncomplete = {
                        customReps = ((reps ?: 5) - 1).coerceAtLeast(0)
                        showRepEntry = true
                    },
                    onCancel = onDismiss
                )
            } else {
                RepEntryPage(
                    targetReps = reps ?: 5,
                    customReps = customReps,
                    onRepsChanged = { customReps = it },
                    onConfirm = { onComplete(SetStatus.PARTIAL, customReps, weightKg, rpe) },
                    onBack = { showRepEntry = false }
                )
            }
        }
    }
}

@Composable
private fun StatusSelectionPage(
    info: SelectedSetInfo,
    weightKg: Double?,
    onWeightChange: (Double) -> Unit,
    reps: Int?,
    onRepsChange: (Int) -> Unit,
    rpe: Double?,
    onRpeChange: (Double?) -> Unit,
    onEasy: () -> Unit,
    onHard: () -> Unit,
    onIncomplete: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            info.exerciseName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            stringResource(R.string.modal_set_n, info.setIndex + 1),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Stepper(
            label = stringResource(R.string.modal_weight),
            value = stringResource(R.string.weight_kg, formatKg(weightKg ?: 0.0)),
            decreaseDescription = stringResource(R.string.card_decrease_weight),
            increaseDescription = stringResource(R.string.card_increase_weight),
            canDecrease = (weightKg ?: 0.0) > 0.0,
            onDecrease = { onWeightChange(stepWeight(weightKg ?: 0.0, -info.weightIncrementKg)) },
            onIncrease = { onWeightChange(stepWeight(weightKg ?: 0.0, info.weightIncrementKg)) }
        )
        Stepper(
            label = stringResource(R.string.modal_reps),
            value = (reps ?: 0).toString(),
            decreaseDescription = stringResource(R.string.modal_decrease_reps),
            increaseDescription = stringResource(R.string.modal_increase_reps),
            canDecrease = (reps ?: 0) > 0,
            onDecrease = { onRepsChange(((reps ?: 0) - 1).coerceAtLeast(0)) },
            onIncrease = { onRepsChange((reps ?: 0) + 1) }
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            stringResource(R.string.modal_rpe),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
        RpeChips(SET_RPE_VALUES, rpe, onRpeChange, modifier = Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.modal_rpe_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onEasy,
            colors = ButtonDefaults.buttonColors(containerColor = SetEasyColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(stringResource(R.string.status_easy), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onHard,
            colors = ButtonDefaults.buttonColors(containerColor = SetHardColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        ) {
            Icon(Icons.Default.Whatshot, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(stringResource(R.string.status_hard), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onIncomplete,
            colors = ButtonDefaults.buttonColors(containerColor = SetPartialColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(stringResource(R.string.status_incomplete), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

@Composable
private fun Stepper(
    label: String,
    value: String,
    decreaseDescription: String,
    increaseDescription: String,
    canDecrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDecrease, enabled = canDecrease, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Remove, contentDescription = decreaseDescription)
        }
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 88.dp)
        )
        IconButton(onClick = onIncrease, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Add, contentDescription = increaseDescription)
        }
    }
}

@Composable
private fun RepEntryPage(
    targetReps: Int,
    customReps: Int,
    onRepsChanged: (Int) -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Text(
                stringResource(R.string.modal_reps_question),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            customReps.toString(),
            fontSize = 72.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            stringResource(R.string.modal_of_target, targetReps),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onRepsChanged((customReps - 1).coerceAtLeast(0)) },
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = stringResource(R.string.modal_decrease_reps),
                    modifier = Modifier.size(32.dp)
                )
            }
            IconButton(
                onClick = { onRepsChanged(customReps + 1) },
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.modal_increase_reps),
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onConfirm,
            colors = ButtonDefaults.buttonColors(containerColor = SetPartialColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(stringResource(R.string.action_confirm), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
