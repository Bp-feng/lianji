package com.gymlog.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.ListRow
import com.gymlog.app.data.warmup.WarmupAuto
import com.gymlog.app.ui.workout.DefaultRuleDialog

/** Settings → 训练中: what the workout cards point out. */
@Composable
fun TrainingSection() {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var recordMarks by remember { mutableStateOf(settings.recordMarks) }
    var recordHints by remember { mutableStateOf(settings.recordHints) }
    var defaultRule by remember { mutableStateOf(settings.defaultProgression) }
    var showRuleDialog by remember { mutableStateOf(false) }
    var warmupAuto by remember { mutableStateOf(settings.warmupAuto) }
    var showWarmupDialog by remember { mutableStateOf(false) }
    var setTrend by remember { mutableStateOf(settings.setTrend) }
    if (showWarmupDialog) {
        AlertDialog(
            onDismissRequest = { showWarmupDialog = false },
            title = { Text(tr("自动加热身组", "Warm-ups by themselves")) },
            text = {
                Column {
                    Text(
                        tr(
                            "开练时按正式重量排好热身组：大重量复合动作从空杆开始爬几组，小重量孤立动作一组或不加。热身组不计入训练量、纪录和进阶，只存在这台手机和备份里。不自动加时也可以在卡片菜单里自己加。",
                            "When a workout starts, lay out warm-ups from the work weight: a heavy compound lift climbs from the empty bar, a light isolation lift gets one or none. Warm-ups don't count towards volume, records or progression, and stay on this phone and in backups. Without this you can still add them from the card's menu.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WarmupAuto.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    warmupAuto = option
                                    settings.warmupAuto = option
                                    showWarmupDialog = false
                                }
                                .padding(vertical = 2.dp),
                        ) {
                            RadioButton(selected = option == warmupAuto, onClick = null)
                            Text(option.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWarmupDialog = false }) { Text(tr("关闭", "Close")) } },
        )
    }

    if (showRuleDialog) {
        DefaultRuleDialog(
            current = defaultRule,
            onSave = { defaultRule = it; settings.defaultProgression = it; showRuleDialog = false },
            onDismiss = { showRuleDialog = false },
        )
    }

    ListRow(
        tr("默认进阶规则", "Default progression"),
        subtitle = tr("卡片上建议的重量怎么来。每个动作也可以在卡片菜单里单独设。", "How the weight a card suggests is worked out. Each exercise can have its own, from the card's menu."),
        value = defaultRule.label,
        chevron = true,
        onClick = { showRuleDialog = true },
    )
    ListRow(
        tr("自动加热身组", "Warm-ups by themselves"),
        subtitle = tr("按正式重量排好，不计入训练量和纪录。", "Laid out from the work weight; they don't count towards volume or records."),
        value = warmupAuto.label,
        chevron = true,
        divider = true,
        onClick = { showWarmupDialog = true },
    )
    SettingSwitch(
        title = tr("标出新纪录", "Mark new records"),
        hint = tr(
            "一组做完就标出破了哪项纪录：最大重量、该重量最多次数、预估 1RM、单组容量。热身组不算。",
            "When a set is ticked, mark the records it beats: heaviest, most reps at the weight, e1RM, biggest set.",
        ),
        checked = recordMarks,
        onCheckedChange = { recordMarks = it; settings.recordMarks = it },
        divider = true,
    )
    SettingSwitch(
        title = tr("每组和上次比", "Compare each set with last time"),
        hint = tr("做完的组号旁标 ↑ = ↓：和上次同一组比，先看重量再看次数，一升一降时看预估 1RM。", "A ↑, = or ↓ by each done set against the same set last time: weight first, then reps; when they pull apart, the estimated 1RM."),
        checked = setTrend,
        onCheckedChange = { setTrend = it; settings.setTrend = it },
        divider = true,
    )
    SettingSwitch(
        title = tr("组前提示离纪录多远", "Say how close a set is to a record"),
        hint = tr("在下一组上方显示，比如“这个重量再多 1 次就破纪录”。", "Above the next set, e.g. “1 more rep for a record at this weight”."),
        checked = recordHints,
        onCheckedChange = { recordHints = it; settings.recordHints = it },
        divider = true,
    )
}
