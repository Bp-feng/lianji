package com.gymlog.app.ui.diet

import com.gymlog.app.data.core.CoreFood
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.r1
import com.gymlog.app.data.core.CoreFormat.r10
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.NormFood
import com.gymlog.app.data.core.dayEnergy
import com.gymlog.app.data.core.dayIntake
import com.gymlog.app.data.core.intakeTarget
import com.gymlog.app.data.core.sumItems
import com.gymlog.app.data.core.tdeeBase
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

// The 饮食 page's rules, as the web page has them (fitness-tracker.html: newItem, saveFoodForm,
// the qty buttons, addDraft, renderDietSummary, renderMeals, fitemHTML). Kept free of Android so
// DietRulesTest can check them.

/** The meal a new entry goes to by default, from the hour: as on the web. */
fun defaultMeal(hour: Int): String = when {
    hour < 10 -> "早餐"
    hour < 14 -> "午餐"
    hour < 17 -> "加餐"
    hour < 21 -> "晚餐"
    else -> "加餐"
}

/** Which of the four cards an item shows under: anything that isn't one of them is 加餐. */
fun mealCard(meal: String): String = if (meal in MEALS) meal else "加餐"

/** One serving of a new item, rounded as the web stores it. [src]: lib, manual or ai. */
fun newMealItem(
    date: LocalDate, meal: String, name: String, unit: String?, kcal: Double,
    p: Double?, c: Double?, f: Double?, src: String,
) = MealItem(
    date = date,
    meal = meal,
    name = name.trim().take(40),
    unit = unit?.trim()?.take(40) ?: "",
    qty = 1.0,
    kcal = jsRound(kcal),
    proteinG = r1(p),
    carbsG = r1(c),
    fatG = r1(f),
    src = src,
)

/** [old] with the edit form's values for one serving; its meal, servings and source stay. */
fun editedMealItem(old: MealItem, name: String, unit: String?, kcal: Double, p: Double?, c: Double?, f: Double?) = old.copy(
    name = name.trim().take(40),
    unit = unit?.trim()?.take(40) ?: "",
    kcal = jsRound(kcal),
    proteinG = r1(p),
    carbsG = r1(c),
    fatG = r1(f),
)

/** Servings after a − or + (half a serving, at least half), or null if that changes nothing. */
fun steppedQty(qty: Double, up: Boolean): Double? {
    val q0 = qty.takeIf { it != 0.0 && it.isFinite() } ?: 1.0
    val q = max(0.5, jsRound((q0 + if (up) 0.5 else -0.5) * 2) / 2)
    return q.takeIf { it != q0 }
}

/** What the form must have before it saves: a name and a kcal of zero or more. */
fun formKcal(name: String, kcal: String): Double? =
    if (name.isBlank()) null else com.gymlog.app.data.core.CoreFormat.num(kcal.trim())?.takeIf { it >= 0 }

/** One AI-estimated food in the preview; [k0] is the AI's own kcal, so an edit can scale the macros. */
data class DraftFood(val food: NormFood, val kcal: Double, val k0: Double, val id: Int = 0) {
    private val factor get() = if (k0 > 0) jsRound(kcal) / k0 else 1.0
    val p get() = food.p * factor
    val c get() = food.c * factor
    val f get() = food.f * factor
}

/**
 * The preview's items as new rows: the kcal as typed, the macros scaled with it, each in its own
 * meal or else [meal]. Items with no kcal left are dropped.
 */
fun draftItems(draft: List<DraftFood>, date: LocalDate, meal: String): List<MealItem> =
    draft.filter { it.kcal > 0 }.map { d ->
        newMealItem(date, d.food.meal ?: meal, d.food.name, d.food.unit, jsRound(d.kcal), d.p, d.c, d.f, "ai")
    }

/** An item's line under its name: serving, protein for the servings, and whether the AI estimated it. */
fun itemSubline(item: MealItem): String {
    val q = item.qty.takeIf { it != 0.0 } ?: 1.0
    val unit = item.unit.orEmpty()
    return unit + (if (unit.isNotEmpty()) " · " else "") + "蛋白质 ${fmt((item.proteinG ?: 0.0) * q)} g" +
        if (item.src == "ai") " · AI 估算" else ""
}

fun itemKcal(item: MealItem): String = fmtInt(item.kcal * (item.qty.takeIf { it != 0.0 } ?: 1.0))

fun qtyLabel(item: MealItem): String = "×" + fmt(item.qty.takeIf { it != 0.0 } ?: 1.0)

/** A meal card's header line. */
fun mealHeadline(items: List<MealItem>): String {
    if (items.isEmpty()) return "还没记录"
    val s = sumItems(items.map { CoreFood(it.meal, it.name, it.unit, it.qty, it.kcal, it.proteinG, it.carbsG, it.fatG) })
    return "${fmtInt(s.kcal)} 千卡 · 蛋白质 ${jsRound(s.p).toLong()} g"
}

/** A bar: [band] is where the target range sits and [fill] how far the day got, both as 0–1 of the bar. */
data class Meter(val bandStart: Float, val bandWidth: Float, val fill: Float, val over: Boolean)

/** Everything the summary card shows for one day, worded as on the web. */
data class DietSummary(
    val title: String,
    val kcal: String,
    /** "建议 … · 还可以吃约 …", or how to get a suggestion. */
    val target: String,
    val meter: Meter?,
    /** The day's estimated energy and the gap, once something is logged. */
    val energy: String?,
    val protein: String,
    val proteinTarget: String?,
    val proteinMeter: Meter?,
    val carbs: String,
    val carbsShare: String,
    val fat: String,
    val fatShare: String,
    /** Today only: when the advice comes from the logged food and weight. */
    val adaptive: String?,
)

private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

fun dietSummary(src: CoreSource, ds: LocalDate): DietSummary {
    val t = src.today
    val s = src.dayIntake(ds)
    val e = src.dayEnergy(ds)
    val base = src.tdeeBase()
    val goal = src.profile.goal?.takeIf { it.isNotEmpty() }
    val title = if (ds == t) "今天吃了" else "${ds.monthValue}/${ds.dayOfMonth} ${WEEKDAYS[ds.dayOfWeek.value - 1]}吃了"

    val target: String
    var meter: Meter? = null
    val tg = base?.let { intakeTarget(it.avg, it.bmr, goal) }
    if (tg != null) {
        val status = when {
            s.kcal < tg.lo -> "还可以吃约 ${fmtInt(r10(tg.lo - s.kcal))}–${fmtInt(r10(tg.hi - s.kcal))} 千卡"
            s.kcal <= tg.hi -> "已经在建议范围内"
            else -> "超出建议上限约 ${fmtInt(r10(s.kcal - tg.hi))} 千卡"
        }
        target = "建议 ${fmtInt(r10(tg.lo))}–${fmtInt(r10(tg.hi))} 千卡${if (goal != null) "（$goal）" else ""} · $status"
        val sc = max(tg.hi * 1.2, s.kcal * 1.05)
        meter = Meter((tg.lo / sc).toFloat(), ((tg.hi - tg.lo) / sc).toFloat(), (s.kcal / sc).toFloat(), s.kcal > tg.hi)
    } else {
        target = "在「设置 → 个人资料与目标」里填好年龄、身高，并记一次体重，这里会显示建议吃多少。"
    }

    val energy = if (e.missing.isEmpty() && s.kcal > 0) {
        val df = e.total - s.kcal
        "这天消耗估算约 ${fmtInt(r10(e.total))} 千卡，${if (df >= 0) "热量缺口" else "热量盈余"}约 ${fmtInt(r10(abs(df)))} 千卡" +
            (if (ds == t) "（今天还没过完）" else "") + "。"
    } else null

    val kg = base?.kg
    val pLo = kg?.let { jsRound(it * 1.6) }
    val pHi = kg?.let { jsRound(it * 2.2) }
    val proteinMeter = if (pLo != null && pHi != null) {
        val ps = max(pHi * 1.2, s.p).takeIf { it != 0.0 } ?: 1.0
        Meter((pLo / ps).toFloat(), ((pHi - pLo) / ps).toFloat(), (s.p / ps).toFloat(), false)
    } else null
    val ck = s.c * 4
    val fk = s.f * 9
    val tot = (s.p * 4 + ck + fk).takeIf { it != 0.0 } ?: 1.0
    fun share(v: Double) = if (s.kcal != 0.0) "占热量 ${jsRound(v / tot * 100).toLong()}%" else ""

    val adaptive = base?.ad?.takeIf { ds == t }?.let { ad ->
        "结合你最近 ${ad.n} 天的饮食和体重变化，实际消耗约 ${fmtInt(r10(ad.tdee))} 千卡/天（只按公式算是 ${fmtInt(r10(base.formula))}），上面的建议按前一个数算。"
    }

    return DietSummary(
        title = title,
        kcal = fmtInt(s.kcal),
        target = target,
        meter = meter,
        energy = energy,
        protein = "${jsRound(s.p).toLong()} g",
        proteinTarget = if (pLo != null) "目标 ${pLo.toLong()}–${pHi!!.toLong()} g（每公斤体重 1.6–2.2 g）" else null,
        proteinMeter = proteinMeter,
        carbs = "${jsRound(s.c).toLong()} g",
        carbsShare = share(ck),
        fat = "${jsRound(s.f).toLong()} g",
        fatShare = share(fk),
        adaptive = adaptive,
    )
}
