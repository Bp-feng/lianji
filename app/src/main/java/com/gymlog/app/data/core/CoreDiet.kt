package com.gymlog.app.data.core

import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.num
import com.gymlog.app.data.core.CoreFormat.r1
import com.gymlog.app.data.core.CoreFormat.r10
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.term
import java.time.LocalDate
import kotlin.math.abs

// Food: day totals, the intake advice, the 常吃 list, and cleaning up what the AI estimates.

data class Intake(val kcal: Double, val p: Double, val c: Double, val f: Double)

/** Eat [lo]–[hi] kcal a day; [clamped]: the low end was raised to the BMR; [wk]: kg lost per week at the middle (negative: gained). */
data class IntakeTarget(val lo: Double, val hi: Double, val clamped: Boolean, val wk: Double)

/** One entry of the 常吃 list: the first time it was logged, and how often. */
data class FrequentFood(val name: String, val unit: String, val kcal: Double, val p: Double, val c: Double, val f: Double, val n: Int)

/** A food the AI estimated, cleaned up: per serving, and its meal when the AI said one. */
data class NormFood(val name: String, val unit: String, val kcal: Double, val p: Double, val c: Double, val f: Double, val meal: String?)

private fun pos(v: Double?) = v?.takeIf { it.isFinite() } ?: 0.0

fun sumItems(items: List<CoreFood>): Intake {
    var kcal = 0.0
    var p = 0.0
    var c = 0.0
    var f = 0.0
    for (it in items) {
        val q = it.qty?.takeIf { q -> q != 0.0 && q.isFinite() } ?: 1.0
        kcal += pos(it.kcal) * q
        p += pos(it.p) * q
        c += pos(it.c) * q
        f += pos(it.f) * q
    }
    return Intake(kcal, p, c, f)
}

fun CoreSource.dayItems(ds: LocalDate): List<CoreFood> = meals.firstOrNull { it.date == ds }?.items ?: emptyList()

fun CoreSource.dayIntake(ds: LocalDate): Intake = sumItems(dayItems(ds))

private val GOAL_FACTORS = mapOf("减脂" to (0.8 to 0.87), "增肌" to (1.05 to 1.1), "提升力量" to (1.0 to 1.05), "塑形" to (0.88 to 0.95))

fun intakeTarget(avg: Double, bmr: Double, goal: String?): IntakeTarget {
    val f = GOAL_FACTORS[goal] ?: (0.95 to 1.03)
    var lo = avg * f.first
    var hi = avg * f.second
    var clamped = false
    if (lo < bmr) {
        lo = bmr
        clamped = true
    }
    if (hi < lo + 100) hi = lo + 100
    return IntakeTarget(lo, hi, clamped, (avg - (lo + hi) / 2) * 7 / 7700)
}

/** The advice sentence under 每日消耗, with the page's <b> marks. */
fun intakeAdvice(avg: Double, bmr: Double, kg: Double, goal: String?): String {
    val t = intakeTarget(avg, bmr, goal)
    if (appLang == Lang.IT) {
        return (if (!goal.isNullOrEmpty()) "Per il tuo obiettivo (${term(goal).lowercase()}), " else "Nessun obiettivo di allenamento impostato; per mantenere il peso, ") +
            "mangia <b>${fmtInt(r10(t.lo))}–${fmtInt(r10(t.hi))} kcal</b> al giorno, con <b>${jsRound(kg * 1.6).toLong()}–${jsRound(kg * 2.2).toLong()} g</b> di proteine. " +
            (if (abs(t.wk) >= 0.05) "Così dovresti ${if (t.wk > 0) "perdere" else "prendere"} circa ${fmt(abs(t.wk), 1)} kg a settimana. " else "Così il tuo peso dovrebbe restare più o meno uguale. ") +
            (if (t.clamped) "Mangiare a lungo meno del metabolismo basale rende difficile mantenere il muscolo, quindi il limite inferiore si ferma lì. " else "") +
            "Tra due o tre settimane, confrontalo con l'andamento del peso e aggiusta."
    }
    if (appLang == Lang.EN) {
        return (if (!goal.isNullOrEmpty()) "For your goal (${term(goal).lowercase()}), " else "No training goal set; to keep your weight, ") +
            "eat <b>${fmtInt(r10(t.lo))}–${fmtInt(r10(t.hi))} kcal</b> a day, with <b>${jsRound(kg * 1.6).toLong()}–${jsRound(kg * 2.2).toLong()} g</b> of protein. " +
            (if (abs(t.wk) >= 0.05) "That way you should ${if (t.wk > 0) "lose" else "gain"} about ${fmt(abs(t.wk), 1)} kg a week. " else "That way your weight should stay about the same. ") +
            (if (t.clamped) "Eating less than your basal metabolism for long makes it hard to keep muscle, so the lower end stops there. " else "") +
            "In two or three weeks, check it against your weight trend and adjust."
    }
    return (if (!goal.isNullOrEmpty()) "按「$goal」目标" else "还没设置训练目标，按维持体重算") +
        "，建议每天吃 <b>${fmtInt(r10(t.lo))}–${fmtInt(r10(t.hi))} 千卡</b>，蛋白质 <b>${jsRound(kg * 1.6).toLong()}–${jsRound(kg * 2.2).toLong()} 克</b>。" +
        (if (abs(t.wk) >= 0.05) "这样吃体重大约每周${if (t.wk > 0) "下降" else "上升"} ${fmt(abs(t.wk), 1)} kg。" else "这样吃体重应该基本不变。") +
        (if (t.clamped) "长期吃得比基础代谢还少不利于保留肌肉，所以下限按基础代谢算。" else "") +
        "两三周后对照体重趋势再微调。"
}

/** The 30 foods logged most often, by name and serving; ties keep the order they were first logged. */
fun CoreSource.frequentFoods(): List<FrequentFood> {
    val m = LinkedHashMap<String, FrequentFood>()
    for (d in meals) for (it in d.items) {
        val name = it.name?.takeIf { n -> n.isNotEmpty() } ?: continue
        val k = name + "|" + (it.unit ?: "")
        val e = m[k]
        m[k] = e?.copy(n = e.n + 1) ?: FrequentFood(name, it.unit ?: "", pos(it.kcal), pos(it.p), pos(it.c), pos(it.f), 1)
    }
    return m.values.sortedByDescending { it.n }.take(30)
}

private val MEAL_ALIAS = mapOf("早饭" to "早餐", "午饭" to "午餐", "中饭" to "午餐", "晚饭" to "晚餐", "夜宵" to "加餐", "宵夜" to "加餐", "下午茶" to "加餐")
private val MEAL_IN_NAME = Regex(
    "^\\s*(早餐|早饭|午餐|午饭|中饭|晚餐|晚饭|加餐|夜宵|宵夜|下午茶)\\s*[：:]\\s*|\\s*[（(](早餐|早饭|午餐|午饭|中饭|晚餐|晚饭|加餐|夜宵|宵夜|下午茶)[）)]\\s*$",
)

/** One of the four meals, from what the AI or the user wrote (早饭 -> 早餐, 夜宵 -> 加餐), or null. */
fun normMeal(m: String?): String? {
    val s = (m ?: "").trim()
    return (MEAL_ALIAS[s] ?: s).takeIf { it in MEALS }
}

/** "早餐：燕麦粥" or "牛肉面（午餐）": the meal taken out of the name. */
fun splitMealName(raw: String?): Pair<String, String?> {
    val name = (raw ?: "").trim()
    val m = MEAL_IN_NAME.find(name) ?: return name to null
    val rest = MEAL_IN_NAME.replaceFirst(name, "").trim().ifEmpty { name }
    return rest to normMeal(m.groupValues[1].ifEmpty { m.groupValues[2] })
}

/** A food item as the AI returned it (JSON values: numbers, strings or nothing). */
fun normFood(name: Any?, unit: Any?, kcal: Any?, p: Any?, c: Any?, f: Any?, meal: Any?): NormFood {
    val sp = splitMealName(name?.let(::jsString))
    return NormFood(
        name = sp.first.take(40),
        unit = (unit?.let(::jsString) ?: "").trim().take(40),
        kcal = maxOf(0.0, jsRound(num(kcal) ?: 0.0)),
        p = r1(num(p)),
        c = r1(num(c)),
        f = r1(num(f)),
        meal = normMeal(meal?.let(::jsString)) ?: sp.second,
    )
}

/** String(v) for the JSON values the AI sends; empty for nothing, as `x||''` would give. */
internal fun jsString(v: Any): String = when (v) {
    is String -> v
    is Double -> if (v == 0.0) "" else fmtJsNumber(v)
    is Number -> if (v.toDouble() == 0.0) "" else fmtJsNumber(v.toDouble())
    is Boolean -> if (v) "true" else ""
    else -> v.toString()
}

private fun fmtJsNumber(d: Double): String = if (d == Math.rint(d) && abs(d) < 1e21) d.toLong().toString() else d.toString()
