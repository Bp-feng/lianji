package com.gymlog.app.ui.coach

import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.PlanCardio
import com.gymlog.app.data.core.PlanLift

// The 教练 page's words, as the web page has them (its coach view and the App plan dialog).

/** The quick questions above the box: the chip's label and the question it asks. */
val QUICK_QUESTIONS = listOf(
    "点评最近一次训练" to "点评一下我最近一次训练，哪里做得好，哪里要改？",
    "安排下周计划" to "根据我的目标和最近的记录，帮我安排下周的训练计划，写清每天的动作、组数×次数和重量。",
    "主项进展正常吗" to "我的主项（深蹲、卧推、硬拉、推举）力量进展正常吗？卡住的话该怎么调整？",
    "要不要减载" to "最近恢复够吗？需不需要安排减载周？",
    "今天吃得怎么样" to "看看我今天吃得怎么样？按我的目标，接下来这顿怎么吃比较合适？",
    "饮食建议" to "按我的目标和体重变化，给我每天的热量和蛋白质建议，再举一天的饮食例子。",
    "渐进超负荷怎么用" to "我想每周进步得更稳，给我讲讲渐进超负荷在我现在的训练里怎么用。",
)

/** The answer modes: what is sent, and its name. */
val TIERS = listOf("quick" to "快速回答", "default" to "标准", "complex" to "深度思考")

const val CHAT_HELLO = "你好，我是你的 AI 教练"
const val CHAT_HELLO_NOTE = "我能看到你在这里记录的训练和身体数据，可以帮你排计划、看进展、调整饮食和恢复。下面有几个常用问题，点一下就能问。"
const val CHAT_PLACEHOLDER = "问点什么，例如：卧推卡在 70kg 三周了怎么办？"
const val CHAT_THINKING = "教练正在思考"
const val CHAT_STOPPED = "已停止"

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
        SeesLine("个人资料：" + (if (filled > 0) "已填 $filled/6 项" else "未填写"), profileLink = filled < 6),
        SeesLine("训练记录：共 ${src.workouts.size} 次，其中最近 5 周的 $recent 次带明细"),
        SeesLine("身体数据：${src.body.size} 条"),
        SeesLine("饮食记录：${src.meals.count { it.items.isNotEmpty() }} 天"),
        SeesLine("每周汇总、主项预估 1RM 和页面提示"),
    )
}

const val SEES_NOTE = "每次提问都会把这些记录的摘要一起发给 AI，所以它的建议是基于你的真实数据。AI 通过你自己的 API 密钥（DeepSeek 或 Claude）调用，按用量计费。"

// The AI's 7-day plan, before it goes into 计划.

const val PLAN_BUSY = "AI 正在按你的记录排接下来 7 天的计划，大约要半分钟……"
const val PLAN_EMPTY = "AI 没有排出可以导入 App 的训练，再试一次。"
const val PLAN_BAD_JSON = "AI 返回的格式不对，再试一次。"
const val PLAN_NOTE = "点「放进计划」后，计划马上出现在「计划」页。同名的计划会更新成新内容，训练记录不会变。有氧会按时长建成 App 的有氧动作，速度和坡度会预先填好。"
const val PLAN_IN_WORKOUT = "正在训练中：结束这次训练后再放进计划。"

/** 2 分钟, 90 秒 (fmtRest). */
fun fmtRest(sec: Int): String = if (sec >= 60 && sec % 30 == 0) "${fmt(sec / 60.0, 1)} 分钟" else "$sec 秒"

/** "4 × 8 · 72.5 kg · 休息 2.5 分钟": a lift's line after its name. */
fun liftLine(e: PlanLift): String = buildString {
    append("${e.sets} × ")
    append(if (e.durationSec != null) "${e.durationSec} 秒" else "${e.reps}")
    if (e.durationSec == null) append(if ((e.weightKg ?: 0.0) > 0) " · ${fmt(e.weightKg)} kg" else " · 自重")
    e.restSeconds?.takeIf { it > 0 }?.let { append(" · 休息 ${fmtRest(it)}") }
}

/** "30 分钟 · 4.5 km/h · 坡度 13%": a cardio item's line after its name. */
fun cardioLine(c: PlanCardio): String = buildString {
    append("${c.min} 分钟")
    c.speed?.takeIf { it != 0.0 }?.let { append(" · ${fmt(it, 1)} km/h") }
    c.incline?.let { append(" · 坡度 ${fmt(it, 1)}%") }
}

/** What the 放进计划 button did. */
fun plansSaved(count: Int) = "已把 $count 个计划放进「计划」页"
