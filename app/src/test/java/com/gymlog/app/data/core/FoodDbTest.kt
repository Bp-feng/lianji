package com.gymlog.app.data.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class FoodDbTest {
    private val db = FoodDb.parse(File("src/main/assets/food-db.json").readText())

    @Test
    fun `every food has its numbers per 100 g`() {
        assertTrue(db.foods.size > 500)
        db.foods.forEach { f ->
            assertTrue(f.id, f.name.isNotBlank() && f.en.isNotBlank())
            assertTrue(f.id, f.group in FoodDb.GROUP_ORDER)
            assertTrue(f.id, f.kcal in 0.0..900.0)
            assertTrue(f.id, f.p >= 0 && f.c >= 0 && f.f >= 0 && f.p + f.c + f.f <= 101)
            f.portions.forEach { p -> assertTrue(f.id, p.g > 0 && splitServing(p.label) != null) }
            // 4/4/9, but for alcohol and the fibre of dried mushrooms, seaweed and cocoa.
            if (f.group != "菌藻" && f.group != "饮品") {
                val k = 4 * f.p + 4 * f.c + 9 * f.f
                assertTrue("${f.name}: ${f.kcal} kcal, 4/4/9 gives $k", abs(f.kcal - k) <= maxOf(40.0, f.kcal * 0.25))
            }
        }
        assertEquals(db.foods.size, db.foods.map { it.id }.toSet().size)
        assertTrue(db.sources.map { it.id }.containsAll(listOf("tw", "usda")))
    }

    @Test
    fun `no word names two foods`() {
        val words = db.foods.flatMap { f -> (listOf(f.name) + f.aka).map { FoodDb.norm(it) }.distinct().map { it to f.id } }
        val twice = words.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }
        assertTrue("$twice", twice.isEmpty())
        assertEquals(db.foods.size, db.foods.map { FoodDb.norm(it.en) }.toSet().size)
    }

    @Test
    fun `foods are found by name, alias, Italian and English`() {
        assertEquals("牛后腿肉（瘦，生）", db.find("牛肉")?.name)
        assertEquals("牛后腿肉（瘦，生）", db.find("Fesa")?.name)
        assertEquals("全脂牛奶", db.find("latte")?.name)
        // Without （生）.
        assertEquals("鸡胸肉（生）", db.find("鸡胸肉")?.name)
        assertEquals("猪里脊（生）", db.find("猪里脊")?.name)
        // Full-width and spaces.
        assertEquals("瘦牛肉（熟）", db.find("牛肉(熟)")?.name)
        assertNull(db.find("红烧牛肉"))

        assertEquals("牛后腿肉（瘦，生）", db.search("牛肉").first().name)
        assertEquals("鸡胸肉（生）", db.search("鸡胸").first().name)
        assertEquals("牛后腿肉（瘦，生）", db.search("beef").first().name)
        assertEquals("鸡蛋", db.search("eggs").first().name)
        assertEquals("土豆（生）", db.search("potatoes").first().name)
        assertTrue(db.search("牛").size > 5)
        assertTrue(db.search("  ").isEmpty())
        assertEquals("主食", db.groups.first())
        assertTrue(db.inGroup("肉").all { it.group == "肉" })
    }

    @Test
    fun `common foods are all there`() {
        listOf(
            "牛肉", "奶酪", "面包", "酸奶", "鸡腿肉", "西兰花", "猪肉", "法棍", "土豆", "烟熏三文鱼", "豌豆", "米饭", "燕麦", "橄榄油",
            "南瓜", "鸡蛋", "鸡胸肉", "鸡肉", "金枪鱼", "蘑菇", "菠菜", "水煮蛋", "大虾", "三文鱼", "黑咖啡", "鱿鱼", "香菇", "虾",
            "蔬菜", "芝士片", "白面包", "玉米", "猪里脊肉", "猪肉肠", "牛肋条", "牛肋", "燕麦片（干）", "燕麦片", "煎蛋", "烤猪里脊",
            "海鲈鱼", "海带", "意大利饺子", "德国猪肉香肠", "大米", "坚果", "葡萄酒",
        ).forEach { assertNotNull(it, db.find(it)) }
    }

    @Test
    fun `grams in a serving`() {
        val beef = db.find("牛肉")!!
        assertEquals(183.0, beef.per(150.0).kcal, 0.01)
        assertEquals("150 g", gramUnit(150.0))
        assertEquals("7.5 g", gramUnit(7.5))
        assertEquals("1500 g", gramUnit(1500.0))
        assertEquals(1500.0, gramsIn(gramUnit(1500.0))!!, 0.0)
        assertEquals("2 个（100 g）", gramUnit(100.0, "2 个"))
        assertEquals("2 个（100 g）", FoodPick(db.find("鸡蛋")!!, 100.0, "2 个").unit)

        assertEquals(150.0, gramsIn("150 g")!!, 0.0)
        assertEquals(100.0, gramsIn("2 个（100 g）")!!, 0.0)
        assertEquals(40.0, gramsIn("40 g（干）")!!, 0.0)
        assertEquals(12.5, gramsIn("12,5g")!!, 0.0)
        assertEquals(200.0, gramsIn("200克")!!, 0.0)
        assertNull(gramsIn("1 碗"))
        assertNull(gramsIn("1 kg"))
        assertNull(gramsIn("250 ml"))
        assertNull(gramsIn(null))

        assertEquals("150 g（按生重估计）", withGrams("200 g（按生重估计）", 150.0))
        assertEquals("2 个（120 g）", withGrams("2 个（100 g）", 120.0))
        assertEquals("150 g", withGrams("1 碗", 150.0))

        assertEquals(0.5 to "根", splitServing("半根"))
        assertEquals(1.0 to "汤匙", splitServing("1 汤匙"))
        assertEquals("半根", servingText(0.5, "根"))
        assertEquals("2 个", servingText(2.0, "个"))
        assertEquals("1.5 根", servingText(1.5, "根"))
    }

    @Test
    fun `the add-food list`() {
        val rice = FrequentFood("米饭", "1 碗（约 150 g 熟）", 174.0, 3.9, 38.9, 0.5, 9)
        val egg = FrequentFood("水煮蛋", "1 个", 78.0, 6.3, 0.6, 5.3, 4)
        val plain = pickerRows(listOf(rice, egg), db, "", null)
        assertEquals(listOf(PickerRow.Mine(rice), PickerRow.Mine(egg)), plain)
        // Searching: 常吃 first, then the library.
        val rows = pickerRows(listOf(rice, egg), db, "米", null)
        assertEquals(PickerRow.Mine(rice), rows.first())
        assertTrue(rows.drop(1).all { it is PickerRow.Lib })
        assertTrue(rows.size > 2)
        val meat = pickerRows(listOf(rice), db, "", "肉")
        assertTrue(meat.isNotEmpty() && meat.all { it is PickerRow.Lib && it.food.group == "肉" })
    }
}
