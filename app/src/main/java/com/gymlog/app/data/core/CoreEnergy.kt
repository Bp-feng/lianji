package com.gymlog.app.data.core

import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

// Daily energy: what the web page's 总览 and 饮食 show (its "daily energy estimate" section).

object EnergyTables {
    val ACT = mapOf("久坐" to 1.2, "轻度活动" to 1.35, "中度活动" to 1.5, "重体力" to 1.7)
    val MET = mapOf(
        "跑步" to 9.0, "跑步机" to 9.0, "越野跑" to 10.0, "快走" to 4.3, "徒步" to 6.0, "登山" to 7.0, "爬坡" to 8.0, "骑行" to 7.5,
        "动感单车" to 8.5, "游泳" to 6.0, "自由泳" to 7.0, "蛙泳" to 5.5, "仰泳" to 5.0, "蝶泳" to 11.0, "水中有氧" to 5.5,
        "划船机" to 7.0, "滑雪机" to 6.8, "椭圆机" to 5.0, "登山机" to 9.0, "爬楼梯" to 8.0, "跳绳" to 11.0, "战绳" to 8.0, "HIIT" to 8.0, "Tabata" to 9.0,
        "有氧操" to 6.5, "搏击操" to 7.5, "拳击" to 7.8, "跳舞" to 6.0, "篮球" to 6.5, "足球" to 7.0, "羽毛球" to 5.5,
        "乒乓球" to 4.0, "网球" to 7.0, "匹克球" to 4.5, "排球" to 4.0, "飞盘" to 5.0, "攀岩" to 7.5, "滑雪" to 7.0, "滑冰" to 7.0,
        "原地踏步" to 4.3, "原地后踢跑" to 8.0,
        "轮滑" to 7.5, "瑜伽" to 3.0, "普拉提" to 3.0, "拉伸放松" to 2.5,
    )
    val WALK = setOf("快走", "徒步", "登山", "爬坡")
    val RUN = setOf("跑步", "跑步机", "越野跑")
    /** Steps a phone counts per minute of the other cardio done on foot (running is 160, walking 110). */
    val STEPS_PER_MIN = mapOf("椭圆机" to 120.0, "登山机" to 80.0, "爬楼梯" to 80.0)
}

/** kcal for one cardio item: [gross] for the whole time (what a watch shows), [net] minus the resting kcal the day already counts. */
data class CardioKcal(
    val gross: Double,
    val net: Double,
    val min: Double,
    val method: String,
    val own: Boolean? = null,
    val assumed: Boolean? = null,
)

data class EnergyPart(val name: String, val min: Double, val kcal: Double, val own: Boolean? = null)

data class WorkoutEnergy(val kcal: Double, val parts: List<EnergyPart>)

/** One day's estimate. With [missing] not empty, nothing else is known. */
data class DayEnergy(
    val missing: List<String>,
    val kg: Double = 0.0,
    val bmr: Double = 0.0,
    val neat: Double = 0.0,
    val ex: WorkoutEnergy = WorkoutEnergy(0.0, emptyList()),
    val total: Double = 0.0,
    val method: String = "",
    val neatNote: String = "",
)

data class EnergyDay(val ds: LocalDate, val e: DayEnergy)

/** Real energy use worked back from 3 weeks of food and the weight trend. */
data class AdaptiveTdee(val tdee: Double, val avgIn: Double, val n: Int, val slopeWk: Double)

data class TdeeBase(val avg: Double, val formula: Double, val ad: AdaptiveTdee?, val bmr: Double, val kg: Double)

private fun pos(v: Double?) = v ?: 0.0

/** Speed in m/min: from distance and time, else from the treadmill speed (km/h). */
fun cardioSpeed(c: CoreCardio): Double? {
    val min = pos(c.min)
    val km = pos(c.km)
    val sp = pos(c.speed)
    if (min > 0 && km > 0) return km * 1000 / min
    if (sp > 0) return sp * 1000 / 60
    return null
}

fun cardioMET(c: CoreCardio): Double {
    val t = (c.type ?: "").trim()
    var g = pos(c.incline) / 100
    val v = cardioSpeed(c)
    if (t in EnergyTables.RUN) {
        if (v == null || v == 0.0) return EnergyTables.MET.getValue(t)
        return (0.2 * v + 0.9 * v * g + 3.5) / 3.5 // ACSM running
    }
    if (t in EnergyTables.WALK) {
        if ((v == null || v == 0.0) && g == 0.0 && t != "快走" && t != "爬坡") return EnergyTables.MET.getValue(t)
        if (t == "爬坡" && g == 0.0) g = 0.1
        val vv = v?.takeIf { it != 0.0 } ?: if (t == "快走") 100.0 else 80.0
        return if (vv > 134) (0.2 * vv + 0.9 * vv * g + 3.5) / 3.5 else (0.1 * vv + 1.8 * vv * g + 3.5) / 3.5 // ACSM walking
    }
    if (t == "骑行" && v != null && v != 0.0) {
        val kmh = v * 0.06
        return if (kmh < 16) 4.0 else if (kmh < 19) 6.8 else if (kmh < 22) 8.0 else if (kmh < 25) 10.0 else 12.0
    }
    EnergyTables.MET[t]?.let { return it }
    return when {
        "泳" in t -> 6.0
        "跑" in t -> 9.0
        "走" in t || "步" in t -> 4.3
        "骑" in t || "单车" in t -> 7.0
        "球" in t -> 6.0
        else -> 5.0
    }
}

/** The weight on [ds]: the latest entry up to that day, else the first one at all. */
fun CoreSource.weightOn(ds: LocalDate): Double? {
    val bs = body.filter { pos(it.weight) > 0 }
    return (bs.lastOrNull { it.date <= ds } ?: bs.firstOrNull())?.weight
}

fun CoreSource.cardioKcal(c: CoreCardio, kg: Double?): CardioKcal? {
    if (kg == null || !(kg > 0)) return null
    val t = (c.type ?: "").trim()
    val km = pos(c.km)
    val sp = pos(c.speed)
    var min = pos(c.min)
    var assumed = false
    if (!(min > 0) && km > 0 && sp > 0) min = km / sp * 60
    if (!(min > 0) && km > 0 && t in EnergyTables.RUN) {
        min = km * 6
        assumed = true
    }
    if (!(min > 0)) return null
    val rest = kg * min / 60
    if (pos(c.kcal) > 0) return CardioKcal(c.kcal!!, maxOf(0.0, c.kcal - rest), min, "按你填的数值", own = true)
    val p = profile
    val hr = pos(c.hr)
    val age = pos(p.age)
    if (hr >= 90 && hr <= 210 && t !in EnergyTables.RUN && t !in EnergyTables.WALK && age > 0 && (p.sex == "男" || p.sex == "女")) {
        val k = if (p.sex == "男") (-55.0969 + 0.6309 * hr + 0.1988 * kg + 0.2017 * age) / 4.184
        else (-20.4022 + 0.4472 * hr - 0.1263 * kg + 0.074 * age) / 4.184
        if (k > 0) {
            val g = k * min
            return CardioKcal(g, maxOf(0.0, g - rest), min, "按平均心率 ${CoreFormat.jsRound(hr).toLong()}（Keytel 公式）")
        }
    }
    val cc = c.copy(min = min)
    val met = cardioMET(cc)
    val v = cardioSpeed(cc)
    val g = met * kg * min / 60
    val hasV = v != null && v != 0.0
    val incline = pos(c.incline)
    val walkACSM = t in EnergyTables.WALK && (hasV || incline > 0 || t == "爬坡" || t == "快走")
    val how = when {
        t in EnergyTables.RUN && hasV -> "ACSM 跑步公式，速度 ${fmt(v!! * 0.06, 1)} km/h"
        walkACSM -> "ACSM 步行公式，" + (if (hasV) "速度 ${fmt(v!! * 0.06, 1)} km/h" else "没填速度按 ${if (t == "快走") 6 else 4.8} km/h 估") +
            "，" + (if (incline > 0) "坡度 ${fmt(c.incline)}%" else if (t == "爬坡") "没填坡度按 10% 估" else "平地")
        else -> "MET ${fmt(met, 1)}"
    }
    return CardioKcal(g, maxOf(0.0, g - rest), min, how + if (assumed) "；没填时长，按每公里 6 分钟估" else "", assumed = assumed)
}

fun validSets(e: CoreExercise): List<CoreSet> = e.sets.filter { pos(it.r) > 0 }

fun wSetN(w: CoreWorkout): Int = w.exercises.sumOf { validSets(it).size }

fun CoreSource.workoutEnergy(w: CoreWorkout, kg: Double): WorkoutEnergy {
    var kcal = 0.0
    var cmin = 0.0
    val parts = mutableListOf<EnergyPart>()
    for (c in w.cardio) {
        val r = cardioKcal(c, kg) ?: continue
        cmin += r.min
        kcal += r.net
        parts += EnergyPart(c.type?.takeIf { it.isNotEmpty() } ?: "有氧", r.min, r.net, own = r.own == true)
    }
    val sets = wSetN(w)
    if (sets > 0) {
        var min = pos(w.duration) - cmin
        if (!(min > 0)) min = maxOf(15.0, sets * 2.5)
        val rpe = w.rpe?.takeIf { it != 0.0 } ?: 7.0
        val met = if (rpe >= 9) 6.0 else if (rpe >= 8) 5.0 else if (rpe >= 7) 4.5 else 3.5
        val k = (met - 1) * kg * min / 60
        kcal += k
        parts += EnergyPart("力量训练", min, k)
    }
    return WorkoutEnergy(kcal, parts)
}

/** About how many steps the phone counted during one cardio item; none for a bike, a swim and the like (CORE's cardioSteps). */
private fun cardioSteps(c: CoreCardio): Double {
    val t = (c.type ?: "").trim()
    val perMin = when (t) {
        in EnergyTables.RUN -> 160.0
        in EnergyTables.WALK -> 110.0
        else -> EnergyTables.STEPS_PER_MIN[t] ?: 0.0
    }
    return pos(c.min) * perMin
}

fun CoreSource.dayEnergy(ds: LocalDate): DayEnergy {
    val p = profile
    val bs = body
    val missing = mutableListOf<String>()
    val wRec = bs.lastOrNull { pos(it.weight) > 0 && it.date <= ds } ?: bs.firstOrNull { pos(it.weight) > 0 }
    if (wRec == null) missing += "体重"
    val fRec = bs.lastOrNull { pos(it.bodyFat) > 0 && it.date <= ds && daysBetween(it.date, ds) <= 60 }
    if (fRec == null) {
        if (!(pos(p.age) > 0)) missing += "年龄"
        if (!(pos(p.height) > 0)) missing += "身高"
    }
    if (missing.isNotEmpty()) return DayEnergy(missing)
    val kg = wRec!!.weight!!
    val bmr: Double
    val method: String
    if (fRec != null) {
        bmr = 370 + 21.6 * kg * (1 - fRec.bodyFat!! / 100)
        method = tr("Katch-McArdle 公式，体脂 ${fmt(fRec.bodyFat)}%", "Katch-McArdle formula, ${fmt(fRec.bodyFat)}% body fat", "Formula di Katch-McArdle, ${fmt(fRec.bodyFat)}% di grasso corporeo")
    } else {
        val s = if (p.sex == "男") 5.0 else if (p.sex == "女") -161.0 else -78.0
        bmr = 10 * kg + 6.25 * p.height!! - 5 * p.age!! + s
        method = tr("Mifflin-St Jeor 公式", "Mifflin-St Jeor formula", "Formula di Mifflin-St Jeor") +
            if (p.sex.isNullOrEmpty()) tr("，未填性别取男女平均", ", halfway between men and women as your sex isn't given", ", a metà tra uomini e donne perché il sesso non è indicato") else ""
    }
    val ws = workouts.filter { it.date == ds }
    var exKcal = 0.0
    val exParts = mutableListOf<EnergyPart>()
    ws.forEach { w -> workoutEnergy(w, kg).let { exKcal += it.kcal; exParts += it.parts } }
    val st = bs.firstOrNull { it.date == ds && pos(it.steps) > 0 }
    val neat: Double
    val neatNote: String
    if (st != null) {
        var steps = st.steps!!
        // The day's count includes the steps taken during cardio, which already counts on its own:
        // they come off so daily activity and cardio stay apart and nothing is counted twice.
        ws.forEach { w -> w.cardio.forEach { c -> steps -= cardioSteps(c) } }
        neat = bmr * 0.2 + maxOf(0.0, steps - 3000) * kg * 0.0005
        neatNote = tr("按当天 ${fmtInt(st.steps)} 步", "From the day's ${fmtInt(st.steps)} steps", "Dai ${fmtInt(st.steps)} passi del giorno")
    } else {
        val a = if (EnergyTables.ACT.containsKey(p.activity)) p.activity!! else "久坐"
        neat = bmr * (EnergyTables.ACT.getValue(a) - 1)
        neatNote = tr("按「$a」", "As “${term(a).lowercase()}”", "Come “${term(a).lowercase()}”") + if (p.activity.isNullOrEmpty()) tr("（默认）", " (the default)", " (predefinito)") else ""
    }
    return DayEnergy(emptyList(), kg, bmr, neat, WorkoutEnergy(exKcal, exParts), bmr + neat + exKcal, method, neatNote)
}

/** The last 7 days, oldest first, ending today. */
fun CoreSource.energyWeek(): List<EnergyDay> = (0 until 7).map { i -> today.plusDays((i - 6).toLong()).let { EnergyDay(it, dayEnergy(it)) } }

/** kg per week, least squares over the points ([pts]: day and weight). */
fun CoreSource.weightSlope(pts: List<Pair<LocalDate, Double>>): Double {
    val x0 = pts[0].first
    val xs = pts.map { dayFraction(x0, it.first) }
    val ys = pts.map { it.second }
    val n = xs.size
    val mx = xs.sum() / n
    val my = ys.sum() / n
    var nu = 0.0
    var de = 0.0
    for (i in 0 until n) {
        nu += (xs[i] - mx) * (ys[i] - my)
        de += (xs[i] - mx) * (xs[i] - mx)
    }
    return if (de != 0.0) nu / de * 7 else 0.0
}

/** [off]: how far off, in kcal a day, the weigh-ins' own ups and downs may leave [tdee]. */
private class WorkedBack(val tdee: Double, val avgIn: Double, val n: Int, val slopeWk: Double, val off: Double)

/** What was burnt a day, worked back from the 3 weeks of meals and weigh-ins before [day]. */
private fun CoreSource.workedBack(day: LocalDate): WorkedBack? {
    val kc = mutableListOf<Double>()
    for (i in 1..21) {
        val s = dayIntake(day.minusDays(i.toLong()))
        if (s.kcal >= 800) kc += s.kcal
    }
    if (kc.size < 10) return null
    val pts = body.filter { pos(it.weight) > 0 && daysBetween(it.date, day) >= 1 && daysBetween(it.date, day) <= 21 }.map { it.date to it.weight!! }
    if (pts.size < 4 || dayFraction(pts.first().first, pts.last().first) < 10) return null
    val wk = weightSlope(pts)
    val avg = kc.sum() / kc.size
    // A reading is easily 0.6 kg off the trend.
    val xs = pts.map { dayFraction(pts[0].first, it.first) }
    val mx = xs.sum() / xs.size
    val off = 0.6 * 7700 / sqrt(xs.sumOf { (it - mx) * (it - mx) })
    return WorkedBack(avg - wk / 7 * 7700, avg, kc.size, wk, off)
}

/**
 * The figure the intake advice uses: worked back and formula (some 350 kcal off itself) in proportion
 * to how sure each is, and of that the mean of the last 7 days. One weigh-in used to move the advice
 * by 200 kcal overnight.
 */
fun CoreSource.adaptiveTDEE(): AdaptiveTdee? {
    val ad = workedBack(today) ?: return null
    val energy = (0 until 13).map { dayEnergy(today.minusDays(it.toLong())) }
    val v = mutableListOf<Double>()
    for (i in 0 until 7) {
        val wk = energy.subList(i, i + 7).filter { it.missing.isEmpty() }
        if (wk.isEmpty()) continue
        val f = wk.sumOf { it.total } / wk.size
        val b = (if (i == 0) ad else workedBack(today.minusDays(i.toLong())))?.takeIf { abs(it.tdee - f) / f <= 0.3 }
        // Too far from the formula to be right: returned as it is, and left out by whoever asked.
        if (i == 0 && b == null) break
        val g = if (b != null) 350.0 * 350 / (350.0 * 350 + b.off * b.off) else 0.0
        v += if (b != null) g * b.tdee + (1 - g) * f else f
    }
    return AdaptiveTdee(if (v.isNotEmpty()) v.sum() / v.size else ad.tdee, ad.avgIn, ad.n, ad.slopeWk)
}

/** What the intake advice starts from: the 7-day estimate, or the worked-back value when it is within 30 % of it. */
fun CoreSource.tdeeBase(): TdeeBase? {
    val wk = energyWeek().filter { it.e.missing.isEmpty() }
    if (wk.isEmpty()) return null
    val avg = wk.sumOf { it.e.total } / wk.size
    val last = wk.last().e
    val ad = adaptiveTDEE()
    val use = ad != null && abs(ad.tdee - avg) / avg <= 0.3
    return TdeeBase(if (use) ad!!.tdee else avg, avg, if (use) ad else null, last.bmr, last.kg)
}
