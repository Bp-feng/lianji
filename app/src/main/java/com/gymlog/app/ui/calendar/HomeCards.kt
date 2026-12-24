package com.gymlog.app.ui.calendar

import com.gymlog.app.data.pluralIt
import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.Performance
import com.gymlog.app.data.SessionExtras
import com.gymlog.app.data.added
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.Recap
import com.gymlog.app.data.core.RecapKind
import com.gymlog.app.data.core.StreakInfo
import com.gymlog.app.data.core.WeekLeft
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.core.fmtK
import com.gymlog.app.data.core.md2
import com.gymlog.app.data.core.mondayOf
import com.gymlog.app.data.core.recapDue
import com.gymlog.app.data.core.streak
import com.gymlog.app.data.core.weekLeft
import com.gymlog.app.data.deloadSuggestion
import com.gymlog.app.data.deloadWhy
import com.gymlog.app.data.dismissedFor
import com.gymlog.app.data.performanceTrend
import com.gymlog.app.data.pushedBack
import com.gymlog.app.data.skipped
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.AccentPill
import com.gymlog.app.ui.common.CardHead
import com.gymlog.app.ui.common.IconSquare
import com.gymlog.app.ui.common.ItemCard
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.RowText
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.TintedPill
import com.gymlog.app.ui.common.fittingSize
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.LocalDate

/*
 * The cards under 今天 on the 日历: the week streak and what is left of this week's target, the
 * recap on a Monday or a 1st, and the deload week (this week's, or a suggested one). After openGym's
 * home page (AGPL-3.0; see NOTICE.md); the rules are in Streak.kt, Recap.kt and Deload.kt.
 */

data class HomeUi(
    val streak: StreakInfo,
    val week: WeekLeft,
    val recap: Recap?,
    /** This week is a deload week (its Monday). */
    val deloadWeek: LocalDate?,
    /** Next week is suggested as one, and why. */
    val suggest: Pair<LocalDate, Performance>?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val db = GymLogDatabase.getDatabase(app)
    private val dao = db.lianjiDao()
    private val settings = AppSettings(app)
    private val extras = SessionExtras(app)

    /** Bumped when the page is shown again (today may be another day, a setting may have changed) or a card changed one. */
    private val shown = MutableStateFlow(0)

    val ui: StateFlow<HomeUi?> = combine(tablesChanged(), shown) { _, _ -> }
        .mapLatest {
            withContext(Dispatchers.IO) {
                val src = dao.coreSource(LianjiNames.load(app))
                val cycle = settings.deload
                val thisWeek = mondayOf(src.today)
                val light = extras.deloadSessions()
                val counted = src.workouts.filter { it.sessionId == null || it.sessionId !in light }
                HomeUi(
                    streak = src.streak(),
                    week = src.weekLeft(),
                    recap = if (settings.recapCards) src.recapDue(settings.recapSeen) else null,
                    deloadWeek = thisWeek.takeIf { deloadWhy(cycle, it) != null },
                    suggest = deloadSuggestion(cycle, counted, src.today)?.let { it to performanceTrend(counted, src.today) },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun tablesChanged() = callbackFlow {
        val observer = object : InvalidationTracker.Observer(arrayOf("workout_sessions", "exercise_sets", "exercises", "workouts", "profile", "body_logs")) {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        db.invalidationTracker.addObserver(observer)
        awaitClose { db.invalidationTracker.removeObserver(observer) }
    }.onStart { emit(Unit) }

    fun onShown() {
        shown.value++
    }

    fun putRecapAway(key: String) {
        settings.recapSeen = key
        shown.value++
    }

    fun pushDeloadBack(week: LocalDate) {
        settings.deload = settings.deload.pushedBack(week)
        shown.value++
    }

    fun skipDeload(week: LocalDate) {
        settings.deload = settings.deload.skipped(week)
        shown.value++
    }

    fun acceptSuggestion(week: LocalDate) {
        settings.deload = settings.deload.added(week)
        shown.value++
    }

    fun dismissSuggestion() {
        settings.deload = settings.deload.dismissedFor(LocalDate.now())
        shown.value++
    }
}

/** 「已连续 6 周」 and this week's count; nothing before the first workout. */
@Composable
fun StreakCard(streak: StreakInfo, week: WeekLeft, modifier: Modifier = Modifier) {
    if (streak.best == 0 && week.done == 0) return
    val title = if (streak.current > 0) tr("已连续 ${streak.current} 周", "${streak.current}-week streak", "${pluralIt(streak.current, "settimana", "settimane")} di fila") else tr("本周还没练", "No workout yet this week", "Ancora nessun allenamento questa settimana")
    val weekPart = if (week.left > 0) tr("本周 ${week.done}/${week.of} 次，还差 ${week.left} 次", "${week.done}/${week.of} this week, ${week.left} to go", "${week.done}/${week.of} questa settimana, ${if (week.left == 1) "ne manca 1" else "ne mancano ${week.left}"}")
    else tr("本周 ${week.done}/${week.of} 次，目标完成", "${week.done}/${week.of} this week, done", "${week.done}/${week.of} questa settimana, obiettivo raggiunto")
    val skips = if (streak.skips > 0) tr(" · 可漏练 ${streak.skips} 周不断", " · ${streak.skips} week(s) you can miss", " · ${if (streak.skips == 1) "1 settimana che puoi saltare" else "${streak.skips} settimane che puoi saltare"}") else ""
    ItemCard(modifier, chevron = false) {
        IconSquare(Icons.Default.Whatshot, tint = if (streak.current > 0) Tints.Orange else Tints.Gray)
        RowText(title, weekPart + skips, titleWeight = FontWeight.Medium)
        if (streak.best > streak.current) Tag(tr("最长 ${streak.best} 周", "Best ${streak.best}", "Massimo ${streak.best}"))
    }
}

/** 「上周小结」/「11 月小结」: the stretch's numbers, put away with ×. */
@Composable
fun RecapCard(recap: Recap, streak: Int, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    val p = recap.period
    val title = if (p.kind == RecapKind.WEEK) tr("上周小结", "Last week", "Settimana scorsa")
    else tr("${p.from.monthValue} 月小结", p.from.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " recap", "Riepilogo di " + p.from.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ITALIAN))
    val before = if (p.kind == RecapKind.WEEK) tr("前一周", "week before", "settimana prima") else tr("上上个月", "month before", "mese prima")
    LianjiCard(modifier) {
        CardHead(
            title,
            icon = Icons.Default.Insights,
            tint = Tints.Indigo,
            subtitle = "${md2(p.from)} – ${md2(p.to)}",
            action = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = tr("收起小结", "Put the recap away", "Chiudi il riepilogo"), tint = c.label3, modifier = Modifier.size(20.dp))
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        val top = recap.topGroup
        val cells = listOf(
            tr("${recap.workouts} 次", "${recap.workouts}", "${recap.workouts}") to tr("训练（$before ${recap.workoutsBefore} 次）", "workouts ($before: ${recap.workoutsBefore})", "allenamenti ($before: ${recap.workoutsBefore})"),
            minutesText(recap.minutes) to tr("时长", "time", "tempo"),
            fmtK(recap.volumeKg) + " kg" to tr("训练量", "volume", "volume"),
            "${recap.sets}" to tr("组", "sets", "serie"),
            tr("${recap.records} 项", "${recap.records}", "${recap.records}") to tr("预估 1RM 新高", "e1RM records", "record di 1RM stimato"),
            (top?.let { term(it.first) } ?: "—") to (top?.let { tr("练得最多（${it.second} 组）", "most sets (${it.second})", "più serie (${it.second})") } ?: tr("练得最多", "most sets", "più serie")),
        )
        // Two to a row: a third of a phone's width cuts 「14 小时 36 分」.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val size = fittingSize(cells.map { it.first }, 20.sp, FontWeight.SemiBold, (maxWidth - 12.dp) / 2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cells.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { (value, label) -> RecapCell(value, label, size, Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (streak > 1) {
            Spacer(Modifier.height(10.dp))
            Text(tr("已连续 $streak 周，接着保持。", "$streak weeks in a row. Keep it going.", "$streak settimane di fila. Continua così."), color = c.label2, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RecapCell(value: String, label: String, size: TextUnit, modifier: Modifier) {
    val c = LocalLianjiColors.current
    Column(modifier) {
        Text(value, color = c.label, fontSize = size, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = c.label2, fontSize = 12.sp, lineHeight = 15.sp)
    }
}

private fun minutesText(m: Int): String = when {
    m <= 0 -> "—"
    m >= 60 -> tr("${m / 60} 小时 ${m % 60} 分", "${m / 60} h ${m % 60} min", "${m / 60} h ${m % 60} min")
    else -> tr("$m 分钟", "$m min", "$m min")
}

/** This week is a deload week: what that means, 推迟一周, 这周不减. */
@Composable
fun DeloadWeekCard(onPushBack: () -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    LianjiCard(modifier) {
        CardHead(
            tr("本周是减载周", "Deload week", "Settimana di scarico"),
            icon = Icons.Default.SelfImprovement,
            tint = Tints.Teal,
            subtitle = tr(
                "从计划开始的训练每个动作约 6 成组数，重量不加，也不算进加重和退重。",
                "Workouts from a plan get about 60% of their sets at the same weight, and stay out of the progression rules.",
                "Gli allenamenti da una scheda hanno circa il 60% delle serie allo stesso peso, e restano fuori dalle regole di progressione.",
            ),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TintedPill(tr("推迟一周", "Next week instead", "Rimanda di una settimana"), onPushBack)
            TintedPill(tr("这周不减", "Not this week", "Non questa settimana"), onSkip)
        }
    }
}

/** The numbers went down: make next week a deload week? */
@Composable
fun DeloadSuggestCard(perf: Performance, onYes: () -> Unit, onNo: () -> Unit, modifier: Modifier = Modifier) {
    LianjiCard(modifier) {
        CardHead(
            tr("下周减载一周？", "Deload next week?", "Scarico la prossima settimana?"),
            icon = Icons.Default.SelfImprovement,
            tint = Tints.Teal,
            subtitle = tr(
                "最近两周 ${perf.compared} 个动作里有 ${perf.down} 个预估 1RM 比前两周低 2% 以上。练轻一周常常能缓过来。",
                "${perf.down} of ${perf.compared} lifts are 2% or more below the two weeks before. An easier week often helps.",
                "${perf.down} esercizi su ${perf.compared} sono almeno il 2% sotto le due settimane precedenti. Una settimana più leggera spesso aiuta.",
            ),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentPill(tr("下周减载", "Deload next week", "Sì, scarico"), onYes)
            TintedPill(tr("不用", "No thanks", "No, grazie"), onNo)
        }
    }
}

/** All of them, under 今天; each with the gap below it. */
@Composable
fun HomeCards(ui: HomeUi, vm: HomeViewModel) {
    val gap = Modifier.padding(bottom = 12.dp)
    ui.deloadWeek?.let { wk -> DeloadWeekCard({ vm.pushDeloadBack(wk) }, { vm.skipDeload(wk) }, gap) }
    ui.suggest?.let { (wk, perf) -> DeloadSuggestCard(perf, { vm.acceptSuggestion(wk) }, vm::dismissSuggestion, gap) }
    ui.recap?.let { r -> RecapCard(r, ui.streak.current, { vm.putRecapAway(r.period.key) }, gap) }
    StreakCard(ui.streak, ui.week, gap)
}
