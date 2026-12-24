package com.gymlog.app.data.sync

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Local rows <-> server rows (supabase/migrations). Values outside the server's checks are sent
 * as null rather than failing the whole batch. A session's title, which only another client (练迹)
 * edits, is sent just for a row the server doesn't have, so a push never undoes a change to it.
 * A set's RPE and a session's notes and RPE are kept on both sides since database version 12.
 */
object SyncRows {
    private fun Int?.within(lo: Int, hi: Int) = this?.takeIf { it in lo..hi }
    private fun Double?.within(lo: Double, hi: Double) = this?.takeIf { !it.isNaN() && it >= lo && it <= hi }
    private fun Double?.positiveUpTo(hi: Double) = this?.takeIf { it > 0.0 && it <= hi }
    private fun name(s: String, fallback: String) = s.trim().ifEmpty { fallback }.take(80)

    fun exercise(e: Exercise, uid: String, modifiedAt: Long): JsonObject = buildJsonObject {
        put("id", uid)
        put("name", name(e.name, "动作"))
        put("type", e.type.name)
        val fixed = e.fixedValue?.takeIf { it > 0 }
        put("cardio_fixed_dimension", if (fixed != null) e.cardioFixedDimension?.name else null)
        put("fixed_value", if (e.cardioFixedDimension != null) fixed else null)
        put("level", e.level)
        put("distance_display_km", e.distanceDisplayKm)
        put("weight_increment_kg", e.weightIncrementKg.takeIf { it > 0.0 } ?: 2.5)
        put("library_id", e.libraryId)
        put("client_modified_at", modifiedAt)
        put("deleted", false)
    }

    fun plan(w: Workout, uid: String, modifiedAt: Long): JsonObject = buildJsonObject {
        put("id", uid)
        put("name", name(w.name, "训练"))
        put("client_modified_at", modifiedAt)
        put("deleted", false)
    }

    fun planItem(we: WorkoutExercise, uid: String, planUid: String, exerciseUid: String, modifiedAt: Long): JsonObject =
        buildJsonObject {
            put("id", uid)
            put("plan_id", planUid)
            put("exercise_id", exerciseUid)
            put("sort_order", we.sortOrder)
            put("target_sets", we.targetSets.coerceIn(1, 50))
            put("target_reps", we.targetReps.within(1, 200))
            put("target_weight_kg", we.targetWeightKg.within(0.0, 1000.0))
            put("target_distance_m", we.targetDistanceM?.takeIf { it > 0 })
            put("target_duration_sec", we.targetDurationSec?.takeIf { it > 0 })
            put("rest_seconds", we.restSeconds.within(0, 3600))
            put("target_speed_kmh", we.targetSpeedKmh.positiveUpTo(40.0))
            put("target_incline_pct", we.targetInclinePct.within(-10.0, 40.0))
            put("client_modified_at", modifiedAt)
            put("deleted", false)
        }

    /** Null for a workout still in progress: it is pushed once it's finished. [remote]: the server has the row. */
    fun session(s: WorkoutSession, uid: String, planUid: String?, modifiedAt: Long, remote: Boolean): JsonObject? {
        if (s.status != SessionStatus.COMPLETED) return null
        val minutes = s.completedAt?.let { ((it.toEpochMilli() - s.startedAt.toEpochMilli()) / 60_000).toInt() }
        return buildJsonObject {
            put("id", uid)
            put("plan_id", planUid)
            put("date", s.date.toString())
            put("status", s.status.name)
            put("started_at", s.startedAt.toString())
            put("completed_at", s.completedAt?.toString())
            put("duration_min", minutes.within(0, 1440))
            if (!remote) put("title", text(s.title, 80))
            put("notes", s.notes?.trim()?.takeIf { it.isNotEmpty() }?.take(2000))
            put("rpe", s.rpe.within(1.0, 10.0))
            put("source", s.source ?: "fit")
            put("client_modified_at", modifiedAt)
            put("deleted", false)
        }
    }

    fun set(s: ExerciseSet, uid: String, sessionUid: String, exerciseUid: String, modifiedAt: Long): JsonObject =
        buildJsonObject {
            put("id", uid)
            put("session_id", sessionUid)
            put("exercise_id", exerciseUid)
            put("set_number", s.setNumber.coerceAtLeast(1))
            put("status", s.status.name)
            put("weight_kg", s.weightKg.within(0.0, 1000.0))
            put("reps", s.repsCompleted.within(0, 1000))
            put("distance_m", s.distanceM?.takeIf { it >= 0 })
            put("duration_sec", s.durationSec?.takeIf { it >= 0 })
            put("speed_kmh", s.speedKmh.positiveUpTo(40.0))
            put("incline_pct", s.inclinePct.within(-10.0, 40.0))
            put("avg_hr", s.avgHr.within(30, 250))
            put("kcal", s.kcal.within(0, 10000))
            put("rpe", s.rpe.within(5.0, 10.0))
            put("client_modified_at", modifiedAt)
            put("deleted", false)
        }

    // 练迹's tables (database version 13). Same limits as the web page's cloud.js.

    private fun text(s: String?, max: Int) = s?.trim()?.takeIf { it.isNotEmpty() }?.take(max)
    private fun meal(m: String?) = m?.takeIf { it in MEALS } ?: "加餐"

    fun meal(m: MealItem, uid: String, modifiedAt: Long): JsonObject = buildJsonObject {
        put("id", uid)
        put("date", m.date.toString())
        put("meal", meal(m.meal))
        put("name", name(m.name, "食物"))
        put("unit", text(m.unit, 80))
        put("qty", m.qty.within(0.01, 100.0) ?: 1.0)
        put("kcal", m.kcal.within(0.0, 20000.0) ?: 0.0)
        put("protein_g", m.proteinG.within(0.0, 1000.0))
        put("carbs_g", m.carbsG.within(0.0, 2000.0))
        put("fat_g", m.fatG.within(0.0, 1000.0))
        put("src", text(m.src, 20))
        put("client_modified_at", modifiedAt)
        put("deleted", false)
    }

    fun coachNote(n: CoachNote, uid: String, modifiedAt: Long): JsonObject = buildJsonObject {
        put("id", uid)
        put("text", n.text.take(20000))
        put("created_at", n.createdAt.toString())
        put("client_modified_at", modifiedAt)
        put("deleted", false)
    }

    /** Keyed by (user, day) on the server. A deletion goes up as the row with deleted set. */
    fun bodyLog(b: BodyLog, userId: String): JsonObject = buildJsonObject {
        put("user_id", userId)
        put("date", b.date.toString())
        put("weight_kg", b.weightKg.within(20.0, 400.0))
        put("body_fat_pct", b.bodyFatPct.within(1.0, 75.0))
        put("waist_cm", b.waistCm.within(30.0, 250.0))
        put("steps", b.steps.within(0, 200000))
        put("notes", text(b.notes, 500))
        put("client_modified_at", b.modifiedAt)
        put("deleted", b.deleted)
    }

    fun profile(p: Profile, userId: String): JsonObject = buildJsonObject {
        put("user_id", userId)
        put("sex", p.sex?.takeIf { it == "男" || it == "女" })
        put("age", p.age.within(10, 100))
        put("height_cm", p.heightCm.within(100.0, 250.0))
        put("goal", text(p.goal, 10_000))
        put("level", text(p.level, 10_000))
        put("days_per_week", p.daysPerWeek.within(1, 7))
        put("activity", text(p.activity, 10_000))
        put("equipment", text(p.equipment, 10_000))
        put("injuries", text(p.injuries, 10_000))
        put("notes", text(p.notes, 10_000))
        put("client_modified_at", p.modifiedAt)
        put("deleted", false)
    }

    // --- server -> local ---

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.dbl(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull

    fun uid(row: JsonObject): String? = row.str("id")
    fun modifiedAt(row: JsonObject): Long = (row["client_modified_at"] as? JsonPrimitive)?.longOrNull ?: 0L
    fun deleted(row: JsonObject): Boolean = row.bool("deleted") == true
    fun serverUpdatedAt(row: JsonObject): String? = row.str("server_updated_at")
    fun ref(row: JsonObject, k: String): String? = row.str(k)

    private fun instant(s: String?): Instant? = s?.let {
        runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() ?: runCatching { Instant.parse(it) }.getOrNull()
    }

    fun toExercise(row: JsonObject, localId: Long): Exercise? {
        val type = row.str("type")?.let { t -> ExerciseType.entries.firstOrNull { it.name == t } } ?: return null
        val fixed = row.int("fixed_value")?.takeIf { it > 0 }
        val dim = row.str("cardio_fixed_dimension")?.let { d -> CardioFixedDimension.entries.firstOrNull { it.name == d } }
            ?.takeIf { fixed != null } // the app needs a value with a fixed dimension
        return Exercise(
            id = localId,
            name = row.str("name")?.takeIf { it.isNotBlank() } ?: return null,
            type = type,
            cardioFixedDimension = dim,
            fixedValue = if (dim != null) fixed else null,
            level = row.int("level"),
            distanceDisplayKm = row.bool("distance_display_km") == true,
            weightIncrementKg = row.dbl("weight_increment_kg")?.takeIf { it > 0.0 } ?: 2.5,
            libraryId = row.str("library_id"),
        )
    }

    fun toWorkout(row: JsonObject, localId: Long): Workout? =
        row.str("name")?.takeIf { it.isNotBlank() }?.let { Workout(id = localId, name = it) }

    fun toWorkoutExercise(row: JsonObject, localId: Long, workoutId: Long, exerciseId: Long): WorkoutExercise =
        WorkoutExercise(
            id = localId,
            workoutId = workoutId,
            exerciseId = exerciseId,
            targetSets = (row.int("target_sets") ?: 1).coerceIn(1, 50),
            targetReps = row.int("target_reps"),
            targetWeightKg = row.dbl("target_weight_kg"),
            targetDistanceM = row.int("target_distance_m"),
            targetDurationSec = row.int("target_duration_sec"),
            sortOrder = row.int("sort_order") ?: 0,
            restSeconds = row.int("rest_seconds"),
            targetSpeedKmh = row.dbl("target_speed_kmh"),
            targetInclinePct = row.dbl("target_incline_pct"),
        )

    /** Null for anything but a finished workout: an unfinished one from elsewhere would hijack the active workout. */
    fun toSession(row: JsonObject, localId: Long, workoutId: Long?): WorkoutSession? {
        if (row.str("status") != SessionStatus.COMPLETED.name) return null
        val date = row.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val started = instant(row.str("started_at")) ?: return null
        return WorkoutSession(
            id = localId,
            workoutId = workoutId,
            date = date,
            status = SessionStatus.COMPLETED,
            startedAt = started,
            completedAt = instant(row.str("completed_at")),
            notes = row.str("notes")?.takeIf { it.isNotBlank() },
            rpe = row.dbl("rpe").within(1.0, 10.0),
            title = row.str("title")?.takeIf { it.isNotBlank() },
            source = row.str("source"),
        )
    }

    fun toSet(row: JsonObject, localId: Long, sessionId: Long, exerciseId: Long): ExerciseSet {
        val rpe = row.dbl("rpe").within(5.0, 10.0)
        return ExerciseSet(
            id = localId,
            sessionId = sessionId,
            exerciseId = exerciseId,
            setNumber = (row.int("set_number") ?: 1).coerceAtLeast(1),
            weightKg = row.dbl("weight_kg"),
            repsCompleted = row.int("reps"),
            distanceM = row.int("distance_m"),
            durationSec = row.int("duration_sec"),
            // A set logged on the web has no Fit status: it was done, and hard if its RPE says so.
            status = row.str("status")?.let { s -> SetStatus.entries.firstOrNull { it.name == s } } ?: statusForRpe(rpe),
            speedKmh = row.dbl("speed_kmh"),
            inclinePct = row.dbl("incline_pct"),
            avgHr = row.int("avg_hr"),
            kcal = row.int("kcal"),
            rpe = rpe,
        )
    }

    private fun date(row: JsonObject) = row.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun toMeal(row: JsonObject, localId: Long): MealItem? {
        return MealItem(
            id = localId,
            date = date(row) ?: return null,
            meal = meal(row.str("meal")),
            name = row.str("name")?.takeIf { it.isNotBlank() } ?: return null,
            unit = row.str("unit")?.takeIf { it.isNotBlank() },
            qty = row.dbl("qty")?.takeIf { it > 0.0 } ?: 1.0,
            kcal = row.dbl("kcal")?.takeIf { it >= 0.0 } ?: 0.0,
            proteinG = row.dbl("protein_g"),
            carbsG = row.dbl("carbs_g"),
            fatG = row.dbl("fat_g"),
            src = row.str("src"),
        )
    }

    fun toCoachNote(row: JsonObject, localId: Long): CoachNote? {
        return CoachNote(
            id = localId,
            text = row.str("text") ?: return null,
            createdAt = instant(row.str("created_at")) ?: Instant.ofEpochMilli(modifiedAt(row)),
        )
    }

    /** A pulled day: clean, as the server has it. */
    fun toBodyLog(row: JsonObject): BodyLog? {
        return BodyLog(
            date = date(row) ?: return null,
            weightKg = row.dbl("weight_kg"),
            bodyFatPct = row.dbl("body_fat_pct"),
            waistCm = row.dbl("waist_cm"),
            steps = row.int("steps"),
            notes = row.str("notes")?.takeIf { it.isNotBlank() },
            modifiedAt = modifiedAt(row),
            dirty = false,
        )
    }

    fun toProfile(row: JsonObject): Profile = Profile(
        sex = row.str("sex"),
        age = row.int("age"),
        heightCm = row.dbl("height_cm"),
        goal = row.str("goal"),
        level = row.str("level"),
        daysPerWeek = row.int("days_per_week"),
        activity = row.str("activity"),
        equipment = row.str("equipment"),
        injuries = row.str("injuries"),
        notes = row.str("notes"),
        modifiedAt = modifiedAt(row),
        dirty = false,
    )

    /** 练迹 counts a set with no RPE but marked 吃力 as RPE 9; the other way round, RPE 9+ is 吃力. */
    fun statusForRpe(rpe: Double?): SetStatus = if (rpe != null && rpe >= 9.0) SetStatus.HARD else SetStatus.EASY
}

/** What to do with a pulled row, given what this device knows about it. */
enum class PullAction { KEEP_LOCAL, UPDATE_LOCAL, DELETE_LOCAL, INSERT_LOCAL, NOTHING }

/**
 * Last writer wins, by the time each device recorded the change. A local edit that hasn't been
 * pushed yet and is newer than the server's version stays; it goes up on the next push.
 */
fun pullAction(local: SyncId?, remoteModifiedAt: Long, remoteDeleted: Boolean, deletedHereAt: Long? = null): PullAction = when {
    // Deleted on this phone, the deletion not sent yet (the pull runs before the push): the server's copy
    // may still come back, for instance one this phone sent just before deleting it. The deletion wins
    // unless the server's copy was changed after it, somewhere else.
    local == null && deletedHereAt != null ->
        if (!remoteDeleted && remoteModifiedAt > deletedHereAt) PullAction.INSERT_LOCAL else PullAction.NOTHING
    else -> pullAction(local?.dirty, local?.modifiedAt ?: 0L, remoteModifiedAt, remoteDeleted)
}

/** The same for rows that carry their own sync state (body logs, the profile). [localDirty] is null when there is no local row. */
fun pullAction(localDirty: Boolean?, localModifiedAt: Long, remoteModifiedAt: Long, remoteDeleted: Boolean): PullAction = when {
    localDirty == null -> if (remoteDeleted) PullAction.NOTHING else PullAction.INSERT_LOCAL
    localDirty && localModifiedAt >= remoteModifiedAt -> PullAction.KEEP_LOCAL
    // Our own push coming back, or a version already applied.
    !localDirty && localModifiedAt == remoteModifiedAt && !remoteDeleted -> PullAction.NOTHING
    remoteDeleted -> PullAction.DELETE_LOCAL
    else -> PullAction.UPDATE_LOCAL
}

/**
 * First sync of a device that already has data: the same exercise added on two phones should
 * end up as one. A local exercise the server has never seen matches a pulled one with the same
 * library entry (or, without one, the same name) and the same type and fixed cardio part.
 */
fun matchExercise(remote: Exercise, candidates: List<Exercise>): Exercise? = candidates.firstOrNull { local ->
    local.type == remote.type &&
        local.cardioFixedDimension == remote.cardioFixedDimension &&
        local.fixedValue == remote.fixedValue &&
        if (remote.libraryId != null) local.libraryId == remote.libraryId
        else local.libraryId == null && local.name.trim().equals(remote.name.trim(), ignoreCase = true)
}

/** The same for plans, by name. */
fun matchWorkout(remote: Workout, candidates: List<Workout>): Workout? =
    candidates.firstOrNull { it.name.trim() == remote.name.trim() }
