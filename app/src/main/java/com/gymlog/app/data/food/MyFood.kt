package com.gymlog.app.data.food

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.gymlog.app.data.core.DbFood
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.core.Portion
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * A food the user added to the library (食材库 → 我的), per 100 g like the library's own. Kept on
 * the phone and in the backup file; not synced. Meals logged from it store their own figures, so
 * changing or deleting it leaves them as they are.
 */
@Entity(tableName = "my_foods")
data class MyFood(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** One of the library's groups (FoodDb.GROUP_ORDER), or empty. */
    @ColumnInfo(defaultValue = "") val foodGroup: String = "",
    /** Other names it is found by, separated by commas. */
    @ColumnInfo(defaultValue = "") val aka: String = "",
    val kcal: Double,
    val p: Double,
    val c: Double,
    val f: Double,
    val fiber: Double? = null,
    val sugar: Double? = null,
    /** Sodium, mg. */
    val na: Double? = null,
    /** Its servings as JSON: [{"label":"1 个","g":50.0}]. */
    @ColumnInfo(defaultValue = "[]") val portions: String = "[]",
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun portionList(): List<Portion> = parsePortions(portions)

    fun akaList(): List<String> = splitAka(aka)

    /** As a library food, so search, the gram dialog and the one-line parser treat it the same. */
    fun toDbFood() = DbFood(
        id = idOf(id), name = name, en = "", aka = akaList(), group = foodGroup,
        kcal = kcal, p = p, c = c, f = f, fiber = fiber, sugar = sugar, na = na, portions = portionList(),
    )

    companion object {
        const val PREFIX = "my:"

        fun idOf(id: Long) = "$PREFIX$id"

        /** The row id of one of the user's foods, or null for the library's. */
        fun rowId(food: DbFood): Long? = food.id.removePrefix(PREFIX).takeIf { food.id.startsWith(PREFIX) }?.toLongOrNull()

        fun parsePortions(text: String): List<Portion> = PortionJson.parse(text)

        fun portionsText(list: List<Portion>): String = PortionJson.text(list)

        /** "fesa, girello；牛后腿" → [fesa, girello, 牛后腿]: commas of either width, 、 and ；. */
        fun splitAka(text: String): List<String> = text.split(',', '，', '、', ';', '；').map { it.trim() }.filter { it.isNotEmpty() }

        /** Per 100 g from the figures for one serving of [grams] grams. */
        fun per100(value: Double, grams: Double): Double = value * 100 / grams

        /** Room's schema for version 16 (checked against schemas/16.json by MyFoodTest). */
        val migration15to16 = listOf(
            "CREATE TABLE IF NOT EXISTS `my_foods` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`foodGroup` TEXT NOT NULL DEFAULT '', `aka` TEXT NOT NULL DEFAULT '', `kcal` REAL NOT NULL, `p` REAL NOT NULL, " +
                "`c` REAL NOT NULL, `f` REAL NOT NULL, `fiber` REAL, `sugar` REAL, `na` REAL, `portions` TEXT NOT NULL DEFAULT '[]', " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
        )
    }
}

/**
 * Servings as JSON. Outside [MyFood]: Room's code generator reads the entity before the
 * serialization plugin has made Portion.serializer(), and couldn't resolve the type.
 */
private object PortionJson {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Portion.serializer())

    fun parse(text: String): List<Portion> =
        runCatching { json.decodeFromString(serializer, text) }.getOrDefault(emptyList()).filter { it.g > 0 && it.label.isNotBlank() }

    fun text(list: List<Portion>): String = json.encodeToString(serializer, list)
}

/** The library with the user's foods in it: theirs first, so a name both have finds theirs. */
fun FoodDb.withMine(mine: List<MyFood>): FoodDb = FoodDb(sources, mine.map { it.toDbFood() } + foods)

val DbFood.isMine: Boolean get() = id.startsWith(MyFood.PREFIX)

@Dao
interface MyFoodDao {
    @Query("SELECT * FROM my_foods ORDER BY name")
    fun all(): Flow<List<MyFood>>

    @Query("SELECT * FROM my_foods WHERE id = :id")
    suspend fun byId(id: Long): MyFood?

    @Insert
    suspend fun insert(food: MyFood): Long

    @Update
    suspend fun update(food: MyFood)

    @Delete
    suspend fun delete(food: MyFood)
}
