package com.gymlog.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.WideButton
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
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

    val c = LocalLianjiColors.current
    LianjiSheet(
        onDismissRequest = onDismiss,
        title = tr("热身组", "Warm-up sets", "Serie di riscaldamento"),
        subtitle = tr(
            "$exerciseName · 正式重量 ${formatKg(workKg)} kg。热身组不计入训练量、纪录和进阶。",
            "$exerciseName · work weight ${formatKg(workKg)} kg. Warm-ups don't count towards volume, records or progression.",
            "$exerciseName · peso di lavoro ${formatKg(workKg)} kg. Il riscaldamento non conta per volume, record o progressione.",
        ),
    ) {
        if (edit.isEmpty()) {
            Text(
                tr("这个重量不用热身组。也可以自己加一组。", "No warm-ups needed at this weight. You can still add one.", "A questo peso non serve riscaldamento. Puoi comunque aggiungerne una serie."),
                color = c.label2,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else Section {
            edit.forEachIndexed { i, row ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (i > 0) Modifier.hairlineTop(c.sep, 14.dp) else Modifier)
                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    // The warm-up's number, in a small grey square as the sets are on the card.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(c.fill)
                    ) {
                        Text("${i + 1}", color = c.label2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    SmallStepper(
                        text = if (row.weightKg <= 0) tr("自重", "Body", "Corpo") else "${formatKg(row.weightKg)} kg",
                        onMinus = { change(i, row.copy(weightKg = stepWeight(row.weightKg, -stepKg))) },
                        onPlus = { change(i, row.copy(weightKg = stepWeight(row.weightKg, stepKg))) },
                        minusEnabled = row.weightKg > 0,
                        modifier = Modifier.weight(1.25f),
                    )
                    SmallStepper(
                        text = tr("${row.reps} 次", "× ${row.reps}", "× ${row.reps}"),
                        onMinus = { change(i, row.copy(reps = row.reps - 1)) },
                        onPlus = { change(i, row.copy(reps = row.reps + 1)) },
                        minusEnabled = row.reps > 1,
                        plusEnabled = row.reps < MAX_WARMUP_REPS,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = tr("删掉这组", "Remove", "Togli")) { edit.removeAt(i); auto = false }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = tr("删掉这组", "Remove", "Togli"), tint = c.label2, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Section {
            if (edit.size < MAX_WARMUPS) {
                MenuRow(
                    tr("加一组", "Add one", "Aggiungi"),
                    {
                        val last = edit.lastOrNull()
                        edit += WarmupSet(
                            sessionId = 0, exerciseId = 0, position = edit.size,
                            weightKg = last?.let { minOf(stepWeight(it.weightKg, stepKg), workKg) } ?: kind.barKg,
                            reps = 5,
                        )
                        auto = false
                    },
                    icon = Icons.Default.Add,
                )
            }
            MenuRow(
                tr("按正式重量重排", "Rebuild from work weight", "Ricalcola dal peso di lavoro"),
                {
                    edit.clear()
                    edit.addAll(generated)
                    auto = true
                },
                icon = Icons.Default.Refresh,
                divider = edit.size < MAX_WARMUPS,
            )
        }
        WideButton(tr("保存", "Save", "Salva"), { onSave(edit.toList(), auto) })
        QuietButton(tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}

/** − value +, with small round grey buttons. */
@Composable
private fun SmallStepper(
    text: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    val c = LocalLianjiColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        RoundIconButton(Icons.Default.Remove, tr("减", "Less", "Meno"), onMinus, enabled = minusEnabled, container = c.fill, modifier = Modifier.size(30.dp))
        Text(
            text,
            color = c.label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f),
        )
        RoundIconButton(Icons.Default.Add, tr("加", "More", "Più"), onPlus, enabled = plusEnabled, container = c.fill, modifier = Modifier.size(30.dp))
    }
}
