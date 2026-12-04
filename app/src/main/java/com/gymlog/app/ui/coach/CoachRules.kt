package com.gymlog.app.ui.coach

import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.PlanCardio
import com.gymlog.app.data.core.PlanLift
import com.gymlog.app.data.plural
import com.gymlog.app.data.tr

// The 教练 page's words, as the web page has them (its coach view and the App plan dialog).

/** The quick questions above the box: the chip's label and the question it asks. */
fun quickQuestions() = listOf(
    tr("点评最近一次训练", "My last workout") to
        tr("点评一下我最近一次训练，哪里做得好，哪里要改？", "Review my last workout: what went well, and what should I change?"),
    tr("安排下周计划", "Plan next week") to tr(
        "根据我的目标和最近的记录，帮我安排下周的训练计划，写清每天的动作、组数×次数和重量。",
        "Going by my goal and recent records, plan my training for next week, with each day's exercises, sets × reps and weights.",
    ),
    tr("主项进展正常吗", "My main lifts") to
        tr("我的主项（深蹲、卧推、硬拉、推举）力量进展正常吗？卡住的话该怎么调整？", "Are my main lifts (squat, bench press, deadlift, overhead press) progressing as they should? If one is stuck, what do I change?"),
    tr("要不要减载", "Time to deload?") to tr("最近恢复够吗？需不需要安排减载周？", "Am I recovering enough? Do I need a deload week?"),
    tr("今天吃得怎么样", "My food today") to
        tr("看看我今天吃得怎么样？按我的目标，接下来这顿怎么吃比较合适？", "How did I eat today? For my goal, what should the next meal be?"),
    tr("饮食建议", "What to eat") to
        tr("按我的目标和体重变化，给我每天的热量和蛋白质建议，再举一天的饮食例子。", "For my goal and weight trend, how many calories and how much protein should I eat a day? Give me an example day."),
    tr("渐进超负荷怎么用", "Progressive overload") to
        tr("我想每周进步得更稳，给我讲讲渐进超负荷在我现在的训练里怎么用。", "I'd like steadier progress from week to week. How do I use progressive overload in my training?"),
)

/** The answer modes: what is sent, its name, and that in short. */
fun tiers() = listOf(
    Triple("quick", tr("快速回答", "Quick answer"), tr("快速", "Quick")),
    Triple("default", tr("标准", "Standard"), tr("标准", "Standard")),
    Triple("complex", tr("深度思考", "Think longer"), tr("深度思考", "Longer")),
)

/** One line of 教练能看到什么; [profileLink] adds 去完善, which opens the profile. */
data class SeesLine(val text: String, val profileLink: Boolean = false)

/** 教练能看到什么 (renderCoachSide): what the coach reads, counted from the same records. */
fun coachSees(src: CoreSource): List<SeesLine> {
    val p = src.profile
    val filled = listOf(
        !p.sex.isNullOrEmpty(), (p.age ?: 0.0) != 0.0, (p.height ?: 0.0) != 0.0,
        !p.goal.isNullOrEmpty(), !p.level.isNullOrEmpty(), (p.days ?: 0.0) != 0.0,
    ).count { it }
    val recent = src.workouts.count { src.daysBetween(it.date, src.today) in 0L..35L }
    return listOf(
        SeesLine(
            if (filled > 0) tr("个人资料：已填 $filled/6 项", "Profile: $filled of 6 filled in") else tr("个人资料：未填写", "Profile: not filled in"),
            profileLink = filled < 6,
        ),
        SeesLine(tr("训练记录：共 ${src.workouts.size} 次，其中最近 5 周的 $recent 次带明细", "Workouts: ${src.workouts.size}, in detail the $recent of the last 5 weeks")),
        SeesLine(tr("身体数据：${src.body.size} 条", "Body data: ${plural(src.body.size, "day")}")),
        SeesLine(src.meals.count { it.items.isNotEmpty() }.let { tr("饮食记录：$it 天", "Food: ${plural(it, "day")}") }),
        SeesLine(tr("每周汇总、主项预估 1RM 和页面提示", "Weekly totals, the main lifts' estimated 1RM and the tips")),
    )
}

// The AI's 7-day plan, before it goes into 计划.

/** 2 分钟, 90 秒 (fmtRest). */
fun fmtRest(sec: Int): String = if (sec >= 60 && sec % 30 == 0) fmt(sec / 60.0, 1) + tr(" 分钟", " min") else "$sec " + tr("秒", "s")

/** "4 × 8 · 72.5 kg · 休息 2.5 分钟": a lift's line after its name. */
fun liftLine(e: PlanLift): String = buildString {
    append("${e.sets} × ")
    append(if (e.durationSec != null) "${e.durationSec} " + tr("秒", "s") else "${e.reps}")
    if (e.durationSec == null) append(if ((e.weightKg ?: 0.0) > 0) " · ${fmt(e.weightKg)} kg" else tr(" · 自重", " · bodyweight"))
    e.restSeconds?.takeIf { it > 0 }?.let { append(tr(" · 休息 ", " · rest ") + fmtRest(it)) }
}

/** "30 分钟 · 4.5 km/h · 坡度 13%": a cardio item's line after its name. */
fun cardioLine(c: PlanCardio): String = buildString {
    append("${c.min} " + tr("分钟", "min"))
    c.speed?.takeIf { it != 0.0 }?.let { append(" · ${fmt(it, 1)} km/h") }
    c.incline?.let { append(tr(" · 坡度 ${fmt(it, 1)}%", " · ${fmt(it, 1)}% incline")) }
}

/** What the 放进计划 button did. */
fun plansSaved(count: Int) = tr("已把 $count 个计划放进「计划」页", "${plural(count, "plan")} added to Plans")
