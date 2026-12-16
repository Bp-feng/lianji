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
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.muscles.Fatigue
import com.gymlog.app.data.muscles.READY_BELOW
import com.gymlog.app.data.muscles.RECOVERING_BELOW
import com.gymlog.app.data.muscles.REGIONS
import com.gymlog.app.data.muscles.ReadyAt
import com.gymlog.app.data.muscles.fatigueOf
import com.gymlog.app.data.muscles.muscleLoads
import com.gymlog.app.data.muscles.readyTimes
import com.gymlog.app.data.muscles.regionName
import com.gymlog.app.data.muscles.setsOver
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.BodyMap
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
 * A card of the 总览 after openGym's (AGPL-3.0; see NOTICE.md): the body map, shaded by how
 * tired each muscle is or by the week's sets on it.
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
    val fatigue = fatigueOf(loads, nowMs)
    return MuscleUi(
        fatigue = fatigue,
        weekSets = setsOver(loads, nowMs, 7),
        // The most tired first: the ones to leave alone today.
        ready = readyTimes(fatigue).sortedByDescending { it.ms },
        female = src.profile.sex == "女",
        nowMs = nowMs,
        zone = src.zone,
        anyRecent = loads.any { it.atMs > nowMs - 30L * 86_400_000 && it.sets.isNotEmpty() },
    )
}

/** Tired 0 (ready), 2 (recovering), 3, 4 (very): yellow, orange, red. */
fun fatigueLevel(v: Double): Int = when {
    v < READY_BELOW -> 0
    v <= RECOVERING_BELOW -> 2
    v <= 0.75 -> 3
    else -> 4
}

/** The week's hard sets: none, under 3, 3–5, 6–9, 10 and more. */
fun weekLevel(sets: Double): Int = when {
    sets <= 0.05 -> 0
    sets < 3 -> 1
    sets < 6 -> 2
    sets < 10 -> 3
    else -> 4
}

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** 「约 20 小时后（周四 07:00）」. */
fun readyText(r: ReadyAt, nowMs: Long, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(nowMs + r.ms).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = when (at.toLocalDate()) {
        today -> tr("今天", "today")
        today.plusDays(1) -> tr("明天", "tomorrow")
        else -> weekdayName(at.toLocalDate())
    }
    val hours = ceil(r.ms / 3_600_000.0).toInt()
    return tr("约 $hours 小时后（$day ${at.format(CLOCK)}）", "in about $hours h ($day ${at.format(CLOCK)})")
}

@Composable
fun MuscleSection(m: MuscleUi) {
    val c = LocalLianjiColors.current
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val fatigueView = mode == 0
    LianjiCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("肌肉状态", "Muscles"), color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Segmented(listOf(tr("恢复", "Recovery"), tr("7 天练量", "7-day sets")), mode, { mode = it }, Modifier.width(170.dp))
        }
        Spacer(Modifier.height(12.dp))
        val levels = if (fatigueView) m.fatigue.mapValues { fatigueLevel(it.value) } else m.weekSets.mapValues { weekLevel(it.value) }
        val tired = m.ready.filter { it.state == Fatigue.TIRED }.map { regionName(it.slug) }
        val described = if (fatigueView) {
            if (tired.isEmpty()) tr("人体图：没有疲劳的肌肉", "Body map: no tired muscles")
            else tr("人体图：疲劳的肌肉有 ${tired.joinToString("、")}", "Body map: tired muscles: ${tired.joinToString(", ")}")
        } else {
            val worked = REGIONS.filter { (m.weekSets[it.slug] ?: 0.0) > 0.05 }.map { regionName(it.slug) + " " + fmt(m.weekSets[it.slug], 1) }
            tr("人体图：近 7 天各肌肉组数 ${worked.joinToString("、")}", "Body map, sets in the last 7 days: ${worked.joinToString(", ")}")
        }
        BodyMap(levels, Modifier.fillMaxWidth().padding(horizontal = 12.dp), if (fatigueView) BodyMapStyle.FATIGUE else BodyMapStyle.VOLUME, m.female, description = described)
        Spacer(Modifier.height(10.dp))
        if (fatigueView) {
            BodyMapLegend(listOf(0 to tr("已恢复", "Ready"), 2 to tr("恢复中", "Recovering"), 3 to tr("疲劳", "Tired"), 4 to tr("很累", "Very tired")), BodyMapStyle.FATIGUE)
        } else {
            BodyMapLegend(listOf(0 to tr("没练", "None"), 1 to "1–2", 2 to "3–5", 3 to "6–9", 4 to tr("10+ 组", "10+")), BodyMapStyle.VOLUME)
        }
        Spacer(Modifier.height(10.dp))
        if (!m.anyRecent) {
            Text(tr("最近 30 天没有训练记录，所有肌肉都已恢复。", "No workouts in the last 30 days: everything is recovered."), color = c.label2, fontSize = 13.sp)
        } else if (fatigueView) {
            if (m.ready.isEmpty()) {
                Text(tr("所有肌肉都已恢复，今天练什么都行。", "Everything is recovered: train whatever you like today."), color = c.label2, fontSize = 13.sp)
            } else {
                m.ready.take(6).forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(com.gymlog.app.ui.common.bodyLevelColor(c, fatigueLevel(m.fatigue[r.slug] ?: 0.0), BodyMapStyle.FATIGUE)))
                        Spacer(Modifier.width(8.dp))
                        Text(regionName(r.slug), color = c.label, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(readyText(r, m.nowMs, m.zone), color = c.label2, fontSize = 13.sp)
                    }
                }
                Text(
                    tr("按近期每块肌肉的组数和用力程度估算，过一段时间自然消退；仅供参考。", "Estimated from each muscle's recent sets and effort, fading with time. A rough guide."),
                    color = c.label3, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            Text(
                tr("主要发力的肌肉每组算 1 组，辅助的算 0.4 组；有氧每 30 分钟算 1 组。", "A prime mover's set counts 1, a helper's 0.4; 30 minutes of cardio counts as one set."),
                color = c.label3, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
}
