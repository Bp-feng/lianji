package com.gymlog.app.data.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A food in the built-in list: kcal and macros (grams) for one [unit]. */
@Serializable
data class LibraryFood(val name: String, val unit: String, val kcal: Double, val p: Double, val c: Double, val f: Double)

@Serializable
private data class FoodsFile(val foods: List<LibraryFood>)

/**
 * The web page's built-in food list (FOODS), shipped as assets/foods.json by 网页版/core-tests/golden.mjs.
 * The app now offers the food library (FoodDb) instead; this list stays because entries logged from
 * it, on the web or before, keep its names and servings (Language.kt has them in English).
 */
object FoodLibrary {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): List<LibraryFood> = json.decodeFromString(FoodsFile.serializer(), text).foods
}
