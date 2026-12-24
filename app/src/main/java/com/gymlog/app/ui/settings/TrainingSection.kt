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
            title = tr("减载周", "Deload weeks", "Settimane di scarico"),
            subtitle = tr(
                "每隔几周轻松一周：从计划开始的训练每个动作约 6 成组数，重量不加，这些训练也不算进加重和退重。从这周算起，第 N 周是减载周；到时日历上可以推迟一周或这周不减。",
                "One easy week every few: workouts from a plan get about 60% of their sets at the same weight, and stay out of the progression rules. Counted from this week, every Nth week is one; the calendar lets you push it back a week or skip it.",
                "Una settimana facile ogni tanto: gli allenamenti da una scheda hanno circa il 60% delle serie allo stesso peso, e restano fuori dalle regole di progressione. Contando da questa settimana, ogni N-esima settimana è di scarico; dal calendario puoi rimandarla di una settimana o saltarla.",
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
            title = tr("忘了结束训练", "Forgotten workouts", "Allenamenti dimenticati"),
            subtitle = tr(
                "训练这么久没动静且没有计时，就发通知问「还在练吗？」。如果 $FORGOTTEN_GRACE_MINUTES 分钟后通知仍在、训练也没新记录，就按最后一组的时间加一次休息结束。没做过组、通知被关闭或划掉时，训练会继续。",
                "After this much inactivity with no timer running, a notification asks if you're still training. If it is still there after $FORGOTTEN_GRACE_MINUTES min and nothing has changed, the workout ends at the last set plus a rest. It stays open if no set was logged or the notification was blocked or dismissed.",
                "Dopo questo periodo di inattività senza un timer attivo, una notifica chiede se ti stai ancora allenando. Se dopo $FORGOTTEN_GRACE_MINUTES min è ancora visibile e non ci sono novità, l’allenamento termina all’ultima serie più un recupero. Rimane aperto se non hai registrato serie o la notifica è stata bloccata o rimossa.",
            ),
        ) {
            Section {
                FORGOTTEN_ASK_CHOICES.forEachIndexed { i, m ->
                    MenuRow(
                        if (m <= 0) tr("不问", "Never", "Mai") else tr("$m 分钟", "$m min", "$m min"),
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
            title = { Text(tr("自动加热身组", "Warm-ups by themselves", "Riscaldamento automatico")) },
            text = {
                Column {
                    Text(
                        tr(
                            "开练时按正式重量排好热身组：大重量复合动作从空杆开始爬几组，小重量孤立动作一组或不加。热身组不计入训练量、纪录和进阶，只存在这台手机和备份里。不自动加时也可以在卡片菜单里自己加。",
                            "When a workout starts, lay out warm-ups from the work weight: a heavy compound lift climbs from the empty bar, a light isolation lift gets one or none. Warm-ups don't count towards volume, records or progression, and stay on this phone and in backups. Without this you can still add them from the card's menu.",
                            "All'inizio dell'allenamento, prepara le serie di riscaldamento dal peso di lavoro: un multiarticolare pesante sale dal bilanciere scarico, un esercizio di isolamento leggero ne ha una o nessuna. Il riscaldamento non conta per volume, record o progressione, e resta su questo telefono e nei backup. Senza questa opzione puoi comunque aggiungerlo dal menu dell'esercizio.",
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
            confirmButton = { TextButton(onClick = { showWarmupDialog = false }) { Text(tr("关闭", "Close", "Chiudi")) } },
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
        tr("默认进阶规则", "Default progression", "Progressione predefinita"),
        subtitle = tr("卡片上建议的重量怎么来。每个动作也可以在卡片菜单里单独设。", "How the weight a card suggests is worked out. Each exercise can have its own, from the card's menu.", "Come viene calcolato il peso suggerito per un esercizio. Ogni esercizio può avere la sua, dal menu dell'esercizio."),
        value = defaultRule.label,
        chevron = true,
        onClick = { showRuleDialog = true },
    )
    ListRow(
        tr("自动加热身组", "Warm-ups by themselves", "Riscaldamento automatico"),
        subtitle = tr("按正式重量排好，不计入训练量和纪录。", "Laid out from the work weight; they don't count towards volume or records.", "Preparate dal peso di lavoro; non contano per volume o record."),
        value = warmupAuto.label,
        chevron = true,
        divider = true,
        onClick = { showWarmupDialog = true },
    )
    SettingSwitch(
        title = tr("标出新纪录", "Mark new records", "Segna i nuovi record"),
        hint = tr(
            "一组做完就标出破了哪项纪录：最大重量、该重量最多次数、预估 1RM、单组容量。热身组不算。",
            "When a set is ticked, mark the records it beats: heaviest, most reps at the weight, e1RM, biggest set.",
            "Quando spunti una serie, segna i record che batte: più pesante, più ripetizioni a quel peso, 1RM stimato, serie con più volume.",
        ),
        checked = recordMarks,
        onCheckedChange = { recordMarks = it; settings.recordMarks = it },
        divider = true,
    )
    SettingSwitch(
        title = tr("每组和上次比", "Compare each set with last time", "Confronta ogni serie con l'ultima volta"),
        hint = tr("做完的组号旁标 ↑ = ↓：和上次同一组比，先看重量再看次数，一升一降时看预估 1RM。", "A ↑, = or ↓ by each done set against the same set last time: weight first, then reps; when they pull apart, the estimated 1RM.", "Un ↑, = o ↓ accanto a ogni serie fatta, rispetto alla stessa serie dell'ultima volta: prima il peso, poi le ripetizioni; se vanno in direzioni opposte, l'1RM stimato."),
        checked = setTrend,
        onCheckedChange = { setTrend = it; settings.setTrend = it },
        divider = true,
    )
    ListRow(
        tr("忘了结束训练", "Forgotten workouts", "Allenamenti dimenticati"),
        subtitle = tr("很久没动静就问一声，没人回答就按最后一组结束。", "Asks when a workout goes quiet; ends it at its last set if nobody answers.", "Chiede conferma quando un allenamento resta fermo; lo termina all'ultima serie se nessuno risponde."),
        value = forgottenAskLabel(forgottenAsk),
        chevron = true,
        divider = true,
        onClick = { showForgottenSheet = true },
    )
    ListRow(
        tr("减载周", "Deload weeks", "Settimane di scarico"),
        subtitle = tr("每隔几周练轻一周，让身体缓一缓。", "An easier week every few, to let the body catch up.", "Una settimana più leggera ogni tanto, per far recuperare il corpo."),
        value = deloadLabel(deload.every),
        chevron = true,
        divider = true,
        onClick = { showDeloadSheet = true },
    )
    SettingSwitch(
        title = tr("成绩下降时建议减载", "Suggest a deload when numbers drop", "Suggerisci uno scarico quando i numeri calano"),
        hint = tr(
            "最近两周多数动作的预估 1RM 比前两周低 2% 以上，日历上问一声下周要不要减载。",
            "When most lifts' estimated 1RM over the last two weeks is 2% or more below the two before, the calendar asks about a deload next week.",
            "Quando l'1RM stimato della maggior parte degli esercizi nelle ultime due settimane è almeno il 2% sotto le due precedenti, il calendario propone uno scarico la settimana dopo.",
        ),
        checked = deload.auto,
        onCheckedChange = { deload = deload.copy(auto = it); settings.deload = deload },
        divider = true,
    )
    SettingSwitch(
        title = tr("周 / 月小结", "Weekly and monthly recap", "Riepilogo settimanale e mensile"),
        hint = tr("每周一在日历上回顾上周，每月 1 号回顾上个月。", "On Mondays the calendar looks back at last week, on the 1st at last month.", "Il lunedì il calendario riassume la settimana scorsa, il primo del mese il mese scorso."),
        checked = recapCards,
        onCheckedChange = { recapCards = it; settings.recapCards = it },
        divider = true,
    )
    SettingSwitch(
        title = tr("组前提示离纪录多远", "Say how close a set is to a record", "Indica quanto manca a un record"),
        hint = tr("在下一组上方显示，比如“这个重量再多 1 次就破纪录”。", "Above the next set, e.g. “1 more rep for a record at this weight”.", "Sopra la serie successiva, per esempio “1 ripetizione in più per un record a questo peso”."),
        checked = recordHints,
        onCheckedChange = { recordHints = it; settings.recordHints = it },
        divider = true,
    )
}

private fun deloadLabel(every: Int): String = if (every <= 0) tr("不安排", "Off", "No") else tr("每 $every 周", "Every $every weeks", "Ogni $every settimane")
