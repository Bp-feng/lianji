package com.gymlog.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    SettingSwitch(
        title = tr("标出新纪录", "Mark new records"),
        hint = tr(
            "一组做完就标出破了哪项纪录：最大重量、该重量最多次数、预估 1RM、单组容量。",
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
