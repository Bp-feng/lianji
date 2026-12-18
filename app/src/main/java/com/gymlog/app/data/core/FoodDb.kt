package com.gymlog.app.data.core

import android.content.Context
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.registerFoodTerms
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale

/** A common serving of a food: "1 个" weighs [g] grams. */
@Serializable
data class Portion(val label: String, val g: Double)

/**
 * A food in the library (assets/food-db.json, built by food-library/tools/build.py from the Taiwan
 * FDA and USDA data). Values are per 100 g; fibre, sugar (g) and sodium (mg) only where the source has them.
 */
@Serializable
data class DbFood(
    val id: String,
    val name: String,
    val en: String,
    /** The Italian name (food-library/it.txt); empty for the user's own foods. */
    val it: String = "",
    val aka: List<String> = emptyList(),
    val group: String,
    val kcal: Double,
    val p: Double,
    val c: Double,
    val f: Double,
    val fiber: Double? = null,
    val sugar: Double? = null,
    val na: Double? = null,
    val portions: List<Portion> = emptyList(),
)

@Serializable
data class FoodSource(val id: String, val zh: String, val en: String, val it: String = "")

/** A data source's name in Italian, else in English. */
fun italianSource(s: FoodSource): String = s.it.ifEmpty { s.en }

@Serializable
private data class FoodDbFile(val sources: List<FoodSource>, val foods: List<DbFood>)

/** What some grams of a food come to. */
data class Nutrients(val kcal: Double, val p: Double, val c: Double, val f: Double, val fiber: Double?, val sugar: Double?, val na: Double?)

fun DbFood.per(grams: Double): Nutrients {
    val k = grams / 100
    return Nutrients(kcal * k, p * k, c * k, f * k, fiber?.times(k), sugar?.times(k), na?.times(k))
}

/** [grams] of a library food, and the serving it was picked as ("2 个", "半根") when it was. */
data class FoodPick(val food: DbFood, val grams: Double, val serving: String? = null) {
    val nutrients: Nutrients get() = food.per(grams)
    /** As the entry's serving is stored: "150 g", or "2 个（100 g）". */
    val unit: String get() = gramUnit(grams, serving)
}

/** "150 g", or with a serving "2 个（100 g）": the number [gramsIn] reads back. */
fun gramUnit(grams: Double, serving: String? = null): String {
    val g = gramText(grams) + " g"
    return if (serving.isNullOrBlank()) g else "$serving（$g）"
}

/** Whole grams from 10 g up, one decimal below; never "1,000", which would read back as 1. */
fun gramText(grams: Double): String = if (grams >= 10) CoreFormat.jsRound(grams).toLong().toString() else CoreFormat.fmtStored(grams)

private val GRAMS = Regex("""(\d+(?:[.,]\d+)?)\s*(?:g|克)(?![a-z])""", RegexOption.IGNORE_CASE)

/** The grams a stored serving names ("150 g", "2 个（100 g）", "200 g（按生重估计）"), or null. */
fun gramsIn(unit: String?): Double? =
    GRAMS.find(unit ?: "")?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }

/** [unit] with its grams changed to [grams]: "200 g（按生重估计）" → "150 g（按生重估计）". */
fun withGrams(unit: String, grams: Double): String {
    val m = GRAMS.find(unit) ?: return gramUnit(grams)
    return unit.replaceRange(m.groups[1]!!.range, gramText(grams))
}

/** A serving's label as a count and a measure word: "1 个" → (1, 个), "半根" → (0.5, 根). */
fun splitServing(label: String): Pair<Double, String>? {
    val m = Regex("""^(\d+(?:\.\d+)?|半)\s*(\S+)$""").find(label.trim()) ?: return null
    val n = if (m.groupValues[1] == "半") 0.5 else m.groupValues[1].toDouble()
    return n to m.groupValues[2]
}

/** [count] of [measure] as a serving's text: "2 个", "半根", "1.5 根". */
fun servingText(count: Double, measure: String): String = if (count == 0.5) "半$measure" else "${CoreFormat.fmtStored(count, 2)} $measure"

/** The library, with the words it is found by. */
class FoodDb(val sources: List<FoodSource>, val foods: List<DbFood>) {
    private val byName = foods.associateBy { it.name }

    /**
     * Every name, alias, English and Italian name, normalised ([norm]), to its food; then names without a
     * trailing （生） or （鲜）, so 鸡胸肉 finds 鸡胸肉（生）, unless another food has that word.
     * The first food keeps a word used twice.
     */
    val keys: Map<String, DbFood> = buildMap {
        foods.forEach { f -> (listOf(f.name) + f.aka + f.en + f.it).forEach { w -> norm(w).takeIf { it.isNotEmpty() }?.let { putIfAbsent(it, f) } } }
        foods.forEach { f -> RAW.find(norm(f.name))?.let { putIfAbsent(norm(f.name).substring(0, it.range.first), f) } }
    }

    /** The groups, in the order the picker shows them. */
    val groups: List<String> = GROUP_ORDER.filter { g -> foods.any { it.group == g } } + foods.map { it.group }.distinct().filter { it.isNotBlank() && it !in GROUP_ORDER }

    fun byName(name: String): DbFood? = byName[name]

    /** The food a word names exactly: its name, an alias or its English name. */
    fun find(word: String): DbFood? = keys[norm(word)]

    /**
     * Foods for the search box: a word that names one first, then names that start with the query,
     * then names, aliases and English names that contain it. Within each, the library's order.
     */
    fun search(query: String, limit: Int = 60): List<DbFood> {
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        // "eggs", "potatoes": the word without its plural ending counts as much.
        val one = if (q.length <= 3 || !q.endsWith("s")) null else if (q.endsWith("oes")) q.dropLast(2) else q.dropLast(1)
        return foods.map { it to minOf(rank(it, q), one?.let { o -> rank(it, o) } ?: 9) }
            .filter { it.second < 9 }.sortedBy { it.second }.take(limit).map { it.first }
    }

    private fun rank(f: DbFood, q: String): Int {
        val name = norm(f.name)
        val words = f.aka.map(::norm) + norm(f.en) + norm(f.it)
        return when {
            name == q || q in words -> 0
            name.startsWith(q) -> 1
            words.any { it.startsWith(q) } -> 2
            q in name -> 3
            words.any { q in it } -> 4
            else -> 9
        }
    }

    fun inGroup(group: String): List<DbFood> = if (group == MINE_GROUP) mine() else foods.filter { it.group == group }

    /** The user's own foods (MyFood), whose ids start with "my:". */
    fun mine(): List<DbFood> = foods.filter { it.id.startsWith(MINE_GROUP) }

    companion object {
        /** The 我的 chip: the user's own foods, whatever their group. */
        const val MINE_GROUP = "my:"

        val GROUP_ORDER = listOf("主食", "肉", "鱼虾", "蛋", "奶", "豆制品", "蔬菜", "菌藻", "水果", "坚果", "油", "面点", "熟食", "点心", "饮品", "调味", "糖")

        private val RAW = Regex("""\((生|鲜)\)$""")

        private val json = Json { ignoreUnknownKeys = true }
        @Volatile private var cached: FoodDb? = null

        fun parse(text: String): FoodDb = json.decodeFromString(FoodDbFile.serializer(), text).let { FoodDb(it.sources, it.foods) }

        /** The library, read once; its English and Italian names go to term(). */
        fun load(context: Context): FoodDb = cached ?: synchronized(this) {
            cached ?: context.assets.open("food-db.json").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }.also {
                registerFoodTerms(it.foods.associate { f -> f.name to f.en }, it.foods.associate { f -> f.name to f.it.ifEmpty { f.en } })
                cached = it
            }
        }

        /** Words as the library compares them: full-width forms folded (（ → (, ２ → 2), lower case, single spaces. */
        fun norm(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ").trim()
    }
}

/** A row of the add-food list: a 常吃 food (one tap adds it as before) or a library food (asks for the grams). */
sealed interface PickerRow {
    data class Mine(val food: FrequentFood) : PickerRow
    data class Lib(val food: DbFood) : PickerRow
}

/**
 * The add-food list. Searching: the 常吃 foods that match, then the library's ([FoodDb.search]).
 * A group picked: that group of the library. Otherwise the 常吃 foods.
 */
fun pickerRows(frequent: List<FrequentFood>, db: FoodDb, query: String, group: String?): List<PickerRow> {
    val q = query.trim()
    return when {
        q.isNotEmpty() -> frequent.filter { it.name.contains(q, ignoreCase = true) || com.gymlog.app.data.term(it.name).contains(q, ignoreCase = true) }
            .take(20).map { PickerRow.Mine(it) } + db.search(q).map { PickerRow.Lib(it) }
        group != null -> db.inGroup(group).map { PickerRow.Lib(it) }
        else -> frequent.take(80).map { PickerRow.Mine(it) }
    }
}
