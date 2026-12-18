package com.gymlog.app.ui.overview

import com.gymlog.app.data.pluralIt
import com.gymlog.app.data.plates.platesFor
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.r10
import com.gymlog.app.data.core.CoreFormat.r5
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.core.LiftPoint
import com.gymlog.app.data.core.Tip
import com.gymlog.app.data.core.cardioMin
import com.gymlog.app.data.core.computeTips
import com.gymlog.app.data.core.dayEnergy
import com.gymlog.app.data.core.dayIntake
import com.gymlog.app.data.core.dayName
import com.gymlog.app.data.core.energyWeek
import com.gymlog.app.data.core.fmtCardio
import com.gymlog.app.data.core.fmtSets
import com.gymlog.app.data.core.groupSets
import com.gymlog.app.data.core.intakeAdvice
import com.gymlog.app.data.core.jsNum
import com.gymlog.app.data.core.liftData
import com.gymlog.app.data.core.liftSummary
import com.gymlog.app.data.core.md2
import com.gymlog.app.data.core.mondayOf
import com.gymlog.app.data.core.sign
import com.gymlog.app.data.core.tdeeBase
import com.gymlog.app.data.core.wVol
import com.gymlog.app.data.core.weekdayName
import com.gymlog.app.data.core.weekly
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.plural
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// The 总览's sections, worded and computed as the web page's renderOverview does (renderStats,
// renderEnergy, renderTips, renderAdvice, renderVolume, renderWeight, renderLifts, renderGroups,
// renderRecent). The rules themselves are the CORE block's (data/core); this is the page around
// them. Kept free of Android so OverviewRulesTest can check it.

/** Up or down against the same days last week, for the colour. */
enum class Trend { UP, DOWN }

data class Stat(val k: String, val v: String, val unit: String?, val d: String, val trend: Trend? = null, val pips: Pair<Int, Int>? = null)

/** "2026 年 11 月 28 日 · 周六", "Saturday, November 28, 2026", "Sabato 28 novembre 2026" */
fun headerDate(d: LocalDate): String = when (appLang) {
    Lang.ZH -> "${d.year} 年 ${d.monthValue} 月 ${d.dayOfMonth} 日 · ${weekdayName(d)}"
    Lang.EN -> DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH).format(d)
    Lang.IT -> DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALIAN).format(d).replaceFirstChar { it.uppercase() }
}

private fun pos(v: Double?) = v?.takeIf { it.isFinite() } ?: 0.0

/** A number as the page prints it in a template ("37.5", "120"). */
private fun raw(d: Double) = jsNum(d)

/** This week against last week up to the same day; the weight and its change (renderStats). */
fun stats(src: CoreSource): List<Stat> {
    val ws = src.workouts
    val t = src.today
    val mon = mondayOf(t)
    val dow = t.dayOfWeek.value - 1
    val wk = ws.filter { it.date >= mon && it.date <= t }
    val lwS = mon.minusDays(7)
    val lwE = mon.minusDays((7 - dow).toLong())
    val lw = ws.filter { it.date >= lwS && it.date <= lwE }
    val target = src.profile.days?.takeIf { it != 0.0 }?.toInt() ?: 3
    val vol = wk.sumOf { wVol(it) }
    val lvol = lw.sumOf { wVol(it) }
    val car = wk.sumOf { cardioMin(it) }
    val lcar = lw.sumOf { cardioMin(it) }
    fun cmp(a: Double, b: Double): Pair<String, Trend?> {
        if (b == 0.0 && a == 0.0) return tr("上周同期也没有", "None last week either", "Nemmeno la sett. scorsa") to null
        if (b == 0.0) return tr("上周同期为 0", "None by now last week", "Nessuno a questo punto la settimana scorsa") to null
        val d = (a - b) / b * 100
        return "${if (d >= 0) "+" else "−"}${abs(jsRound(d)).toLong()}% ${tr("比上周同期", "on last week", "sulla sett. scorsa")}" to (if (d >= 0) Trend.UP else Trend.DOWN)
    }
    val bs = src.body.filter { pos(it.weight) > 0 }
    val last = bs.lastOrNull()
    var wv = "—"
    var wd = tr("还没有体重记录", "None logged yet", "Ancora niente registrato")
    if (last != null) {
        wv = fmt(last.weight)
        val ref = bs.lastOrNull { src.daysBetween(it.date, last.date) >= 28 }
            ?: bs.first().takeIf { it !== last && src.daysBetween(it.date, last.date) >= 7 }
        wd = if (ref != null) "${sign(last.weight!! - ref.weight!!)} kg ${tr("较", "since", "dal")} ${md2(ref.date)}" else tr("${md2(last.date)} 称重", "On ${md2(last.date)}", "Il ${md2(last.date)}")
    }
    val (vd, vt) = cmp(vol, lvol)
    val (cd, ct) = cmp(car, lcar)
    return listOf(
        Stat(tr("本周训练", "Workouts this week", "Sedute questa settimana"), "${wk.size}", tr("/ $target 次", "/ $target", "/ $target"),
            if (wk.size >= target) tr("本周目标已完成", "Goal reached", "Obiettivo raggiunto") else tr("还差 ${target - wk.size} 次", "${target - wk.size} to go", if (target - wk.size == 1) "Ne manca 1" else "Ne mancano ${target - wk.size}"),
            pips = wk.size to max(target, wk.size)),
        Stat(tr("本周训练量", "Volume this week", "Volume questa settimana"), fmtInt(vol), "kg", vd, vt),
        Stat(tr("本周有氧", "Cardio this week", "Cardio questa settimana"), raw(car), tr("分钟", "min", "min"), cd, ct),
        Stat(tr("体重", "Body weight", "Peso corporeo"), wv, if (last != null) "kg" else null, wd),
    )
}

/** One day's bar in the energy card: its parts as shares of the tallest day, and the food eaten. */
data class EnergyBar(
    val ds: LocalDate,
    val label: String,
    /** Null when that day can't be estimated. */
    val total: Double?,
    val bmr: Double = 0.0,
    val neat: Double = 0.0,
    val ex: Double = 0.0,
    val intake: Double = 0.0,
)

sealed interface EnergyCard {
    /** Weight, age or height missing: what to fill in. */
    data class Missing(val text: String, val needWeight: Boolean, val needProfile: Boolean) : EnergyCard

    data class Shown(
        val dayLabel: String,
        val day: LocalDate,
        val total: String,
        val range: String,
        /** "已吃 1,295 千卡 · 热量缺口约 1,970 千卡" or that nothing was logged. */
        val intake: String,
        val dietLink: String,
        /** The shares of the total, for the stacked bar. */
        val bmrShare: Float,
        val neatShare: Float,
        val exShare: Float,
        val bmr: String,
        val method: String,
        val neat: String,
        val neatNote: String,
        val ex: String,
        val exNote: String,
        val bars: List<EnergyBar>,
        /** The tallest bar or intake, the bars' scale. */
        val max: Double,
        val average: String,
        val showIntakeLegend: Boolean,
        val adaptive: String?,
        /** With the page's <b> marks. */
        val advice: String,
    ) : EnergyCard
}

/** The daily energy card for [day] (today unless a bar was tapped) (renderEnergy). */
fun energyCard(src: CoreSource, day: LocalDate): EnergyCard {
    val t = src.today
    val e = src.dayEnergy(day)
    if (e.missing.isNotEmpty()) {
        val needMe = e.missing.any { it != "体重" }
        return EnergyCard.Missing(
            tr(
                "估算每天消耗多少千卡，需要知道你的${e.missing.joinToString("、")}。",
                "To estimate the kcal you burn a day, the app needs your ${e.missing.joinToString(", ") { term(it) }}. ",
                "Per stimare le kcal che consumi al giorno, l'app ha bisogno di: ${e.missing.joinToString(", ") { term(it) }}. ",
            ) + if (needMe) tr("在「个人资料与目标」里把性别也填上会更准。", "Add your sex in Profile and goals too, for a closer figure.", "Aggiungi anche il sesso in Profilo e obiettivi, per un valore più preciso.") else "",
            needWeight = "体重" in e.missing,
            needProfile = needMe,
        )
    }
    val week = src.energyWeek().map { it to src.dayIntake(it.ds).kcal }
    val ok = week.filter { it.first.e.missing.isEmpty() }
    val avg = ok.sumOf { it.first.e.total } / ok.size
    val maxV = max(ok.maxOf { it.first.e.total }, week.maxOf { it.second })
    val inD = week.filter { it.second >= 500 && it.first.ds != t }
    val avgIn = if (inD.isNotEmpty()) inD.sumOf { it.second } / inD.size else null
    val base = src.tdeeBase()
    val ik = src.dayIntake(day).kcal
    val exNote = if (e.ex.parts.isNotEmpty()) {
        e.ex.parts.joinToString(tr("、", ", ", ", ")) { p ->
            term(p.name) + (if (p.min != 0.0) " ${jsRound(p.min).toLong()} ${tr("分钟", "min", "min")}" else "") + " ${fmtInt(r5(p.kcal))}" +
                if (p.own == true) tr("（你填的）", " (as entered)", " (come inserito)") else ""
        } + tr(" · 只算比静坐多出的部分", " · only what sitting still doesn't burn", " · solo ciò che non bruci stando fermo")
    } else if (day == t) tr("今天还没有训练记录", "No workout logged today", "Nessun allenamento registrato oggi") else tr("这天没有训练", "No workout that day", "Nessun allenamento quel giorno")
    val bars = week.map { (d, intake) ->
        // "Today" is too long for a bar.
        val label = if (d.ds == t) tr("今天", weekdayName(t), weekdayName(t)) else weekdayName(d.ds).removePrefix("周")
        if (d.e.missing.isNotEmpty()) {
            EnergyBar(d.ds, label, null)
        } else {
            val x = d.e
            EnergyBar(d.ds, label, x.total, x.bmr, x.neat, x.ex.kcal, intake)
        }
    }
    return EnergyCard.Shown(
        dayLabel = (if (day == t) tr("今天 · ", "Today · ", "Oggi · ") else "") + dayName(day),
        day = day,
        total = fmtInt(r10(e.total)),
        range = "${fmtInt(r10(e.total * 0.9))}–${fmtInt(r10(e.total * 1.1))}".let {
            tr("大约在 $it 之间 · 按体重 ${fmt(e.kg)} kg 计算", "Likely $it · at ${fmt(e.kg)} kg body weight", "Probabilmente $it · con ${fmt(e.kg)} kg di peso corporeo")
        },
        intake = if (ik > 0) {
            val gap = fmtInt(r10(abs(e.total - ik)))
            if (e.total - ik >= 0) tr("已吃 ${fmtInt(ik)} 千卡 · 热量缺口约 $gap 千卡", "${fmtInt(ik)} kcal eaten · deficit about $gap kcal", "${fmtInt(ik)} kcal mangiate · deficit di circa $gap kcal")
            else tr("已吃 ${fmtInt(ik)} 千卡 · 热量盈余约 $gap 千卡", "${fmtInt(ik)} kcal eaten · surplus about $gap kcal", "${fmtInt(ik)} kcal mangiate · surplus di circa $gap kcal")
        } else if (day == t) tr("今天还没记录饮食", "No food logged today", "Nessun pasto registrato oggi") else tr("这天还没记录饮食", "No food logged that day", "Nessun pasto registrato quel giorno"),
        dietLink = if (ik > 0) tr("看饮食明细", "See the food", "Vedi i pasti") else tr("去记录", "Log some", "Registra"),
        bmrShare = (e.bmr / e.total).toFloat(),
        neatShare = (e.neat / e.total).toFloat(),
        exShare = (e.ex.kcal / e.total).toFloat(),
        bmr = fmtInt(r10(e.bmr)),
        method = e.method,
        neat = fmtInt(r10(e.neat)),
        neatNote = e.neatNote + if (e.neatNote.contains(tr("步", "steps", "passi"))) "" else tr(" · 记下当天步数会更准", " · log the day's steps for a closer figure", " · registra i passi del giorno per un valore più preciso"),
        ex = fmtInt(r10(e.ex.kcal)),
        exNote = exNote,
        bars = bars,
        max = maxV,
        average = tr("近 ${ok.size} 天平均消耗 ${fmtInt(r10(avg))} 千卡/天", "Last ${plural(ok.size, "day")}: ${fmtInt(r10(avg))} kcal a day burnt", "Ultimi ${pluralIt(ok.size, "giorno", "giorni")}: ${fmtInt(r10(avg))} kcal consumate al giorno") +
            (if (avgIn != null) tr("，有饮食记录的 ${inD.size} 天平均吃 ${fmtInt(r10(avgIn))}", ", ${fmtInt(r10(avgIn))} eaten (${plural(inD.size, "day")} logged)", ", ${fmtInt(r10(avgIn))} mangiate (${pluralIt(inD.size, "giorno registrato", "giorni registrati")})") else "") +
            tr(" · 点柱子看那天的明细", " · tap a bar for that day", " · tocca una barra per quel giorno"),
        showIntakeLegend = week.any { it.second > 0 },
        adaptive = base?.ad?.let {
            tr(
                "结合你最近 ${it.n} 天的饮食和体重变化，实际消耗约 ${fmtInt(r10(it.tdee))} 千卡/天，下面的建议按这个数算。体重称得越勤，这个数越准。",
                "Going by your last ${plural(it.n, "day")} of food and your weight, you really burn about ${fmtInt(r10(it.tdee))} kcal a day; the advice below uses that. The more often you weigh yourself, the closer it is.",
                "In base agli ultimi ${pluralIt(it.n, "giorno", "giorni")} di alimentazione e al tuo peso, consumi davvero circa ${fmtInt(r10(it.tdee))} kcal al giorno; i consigli qui sotto usano questo valore. Più spesso ti pesi, più è preciso.",
            )
        },
        advice = intakeAdvice(base?.avg ?: avg, e.bmr, e.kg, src.profile.goal),
    )
}

/** How the estimate works: the page's 「这个数是怎么算的」, with its <b> marks. */
fun energyHow() = listOf(
    tr(
        "<b>基础代谢</b>：60 天内记过体脂率时用 Katch-McArdle 公式（370 + 21.6 × 去脂体重），否则用 Mifflin-St Jeor 公式（10 × 体重 + 6.25 × 身高 − 5 × 年龄，男性 +5，女性 −161）。",
        "<b>Basal metabolism</b>: with body fat logged in the last 60 days, the Katch-McArdle formula (370 + 21.6 × lean mass); otherwise Mifflin-St Jeor (10 × weight + 6.25 × height − 5 × age, +5 for men, −161 for women).",
        "<b>Metabolismo basale</b>: se hai registrato il grasso corporeo negli ultimi 60 giorni, la formula di Katch-McArdle (370 + 21,6 × massa magra); altrimenti Mifflin-St Jeor (10 × peso + 6,25 × altezza − 5 × età, +5 per gli uomini, −161 per le donne).",
    ),
    tr(
        "<b>日常活动与消化</b>：当天记了步数就按步数算（会扣掉跑步、快走、爬坡、椭圆机、登山机、爬楼梯时走的步数，这些算在有氧里，避免重复），否则按「我的」里选的日常活动量乘系数（久坐 1.2、轻度 1.35、中度 1.5、重体力 1.7）。",
        "<b>Daily activity and digestion</b>: from the day's steps if logged, less the ones taken while running, walking, on the elliptical or climbing stairs, which count as cardio. Otherwise from the activity level in your profile (sedentary 1.2, light 1.35, moderate 1.5, very active 1.7).",
        "<b>Attività quotidiana e digestione</b>: dai passi del giorno se registrati, meno quelli fatti correndo, camminando, all'ellittica o salendo le scale, che contano come cardio. Altrimenti dal livello di attività nel profilo (sedentario 1,2, leggero 1,35, moderato 1,5, molto attivo 1,7).",
    ),
    tr(
        "<b>训练消耗</b>：有氧填了千卡就直接用；没填就按 MET × 体重 × 时长估算净消耗，跑步、快走、爬坡会结合速度和坡度用 ACSM 公式。力量训练用总时长减去有氧时间，再按 RPE 取 MET 3.5–6。",
        "<b>Training</b>: for cardio, the kcal you entered; otherwise MET × weight × time, with the ACSM equations for running and walking (speed and incline). For strength, the workout's length less its cardio, at MET 3.5–6 by RPE.",
        "<b>Allenamento</b>: per il cardio, le kcal che hai inserito; altrimenti MET × peso × tempo, con le equazioni ACSM per corsa e camminata (velocità e pendenza). Per la forza, la durata dell'allenamento meno il cardio, a MET 3,5–6 secondo l'RPE.",
    ),
    tr(
        "这是估算，误差一般在 ±10–15%。最好的校准方法是对照两三周的体重趋势：吃的和估算差不多、体重却在涨，说明实际消耗比估算低。",
        "This is an estimate, usually within 10–15%. The best check is your weight over two or three weeks: if you eat about this much and still gain, you burn less than it says.",
        "È una stima, di solito entro il 10–15%. La verifica migliore è il tuo peso in due o tre settimane: se mangi più o meno così e aumenti comunque, consumi meno di quanto indica.",
    ),
)

/** A tip's badge (renderTips). */
fun tipBadge(t: Tip) = when (t.lv) {
    "good" -> tr("✓ 不错", "✓ Good", "✓ Bene")
    "warn" -> tr("! 注意", "! Note", "! Nota")
    "bad" -> tr("!! 警惕", "!! Careful", "!! Attenzione")
    else -> tr("i 提示", "i Tip", "i Consiglio")
}

fun tips(src: CoreSource): List<Tip> = src.computeTips()

/** "11月25日 20:49", "Nov 25, 20:49" (fmtTime). */
fun fmtTime(at: Instant, zone: ZoneId): String {
    val d = at.atZone(zone)
    return tr("${d.monthValue}月${d.dayOfMonth}日", md2(d.toLocalDate()) + ",", md2(d.toLocalDate()) + ",") + " ${"%02d".format(d.hour)}:${"%02d".format(d.minute)}"
}

/** A long review shows folded until opened. */
const val ADVICE_FOLD_CHARS = 260

/** Grid lines for a bar chart up to [max]: steps of 1, 2, 2.5, 5 or 10 × a power of ten (niceTicks). */
fun niceTicks(max: Double, count: Int): List<Double> {
    val raw = max / count
    val mag = 10.0.pow(floor(log10(raw)))
    val n = raw / mag
    val step = (if (n <= 1) 1.0 else if (n <= 2) 2.0 else if (n <= 2.5) 2.5 else if (n <= 5) 5.0 else 10.0) * mag
    val top = ceil(max / step) * step
    val out = mutableListOf<Double>()
    var v = 0.0
    while (v <= top + step * 1e-6) {
        out += jsRound(v * 1000) / 1000
        v += step
    }
    return out
}

data class VolumeBar(val start: LocalDate, val vol: Double, val current: Boolean, val label: String, val tip: String)

/** The weekly volume chart: 8 to 12 weeks, as many as the history covers (renderVolume); null without workouts. */
fun volumeChart(src: CoreSource): List<VolumeBar>? {
    val ws = src.workouts
    if (ws.isEmpty()) return null
    val first = ws.last().date
    // Weeks between the Mondays as the page measures them (milliseconds, so a DST change shortens one).
    val since = floor(src.dayFraction(mondayOf(first), mondayOf(src.today)) / 7).toInt() + 1
    val n = max(8, min(12, since))
    return src.weekly(n).map { d ->
        val tip = "${md2(d.start)}–${md2(d.start.plusDays(6))}${if (d.current) tr("（本周，进行中）", " (this week so far)", " (settimana in corso)") else ""}\n" +
            tr("训练量", "Volume", "Volume") + " ${fmtInt(d.vol)} kg\n" + tr("${d.sessions} 次训练", plural(d.sessions, "workout"), pluralIt(d.sessions, "allenamento", "allenamenti")) +
            if (d.cardio != 0.0) tr(" · 有氧 ${raw(d.cardio)} 分钟", " · ${raw(d.cardio)} min of cardio", " · ${raw(d.cardio)} min di cardio") else ""
        VolumeBar(d.start, d.vol, d.current, if (d.current) tr("本周", "Now", "Ora") else md2(d.start), tip)
    }
}

/** [x]: 0 at the chart's left edge, 1 at the last weigh-in. */
data class WeightPoint(val ds: LocalDate, val w: Double, val avg: Double, val x: Float, val tip: String)

data class WeightChart(val points: List<WeightPoint>, val ymin: Double, val ymax: Double, val step: Double, val xLabels: List<String>)

/** The last 120 days of weight with its 7-day mean, and the axis the page picks (renderWeight); null without any. */
fun weightChart(src: CoreSource): WeightChart? {
    val t = src.today
    val raw = src.body.filter { pos(it.weight) > 0 && src.daysBetween(it.date, t) in 0L..120L }
    if (raw.isEmpty()) return null
    val last = raw.last().date
    // At least two weeks wide, ending at the last weigh-in.
    val span = max(src.dayFraction(raw.first().date, last), 14.0)
    val pts = raw.map { b ->
        val win = raw.filter { it.date <= b.date && src.dayFraction(it.date, b.date) <= 6 }
        val avg = win.sumOf { it.weight!! } / win.size
        val x = (1 - src.dayFraction(b.date, last) / span).toFloat()
        WeightPoint(b.date, b.weight!!, avg, x, dayName(b.date) + "\n" + tr("体重", "Weight", "Peso") + " ${fmt(b.weight)} kg\n" + tr("7 日均值", "7-day mean", "Media 7 giorni") + " ${fmt(avg, 2)} kg")
    }
    val lo = pts.minOf { min(it.w, it.avg) }
    val hi = pts.maxOf { max(it.w, it.avg) }
    val padv = max(0.4, (hi - lo) * 0.15)
    val range = (hi - lo) + 2 * padv
    val step = listOf(0.2, 0.5, 1.0, 2.0, 5.0, 10.0).firstOrNull { range / it <= 4 } ?: 10.0
    val ymin = floor((lo - padv) / step) * step
    val ymax = ceil((hi + padv) / step) * step
    // Four dates under the axis: the left edge, a third, two thirds, the last weigh-in.
    val labels = (0..3).map { k -> md2(last.minusDays(ceil(span * (3 - k) / 3).toLong())) }
    return WeightChart(pts, ymin, ymax, step, labels)
}

data class LiftRow(
    val name: String,
    val best: String,
    val e1: String,
    val delta: String,
    val trend: Trend?,
    /** Each workout's best 1RM, oldest first, for the sparkline. */
    val spark: List<Double>,
    val plates: Plates?,
)

/** The top five lifts (renderLifts); null when there is nothing to estimate from. */
fun liftRows(src: CoreSource): List<LiftRow>? {
    val ls = src.liftData().take(5)
    if (ls.isEmpty()) return null
    return ls.map { l ->
        val sm = liftSummary(l)
        val delta = sm.delta
        val (dl, tr) = when {
            delta == null -> tr("近 4 周新动作", "New lately", "Nuovo di recente") to null
            abs(delta) < 0.25 -> tr("和 4 周前持平", "No change", "Nessuna variazione") to null
            else -> "${sign(delta)} kg ${tr("比 4 周前", "in 4 weeks", "in 4 settimane")}" to (if (delta > 0) Trend.UP else Trend.DOWN)
        }
        LiftRow(
            name = exerciseTerm(l.name),
            best = tr("最佳一组", "Best set", "Serie migliore") + " ${fmt(sm.cur.set.w)} kg × ${jsNum(sm.cur.set.r)} · ${md2(sm.cur.date)}",
            e1 = fmt(sm.cur.e1),
            delta = dl,
            trend = tr,
            spark = l.ss.map(LiftPoint::e1),
            plates = if (src.names.isBarbell(l.name)) plateLoad(sm.last.topW) else null,
        )
    }
}

/** The plates for [total] kg on a 20 kg bar, each side; [side] the plates; [label] the page's words. */
data class Plates(val side: List<Double>, val label: String)

/** The page's plateLoad: the fewest standard plates per side, and what's left over. */
fun plateLoad(total: Double): Plates? {
    val load = platesFor(total, 20.0) ?: return null
    val list = load.perSide
    val side = load.leftOverKg / 2
    if (list.isEmpty()) return Plates(emptyList(), tr("上次最重 空杆 20 kg", "Last top set: the empty bar, 20 kg", "Ultima serie top: bilanciere scarico, 20 kg"))
    val each = list.joinToString(" + ") { fmt(it, 2) }
    return Plates(
        list,
        tr("上次最重 ${fmt(total, 2)} kg = 20 kg 杆 + 每侧 $each", "Last top set: ${fmt(total, 2)} kg = 20 kg bar + $each a side", "Ultima serie top: ${fmt(total, 2)} kg = bilanciere da 20 kg + $each per lato") +
            if (side > 0.01) tr("（还差 ${fmt(side * 2, 2)} kg 小片）", " (and ${fmt(side * 2, 2)} kg of small plates)", " (più ${fmt(side * 2, 2)} kg di dischi piccoli)") else "",
    )
}

data class GroupBar(val group: String, val sets: Int, val share: Float, val state: Int)

/** Sets per muscle group in the last 7 days against 10–20 a week (renderGroups); null if none. */
fun groupBars(src: CoreSource): Pair<List<GroupBar>, Int>? {
    val g = src.groupSets(7)
    if (g.values.sum() == 0) return null
    val keys = listOf("胸部", "背部", "肩部", "手臂", "腿部", "臀部", "核心") + listOf("全身", "其他").filter { (g[it] ?: 0) != 0 }
    val scale = max(24, g.values.maxOrNull() ?: 0)
    return keys.map { k ->
        val v = g[k] ?: 0
        GroupBar(term(k), v, v.toFloat() / scale, if (v > 20) 1 else if (v >= 10) 0 else -1)
    } to scale
}

data class RecentRow(
    val sessionId: Long?,
    val day: String,
    val monthDay: String,
    val title: String,
    val fromApp: Boolean,
    val summary: String,
    val vol: String,
    val rpe: String?,
)

/** A title from the muscle groups trained, when the workout has none (autoTitle). */
fun autoTitle(src: CoreSource, w: CoreWorkout): String {
    val g = w.exercises.map { src.names.group(it) }.distinct()
    if (g.isEmpty()) return if (w.cardio.isNotEmpty()) term("有氧") else tr("训练", "Workout", "Allenamento")
    return (g.take(3) + if (w.cardio.isNotEmpty()) listOf("有氧") else emptyList()).joinToString(" + ") { term(it) }
}

/** The four latest workouts (renderRecent / wItem). */
fun recentRows(src: CoreSource): List<RecentRow> = src.workouts.take(4).map { w ->
    val sum = (w.exercises.take(3).map { "${exerciseTerm(it.name)} ${fmtSets(it.sets)}" } + w.cardio.map { src.fmtCardio(it, true, w.date) })
        .joinToString(tr("；", "; ", "; ")) + if (w.exercises.size > 3) tr(" 等 ${w.exercises.size} 个动作", " … ${w.exercises.size} exercises in all", " … ${w.exercises.size} esercizi in tutto") else ""
    val vol = wVol(w)
    RecentRow(
        sessionId = w.sessionId,
        day = "${w.date.dayOfMonth}",
        monthDay = tr("${w.date.monthValue}月", md2(w.date).substringBefore(' '), md2(w.date).substringAfter(' ')) + " " + weekdayName(w.date),
        title = w.title?.takeIf { it.isNotEmpty() } ?: autoTitle(src, w),
        fromApp = w.src == "fit",
        summary = sum,
        vol = if (vol != 0.0) fmtInt(vol) + " kg" else "",
        rpe = w.rpe?.takeIf { it != 0.0 }?.let { "RPE ${jsNum(it)}" },
    )
}

