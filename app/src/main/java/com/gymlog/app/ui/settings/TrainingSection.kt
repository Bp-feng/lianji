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
import com.gymlog.app.data.WorkoutLook
import com.gymlog.app.data.tr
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
    var workoutLook by remember { mutableStateOf(settings.workoutLook) }
    var showLookDialog by remember { mutableStateOf(false) }

    if (showLookDialog) {
        AlertDialog(
            onDismissRequest = { showLookDialog = false },
            title = { Text(tr("训练界面配色", "Workout screen colours")) },
            text = {
                Column {
                    Text(
                        tr(
                            "只管训练中的页面：深色是黑底深灰卡片，在健身房里不刺眼。跟随手机就是看系统有没有开深色模式。下次打开训练时生效。",
                            "Only the workout screen: dark is a black page with dark-grey cards, easy on the eyes in the gym. As the phone follows the system's dark mode. Takes effect the next time a workout opens.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WorkoutLook.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    workoutLook = option
                                    settings.workoutLook = option
                                    showLookDialog = false
                                }
                                .padding(vertical = 2.dp),
                        ) {
                            RadioButton(selected = option == workoutLook, onClick = null)
                            Text(option.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLookDialog = false }) { Text(tr("关闭", "Close")) } },
        )
    }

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

    Text(tr("训练中", "During a workout"), style = MaterialTheme.typography.titleMedium)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showLookDialog = true }
            .padding(vertical = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(tr("训练界面配色", "Workout screen colours"), style = MaterialTheme.typography.bodyLarge)
            Text(
                tr("浅色、深色，或跟随手机的深色模式。", "Light, dark, or as the phone's dark mode."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(workoutLook.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showRuleDialog = true }
            .padding(vertical = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(tr("默认进阶规则", "Default progression"), style = MaterialTheme.typography.bodyLarge)
            Text(
                tr("卡片上建议的重量怎么来。每个动作也可以在卡片菜单里单独设。", "How the weight a card suggests is worked out. Each exercise can have its own, from the card's menu."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(defaultRule.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showWarmupDialog = true }
            .padding(vertical = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(tr("自动加热身组", "Warm-ups by themselves"), style = MaterialTheme.typography.bodyLarge)
            Text(
                tr("按正式重量排好，不计入训练量和纪录。", "Laid out from the work weight; they don't count towards volume or records."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(warmupAuto.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
    SettingSwitch(
        title = tr("标出新纪录", "Mark new records"),
        hint = tr(
            "一组做完就标出破了哪项纪录：最大重量、该重量最多次数、预估 1RM、单组容量。热身组不算。",
            "When a set is ticked, mark the records it beats: heaviest, most reps at the weight, e1RM, biggest set.",
        ),
        checked = recordMarks,
        onCheckedChange = { recordMarks = it; settings.recordMarks = it },
    )
    SettingSwitch(
        title = tr("组前提示离纪录多远", "Say how close a set is to a record"),
        hint = tr("在下一组上方显示，比如“这个重量再多 1 次就破纪录”。", "Above the next set, e.g. “1 more rep for a record at this weight”."),
        checked = recordHints,
        onCheckedChange = { recordHints = it; settings.recordHints = it },
    )
}
