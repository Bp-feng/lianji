package com.gymlog.app.data.food

import com.gymlog.app.data.backup.BackupCodec
import com.gymlog.app.data.backup.sampleBackupData
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.core.FoodParse
import com.gymlog.app.data.core.Portion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

/** The user's own foods: stored per 100 g, found like the library's, and kept in the backup file. */
class MyFoodTest {
    private val library = FoodDb.parse(File("src/main/assets/food-db.json").readText())

    // Made-up foods, not anyone's records.
    private val yogurt = MyFood(
        id = 1, name = "某牌希腊酸奶", foodGroup = "奶", aka = "yogurt greco, 希腊酸奶杯",
        kcal = 97.0, p = 9.0, c = 4.0, f = 5.0, sugar = 4.0,
        portions = MyFood.portionsText(listOf(Portion("1 杯", 150.0))), createdAt = 1, updatedAt = 1,
    )
    private val egg = MyFood(id = 2, name = "鸡蛋", kcal = 150.0, p = 13.0, c = 1.0, f = 10.0, createdAt = 1, updatedAt = 1)
    private val db = library.withMine(listOf(yogurt, egg))

    @Test
    fun `stored per 100 g, with its servings and other names`() {
        val f = yogurt.toDbFood()
        assertEquals("my:1", f.id)
        assertTrue(f.isMine)
        assertEquals(1L, MyFood.rowId(f))
        assertNull(MyFood.rowId(library.foods.first()))
        assertEquals(listOf(Portion("1 杯", 150.0)), f.portions)
        assertEquals(listOf("yogurt greco", "希腊酸奶杯"), f.aka)
        assertEquals(listOf("a", "b", "c", "d"), MyFood.splitAka("a，b、c；d,"))
        // 250 kcal for a 80 g bar is 312.5 per 100 g.
        assertEquals(312.5, MyFood.per100(250.0, 80.0), 1e-9)
        assertEquals(emptyList<Portion>(), MyFood.parsePortions("not json"))
    }

    @Test
    fun `search, the 我的 chip and the one-line parser find them`() {
        assertEquals("my:1", db.search("某牌").first().id)
        // The library's 希腊酸奶 is also called yogurt greco: the user's food has the word first.
        assertEquals("my:1", db.find("yogurt greco")?.id)
        assertEquals(listOf("my:1", "my:2"), db.inGroup(FoodDb.MINE_GROUP).map { it.id })
        assertTrue(db.inGroup("奶").any { it.id == "my:1" })
        // A food without a group is no chip of its own.
        assertFalse("" in db.groups)
        assertEquals(library.groups, db.groups)

        val parsed = FoodParse.parse("某牌希腊酸奶 200g，yogurt greco 150g", db)
        assertEquals(listOf("my:1" to 200.0, "my:1" to 150.0), parsed.foods.map { it.pick.food.id to it.pick.grams })
        assertEquals(194.0, parsed.foods[0].pick.nutrients.kcal, 1e-9)
    }

    @Test
    fun `a name the library has too finds the user's food first`() {
        assertTrue(library.find("鸡蛋")?.isMine == false)
        assertEquals("my:2", db.find("鸡蛋")?.id)
        assertEquals("my:2", db.search("鸡蛋").first().id)
        assertEquals("my:2", FoodParse.parse("鸡蛋 100g", db).foods.single().pick.food.id)
        // The library's own egg is still there, under its group.
        assertTrue(db.inGroup("蛋").any { !it.isMine })
    }

    @Test
    fun `backups carry them, and an older file leaves them alone`() {
        val at = Instant.parse("2026-12-14T10:00:00Z")
        val data = sampleBackupData().copy(myFoods = listOf(yogurt, egg))
        val json = BackupCodec.encode(data, at, "2.0")
        assertEquals(data, BackupCodec.decode(json))

        val older = JsonObject(Json.parseToJsonElement(json).jsonObject.filterKeys { it != "myFoods" })
        assertNull(BackupCodec.decode(older.toString()).myFoods)
    }

    /** The migration must create the table exactly as Room expects it, or the app crashes on upgrade. */
    @Test
    fun `the migration matches room's schema for version 16`() {
        val schema = File("schemas/com.gymlog.app.data.GymLogDatabase/16.json")
        val db = Json.parseToJsonElement(schema.readText()).jsonObject["database"]!!.jsonObject
        assertEquals(16, db["version"]!!.jsonPrimitive.content.toInt())
        val table = db["entities"]!!.jsonArray.map { it.jsonObject }.first { it["tableName"]!!.jsonPrimitive.content == "my_foods" }
        val create = table["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "my_foods")
        assertEquals(create, MyFood.migration15to16.single())
    }
}
