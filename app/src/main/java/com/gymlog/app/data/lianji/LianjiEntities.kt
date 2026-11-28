package com.gymlog.app.data.lianji

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

// What 练迹 (the web app) keeps besides workouts, now on the phone too: food, body measurements,
// the profile and the weekly reviews. Each mirrors its cloud table (supabase/migrations) and syncs
// with it. The native 饮食 page (ui/diet) edits the food and Settings the body weight; the native
// 总览 / 教练 / profile pages will edit the rest.

/** The four meals 练迹 files food under. Anything else (夜宵, 下午茶) counts as 加餐. */
val MEALS = listOf("早餐", "午餐", "晚餐", "加餐")

/**
 * One food eaten on [date]: [qty] servings of [unit], with [kcal] and the macros (grams) per
 * serving. [src] is how it was entered on the web: ai, lib or manual. Synced through `sync_ids`
 * like workouts; within a day, items are in the order of their sync_ids.modifiedAt, as on the web.
 */
@Entity(tableName = "meal_items", indices = [Index(value = ["date"])])
data class MealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val meal: String,
    val name: String,
    val unit: String? = null,
    val qty: Double = 1.0,
    val kcal: Double = 0.0,
    val proteinG: Double? = null,
    val carbsG: Double? = null,
    val fatG: Double? = null,
    val src: String? = null,
)

/** One AI weekly review. The latest one is shown, and the training-plan request reads it. */
@Entity(tableName = "coach_notes")
data class CoachNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Instant,
)

/**
 * One day's body measurements. The cloud keys these by day, not by id, so the row carries its
 * own sync state instead of a `sync_ids` entry: [modifiedAt] (epoch ms, newer wins), [dirty]
 * (changed here, not on the server yet) and [deleted] (kept until the server has the deletion).
 */
@Entity(tableName = "body_logs")
data class BodyLog(
    @PrimaryKey val date: LocalDate,
    val weightKg: Double? = null,
    val bodyFatPct: Double? = null,
    val waistCm: Double? = null,
    val steps: Int? = null,
    val notes: String? = null,
    val modifiedAt: Long,
    val dirty: Boolean,
    val deleted: Boolean = false,
)

/** The user's profile (练迹「我的」): a single row, with its own sync state like [BodyLog]. */
@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 1,
    val sex: String? = null,
    val age: Int? = null,
    val heightCm: Double? = null,
    val goal: String? = null,
    val level: String? = null,
    val daysPerWeek: Int? = null,
    val activity: String? = null,
    val equipment: String? = null,
    val injuries: String? = null,
    val notes: String? = null,
    val modifiedAt: Long,
    val dirty: Boolean,
)
