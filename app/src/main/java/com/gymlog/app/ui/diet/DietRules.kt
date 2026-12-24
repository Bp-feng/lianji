package com.gymlog.app.ui.diet

import com.gymlog.app.data.pluralIt
import com.gymlog.app.data.ai.FoodEstimate
import com.gymlog.app.data.core.CoreFood
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.r1
import com.gymlog.app.data.core.CoreFormat.r10
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.FoodPick
import com.gymlog.app.data.core.NormFood
import com.gymlog.app.data.core.dayEnergy
import com.gymlog.app.data.core.dayIntake
import com.gymlog.app.data.core.dayName
import com.gymlog.app.data.core.intakeTarget
import com.gymlog.app.data.core.sumItems
import com.gymlog.app.data.core.tdeeBase
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.plural
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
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

/**
 * One food in the preview. From the AI: [k0] is its own kcal, so an edit can scale the macros. From
 * the library: [pick], its grams (edited instead of the kcal), and [guessed] when no amount was given.
 */
data class DraftFood(
    val food: NormFood,
    val kcal: Double,
    val k0: Double,
    val id: Int = 0,
    val pick: FoodPick? = null,
    val guessed: Boolean = false,
) {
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
        newMealItem(date, d.food.meal ?: meal, d.food.name, d.food.unit, jsRound(d.kcal), d.p, d.c, d.f, if (d.pick != null) "lib" else "ai")
    }

/** A library food in the preview. */
fun libDraft(pick: FoodPick, guessed: Boolean, id: Int): DraftFood {
    val n = pick.nutrients
    return DraftFood(NormFood(pick.food.name, pick.unit, n.kcal, n.p, n.c, n.f, null), n.kcal, n.kcal, id, pick, guessed)
}

/** The preview with the AI's [answer] about its unknown words. Its other foods stay as they are, grams changed or not. */
fun Estimate.Preview.withAnswer(answer: FoodEstimate, nextId: () -> Int): Estimate.Preview {
    val found = answer.items.map { DraftFood(it.copy(meal = null), it.kcal, it.kcal, id = nextId()) }
    return copy(
        items = items + found, unknown = emptyList(), asking = false, note = answer.note,
        error = if (found.isEmpty()) tr("AI 没认出这几样。", "The AI couldn't make these out either.", "Nemmeno l'IA è riuscita a riconoscerli.") else null,
    )
}

/** A library food as a new entry: its grams as the serving ("150 g", "2 个（100 g）"), one of it. */
fun pickItem(pick: FoodPick, date: LocalDate, meal: String): MealItem {
    val n = pick.nutrients
    return newMealItem(date, meal, pick.food.name, pick.unit, n.kcal, n.p, n.c, n.f, "lib")
}

/** An item's line under its name: serving, protein for the servings, and whether the AI estimated it. */
fun itemSubline(item: MealItem): String {
    val q = item.qty.takeIf { it != 0.0 } ?: 1.0
    val unit = item.unit.orEmpty()
    return term(unit) + (if (unit.isNotEmpty()) " · " else "") + tr("蛋白质", "protein", "proteine") + " ${fmt((item.proteinG ?: 0.0) * q)} g" +
        if (item.src == "ai") tr(" · AI 估算", " · AI estimate", " · stima IA") else ""
}

fun itemKcal(item: MealItem): String = fmtInt(item.kcal * (item.qty.takeIf { it != 0.0 } ?: 1.0))

fun qtyLabel(item: MealItem): String = "×" + fmt(item.qty.takeIf { it != 0.0 } ?: 1.0)

/** A meal card's header line. */
fun mealHeadline(items: List<MealItem>): String {
    if (items.isEmpty()) return tr("还没记录", "Nothing yet", "Ancora niente")
    val s = sumItems(items.map { CoreFood(it.meal, it.name, it.unit, it.qty, it.kcal, it.proteinG, it.carbsG, it.fatG) })
    return fmtInt(s.kcal) + tr(" 千卡 · 蛋白质 ", " kcal · protein ", " kcal · proteine ") + "${jsRound(s.p).toLong()} g"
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
    /** The language it is worded in: what was kept from before a change isn't shown. */
    val lang: Lang = appLang,
)

fun dietSummary(src: CoreSource, ds: LocalDate): DietSummary {
    val t = src.today
    val s = src.dayIntake(ds)
    val e = src.dayEnergy(ds)
    val base = src.tdeeBase()
    val goal = src.profile.goal?.takeIf { it.isNotEmpty() }
    val title = if (ds == t) tr("今天吃了", "Eaten today", "Mangiato oggi") else tr("${dayName(ds)}吃了", "Eaten on ${dayName(ds)}", "Mangiato ${dayName(ds)}")

    val target: String
    var meter: Meter? = null
    val tg = base?.let { intakeTarget(it.avg, it.bmr, goal) }
    if (tg != null) {
        val status = when {
            s.kcal < tg.lo -> "${fmtInt(r10(tg.lo - s.kcal))}–${fmtInt(r10(tg.hi - s.kcal))}".let { tr("还可以吃约 $it 千卡", "about $it kcal to go", "mancano circa $it kcal") }
            s.kcal <= tg.hi -> tr("已经在建议范围内", "within that now", "ora sei nell'intervallo")
            else -> fmtInt(r10(s.kcal - tg.hi)).let { tr("超出建议上限约 $it 千卡", "about $it kcal over", "circa $it kcal in più") }
        }
        target = "${fmtInt(r10(tg.lo))}–${fmtInt(r10(tg.hi))}".let {
            tr("建议 $it 千卡${if (goal != null) "（$goal）" else ""}", "Aim for $it kcal" + if (goal != null) " (${term(goal).lowercase()})" else "", "Obiettivo $it kcal" + if (goal != null) " (${term(goal).lowercase()})" else "")
        } + " · $status"
        val sc = max(tg.hi * 1.2, s.kcal * 1.05)
        meter = Meter((tg.lo / sc).toFloat(), ((tg.hi - tg.lo) / sc).toFloat(), (s.kcal / sc).toFloat(), s.kcal > tg.hi)
    } else {
        target = tr(
            "在「设置 → 个人资料与目标」里填好年龄、身高，并记一次体重，这里会显示建议吃多少。",
            "Fill in your age and height in Settings → Profile and goals and log your weight once, and this says how much to eat.",
            "Inserisci età e altezza in Impostazioni → Profilo e obiettivi e registra il peso una volta, e qui vedrai quanto mangiare.",
        )
    }

    val energy = if (e.missing.isEmpty() && s.kcal > 0) {
        val df = e.total - s.kcal
        tr(
            "这天消耗估算约 ${fmtInt(r10(e.total))} 千卡，${if (df >= 0) "热量缺口" else "热量盈余"}约 ${fmtInt(r10(abs(df)))} 千卡" + (if (ds == t) "（今天还没过完）" else "") + "。",
            "About ${fmtInt(r10(e.total))} kcal burnt, ${fmtInt(r10(abs(df)))} ${if (df >= 0) "more" else "less"} than eaten" + (if (ds == t) " (the day isn't over yet)." else "."),
            "Circa ${fmtInt(r10(e.total))} kcal consumate, ${fmtInt(r10(abs(df)))} ${if (df >= 0) "in più" else "in meno"} di quelle mangiate" + (if (ds == t) " (la giornata non è ancora finita)." else "."),
        )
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
    fun share(v: Double) = if (s.kcal != 0.0) "${jsRound(v / tot * 100).toLong()}%".let { tr("占热量 $it", "$it of the calories", "$it delle calorie") } else ""

    val adaptive = base?.ad?.takeIf { ds == t }?.let { ad ->
        tr(
            "结合你最近 ${ad.n} 天的饮食和体重变化，实际消耗约 ${fmtInt(r10(ad.tdee))} 千卡/天（只按公式算是 ${fmtInt(r10(base.formula))}），上面的建议按前一个数算。",
            "Going by your last ${plural(ad.n, "day")} of food and your weight, you really burn about ${fmtInt(r10(ad.tdee))} kcal a day (by the formula alone, ${fmtInt(r10(base.formula))}); the range above uses the first figure.",
            "In base agli ultimi ${pluralIt(ad.n, "giorno", "giorni")} di alimentazione e al tuo peso, consumi davvero circa ${fmtInt(r10(ad.tdee))} kcal al giorno (con la sola formula, ${fmtInt(r10(base.formula))}); l'intervallo qui sopra usa il primo valore.",
        )
    }

    return DietSummary(
        title = title,
        kcal = fmtInt(s.kcal),
        target = target,
        meter = meter,
        energy = energy,
        protein = "${jsRound(s.p).toLong()} g",
        proteinTarget = if (pLo != null) "${pLo.toLong()}–${pHi!!.toLong()} g".let { tr("目标 $it（每公斤体重 1.6–2.2 g）", "Goal $it (1.6–2.2 g per kg of body weight)", "Obiettivo $it (1,6–2,2 g per kg di peso corporeo)") } else null,
        proteinMeter = proteinMeter,
        carbs = "${jsRound(s.c).toLong()} g",
        carbsShare = share(ck),
        fat = "${jsRound(s.f).toLong()} g",
        fatShare = share(fk),
        adaptive = adaptive,
    )
}
