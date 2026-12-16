package com.gymlog.app.ui.settings

import com.gymlog.app.data.DELOAD_EVERY_CHOICES
import com.gymlog.app.data.FORGOTTEN_ASK_CHOICES
import com.gymlog.app.data.withEvery
import java.time.LocalDate
import com.gymlog.app.data.FORGOTTEN_GRACE_MINUTES
import com.gymlog.app.data.forgottenAskLabel
import com.gymlog.app.service.ForgottenWorkout
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.Section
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
    var deload by remember { mutableStateOf(settings.deload) }
    var showDeloadSheet by remember { mutableStateOf(false) }
    var recapCards by remember { mutableStateOf(settings.recapCards) }
    if (showDeloadSheet) {
        LianjiSheet(
            onDismissRequest = { showDeloadSheet = false },
            title = tr("减载周", "Deload weeks"),
            subtitle = tr(
                "每隔几周轻松一周：从计划开始的训练每个动作约 6 成组数，重量不加，这些训练也不算进加重和退重。从这周算起，第 N 周是减载周；到时日历上可以推迟一周或这周不减。",
                "One easy week every few: workouts from a plan get about 60% of their sets at the same weight, and stay out of the progression rules. Counted from this week, every Nth week is one; the calendar lets you push it back a week or skip it.",
            ),
        ) {
            Section {
                DELOAD_EVERY_CHOICES.forEachIndexed { i, n ->
                    MenuRow(
                        deloadLabel(n),
                        {
                            deload = deload.withEvery(n, LocalDate.now())
                            settings.deload = deload
                            showDeloadSheet = false
                        },
                        selected = n == deload.every,
                        divider = i > 0,
                    )
                }
            }
        }
    }
    var forgottenAsk by remember { mutableStateOf(settings.forgottenAskMinutes) }
    var showForgottenSheet by remember { mutableStateOf(false) }
    if (showForgottenSheet) {
        LianjiSheet(
            onDismissRequest = { showForgottenSheet = false },
            title = tr("忘了结束训练", "Forgotten workouts"),
            subtitle = tr(
                "训练这么久没动静（没记组、没在休息或计时）就发通知问「还在练吗？」。$FORGOTTEN_GRACE_MINUTES 分钟内不回答，就按最后一组的时间加一次休息结束，时长不会被拉长；一组都没做的训练只问不结束。",
                "When a workout goes this long with nothing logged and no rest or hold running, a notification asks if you're still training. With no answer in $FORGOTTEN_GRACE_MINUTES min it ends at its last set plus a rest, so its length stays true; one with no set done is only asked about.",
            ),
        ) {
            Section {
                FORGOTTEN_ASK_CHOICES.forEachIndexed { i, m ->
                    MenuRow(
                        if (m <= 0) tr("不问", "Never") else tr("$m 分钟", "$m min"),
                        {
                            forgottenAsk = m
                            settings.forgottenAskMinutes = m
                            ForgottenWorkout.settingChanged(context)
                            showForgottenSheet = false
                        },
                        selected = m == forgottenAsk,
                        divider = i > 0,
                    )
                }
            }
        }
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
    ListRow(
        tr("忘了结束训练", "Forgotten workouts"),
        subtitle = tr("很久没动静就问一声，没人回答就按最后一组结束。", "Asks when a workout goes quiet; ends it at its last set if nobody answers."),
        value = forgottenAskLabel(forgottenAsk),
        chevron = true,
        divider = true,
        onClick = { showForgottenSheet = true },
    )
    ListRow(
        tr("减载周", "Deload weeks"),
        subtitle = tr("每隔几周练轻一周，让身体缓一缓。", "An easier week every few, to let the body catch up."),
        value = deloadLabel(deload.every),
        chevron = true,
        divider = true,
        onClick = { showDeloadSheet = true },
    )
    SettingSwitch(
        title = tr("成绩下降时建议减载", "Suggest a deload when numbers drop"),
        hint = tr(
            "最近两周多数动作的预估 1RM 比前两周低 2% 以上，日历上问一声下周要不要减载。",
            "When most lifts' estimated 1RM over the last two weeks is 2% or more below the two before, the calendar asks about a deload next week.",
        ),
        checked = deload.auto,
        onCheckedChange = { deload = deload.copy(auto = it); settings.deload = deload },
        divider = true,
    )
    SettingSwitch(
        title = tr("周 / 月小结", "Weekly and monthly recap"),
        hint = tr("每周一在日历上回顾上周，每月 1 号回顾上个月。", "On Mondays the calendar looks back at last week, on the 1st at last month."),
        checked = recapCards,
        onCheckedChange = { recapCards = it; settings.recapCards = it },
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

private fun deloadLabel(every: Int): String = if (every <= 0) tr("不安排", "Off") else tr("每 $every 周", "Every $every weeks")
