package com.gymlog.app.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.StepperRow
import com.gymlog.app.ui.common.WideButton
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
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

    fun save() {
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
    }

    LianjiSheet(onDismissRequest = onDismiss, title = tr("进阶规则", "Progression rule", "Regola di progressione"), subtitle = exerciseName) {
        Section {
            RuleOption(
                title = tr("跟设置走（现在是「${defaultRule.label}」）", "As in Settings (now: ${defaultRule.label})", "Come nelle Impostazioni (ora: ${defaultRule.label})"),
                description = null,
                selected = rule == null,
                divider = false,
                onSelect = { rule = null },
            )
            ProgressionRule.entries.forEach { r ->
                RuleOption(r.label, r.description, rule == r, divider = true) { rule = r }
            }
        }
        if ((rule ?: defaultRule) == ProgressionRule.DOUBLE) {
            Section(title = tr("次数区间", "Rep range", "Intervallo di ripetizioni")) {
                StepperRow(
                    tr("最少", "From", "Da"), tr("$bottom 次", "$bottom", "$bottom"),
                    onMinus = { bottom -= 1 }, onPlus = { bottom += 1 },
                    minusEnabled = bottom - 1 >= 1, plusEnabled = bottom + 1 <= top - 1,
                )
                StepperRow(
                    tr("最多", "To", "A"), tr("$top 次", "$top", "$top"),
                    onMinus = { top -= 1 }, onPlus = { top += 1 },
                    minusEnabled = top - 1 >= bottom + 1, plusEnabled = top + 1 <= MAX_RANGE_REPS,
                    divider = true,
                )
            }
        }
        WideButton(tr("保存", "Save", "Salva"), ::save)
        QuietButton(tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}

/** The rule of exercises without one of their own (Settings). */
@Composable
fun DefaultRuleDialog(current: ProgressionRule, onSave: (ProgressionRule) -> Unit, onDismiss: () -> Unit) {
    var rule by remember { mutableStateOf(current) }
    LianjiSheet(
        onDismissRequest = onDismiss,
        title = tr("默认进阶规则", "Default progression", "Progressione predefinita"),
        subtitle = tr("没单独设规则的动作都用这个。每个动作可以在训练卡片的菜单里单独改。", "For every exercise without a rule of its own; set one from a workout card's menu.", "Per ogni esercizio senza una regola propria; impostala dal menu di un esercizio durante l'allenamento."),
    ) {
        Section {
            ProgressionRule.entries.forEachIndexed { i, r ->
                RuleOption(r.label, r.description, rule == r, divider = i > 0) { rule = r }
            }
        }
        WideButton(tr("保存", "Save", "Salva"), { onSave(rule) })
        QuietButton(tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}

/** One rule to pick: its name and what it does, ticked when it is the one. */
@Composable
private fun RuleOption(title: String, description: String?, selected: Boolean, divider: Boolean, onSelect: () -> Unit) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, 14.dp) else Modifier)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.label, fontSize = 16.sp, lineHeight = 21.sp)
            if (description != null) {
                Text(description, color = c.label2, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = c.accentInk,
            modifier = Modifier.size(20.dp).alpha(if (selected) 1f else 0f),
        )
    }
}
