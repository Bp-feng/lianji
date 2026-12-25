package com.gymlog.app.ui.overview

import com.gymlog.app.ui.chatgpt.ManageUsage
import com.gymlog.app.ui.common.SoftButton
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.TintedPill
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.PageHeader
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.gymlog.app.R
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymlog.app.data.core.Tip
import com.gymlog.app.data.appLang
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.MarkdownText
import com.gymlog.app.ui.common.inlineMarkdown
import java.time.LocalDate

// 总览, native: the web page's 本周概览 with the same numbers and words (OverviewRules).

private val UP = Color(0xFF2E9E4F)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    onOpenWorkout: (Long) -> Unit,
    onOpenDiet: (LocalDate) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenCoach: () -> Unit,
    onOpenHistory: () -> Unit,
    vm: OverviewViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsState()
    val review by vm.review.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var bodySheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.onShown() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        val u = ui?.takeIf { it.lang == appLang }
        if (u == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "head") {
                PageHeader(title = stringResource(R.string.nav_overview), subtitle = u.header) {
                    // The coach has no tab of its own; it opens from here.
                    TintedPill(tr("教练", "Coach", "Coach"), onOpenCoach, icon = Icons.Default.AutoAwesome)
                    RoundIconButton(Icons.Default.MonitorWeight, tr("记身体数据（体重、体脂、腰围、步数）", "Log body data (weight, body fat, waist, steps)", "Registra dati corporei (peso, grasso corporeo, vita, passi)"), { bodySheet = true })
                }
            }
            item(key = "stats") { StatsGrid(u.stats) }
            item(key = "energy") { EnergySection(u.energy, vm::showEnergyDay, onOpenDiet, { bodySheet = true }, onOpenProfile) }
            item(key = "tips") { TipsSection(u.tips, onOpenProfile) }
            item(key = "ai") { AdviceSection(u.advice, review, vm, onOpenCoach) }
            item(key = "muscles") { MuscleSection(u.muscles) }
            item(key = "volume") {
                Section(tr("每周训练量", "Weekly volume", "Volume settimanale"), tr("重量 × 次数之和，单位 kg", "weight × reps, in kg", "peso × ripetizioni, in kg")) {
                    u.volume?.let { VolumeChart(it) } ?: Empty(
                        tr("还没有训练记录", "No workouts yet", "Ancora nessun allenamento"),
                        tr("记下第一次训练后，这里会出现每周训练量。", "Your weekly volume shows here from your first workout on.", "Il volume settimanale compare qui dal tuo primo allenamento."),
                    )
                }
            }
            item(key = "weight") {
                Section(tr("体重趋势", "Body weight", "Peso corporeo"), tr("● 每次称重  — 7 日均值", "● weigh-ins  — 7-day mean", "● pesate  — media 7 giorni")) {
                    u.weight?.let { WeightTrendChart(it) } ?: Empty(
                        tr("还没有体重记录", "No body weight logged yet", "Nessun peso corporeo registrato"),
                        tr("点上面的「记身体数据」记下体重，这里会画出趋势和 7 日均值。", "Log it with “+ Body data” above to see the trend and its 7-day mean.", "Registralo con “+ Dati corporei” qui sopra per vedere l'andamento e la media di 7 giorni."),
                    )
                }
            }
            item(key = "lifts") { LiftsSection(u.lifts) }
            item(key = "strength") { StrengthSection(u.strength) }
            item(key = "groups") { GroupsSection(u.groups) }
            item(key = "recent") { RecentSection(u.recent, onOpenWorkout, onOpenHistory) }
        }
    }
    if (bodySheet) BodyLogSheet(vm, onDismiss = { bodySheet = false })
}

/** A card with its title (and a faint note on the right), openGym's CardHead. */
@Composable
private fun Section(title: String, sub: String? = null, content: @Composable () -> Unit) {
    val c = LocalLianjiColors.current
    LianjiCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                sub?.let { Text(it, fontSize = 13.sp, color = c.label2, modifier = Modifier.padding(start = 8.dp)) }
            }
            content()
        }
    }
}

@Composable
private fun Empty(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun trendColor(t: Trend?) = when (t) {
    Trend.UP -> UP
    Trend.DOWN -> MaterialTheme.colorScheme.error
    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun StatsGrid(stats: List<Stat>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    LianjiCard(Modifier.weight(1f), padding = 12.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(s.k, fontSize = 13.sp, color = LocalLianjiColors.current.label2)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(s.v, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = LocalLianjiColors.current.label)
                                s.unit?.let {
                                    Spacer(Modifier.width(3.dp))
                                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 3.dp))
                                }
                            }
                            s.pips?.let { (done, of) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    repeat(of) { i ->
                                        Box(
                                            Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(
                                                if (i < done) LocalLianjiColors.current.accent else LocalLianjiColors.current.fill,
                                            ),
                                        )
                                    }
                                }
                            }
                            Text(s.d, style = MaterialTheme.typography.bodySmall, color = trendColor(s.trend), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnergySection(
    e: EnergyCard,
    onPick: (LocalDate) -> Unit,
    onOpenDiet: (LocalDate) -> Unit,
    onBody: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    when (e) {
        is EnergyCard.Missing -> Section(tr("每日消耗估算", "Daily energy", "Energia giornaliera")) {
            Text(tr("还差一点信息就能算", "Almost there", "Quasi fatto"), fontWeight = FontWeight.Bold)
            Text(e.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.needWeight) Button(onClick = onBody) { Text(tr("记录体重", "Log weight", "Registra il peso")) }
                if (e.needProfile) Button(onClick = onOpenProfile) { Text(tr("填写资料", "Edit profile", "Modifica profilo")) }
            }
        }
        is EnergyCard.Shown -> Section(tr("每日消耗估算", "Daily energy", "Energia giornaliera"), e.dayLabel) {
            var how by remember { mutableStateOf(false) }
            val c = energyColors()
            Row(verticalAlignment = Alignment.Bottom) {
                Text(e.total, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(tr("千卡", "kcal", "kcal"), modifier = Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(e.range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow {
                Text(e.intake + " · ", style = MaterialTheme.typography.bodySmall)
                Text(
                    e.dietLink, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onOpenDiet(e.day) },
                )
            }
            EnergySplitBar(e.bmrShare, e.neatShare, e.exShare, Modifier.fillMaxWidth())
            EnergyRow(c[0], tr("基础代谢", "Basal metabolism", "Metabolismo basale"), e.bmr, e.method)
            EnergyRow(c[1], tr("日常活动与消化", "Daily activity and digestion", "Attività quotidiana e digestione"), e.neat, e.neatNote)
            EnergyRow(c[2], tr("训练消耗", "Training", "Allenamento"), e.ex, e.exNote)
            HorizontalDivider()
            Text(e.average, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EnergyWeekBars(e.bars, e.max, e.day, onPick)
            if (e.showIntakeLegend) Text(tr("▬ 当天摄入", "▬ eaten that day", "▬ mangiato quel giorno"), style = MaterialTheme.typography.labelSmall)
            e.adaptive?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Surface(color = LocalLianjiColors.current.fill, shape = RoundedCornerShape(10.dp)) {
                Text(inlineMarkdown(e.advice), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
            Text(
                (if (how) "▾ " else "▸ ") + tr("这个数是怎么算的", "How this is worked out", "Come si calcola"), style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { how = !how }.padding(vertical = 4.dp),
            )
            if (how) energyHow().forEach {
                Text(inlineMarkdown(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EnergyRow(color: Color, label: String, value: String, note: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 5.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TipsSection(tips: List<Tip>, onOpenProfile: () -> Unit) {
    Section(tr("训练提示", "Tips", "Consigli"), tr("根据你的记录自动判断", "from your own records", "dai tuoi dati")) {
        tips.forEach { t ->
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 4.dp)) {
                val dark = LocalLianjiColors.current.dark
                val (bg, fg) = when (t.lv) {
                    "good" -> Tints.Green.copy(alpha = 0.16f) to (if (dark) Color(0xFF4CD964) else Color(0xFF1E7B3A))
                    "warn" -> Tints.Orange.copy(alpha = 0.16f) to Tints.orangeInk(dark)
                    "bad" -> Tints.Red.copy(alpha = 0.16f) to (if (dark) Color(0xFFFF6961) else Color(0xFFC62828))
                    else -> LocalLianjiColors.current.accentSoft to LocalLianjiColors.current.accentInk
                }
                Surface(color = bg, shape = RoundedCornerShape(50)) {
                    Text(tipBadge(t), color = fg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(t.t, fontWeight = FontWeight.Bold)
                    Text(t.d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (t.href != null) {
                        Text(tr("去填写", "Fill it in", "Compila"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.clickable(onClick = onOpenProfile))
                    }
                }
            }
        }
    }
}

@Composable
private fun AdviceSection(note: CoachNote?, review: Review, vm: OverviewViewModel, onOpenCoach: () -> Unit) {
    Section(tr("AI 本周点评", "Weekly review", "Analisi settimanale"), tr("AI", "AI", "IA")) {
        if (review is Review.Writing) {
            if (review.text.isEmpty()) {
                Text(tr("教练正在看你的记录……", "The coach is reading your records…", "Il coach sta leggendo i tuoi dati…"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                MarkdownText(review.text)
            }
            SoftButton(onClick = vm::stopReview) { Text(tr("停止", "Stop", "Ferma")) }
            return@Section
        }
        val failed = review as? Review.Failed
        if (failed != null && failed.text.isNotEmpty()) {
            // What it got to, and why it ended there; the last whole review stays below.
            MarkdownText(failed.text)
            Text(failed.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (failed.limit) ManageUsage()
            HorizontalDivider()
        }
        if (note != null) {
            var open by remember(note.id) { mutableStateOf(note.text.length < ADVICE_FOLD_CHARS) }
            Text(tr("生成于", "Written", "Scritta") + " ${fmtTime(note.createdAt, vm.zone())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.animateContentSize().then(if (open) Modifier else Modifier.heightIn(max = 220.dp))) { MarkdownText(note.text) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (note.text.length >= ADVICE_FOLD_CHARS) TextButton(onClick = { open = !open }) {
                    Text(if (open) tr("收起", "Less", "Meno") else tr("展开全文", "Read all", "Leggi tutto"))
                }
                SoftButton(onClick = vm::writeReview) { Text(tr("重新生成", "Rewrite", "Riscrivi")) }
                TextButton(onClick = onOpenCoach) { Text(tr("继续追问", "Ask more", "Chiedi di più")) }
            }
        } else {
            Text(
                tr(
                    "让 AI 教练读一遍你最近的记录，写一份本周点评和接下来 7 天的安排。",
                    "The AI coach reads your recent records and writes a review of the week, with what to do in the next 7 days.",
                    "Il coach IA legge i tuoi dati recenti e scrive un'analisi della settimana, con cosa fare nei prossimi 7 giorni.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = vm::writeReview) { Text(tr("生成本周点评", "Write this week's review", "Scrivi l'analisi di questa settimana")) }
        }
        if (failed != null && failed.text.isEmpty()) {
            Text(failed.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (failed.limit) ManageUsage()
        }
    }
}

@Composable
private fun LiftsSection(lifts: List<LiftRow>?) {
    Section(tr("力量进展", "Strength", "Forza"), tr("预估 1RM（Epley 公式）", "estimated 1RM (Epley)", "1RM stimato (Epley)")) {
        if (lifts == null) {
            Empty(
                tr("还没有力量数据", "No strength data yet", "Ancora nessun dato di forza"),
                tr("记录带重量和次数的组（12 次以内），会估算每个动作的 1RM。", "Log sets with weight and up to 12 reps to see each exercise's estimated 1RM.", "Registra serie con peso e fino a 12 ripetizioni per vedere l'1RM stimato di ogni esercizio."),
            )
            return@Section
        }
        lifts.forEachIndexed { i, l ->
            if (i > 0) HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(l.name, fontWeight = FontWeight.Bold)
                    Text(l.best, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(l.e1, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("kg", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 2.dp, bottom = 3.dp))
                    }
                    Text(l.delta, style = MaterialTheme.typography.bodySmall, color = trendColor(l.trend))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sparkline(l.spark)
                l.plates?.let { PlatePicture(it.side) }
            }
            l.plates?.let { Text(it.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun GroupsSection(groups: Pair<List<GroupBar>, Int>?) {
    Section(tr("近 7 天各肌群组数", "Sets per muscle group, last 7 days", "Serie per gruppo muscolare, ultimi 7 giorni")) {
        if (groups == null) {
            Empty(
                tr("最近 7 天还没有力量训练", "No strength training in the last 7 days", "Nessun allenamento di forza negli ultimi 7 giorni"),
                tr("记录后会显示每个肌群做了多少组，并对照每周 10–20 组的参考范围。", "Once you log some, this shows the sets for each muscle group against 10–20 a week.", "Quando ne registrerai, qui vedrai le serie per ogni gruppo muscolare rispetto alle 10–20 settimanali."),
            )
            return@Section
        }
        groups.first.forEach { GroupBarRow(it, groups.second) }
        Text(tr("浅绿色是参考区间：每个肌群每周 10–20 组。", "Light green is the range to aim for: 10–20 sets a week.", "Il verde chiaro è l'intervallo a cui puntare: 10–20 serie a settimana."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecentSection(rows: List<RecentRow>, onOpen: (Long) -> Unit, onHistory: () -> Unit) {
    LianjiCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("最近训练", "Recent workouts", "Allenamenti recenti"), color = LocalLianjiColors.current.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onHistory) { Text(tr("全部历史", "All", "Tutti")) }
            }
            if (rows.isEmpty()) {
                Empty(tr("还没有训练记录", "No workouts yet", "Ancora nessun allenamento"), tr("点底部中间的「开始」开始今天的训练。", "Tap Start at the bottom to begin one.", "Tocca Inizia in basso per cominciarne uno."))
            }
            rows.forEach { r ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = r.sessionId != null) { r.sessionId?.let(onOpen) }.padding(vertical = 6.dp),
                ) {
                    Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(r.day, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(r.monthDay, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.title, fontWeight = FontWeight.Bold)
                            if (r.fromApp) {
                                Spacer(Modifier.width(6.dp))
                                Tag("App", accent = true)
                            }
                        }
                        Text(r.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (r.vol.isNotEmpty()) Text(r.vol, style = MaterialTheme.typography.bodySmall)
                        r.rpe?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
