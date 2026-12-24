package com.gymlog.app.ui.diet

import com.gymlog.app.data.ai.FoodEstimate
import com.gymlog.app.data.core.CoreBody
import com.gymlog.app.data.core.CoreFood
import com.gymlog.app.data.core.CoreMealDay
import com.gymlog.app.data.core.CoreProfile
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.DbFood
import com.gymlog.app.data.core.FoodPick
import com.gymlog.app.data.core.NormFood
import com.gymlog.app.data.lianji.MealItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The 饮食 page's rules and words, as the web page has them. */
class DietRulesTest {
    private val today = LocalDate.parse("2026-11-28")

    @Test
    fun `the default meal follows the clock`() {
        assertEquals(listOf("早餐", "午餐", "午餐", "加餐", "晚餐", "加餐"), listOf(7, 10, 13, 15, 20, 22).map(::defaultMeal))
        assertEquals("加餐", mealCard("夜宵"))
        assertEquals("午餐", mealCard("午餐"))
    }

    @Test
    fun `servings go in halves, never below half`() {
        assertEquals(1.5, steppedQty(1.0, true)!!, 0.0)
        assertEquals(0.5, steppedQty(1.0, false)!!, 0.0)
        assertNull(steppedQty(0.5, false))
        assertEquals(1.0, steppedQty(1.3, false)!!, 0.0) // to the nearest half
        assertEquals(1.5, steppedQty(0.0, true)!!, 0.0) // no servings recorded counts as one
    }

    @Test
    fun `new and edited items are rounded as the web stores them`() {
        val n = newMealItem(today, "午餐", "  牛肉面  ", " 1 碗 ", 550.6, 25.04, null, 14.25, "manual")
        assertEquals("牛肉面", n.name)
        assertEquals("1 碗", n.unit)
        assertEquals(551.0, n.kcal, 0.0)
        assertEquals(25.0, n.proteinG!!, 0.0)
        assertEquals(0.0, n.carbsG!!, 0.0)
        assertEquals(14.3, n.fatG!!, 1e-9)
        assertEquals(1.0, n.qty, 0.0)
        val e = editedMealItem(n.copy(id = 5, qty = 2.0), "牛肉面（大）", "", 700.0, 30.0, 90.0, 18.0)
        assertEquals(5L, e.id)
        assertEquals(2.0, e.qty, 0.0) // servings stay
        assertEquals("午餐", e.meal)
        assertEquals(700.0, e.kcal, 0.0)
        assertEquals("x".repeat(40), newMealItem(today, "午餐", "x".repeat(50), null, 1.0, null, null, null, "lib").name)
        assertNull(formKcal(" ", "100"))
        assertNull(formKcal("面", "-1"))
        assertEquals(12.5, formKcal("面", "12,5")!!, 0.0)
    }

    @Test
    fun `an edited estimate scales its macros with the kcal`() {
        val f = NormFood("米饭", "1 碗", 200.0, 4.0, 44.0, 0.4, null)
        val g = NormFood("鸡腿", "1 个", 300.0, 25.0, 0.0, 20.0, "晚餐")
        val r = draftItems(listOf(DraftFood(f, 300.0, 200.0), DraftFood(g, 0.0, 300.0)), today, "午餐").single() // no kcal: dropped
        assertEquals("午餐", r.meal)
        assertEquals(300.0, r.kcal, 0.0)
        assertEquals(6.0, r.proteinG!!, 1e-9)
        assertEquals(66.0, r.carbsG!!, 1e-9)
        assertEquals(0.6, r.fatG!!, 1e-9)
        assertEquals("ai", r.src)
        assertEquals("晚餐", draftItems(listOf(DraftFood(g, 300.0, 300.0)), today, "午餐").single().meal)
    }

    @Test
    fun `the AI's foods join the preview as the user has it by then`() {
        val egg = FoodPick(DbFood("x1", "鸡蛋", "Egg", group = "蛋", kcal = 135.0, p = 13.0, c = 1.0, f = 9.0), 100.0)
        val rice = FoodPick(DbFood("x2", "米饭", "Rice", group = "主食", kcal = 130.0, p = 2.5, c = 28.0, f = 0.3), 200.0)
        val asked = Estimate.Preview(listOf(libDraft(egg, false, 0), libDraft(rice, true, 1)), "", listOf("外星果冻"), "鸡蛋 100g，米饭，外星果冻", asking = true)
        // While the AI was asked: 300 g of egg, and no rice after all.
        val now = asked.copy(items = listOf(libDraft(egg.copy(grams = 300.0), false, 0)))

        val then = now.withAnswer(FoodEstimate(listOf(NormFood("外星果冻", "1 份", 120.0, 1.0, 28.0, 0.0, "加餐")), null, null, "按一小份估")) { 2 }
        assertEquals(listOf(0, 2), then.items.map { it.id })
        assertEquals(
            listOf("午餐 鸡蛋 300 g 405.0 lib", "午餐 外星果冻 1 份 120.0 ai"),
            draftItems(then.items, today, "午餐").map { "${it.meal} ${it.name} ${it.unit} ${it.kcal} ${it.src}" },
        )
        assertEquals(Estimate.Preview(then.items, "按一小份估", text = asked.text), then)

        val nothing = now.withAnswer(FoodEstimate(emptyList(), null, null, "")) { 2 }
        assertEquals(now.items to "AI 没认出这几样。", nothing.items to nothing.error)
    }

    @Test
    fun `item lines read as on the web`() {
        val it = MealItem(date = today, meal = "午餐", name = "卤蛋", unit = "1 个", qty = 1.5, kcal = 80.0, proteinG = 7.0, src = "ai")
        assertEquals("1 个 · 蛋白质 10.5 g · AI 估算", itemSubline(it))
        assertEquals("120", itemKcal(it))
        assertEquals("×1.5", qtyLabel(it))
        assertEquals("蛋白质 7 g", itemSubline(it.copy(unit = "", qty = 1.0, src = "lib")))
        assertEquals("还没记录", mealHeadline(emptyList()))
        assertEquals("1,200 千卡 · 蛋白质 70 g", mealHeadline(listOf(it.copy(qty = 10.0, kcal = 120.0))))
    }

    private fun source(meals: List<CoreFood>, body: List<CoreBody> = listOf(CoreBody(today.minusDays(10), weight = 80.0))) = CoreSource(
        workouts = emptyList(),
        body = body,
        meals = listOf(CoreMealDay(today, meals)),
        profile = CoreProfile(sex = "男", age = 30.0, height = 180.0, goal = "减脂", activity = "久坐"),
        today = today,
        zone = ZoneId.of("Europe/Rome"),
    )

    @Test
    fun `the summary says what the web says`() {
        // BMR 10·80 + 6.25·180 − 5·30 + 5 = 1780; 久坐 adds 20 %: 2136 a day. 减脂 would be 1709–1858,
        // below the BMR, so 1780–1880.
        val s = dietSummary(source(listOf(CoreFood("午餐", "饭", kcal = 500.0, p = 30.0, c = 50.0, f = 20.0))), today)
        assertEquals("今天吃了", s.title)
        assertEquals("500", s.kcal)
        assertEquals("建议 1,780–1,880 千卡（减脂） · 还可以吃约 1,280–1,380 千卡", s.target)
        assertEquals("这天消耗估算约 2,140 千卡，热量缺口约 1,640 千卡（今天还没过完）。", s.energy)
        assertEquals("30 g", s.protein)
        assertEquals("目标 128–176 g（每公斤体重 1.6–2.2 g）", s.proteinTarget)
        assertEquals("占热量 40%", s.carbsShare) // 200 of 500 kcal
        assertEquals("占热量 36%", s.fatShare)
        assertNull(s.adaptive)
        val m = s.meter!!
        assertEquals(1780 / 2256.0, m.bandStart.toDouble(), 1e-6) // the bar is 1.2 × the top of the range
        assertEquals(false, m.over)

        val yesterday = dietSummary(source(emptyList()), today.minusDays(1))
        assertEquals("11/27 周五吃了", yesterday.title)
        assertNull(yesterday.energy) // nothing logged
        assertEquals("", yesterday.carbsShare)
        assertEquals("已经在建议范围内", dietSummary(source(listOf(CoreFood("午餐", "饭", kcal = 1800.0))), today).target.substringAfter(" · "))
        assertEquals("超出建议上限约 120 千卡", dietSummary(source(listOf(CoreFood("午餐", "饭", kcal = 2000.0))), today).target.substringAfter(" · "))
    }

    @Test
    fun `without a weight there is no suggestion`() {
        val s = dietSummary(source(emptyList(), body = emptyList()), today)
        assertNull(s.meter)
        assertNull(s.proteinTarget)
        assertEquals("在「设置 → 个人资料与目标」里填好年龄、身高，并记一次体重，这里会显示建议吃多少。", s.target)
    }
}
