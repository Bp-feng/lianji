package com.gymlog.app.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.tr
import com.gymlog.app.data.warmup.WarmupKind
import com.gymlog.app.data.warmup.WarmupSet
import com.gymlog.app.data.warmup.warmupBlock
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.stepWeight

private const val MAX_WARMUPS = 6
private const val MAX_WARMUP_REPS = 30

/**
 * An exercise's warm-up sets in this workout: [rows] as they are, or the ramp for [workKg] when there
 * are none yet. Saves the rows (none: no warm-ups) and whether they are still the ramp's own, which
 * then follows the work weight.
 */
@Composable
fun WarmupDialog(
    exerciseName: String,
    workKg: Double,
    kind: WarmupKind,
    stepKg: Double,
    rows: List<WarmupSet>,
    onSave: (rows: List<WarmupSet>, auto: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val generated = remember(workKg, kind, stepKg) { warmupBlock(workKg, kind, stepKg) }
    val edit = remember { mutableStateListOf<WarmupSet>().apply { addAll(rows.ifEmpty { generated }) } }
    var auto by remember { mutableStateOf(rows.isEmpty() || rows.all { it.auto }) }
    fun change(i: Int, row: WarmupSet) {
        edit[i] = row
        auto = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("$exerciseName 热身组", "$exerciseName: warm-ups")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    tr(
                        "正式重量 ${formatKg(workKg)} kg。热身组不计入训练量、纪录和进阶。",
                        "Work weight ${formatKg(workKg)} kg. Warm-ups don't count towards volume, records or progression.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (edit.isEmpty()) {
                    Text(
                        tr("这个重量不用热身组。也可以自己加一组。", "No warm-ups needed at this weight. You can still add one."),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                edit.forEachIndexed { i, row ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("${i + 1}", modifier = Modifier.width(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SmallStepper(
                            text = if (row.weightKg <= 0) tr("自重", "Body") else "${formatKg(row.weightKg)} kg",
                            onMinus = { change(i, row.copy(weightKg = stepWeight(row.weightKg, -stepKg))) },
                            onPlus = { change(i, row.copy(weightKg = stepWeight(row.weightKg, stepKg))) },
                            minusEnabled = row.weightKg > 0,
                            modifier = Modifier.weight(1.2f),
                        )
                        SmallStepper(
                            text = tr("${row.reps} 次", "× ${row.reps}"),
                            onMinus = { change(i, row.copy(reps = row.reps - 1)) },
                            onPlus = { change(i, row.copy(reps = row.reps + 1)) },
                            minusEnabled = row.reps > 1,
                            plusEnabled = row.reps < MAX_WARMUP_REPS,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { edit.removeAt(i); auto = false }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = tr("删掉这组", "Remove"), modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (edit.size < MAX_WARMUPS) {
                        TextButton(onClick = {
                            val last = edit.lastOrNull()
                            edit += WarmupSet(
                                sessionId = 0, exerciseId = 0, position = edit.size,
                                weightKg = last?.let { minOf(stepWeight(it.weightKg, stepKg), workKg) } ?: kind.barKg,
                                reps = 5,
                            )
                            auto = false
                        }) { Text(tr("加一组", "Add one")) }
                    }
                    TextButton(onClick = {
                        edit.clear()
                        edit.addAll(generated)
                        auto = true
                    }) { Text(tr("按正式重量重排", "Rebuild from work weight")) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(edit.toList(), auto) }) { Text(tr("保存", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

@Composable
private fun SmallStepper(
    text: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        IconButton(onClick = onMinus, enabled = minusEnabled, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Remove, contentDescription = tr("减", "Less"), modifier = Modifier.size(16.dp))
        }
        Text(
            text,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onPlus, enabled = plusEnabled, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Add, contentDescription = tr("加", "More"), modifier = Modifier.size(16.dp))
        }
    }
}
