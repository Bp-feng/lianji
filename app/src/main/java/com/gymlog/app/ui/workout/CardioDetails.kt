package com.gymlog.app.ui.workout

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.CardioEnergy
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.KcalEstimate
import com.gymlog.app.data.KcalSource
import com.gymlog.app.data.displayName
import com.gymlog.app.data.roundKcal
import com.gymlog.app.data.withCardioDetails
import com.gymlog.app.ui.common.formatKg

/** "4.5", "13": the same short form as weights. */
fun formatDecimal(v: Double): String = formatKg(v)

/** Accepts a comma as the decimal mark too, as some keyboards type one. */
fun parseDecimal(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

@StringRes
fun kcalSourceLabel(source: KcalSource): Int = when (source) {
    KcalSource.MEASURED -> R.string.cardio_src_measured
    KcalSource.RUN_EQUATION -> R.string.cardio_src_run
    KcalSource.WALK_EQUATION -> R.string.cardio_src_walk
    KcalSource.MET -> R.string.cardio_src_met
}

@Composable
fun kcalText(e: KcalEstimate): String =
    if (e.source == KcalSource.MEASURED) stringResource(R.string.cardio_kcal_value, e.kcal)
    else stringResource(R.string.cardio_kcal_about, roundKcal(e.kcal))

/** "4.5 km/h · 坡度 13% · 心率 135 · 约 330 千卡"; empty when there is nothing to add. */
@Composable
fun cardioExtrasText(exercise: Exercise, set: ExerciseSet, weightKg: Double?): String {
    val parts = mutableListOf<String>()
    set.speedKmh?.let { parts += stringResource(R.string.cardio_speed_value, formatDecimal(it)) }
    set.inclinePct?.let { parts += stringResource(R.string.cardio_incline_value, formatDecimal(it)) }
    set.avgHr?.let { parts += stringResource(R.string.cardio_hr_value, it) }
    CardioEnergy.estimate(exercise, set, weightKg)?.let { parts += kcalText(it) }
    return parts.joinToString(" · ")
}

/** Total kcal of an exercise's sets for the card header, or null when none can be worked out. */
@Composable
fun cardioSummary(exercise: Exercise, sets: List<ExerciseSet>, weightKg: Double?): String? {
    val estimates = sets.mapNotNull { CardioEnergy.estimate(exercise, it, weightKg) }
    if (estimates.isEmpty()) return null
    val total = estimates.sumOf { it.kcal }
    return if (estimates.all { it.source == KcalSource.MEASURED }) stringResource(R.string.cardio_kcal_value, total)
    else stringResource(R.string.cardio_kcal_about, roundKcal(total))
}

/** The line under a cardio set in a workout: what's recorded beyond time or distance, tap to edit. */
@Composable
fun CardioExtrasLine(exercise: Exercise, set: ExerciseSet, weightKg: Double?, onUpdate: (ExerciseSet) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val text = cardioExtrasText(exercise, set, weightKg)
    val hasDetails = set.speedKmh != null || set.inclinePct != null || set.avgHr != null || set.kcal != null
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { editing = true }
            .padding(start = 32.dp, top = 4.dp, bottom = 2.dp),
    ) {
        if (text.isNotEmpty()) {
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            stringResource(if (hasDetails) R.string.action_edit else R.string.cardio_add_details),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (editing) {
        CardioDetailsDialog(exercise, set, weightKg, onDismiss = { editing = false }, onSave = {
            editing = false
            onUpdate(it)
        })
    }
}

/** The same line, read-only, under a set in a finished workout. */
@Composable
fun CardioExtrasDetail(exercise: Exercise, set: ExerciseSet, weightKg: Double?) {
    val text = cardioExtrasText(exercise, set, weightKg)
    if (text.isEmpty()) return
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 28.dp, bottom = 2.dp),
    )
}

@Composable
fun CardioDetailsDialog(
    exercise: Exercise,
    set: ExerciseSet,
    weightKg: Double?,
    onDismiss: () -> Unit,
    onSave: (ExerciseSet) -> Unit,
) {
    var speed by remember { mutableStateOf(set.speedKmh?.let(::formatDecimal) ?: "") }
    var incline by remember { mutableStateOf(set.inclinePct?.let(::formatDecimal) ?: "") }
    var hr by remember { mutableStateOf(set.avgHr?.toString() ?: "") }
    var kcal by remember { mutableStateOf(set.kcal?.toString() ?: "") }
    val draft = withCardioDetails(exercise, set, parseDecimal(speed), parseDecimal(incline), hr.toIntOrNull(), kcal.toIntOrNull())
    val estimate = CardioEnergy.estimate(exercise, draft.copy(kcal = null), weightKg)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cardio_details_title, exercise.displayName(), set.setNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(speed, { speed = it }, R.string.cardio_speed, decimal = true, Modifier.weight(1f))
                    NumberField(incline, { incline = it }, R.string.cardio_incline, decimal = true, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(hr, { hr = it }, R.string.cardio_hr, decimal = false, Modifier.weight(1f))
                    NumberField(kcal, { kcal = it }, R.string.cardio_kcal, decimal = false, Modifier.weight(1f))
                }
                val distance = draft.distanceM
                if (distance != null && distance != set.distanceM) {
                    Text(
                        stringResource(R.string.cardio_distance_from_speed, formatDecimal(distance / 1000.0)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    when {
                        estimate != null && weightKg != null -> stringResource(
                            R.string.cardio_estimate_line,
                            roundKcal(estimate.kcal),
                            stringResource(kcalSourceLabel(estimate.source)),
                            formatDecimal(weightKg),
                        )
                        weightKg == null -> stringResource(R.string.cardio_need_weight)
                        else -> stringResource(R.string.cardio_need_time)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (draft.kcal != null) {
                    Text(
                        stringResource(R.string.cardio_kcal_entered_wins),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    @StringRes label: Int,
    decimal: Boolean,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v ->
            if (v.length <= 6 && v.all { it.isDigit() || (decimal && (it == '.' || it == ',')) }) onChange(v)
        },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}
