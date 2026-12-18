package com.gymlog.app.ui.workout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.RpeChips
import com.gymlog.app.ui.common.SET_RPE_VALUES
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.StepperRow
import com.gymlog.app.ui.common.WideButton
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
 * Records one set of a weight exercise, in a sheet from the bottom as openGym's: weight and reps
 * start from the set's plan and can be changed for just this set (pyramids, drop sets, an extra
 * rep), an RPE if wanted, and one tap on how it went logs it. 没做完 asks how many reps first.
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

    LianjiSheet(
        onDismissRequest = onDismiss,
        title = info.exerciseName,
        subtitle = stringResource(R.string.modal_set_n, info.setIndex + 1),
    ) {
        if (!showRepEntry) {
            Section {
                StepperRow(
                    title = stringResource(R.string.modal_weight),
                    value = stringResource(R.string.weight_kg, formatKg(weightKg ?: 0.0)),
                    onMinus = { weightKg = stepWeight(weightKg ?: 0.0, -info.weightIncrementKg) },
                    onPlus = { weightKg = stepWeight(weightKg ?: 0.0, info.weightIncrementKg) },
                    minusEnabled = (weightKg ?: 0.0) > 0.0,
                    valueWidth = 84.dp,
                )
                StepperRow(
                    title = stringResource(R.string.modal_reps),
                    value = (reps ?: 0).toString(),
                    onMinus = { reps = ((reps ?: 0) - 1).coerceAtLeast(0) },
                    onPlus = { reps = (reps ?: 0) + 1 },
                    minusEnabled = (reps ?: 0) > 0,
                    divider = true,
                    valueWidth = 84.dp,
                )
            }
            Section(title = stringResource(R.string.modal_rpe), footer = stringResource(R.string.modal_rpe_hint)) {
                RpeChips(SET_RPE_VALUES, rpe, { rpe = it }, modifier = Modifier.fillMaxWidth().padding(12.dp))
            }
            Section(title = tr("这组怎么样", "How did it go", "Com'è andata")) {
                MenuRow(
                    stringResource(R.string.status_easy),
                    onClick = { onComplete(SetStatus.EASY, reps, weightKg, rpe) },
                    subtitle = tr("做完了，还有余力", "Done, with some left in the tank", "Fatta, con ancora margine"),
                    icon = Icons.Default.Check,
                    tint = SetEasyColor,
                )
                MenuRow(
                    stringResource(R.string.status_hard),
                    onClick = { onComplete(SetStatus.HARD, reps, weightKg, rpe) },
                    subtitle = tr("做完了，但很吃力", "Done, but it was a grind", "Fatta, ma è stata dura"),
                    icon = Icons.Default.Whatshot,
                    tint = SetHardColor,
                    divider = true,
                )
                MenuRow(
                    stringResource(R.string.status_incomplete),
                    onClick = {
                        customReps = ((reps ?: 5) - 1).coerceAtLeast(0)
                        showRepEntry = true
                    },
                    subtitle = tr("没做够次数，记下做了几次", "Fell short: say how many reps", "Non completata: indica quante ripetizioni"),
                    icon = Icons.Default.Warning,
                    tint = SetPartialColor,
                    divider = true,
                    chevron = true,
                )
            }
        } else {
            Section(footer = stringResource(R.string.modal_of_target, reps ?: 5)) {
                StepperRow(
                    title = stringResource(R.string.modal_reps_question),
                    value = customReps.toString(),
                    onMinus = { customReps = (customReps - 1).coerceAtLeast(0) },
                    onPlus = { customReps += 1 },
                    minusEnabled = customReps > 0,
                )
            }
            WideButton(stringResource(R.string.action_confirm), { onComplete(SetStatus.PARTIAL, customReps, weightKg, rpe) })
            QuietButton(stringResource(R.string.action_back), { showRepEntry = false })
        }
    }
}
