package com.gymlog.app.ui.calendar

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.GymLogDatabase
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
 * The cards under 今天 on the 日历: the week streak and what is left of this week's target, and the
 * recap on a Monday or a 1st. After openGym's home page (AGPL-3.0; see NOTICE.md); the rules are in
 * Streak.kt and Recap.kt.
 */

data class HomeUi(
    val streak: StreakInfo,
    val week: WeekLeft,
    val recap: Recap?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val db = GymLogDatabase.getDatabase(app)
    private val dao = db.lianjiDao()
    private val settings = AppSettings(app)

    /** Bumped when the page is shown again (today may be another day, a setting may have changed) or a card changed one. */
    private val shown = MutableStateFlow(0)

    val ui: StateFlow<HomeUi?> = combine(tablesChanged(), shown) { _, _ -> }
        .mapLatest {
            withContext(Dispatchers.IO) {
                val src = dao.coreSource(LianjiNames.load(app))
                HomeUi(
                    streak = src.streak(),
                    week = src.weekLeft(),
                    recap = if (settings.recapCards) src.recapDue(settings.recapSeen) else null,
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

}

/** 「已连续 6 周」 and this week's count; nothing before the first workout. */
@Composable
fun StreakCard(streak: StreakInfo, week: WeekLeft, modifier: Modifier = Modifier) {
    if (streak.best == 0 && week.done == 0) return
    val title = if (streak.current > 0) tr("已连续 ${streak.current} 周", "${streak.current}-week streak") else tr("本周还没练", "No workout yet this week")
    val weekPart = if (week.left > 0) tr("本周 ${week.done}/${week.of} 次，还差 ${week.left} 次", "${week.done}/${week.of} this week, ${week.left} to go")
    else tr("本周 ${week.done}/${week.of} 次，目标完成", "${week.done}/${week.of} this week, done")
    val skips = if (streak.skips > 0) tr(" · 可漏练 ${streak.skips} 周不断", " · ${streak.skips} week(s) you can miss") else ""
    ItemCard(modifier, chevron = false) {
        IconSquare(Icons.Default.Whatshot, tint = if (streak.current > 0) Tints.Orange else Tints.Gray)
        RowText(title, weekPart + skips, titleWeight = FontWeight.Medium)
        if (streak.best > streak.current) Tag(tr("最长 ${streak.best} 周", "Best ${streak.best}"))
    }
}

/** 「上周小结」/「11 月小结」: the stretch's numbers, put away with ×. */
@Composable
fun RecapCard(recap: Recap, streak: Int, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    val p = recap.period
    val title = if (p.kind == RecapKind.WEEK) tr("上周小结", "Last week")
    else tr("${p.from.monthValue} 月小结", p.from.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " recap")
    val before = if (p.kind == RecapKind.WEEK) tr("前一周", "week before") else tr("上上个月", "month before")
    LianjiCard(modifier) {
        CardHead(
            title,
            icon = Icons.Default.Insights,
            tint = Tints.Indigo,
            subtitle = "${md2(p.from)} – ${md2(p.to)}",
            action = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = tr("收起小结", "Put the recap away"), tint = c.label3, modifier = Modifier.size(20.dp))
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            RecapCell(tr("${recap.workouts} 次", "${recap.workouts}"), tr("训练（$before ${recap.workoutsBefore} 次）", "workouts ($before: ${recap.workoutsBefore})"), Modifier.weight(1f))
            RecapCell(minutesText(recap.minutes), tr("时长", "time"), Modifier.weight(1f))
            RecapCell(fmtK(recap.volumeKg) + " kg", tr("训练量", "volume"), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            RecapCell("${recap.sets}", tr("组", "sets"), Modifier.weight(1f))
            RecapCell(tr("${recap.records} 项", "${recap.records}"), tr("预估 1RM 新高", "e1RM records"), Modifier.weight(1f))
            val top = recap.topGroup
            RecapCell(top?.let { term(it.first) } ?: "—", top?.let { tr("练得最多（${it.second} 组）", "most sets (${it.second})") } ?: tr("练得最多", "most sets"), Modifier.weight(1f))
        }
        if (streak > 1) {
            Spacer(Modifier.height(10.dp))
            Text(tr("已连续 $streak 周，接着保持。", "$streak weeks in a row. Keep it going."), color = c.label2, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RecapCell(value: String, label: String, modifier: Modifier) {
    val c = LocalLianjiColors.current
    Column(modifier) {
        Text(value, color = c.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, color = c.label2, fontSize = 12.sp, lineHeight = 15.sp)
    }
}

private fun minutesText(m: Int): String = when {
    m <= 0 -> "—"
    m >= 60 -> tr("${m / 60} 小时 ${m % 60} 分", "${m / 60} h ${m % 60} min")
    else -> tr("$m 分钟", "$m min")
}

/** All of them, under 今天; each with the gap below it. */
@Composable
fun HomeCards(ui: HomeUi, vm: HomeViewModel) {
    val gap = Modifier.padding(bottom = 12.dp)
    ui.recap?.let { r -> RecapCard(r, ui.streak.current, { vm.putRecapAway(r.period.key) }, gap) }
    StreakCard(ui.streak, ui.week, gap)
}
