package com.gymlog.app.ui.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.weekdayName
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.muscles.Fatigue
import com.gymlog.app.data.muscles.READY_BELOW
import com.gymlog.app.data.muscles.RECOVERING_BELOW
import com.gymlog.app.data.muscles.MUSCLE_PARTS
import com.gymlog.app.data.muscles.musclePart
import com.gymlog.app.data.muscles.ReadyAt
import com.gymlog.app.data.muscles.fatigueOf
import com.gymlog.app.data.muscles.muscleLoads
import com.gymlog.app.data.muscles.readyTimes
import com.gymlog.app.data.muscles.regionName
import com.gymlog.app.data.muscles.setsOver
import com.gymlog.app.data.records.StrengthLevel
import com.gymlog.app.data.records.levelName
import com.gymlog.app.data.records.strengthLevels
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.MuscleMap3D
import com.gymlog.app.ui.library.RelatedExercises
import com.gymlog.app.ui.common.BodyMapLegend
import com.gymlog.app.ui.common.BodyMapStyle
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.Segmented
import com.gymlog.app.ui.theme.LocalLianjiColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/*
 * Two cards of the 总览 after openGym's (AGPL-3.0; see NOTICE.md): the body map, shaded by how
 * tired each muscle is or by the week's sets on it, and the strength levels of the main lifts.
 */

data class MuscleUi(
    val fatigue: Map<String, Double>,
    val weekSets: Map<String, Double>,
    val ready: List<ReadyAt>,
    val female: Boolean,
    val nowMs: Long,
    val zone: ZoneId,
    val anyRecent: Boolean,
)

fun muscleUi(src: CoreSource, lib: ExerciseLibrary, nowMs: Long): MuscleUi {
    val loads = src.muscleLoads(lib)
    val fatigue = fatigueOf(loads, nowMs).filterKeys { musclePart(it) != null }
    return MuscleUi(
        fatigue = fatigue,
        weekSets = setsOver(loads, nowMs, 7),
        // The most tired first: the ones to leave alone today.
        ready = readyTimes(fatigue).sortedByDescending { it.ms },
        female = src.profile.sex == "女",
        nowMs = nowMs,
        zone = src.zone,
        anyRecent = loads.any { it.atMs <= nowMs && it.atMs > nowMs - 30L * 86_400_000 && it.sets.isNotEmpty() },
    )
}

/** Tired 0 (ready), 2 (recovering), 3, 4 (very): yellow, orange, red. */
fun fatigueLevel(v: Double): Int = when {
    v < READY_BELOW -> 0
    v <= RECOVERING_BELOW -> 2
    v <= 0.75 -> 3
    else -> 4
}

/** The week's weighted sets: none, under 3, 3–5, 6–9, 10 and more. */
fun weekLevel(sets: Double): Int = when {
    sets <= 0.0 -> 0
    sets < 3 -> 1
    sets < 6 -> 2
    sets < 10 -> 3
    else -> 4
}

data class StrengthRow(val name: String, val level: StrengthLevel)

data class StrengthUi(val rows: List<StrengthRow>, val sexKnown: Boolean, val age: Int?)

fun strengthUi(src: CoreSource, lib: ExerciseLibrary): StrengthUi {
    val rows = src.strengthLevels().map { lv ->
        val entry = lib[lv.lift.ids.first()]
        StrengthRow(entry?.let { exerciseTerm(it.name) } ?: lv.lift.name, lv)
    }
    return StrengthUi(rows, src.profile.sex == "男" || src.profile.sex == "女", src.profile.age?.toInt())
}

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** 「约 20 小时后（周四 07:00）」. */
fun readyText(r: ReadyAt, nowMs: Long, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(nowMs + r.ms).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = when (at.toLocalDate()) {
        today -> tr("今天", "today", "oggi")
        today.plusDays(1) -> tr("明天", "tomorrow", "domani")
        else -> weekdayName(at.toLocalDate())
    }
    val hours = ceil(r.ms / 3_600_000.0).toInt()
    return tr("约 $hours 小时后（$day ${at.format(CLOCK)}）", "in about $hours h ($day ${at.format(CLOCK)})", "tra circa $hours h ($day alle ${at.format(CLOCK)})")
}

private fun partSets(n: Double?): String = if (n != null && n > 0 && n < 0.05) "<" + fmt(0.05, 2) else fmt(n ?: 0.0, 1)

@Composable
fun MuscleSection(m: MuscleUi) {
    val c = LocalLianjiColors.current
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val fatigueView = mode == 0
    LianjiCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("肌肉状态", "Muscles", "Muscoli"), color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Segmented(listOf(tr("恢复", "Recovery", "Recupero"), tr("7 天训练量", "7-day sets", "Serie 7 gg")), mode, { mode = it }, Modifier.width(180.dp))
        }
        Spacer(Modifier.height(12.dp))
        val levels = if (fatigueView) m.fatigue.mapValues { fatigueLevel(it.value) } else m.weekSets.mapValues { weekLevel(it.value) }
        val tired = m.ready.filter { it.state == Fatigue.TIRED }.map { regionName(it.slug) }
        val described = if (fatigueView) {
            if (tired.isEmpty()) tr("人体图：没有疲劳的肌肉", "Body map: no tired muscles", "Mappa del corpo: nessun muscolo affaticato")
            else tr("人体图：疲劳的肌肉有 ${tired.joinToString("、")}", "Body map: tired muscles: ${tired.joinToString(", ")}", "Mappa del corpo, muscoli affaticati: ${tired.joinToString(", ")}")
        } else {
            val worked = MUSCLE_PARTS.filter { (m.weekSets[it.slug] ?: 0.0) > 0 }.map { it.name + " " + partSets(m.weekSets[it.slug]) }
            tr("人体图：近 7 天各肌肉组数 ${worked.joinToString("、")}", "Body map, sets in the last 7 days: ${worked.joinToString(", ")}", "Mappa del corpo, serie negli ultimi 7 giorni: ${worked.joinToString(", ")}")
        }
        MuscleMap3D(
            levels = levels, description = described, female = m.female,
            selectedContent = { RelatedExercises(it) },
            style = if (fatigueView) BodyMapStyle.FATIGUE else BodyMapStyle.VOLUME,
            detail = { slug ->
                val sets = partSets(m.weekSets[slug])
                val volume = tr("7 天 $sets 组", "$sets sets in 7 days", "$sets serie in 7 gg")
                val r = m.ready.firstOrNull { it.slug == slug }
                val state = when (fatigueLevel(m.fatigue[slug] ?: 0.0)) {
                    4 -> tr("很累", "Very tired", "Molto affaticato")
                    3 -> tr("疲劳", "Tired", "Affaticato")
                    2 -> tr("恢复中", "Recovering", "In recupero")
                    else -> tr("已恢复", "Ready", "Pronto")
                }
                val summary = if (fatigueView) "$state · $volume" else "$volume · $state"
                if (r == null) summary else summary + "\n" + readyText(r, m.nowMs, m.zone)
            },
        )
        Spacer(Modifier.height(10.dp))
        if (fatigueView) {
            BodyMapLegend(listOf(0 to tr("已恢复", "Ready", "Pronto"), 2 to tr("恢复中", "Recovering", "In recupero"), 3 to tr("疲劳", "Tired", "Affaticato"), 4 to tr("很累", "Very tired", "Molto affaticato")), BodyMapStyle.FATIGUE)
        } else {
            BodyMapLegend(listOf(0 to tr("没练", "None", "Nessuna"), 1 to "<3", 2 to "3–<6", 3 to "6–<10", 4 to tr("10+ 组", "10+", "10+")), BodyMapStyle.VOLUME)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            tr("各部位按动作估算，左右合计。", "Estimates by exercise, both sides combined.", "Stime per esercizio, entrambi i lati insieme."),
            color = c.label2, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 4.dp),
        )
        if (!m.anyRecent) {
            Text(tr("近 30 天没有可用于估算的训练记录。", "No recent training data for this estimate.", "Nessun dato recente per la stima."), color = c.label2, fontSize = 13.sp)
        } else if (fatigueView) {
            if (m.ready.isEmpty()) {
                Text(tr("按近期训练估算，各部位均已恢复。", "All regions appear recovered.", "Tutte le zone risultano recuperate."), color = c.label2, fontSize = 13.sp)
            } else {
                m.ready.take(6).forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(com.gymlog.app.ui.common.bodyLevelColor(c, fatigueLevel(m.fatigue[r.slug] ?: 0.0), BodyMapStyle.FATIGUE)))
                        Spacer(Modifier.width(8.dp))
                        Text(regionName(r.slug), color = c.label, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
                        Text(readyText(r, m.nowMs, m.zone), color = c.label2, fontSize = 13.sp)
                    }
                }
                Text(
                    tr("按近期每块肌肉的组数和用力程度估算，过一段时间自然消退；仅供参考。", "Estimated from each muscle's recent sets and effort, fading with time. A rough guide.", "Stimato dalle serie recenti di ogni muscolo e dallo sforzo, e cala col tempo. Un'indicazione di massima."),
                    color = c.label2, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            Text(
                tr("每组主力肌群计 1 组，辅助肌群计 0.4 组，按动作分配到各部位。有氧每 30 分钟折 1 组。组数不随疲劳衰减。", "Each primary group gets 1 set, helpers 0.4, split by exercise. 30 min of cardio counts as one set. No fatigue adjustment.", "1 serie per i gruppi principali, 0,4 per gli altri, ripartite per esercizio. 30 min di cardio valgono una serie. Nessuna correzione per la fatica."),
                color = c.label2, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
}

@Composable
fun StrengthSection(s: StrengthUi) {
    val c = LocalLianjiColors.current
    LianjiCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("力量水平", "Strength level", "Livello di forza"), color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(tr("预估 1RM ÷ 当时体重", "e1RM ÷ body weight then", "1RM stimato ÷ peso corporeo di allora"), fontSize = 13.sp, color = c.label2)
        }
        Spacer(Modifier.height(8.dp))
        if (s.rows.isEmpty()) {
            Text(
                tr(
                    "做过深蹲、卧推、硬拉、推举、划船等动作（12 次以内）并记了体重后，这里会显示每个动作在入门到精英之间的位置。",
                    "Once you have logged squats, bench, deadlifts, presses or rows (12 reps or fewer) and your body weight, each gets a level from Beginner to Elite here.",
                    "Quando avrai registrato squat, panca, stacchi, distensioni o rematori (12 ripetizioni o meno) e il tuo peso corporeo, qui ognuno riceverà un livello da Principiante a Élite.",
                ),
                color = c.label2, fontSize = 13.sp, lineHeight = 18.sp,
            )
            return@LianjiCard
        }
        s.rows.forEachIndexed { i, row -> StrengthLine(row, Modifier.padding(top = if (i == 0) 0.dp else 12.dp)) }
        val notes = buildList {
            if (!s.sexKnown) add(tr("资料里没填性别，按男性标准算。", "No sex in your profile: graded on the men's table.", "Nessun sesso nel profilo: valutato sulla tabella maschile."))
            if ((s.age ?: 0) > 40) add(tr("已按年龄（${s.age} 岁）放宽标准。", "Eased for your age (${s.age}).", "Adattato alla tua età (${s.age})."))
            if (s.rows.any { it.level.lift.perBell }) add(tr("哑铃动作按单只哑铃算。", "Dumbbell lifts count one dumbbell.", "Gli esercizi con manubri contano un manubrio."))
            if (s.rows.any { it.level.approx }) add(tr("标 ≈ 的训练附近没有称重，用的是最近一次体重。", "≈: no weigh-in near that workout, so the nearest one was used.", "≈: nessuna pesata vicina a quell'allenamento, quindi è stata usata la più vicina."))
            add(tr("标准取自 Strength Level 网站公开的体重比例表，只是粗略参考。", "Standards: bodyweight ratios from the public Strength Level tables, a rough guide only.", "Standard: rapporti col peso corporeo dalle tabelle pubbliche di Strength Level, solo un'indicazione di massima."))
        }
        Text(notes.joinToString(tr("", " ", " ")), color = c.label3, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
fun StrengthLine(row: StrengthRow, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    val lv = row.level
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.name, color = c.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(levelName(lv.level), color = c.accentInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(5.dp))
        LevelPips(lv.level)
        Spacer(Modifier.height(4.dp))
        val approx = if (lv.approx) "≈ " else ""
        val head = tr(
            "${approx}1RM 约 ${fmt(lv.point.e1rm, 1)} kg，体重 ${fmt(lv.bodyweight, 1)} kg 的 ${fmt(lv.ratio, 2)} 倍",
            "${approx}e1RM ${fmt(lv.point.e1rm, 1)} kg, ${fmt(lv.ratio, 2)}× body weight ${fmt(lv.bodyweight, 1)} kg",
            "${approx}1RM stimato ${fmt(lv.point.e1rm, 1)} kg, ${fmt(lv.ratio, 2)}× peso corporeo ${fmt(lv.bodyweight, 1)} kg",
        )
        val next = lv.next?.let { n -> tr("；到 ${fmt(n.e1rmKg, 1)} kg 是${levelName(n.level)}", "; ${levelName(n.level)} at ${fmt(n.e1rmKg, 1)} kg", "; ${levelName(n.level)} a ${fmt(n.e1rmKg, 1)} kg") } ?: tr("；已是最高一档", "; the top level", "; il livello massimo")
        Text(head + next, color = c.label2, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

/** Five steps, those reached in the accent. */
@Composable
private fun LevelPips(level: Int) {
    val c = LocalLianjiColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0..4) {
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= level) c.accent else c.fill))
        }
    }
}
