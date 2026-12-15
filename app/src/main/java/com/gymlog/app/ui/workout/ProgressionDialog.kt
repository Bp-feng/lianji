package com.gymlog.app.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.progression.ExerciseProgression
import com.gymlog.app.data.progression.ProgressionRule
import com.gymlog.app.data.progression.repRange
import com.gymlog.app.data.tr

private const val MAX_RANGE_REPS = 50

/**
 * An exercise's own progression rule, or the default from Settings ([defaultRule]); double
 * progression with its rep range. [fallbackTop] is the plan's reps (or last time's best), the
 * range's top until one is set. Saves null for the default.
 */
@Composable
fun ProgressionRuleDialog(
    exerciseId: Long,
    exerciseName: String,
    current: ExerciseProgression?,
    defaultRule: ProgressionRule,
    fallbackTop: Int?,
    onSave: (ExerciseProgression?) -> Unit,
    onDismiss: () -> Unit,
) {
    // null: follow the default.
    var rule by remember { mutableStateOf(ProgressionRule.fromStored(current?.rule)) }
    val initial = repRange(current?.repsMin, current?.repsMax, fallbackTop)
    var bottom by remember { mutableIntStateOf(initial.bottom) }
    var top by remember { mutableIntStateOf(initial.top) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("$exerciseName 的进阶规则", "$exerciseName: progression")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                RuleOption(
                    title = tr("跟设置走（现在是「${defaultRule.label}」）", "As in Settings (now: ${defaultRule.label})"),
                    description = null,
                    selected = rule == null,
                    onSelect = { rule = null },
                )
                ProgressionRule.entries.forEach { r ->
                    RuleOption(r.label, r.description, rule == r) { rule = r }
                }
                if ((rule ?: defaultRule) == ProgressionRule.DOUBLE) {
                    Text(
                        tr("次数区间", "Rep range"),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    RepsStepper(tr("最少", "From"), bottom, 1..(top - 1)) { bottom = it }
                    RepsStepper(tr("最多", "To"), top, (bottom + 1)..MAX_RANGE_REPS) { top = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val chosen = rule
                // A range is kept only when it isn't the default one, so a changed plan still moves it.
                val default = repRange(null, null, fallbackTop)
                val custom = bottom != default.bottom || top != default.top
                onSave(
                    chosen?.let {
                        ExerciseProgression(
                            exerciseId = exerciseId,
                            rule = it.name,
                            repsMin = bottom.takeIf { custom },
                            repsMax = top.takeIf { custom },
                        )
                    }
                )
            }) { Text(tr("保存", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

/** The rule of exercises without one of their own (Settings). */
@Composable
fun DefaultRuleDialog(current: ProgressionRule, onSave: (ProgressionRule) -> Unit, onDismiss: () -> Unit) {
    var rule by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("默认进阶规则", "Default progression")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    tr("没单独设规则的动作都用这个。每个动作可以在训练卡片的菜单里单独改。", "For every exercise without a rule of its own; set one from a workout card's menu."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ProgressionRule.entries.forEach { r ->
                    RuleOption(r.label, r.description, rule == r) { rule = r }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(rule) }) { Text(tr("保存", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

@Composable
private fun RuleOption(title: String, description: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RepsStepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange(value - 1) }, enabled = value - 1 in range) {
            Icon(Icons.Default.Remove, contentDescription = tr("少一次", "One fewer"))
        }
        Text(tr("$value 次", "$value"), fontWeight = FontWeight.Bold)
        IconButton(onClick = { onChange(value + 1) }, enabled = value + 1 in range) {
            Icon(Icons.Default.Add, contentDescription = tr("多一次", "One more"))
        }
    }
}
