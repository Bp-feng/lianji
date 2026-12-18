package com.gymlog.app.ui.coach

import com.gymlog.app.data.pluralIt
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.PlanCardio
import com.gymlog.app.data.core.PlanLift
import com.gymlog.app.data.plural
import com.gymlog.app.data.tr

// The 教练 page's words, as the web page has them (its coach view and the App plan dialog).

/** The quick questions above the box: the chip's label and the question it asks. */
fun quickQuestions() = listOf(
    tr("点评最近一次训练", "My last workout", "Il mio ultimo allenamento") to
        tr("点评一下我最近一次训练，哪里做得好，哪里要改？", "Review my last workout: what went well, and what should I change?", "Analizza il mio ultimo allenamento: cosa è andato bene e cosa dovrei cambiare?"),
    tr("安排下周计划", "Plan next week", "Pianifica la prossima settimana") to tr(
        "根据我的目标和最近的记录，帮我安排下周的训练计划，写清每天的动作、组数×次数和重量。",
        "Going by my goal and recent records, plan my training for next week, with each day's exercises, sets × reps and weights.",
        "In base al mio obiettivo e ai dati recenti, pianifica il mio allenamento della prossima settimana, con gli esercizi di ogni giorno, serie × ripetizioni e pesi.",
    ),
    tr("主项进展正常吗", "My main lifts", "I miei fondamentali") to
        tr("我的主项（深蹲、卧推、硬拉、推举）力量进展正常吗？卡住的话该怎么调整？", "Are my main lifts (squat, bench press, deadlift, overhead press) progressing as they should? If one is stuck, what do I change?", "I miei fondamentali (squat, panca piana, stacco, lento avanti) progrediscono come dovrebbero? Se uno è bloccato, cosa cambio?"),
    tr("要不要减载", "Time to deload?", "È ora di scaricare?") to tr("最近恢复够吗？需不需要安排减载周？", "Am I recovering enough? Do I need a deload week?", "Recupero abbastanza? Mi serve una settimana di scarico?"),
    tr("今天吃得怎么样", "My food today", "Cosa ho mangiato oggi") to
        tr("看看我今天吃得怎么样？按我的目标，接下来这顿怎么吃比较合适？", "How did I eat today? For my goal, what should the next meal be?", "Come ho mangiato oggi? Per il mio obiettivo, come dovrebbe essere il prossimo pasto?"),
    tr("饮食建议", "What to eat", "Cosa mangiare") to
        tr("按我的目标和体重变化，给我每天的热量和蛋白质建议，再举一天的饮食例子。", "For my goal and weight trend, how many calories and how much protein should I eat a day? Give me an example day.", "Per il mio obiettivo e l'andamento del peso, quante calorie e quante proteine dovrei mangiare al giorno? Fammi un esempio di giornata."),
    tr("渐进超负荷怎么用", "Progressive overload", "Sovraccarico progressivo") to
        tr("我想每周进步得更稳，给我讲讲渐进超负荷在我现在的训练里怎么用。", "I'd like steadier progress from week to week. How do I use progressive overload in my training?", "Vorrei progressi più costanti di settimana in settimana. Come uso il sovraccarico progressivo nel mio allenamento?"),
)

/** The answer modes: what is sent, its name, and that in short. */
fun tiers() = listOf(
    Triple("quick", tr("快速回答", "Quick answer", "Risposta rapida"), tr("快速", "Quick", "Rapida")),
    Triple("default", tr("标准", "Standard", "Standard"), tr("标准", "Standard", "Standard")),
    Triple("complex", tr("深度思考", "Think longer", "Ragiona più a lungo"), tr("深度思考", "Longer", "Più lunga")),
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
            if (filled > 0) tr("个人资料：已填 $filled/6 项", "Profile: $filled of 6 filled in", "Profilo: $filled su 6 compilati") else tr("个人资料：未填写", "Profile: not filled in", "Profilo: non compilato"),
            profileLink = filled < 6,
        ),
        SeesLine(tr("训练记录：共 ${src.workouts.size} 次，其中最近 5 周的 $recent 次带明细", "Workouts: ${src.workouts.size}, in detail the $recent of the last 5 weeks", "Allenamenti: ${src.workouts.size}, nel dettaglio i $recent delle ultime 5 settimane")),
        SeesLine(tr("身体数据：${src.body.size} 条", "Body data: ${plural(src.body.size, "day")}", "Dati corporei: ${pluralIt(src.body.size, "giorno", "giorni")}")),
        SeesLine(src.meals.count { it.items.isNotEmpty() }.let { tr("饮食记录：$it 天", "Food: ${plural(it, "day")}", "Alimentazione: ${pluralIt(it, "giorno", "giorni")}") }),
        SeesLine(tr("每周汇总、主项预估 1RM 和页面提示", "Weekly totals, the main lifts' estimated 1RM and the tips", "Totali settimanali, 1RM stimato dei fondamentali e i consigli")),
    )
}

// The AI's 7-day plan, before it goes into 计划.

/** 2 分钟, 90 秒 (fmtRest). */
fun fmtRest(sec: Int): String = if (sec >= 60 && sec % 30 == 0) fmt(sec / 60.0, 1) + tr(" 分钟", " min", " min") else "$sec " + tr("秒", "s", "s")

/** "4 × 8 · 72.5 kg · 休息 2.5 分钟": a lift's line after its name. */
fun liftLine(e: PlanLift): String = buildString {
    append("${e.sets} × ")
    append(if (e.durationSec != null) "${e.durationSec} " + tr("秒", "s", "s") else "${e.reps}")
    if (e.durationSec == null) append(if ((e.weightKg ?: 0.0) > 0) " · ${fmt(e.weightKg)} kg" else tr(" · 自重", " · bodyweight", " · corpo libero"))
    e.restSeconds?.takeIf { it > 0 }?.let { append(tr(" · 休息 ", " · rest ", " · recupero ") + fmtRest(it)) }
}

/** "30 分钟 · 4.5 km/h · 坡度 13%": a cardio item's line after its name. */
fun cardioLine(c: PlanCardio): String = buildString {
    append("${c.min} " + tr("分钟", "min", "min"))
    c.speed?.takeIf { it != 0.0 }?.let { append(" · ${fmt(it, 1)} km/h") }
    c.incline?.let { append(tr(" · 坡度 ${fmt(it, 1)}%", " · ${fmt(it, 1)}% incline", " · ${fmt(it, 1)}% di pendenza")) }
}

/** What the 放进计划 button did. */
fun plansSaved(count: Int) = tr("已把 $count 个计划放进「计划」页", "${plural(count, "plan")} added to Plans", "${pluralIt(count, "scheda aggiunta", "schede aggiunte")} a Schede")
