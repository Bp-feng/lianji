package com.gymlog.app.ui.workout

import com.gymlog.app.data.records.TrendDir
import com.gymlog.app.ui.theme.SetEasyColor
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gymlog.app.data.tr
import com.gymlog.app.ui.calendar.durationText
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.NoteField
import com.gymlog.app.ui.common.NumberStrip
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.RpeChips
import com.gymlog.app.ui.common.SESSION_RPE_VALUES
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.WideButton
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlin.math.roundToLong

/*
 * The end of a workout, after openGym's (frontend/src/sheets.jsx and views/Workout.jsx, AGPL-3.0;
 * see NOTICE.md): one sheet with both ways out, a summary once it is saved, and at the bottom of
 * the list the rows for adding an exercise or a note and the finish button. No code, name or icon
 * of openGym's is used.
 */

/** An exercise and the sets of it still unticked, for the finish sheet ("卧推 2 组"). */
data class Unticked(val name: String, val count: Int)

/**
 * 完成: what is still unticked, how hard the whole workout felt, then 完成并保存 or 放弃.
 * [allDone] words it as the end of the workout, with 继续练 for whoever has more in them.
 */
@Composable
fun FinishWorkoutSheet(
    setsDone: Int,
    unticked: List<Unticked>,
    rpe: Double?,
    onRpe: (Double?) -> Unit,
    onSave: () -> Unit,
    onDiscard: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val left = unticked.sumOf { it.count }
    val title = when {
        setsDone == 0 -> tr("还没记任何一组", "Nothing logged yet", "Ancora niente registrato")
        left > 0 -> tr("提前结束？", "Finish early?", "Terminare prima?")
        else -> tr("整个训练都做完了！", "That's the whole workout!", "Hai fatto tutto l'allenamento!")
    }
    val subtitle = when {
        setsDone == 0 -> tr("一组都还没打勾，还是要结束吗？", "You haven't ticked any sets. Finish anyway?", "Non hai spuntato nessuna serie. Terminare comunque?")
        left > 0 -> tr(
            "还有 $left 组没打勾：${unticked.joinToString("、") { "${it.name} ${it.count} 组" }}。没打勾的组不算进记录。",
            "$left sets still unticked: ${unticked.joinToString(", ") { "${it.name} ${it.count}" }}. Unticked sets aren't logged.",
            "${if (left == 1) "1 serie ancora da spuntare" else "$left serie ancora da spuntare"}: ${unticked.joinToString(", ") { "${it.name} ${it.count}" }}. Le serie non spuntate non vengono registrate."
        )
        else -> tr("都练完了，辛苦了。记一下整体感觉就保存。", "All done, nice work. Say how it felt and save it.", "Tutto fatto, ottimo lavoro. Indica com'è andata e salva.")
    }
    LianjiSheet(onDismissRequest = onDismiss, title = title, subtitle = subtitle) {
        Section(title = tr("整体感觉多累？（整体 RPE，可不填）", "How hard was the whole workout? (RPE, optional)", "Quanto è stato duro l'allenamento? (RPE, facoltativo)")) {
            RpeChips(SESSION_RPE_VALUES, rpe, onRpe, modifier = Modifier.fillMaxWidth().padding(12.dp))
        }
        Section {
            MenuRow(tr("完成并保存", "Finish and save", "Termina e salva"), onSave, icon = Icons.Default.Flag, accent = true)
        }
        if (onDiscard != null) {
            Section {
                MenuRow(
                    tr("放弃这次训练", "Discard workout", "Scarta l'allenamento"),
                    onDiscard,
                    subtitle = tr("这次的组都不留", "None of its sets are kept", "Nessuna delle sue serie viene tenuta"),
                    icon = Icons.Default.Delete,
                    danger = true,
                )
            }
        }
        QuietButton(if (left == 0 && setsDone > 0) tr("继续练", "Keep going", "Continua") else tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}

/** Are you sure: 放弃 deletes the workout and all its sets. */
@Composable
fun DiscardWorkoutSheet(title: String, text: String, deleteLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    LianjiSheet(onDismissRequest = onDismiss, title = title, subtitle = text) {
        Section {
            MenuRow(deleteLabel, onConfirm, icon = Icons.Default.Delete, danger = true)
        }
        QuietButton(tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}

/** A lift of a saved workout: [today] and [last] time in short, what the [next] session opens at, and which way it went. */
data class LiftCompare(val name: String, val today: String, val last: String?, val next: String?, val dir: TrendDir?)

/** What a saved workout came to: its length, volume, sets, the records it set (exercise, what) and each lift against last time. */
data class WorkoutSummary(
    val minutes: Int,
    val volumeKg: Double,
    val setsDone: Int,
    val setsTotal: Int,
    val records: List<Pair<String, String>>,
    val lifts: List<LiftCompare> = emptyList(),
)

/** Shown once the workout is saved; [onDone] leaves the workout. */
@Composable
fun WorkoutSummaryDialog(summary: WorkoutSummary, onDone: () -> Unit) {
    val c = LocalLianjiColors.current
    Dialog(onDismissRequest = onDone) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(c.page)
                .padding(18.dp)
        ) {
            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = c.accentInk, modifier = Modifier.size(44.dp))
            Text(tr("训练完成！", "Workout complete!", "Allenamento completato!"), color = c.label, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            NumberStrip(
                listOf(
                    tr("时长", "Time", "Tempo") to durationText(summary.minutes),
                    tr("训练量", "Volume", "Volume") to "%,d kg".format(summary.volumeKg.roundToLong()),
                )
            )
            NumberStrip(
                listOf(
                    tr("组数", "Sets", "Serie") to "${summary.setsDone} / ${summary.setsTotal}",
                    tr("新纪录", "Records", "Record") to if (summary.records.isEmpty()) "–" else summary.records.size.toString(),
                ),
                highlight = if (summary.records.isEmpty()) emptySet() else setOf(1)
            )
            if (summary.records.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    summary.records.forEach { (name, what) ->
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = c.gold, modifier = Modifier.size(15.dp).padding(top = 2.dp))
                            Text("$name · $what", color = c.label, fontSize = 14.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }
            if (summary.lifts.isNotEmpty()) LiftLines(summary.lifts)
            WideButton(tr("好的", "Nice!", "Ottimo!"), onDone)
        }
    }
}

/** Each lift today against last time, and the next session's weight: openGym's "last time / next time". */
@Composable
private fun LiftLines(lifts: List<LiftCompare>) {
    val c = LocalLianjiColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
    ) {
        lifts.forEachIndexed { i, l ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (i > 0) Modifier.hairlineTop(c.sep, 12.dp) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(l.name, color = c.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    l.dir?.let { d ->
                        Text(
                            when (d) {
                                TrendDir.UP -> tr("↑ 比上次好", "↑ better", "↑ meglio")
                                TrendDir.DOWN -> tr("↓ 比上次差", "↓ down", "↓ peggio")
                                TrendDir.SAME -> tr("= 和上次一样", "= same", "= uguale")
                            },
                            color = when (d) {
                                TrendDir.UP -> SetEasyColor
                                TrendDir.DOWN -> Color(0xFFFF453A)
                                TrendDir.SAME -> c.label2
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(tr("今天 ${l.today}", "Today ${l.today}", "Oggi ${l.today}"), color = c.label, fontSize = 13.sp, lineHeight = 18.sp)
                if (l.last != null) Text(tr("上次 ${l.last}", "Last ${l.last}", "Ultima ${l.last}"), color = c.label2, fontSize = 13.sp, lineHeight = 18.sp)
                if (l.next != null) Text(tr("下次 ${l.next}", "Next ${l.next}", "Prossima ${l.next}"), color = c.accentInk, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

/** The workout's note: how it went, a seat height, anything for next time. */
@Composable
fun SessionNoteSheet(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    LianjiSheet(onDismissRequest = onDismiss, title = tr("训练备注", "Workout note", "Nota dell'allenamento")) {
        Section {
            NoteField(
                value = text,
                onValueChange = { text = it },
                placeholder = tr("今天状态、器械调到几档、下次要注意的……", "How it went, a seat setting, something for next time…", "Com'è andata, una regolazione del sedile, qualcosa per la prossima volta…"),
                minLines = 4,
            )
        }
        WideButton(tr("保存", "Save", "Salva"), { onSave(text.trim()) })
        QuietButton(tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}

/**
 * The bottom of the workout's list: adding an exercise and the workout's note as one card of two
 * rows, then the finish button, filled once every set is done and quiet before that.
 */
@Composable
fun WorkoutEndRows(
    note: String?,
    exercisesDone: Int,
    exercisesTotal: Int,
    allDone: Boolean,
    canFinish: Boolean,
    onAddExercise: () -> Unit,
    onNote: (() -> Unit)?,
    onFinish: () -> Unit,
) {
    val c = LocalLianjiColors.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Section {
            EndRow(Icons.Outlined.AddCircleOutline, tr("添加动作", "Add exercise", "Aggiungi esercizio"), null, accent = true, divider = false, onClick = onAddExercise)
            if (onNote != null) {
                EndRow(
                    Icons.AutoMirrored.Outlined.Notes,
                    if (note.isNullOrBlank()) tr("写训练备注", "Add a workout note", "Aggiungi una nota all'allenamento") else tr("训练备注", "Workout note", "Nota dell'allenamento"),
                    note?.takeIf { it.isNotBlank() },
                    accent = false,
                    divider = true,
                    onClick = onNote,
                )
            }
        }
        if (canFinish && exercisesTotal > 0) {
            if (allDone) {
                WideButton(tr("完成训练", "Finish workout", "Termina l'allenamento"), onFinish, icon = Icons.Default.Flag)
            } else {
                Text(
                    tr("提前结束 · 已完成 $exercisesDone/$exercisesTotal 个动作", "Finish early · $exercisesDone/$exercisesTotal exercises", "Termina prima · $exercisesDone/$exercisesTotal esercizi"),
                    color = c.label2,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onFinish)
                        .padding(vertical = 13.dp)
                )
            }
        }
    }
}

@Composable
private fun EndRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    note: String?,
    accent: Boolean,
    divider: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, 48.dp) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (accent) c.accentInk else if (note != null) c.gold else c.label2, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (accent) c.accentInk else c.label, fontSize = 16.sp)
            if (note != null) {
                Text(note, color = c.label2, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!accent) com.gymlog.app.ui.common.Chevron()
    }
}
