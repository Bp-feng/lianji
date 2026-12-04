package com.gymlog.app.data.core

import android.content.Context
import com.gymlog.app.data.term
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A food in the built-in list: kcal and macros (grams) for one [unit]. */
@Serializable
data class LibraryFood(val name: String, val unit: String, val kcal: Double, val p: Double, val c: Double, val f: Double)

@Serializable
private data class FoodsFile(val foods: List<LibraryFood>)

/**
 * The web page's built-in food list (FOODS), shipped as assets/foods.json by 运动/core-tests/golden.mjs.
 * The 饮食 page offers it after the user's own 常吃 foods.
 */
object FoodLibrary {
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var cached: List<LibraryFood>? = null

    fun parse(text: String): List<LibraryFood> = json.decodeFromString(FoodsFile.serializer(), text).foods

    fun all(context: Context): List<LibraryFood> = cached ?: synchronized(this) {
        cached ?: context.assets.open("foods.json").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }.also { cached = it }
    }

    /**
     * The picker's list, as on the web: the user's 常吃 first, then the library without the foods
     * already among them (same name and serving), filtered by [query] in the name, at most 80.
     * The Boolean marks a 常吃 entry.
     */
    fun pickerList(frequent: List<FrequentFood>, library: List<LibraryFood>, query: String = ""): List<Pair<LibraryFood, Boolean>> {
        val mine = frequent.map { LibraryFood(it.name, it.unit, it.kcal, it.p, it.c, it.f) to true }
        val rest = library.filter { l -> frequent.none { it.name == l.name && it.unit == l.unit } }.map { it to false }
        val q = query.trim()
        return (mine + rest).filter { q.isEmpty() || it.first.name.contains(q) || term(it.first.name).contains(q, ignoreCase = true) }.take(80)
    }
}
