package com.gymlog.app.data.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FoodParseTest {
    private val db = FoodDb.parse(File("src/main/assets/food-db.json").readText())

    private fun parse(text: String) = FoodParse.parse(text, db)

    /** Each food as "name grams serving". */
    private fun foods(text: String): List<String> = parse(text).foods.map { f ->
        listOfNotNull(f.pick.food.name, gramText(f.pick.grams), f.pick.serving).joinToString(" ")
    }

    @Test
    fun `amounts after the food`() {
        val m = parse("牛肉 150g 西兰花 200 法棍半根")
        assertEquals(listOf("牛后腿肉（瘦，生） 150", "西兰花 200", "法棍 125 半根"), foods("牛肉 150g 西兰花 200 法棍半根"))
        assertTrue(m.unknown.isEmpty())
        assertNull(m.meal)
        assertFalse(m.askAi)
        assertTrue(m.foods.none { it.guessed })
        assertEquals("法棍半根", m.foods[2].text)
        assertEquals(listOf("牛后腿肉（瘦，生） 150", "西兰花 200"), foods("牛肉150g西兰花200g"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150", "西兰花 200"), foods("牛肉 150 克，西兰花 200 克"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150", "西兰花 300 1 颗"), foods("牛肉 约 150g，西兰花"))
        // After a comma the amount belongs to the next food, unless there is none.
        assertEquals(listOf("米饭 150 1 碗", "鸡蛋 100 2 个"), foods("米饭，2 鸡蛋"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150"), foods("牛肉，150g"))
    }

    @Test
    fun `amounts before the food`() {
        assertEquals(listOf("牛后腿肉（瘦，生） 150"), foods("150g牛肉"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150"), foods("150g 牛肉"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150", "西兰花 200"), foods("150g 牛肉，200g 西兰花"))
        assertEquals(listOf("鸡蛋 100 2 个"), foods("两个鸡蛋"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150"), foods("一百五十克牛肉"))
        assertEquals(listOf("牛后腿肉（瘦，生） 150"), foods("一百五克牛肉"))
        assertEquals(listOf("牛后腿肉（瘦，生） 250"), foods("半斤牛肉"))
    }

    @Test
    fun `servings and counts`() {
        assertEquals(listOf("鸡蛋 100 2 个"), foods("鸡蛋 2"))
        assertEquals(listOf("鸡蛋 150 3 个"), foods("鸡蛋三个"))
        assertEquals(listOf("鸡蛋 50 1 颗"), foods("一颗鸡蛋"))
        assertEquals(listOf("橄榄油 13 1 勺"), foods("橄榄油一勺"))
        assertEquals(listOf("橄榄油 5 1 茶匙"), foods("橄榄油 1 茶匙"))
        assertEquals(listOf("米饭 150 1 碗"), foods("米饭"))
        assertEquals(listOf("米饭 300 2 碗"), foods("两碗米饭"))
        assertEquals(listOf("牛后腿肉（瘦，生） 1000"), foods("牛肉 1kg"))
        assertEquals(listOf("全脂牛奶 250 1 杯"), foods("牛奶一杯"))
        assertEquals(listOf("全脂牛奶 300"), foods("牛奶 300ml"))
        // No amount and no serving to go by: 100 g, to be checked.
        val beef = parse("牛肉").foods.single()
        assertEquals(100.0, beef.pick.grams, 0.0)
        assertTrue(beef.guessed)
    }

    @Test
    fun `cooked or raw`() {
        assertEquals(listOf("瘦牛肉（熟） 150"), foods("牛肉 150g 熟重"))
        assertEquals(listOf("瘦牛肉（熟） 150"), foods("熟牛肉 150g"))
        assertEquals(listOf("瘦牛肉（熟） 150"), foods("150g熟牛肉"))
        assertEquals(listOf("鸡胸肉（熟） 200"), foods("鸡胸肉 200g 熟的"))
        assertEquals(listOf("鸡胸肉（生） 200"), foods("鸡胸肉 200g 生重"))
    }

    @Test
    fun `what the library doesn't know goes to the AI`() {
        val m = parse("红烧牛肉")
        assertTrue(m.foods.isEmpty())
        assertEquals(listOf("红烧牛肉"), m.unknown)
        val mixed = parse("牛肉 150g，红烧茄子一盘，米饭")
        assertEquals(listOf("牛后腿肉（瘦，生） 150", "米饭 150 1 碗"), foods("牛肉 150g，红烧茄子一盘，米饭"))
        assertEquals(listOf("红烧茄子一盘"), mixed.unknown)
        // Side by side, unknown words are one dish; a comma makes two.
        assertEquals(listOf("zuppa di pesce"), parse("2 bananas, zuppa di pesce").unknown)
        assertEquals(listOf("螺蛳粉 一碗", "板栗饼"), parse("螺蛳粉 一碗，板栗饼，牛肉 100g").unknown)
        assertFalse(mixed.askAi)
    }

    @Test
    fun `the meal and the day`() {
        val lunch = parse("午饭：鸡蛋 2，香蕉")
        assertEquals("午餐", lunch.meal)
        assertEquals(listOf("鸡蛋 100 2 个", "香蕉 120 1 根"), foods("午饭：鸡蛋 2，香蕉"))
        assertFalse(lunch.askAi)
        assertEquals("早餐", parse("早上吃了燕麦 40g 和牛奶").meal)
        assertEquals(listOf("燕麦片 40", "全脂牛奶 250 1 杯"), foods("早上吃了燕麦 40g 和牛奶"))
        assertTrue(parse("昨天吃了牛肉 150g").askAi)
        assertTrue(parse("早餐鸡蛋，午饭米饭").askAi)
    }

    @Test
    fun `Italian and English`() {
        assertEquals(listOf("牛后腿肉（瘦，生） 200", "香蕉 120 1 根"), foods("fesa 200g e banana"))
        assertEquals(listOf("鸡蛋 100 2 个"), foods("uova 2"))
        assertEquals(listOf("全脂牛奶 250"), foods("Latte 250 ml"))
        assertEquals("午餐", parse("pranzo: fesa 200 g").meal)
        // "oats" is a word of its own, not inside another.
        assertTrue(parse("goats").foods.isEmpty())
        // English words lead to the same foods as the Chinese ones; plurals too.
        assertEquals(
            listOf("鸡蛋 100 2 个", "米饭 150 1 碗", "牛后腿肉（瘦，生） 150", "全脂牛奶 250 1 杯", "香蕉 240 2 根"),
            foods("eggs 2, rice, beef 150 g, milk, 2 bananas"),
        )
        assertEquals(listOf("土豆（生） 200 1 个"), foods("potatoes 1"))
        assertEquals("晚餐", parse("dinner: chicken 200g").meal)
        assertEquals(listOf("鸡腿肉（去皮去骨，生） 200"), foods("dinner: chicken 200g"))
    }
}
