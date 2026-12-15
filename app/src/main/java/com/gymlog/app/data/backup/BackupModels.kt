package com.gymlog.app.data.backup

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.food.MyFood
import com.gymlog.app.data.progression.ExerciseProgression
import com.gymlog.app.data.warmup.WarmupSet
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/** 2 (database version 13): 练迹's food, body log, profile and weekly reviews as well. */
const val BACKUP_FORMAT_VERSION = 2

/** Everything GymLog stores, as Room entities. */
data class BackupData(
    val exercises: List<Exercise>,
    val workouts: List<Workout>,
    val workoutExercises: List<WorkoutExercise>,
    val sessions: List<WorkoutSession>,
    val sets: List<ExerciseSet>,
    /** Null for a version 1 file, which has none of it: an import then leaves that data as it is. */
    val lianji: LianjiBackup? = null,
    /** The user's own foods in the food library; null for a file from before them, which leaves them as they are. */
    val myFoods: List<MyFood>? = null,
    /** Each exercise's own progression rule; null for a file from before them, which keeps the phone's. */
    val progression: List<ExerciseProgression>? = null,
    /** Warm-up sets; null for a file from before them (its workouts then have none). */
    val warmups: List<WarmupSet>? = null,
)

/**
 * 练迹's data. Body logs and the profile come out of a file as the user's changes (modifiedAt 0,
 * dirty), and the import stamps them with the current time. A file without a profile leaves the
 * phone's as it is.
 */
data class LianjiBackup(
    val meals: List<MealItem>,
    val bodyLogs: List<BodyLog>,
    val profile: Profile?,
    val coachNotes: List<CoachNote>,
)

// The file format. Deliberately separate from the Room entities so a schema change can't
// silently change (and break) the format of existing backups.

@Serializable
data class BackupFile(
    val formatVersion: Int,
    val exportedAt: String,
    val appVersion: String,
    val exercises: List<ExerciseDto>,
    val workouts: List<WorkoutDto>,
    val workoutExercises: List<WorkoutExerciseDto>,
    val sessions: List<SessionDto>,
    val sets: List<SetDto>,
    // Version 2; a version 1 file has none of these.
    val meals: List<MealDto>? = null,
    val bodyLogs: List<BodyLogDto>? = null,
    val profile: ProfileDto? = null,
    val coachNotes: List<CoachNoteDto>? = null,
    // Added with database version 16; older files have none, and an import keeps the phone's.
    val myFoods: List<MyFoodDto>? = null,
    // Added with database version 17, the same way.
    val progression: List<ProgressionDto>? = null,
    // Added with database version 18.
    val warmups: List<WarmupDto>? = null,
)

/** A warm-up set before an exercise's work sets in a workout. */
@Serializable
data class WarmupDto(
    val id: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val position: Int,
    val weightKg: Double,
    val reps: Int,
    val done: Boolean,
    val auto: Boolean = false,
)

/** An exercise's own progression rule (a ProgressionRule's name) and rep range. */
@Serializable
data class ProgressionDto(
    val exerciseId: Long,
    val rule: String,
    val repsMin: Int? = null,
    val repsMax: Int? = null,
)

@Serializable
data class MealDto(
    val id: Long,
    val date: String,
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

@Serializable
data class BodyLogDto(
    val date: String,
    val weightKg: Double? = null,
    val bodyFatPct: Double? = null,
    val waistCm: Double? = null,
    val steps: Int? = null,
    val notes: String? = null,
)

@Serializable
data class ProfileDto(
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
)

@Serializable
data class CoachNoteDto(val id: Long, val text: String, val createdAt: String)

/** One of the user's foods, per 100 g; [portions] as MyFood keeps them (JSON). */
@Serializable
data class MyFoodDto(
    val id: Long,
    val name: String,
    val group: String = "",
    val aka: String = "",
    val kcal: Double,
    val p: Double,
    val c: Double,
    val f: Double,
    val fiber: Double? = null,
    val sugar: Double? = null,
    val na: Double? = null,
    val portions: String = "[]",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Serializable
data class ExerciseDto(
    val id: Long,
    val name: String,
    val type: ExerciseType,
    val cardioFixedDimension: CardioFixedDimension? = null,
    val fixedValue: Int? = null,
    val level: Int? = null,
    val distanceDisplayKm: Boolean = false,
    val weightIncrementKg: Double = 2.5,
    // Added in Fit; older files lack it, so those exercises import without a how-to guide.
    val libraryId: String? = null,
)

@Serializable
data class WorkoutDto(val id: Long, val name: String)

@Serializable
data class WorkoutExerciseDto(
    val id: Long,
    val workoutId: Long,
    val exerciseId: Long,
    val targetSets: Int,
    val targetReps: Int? = null,
    val targetWeightKg: Double? = null,
    val targetDistanceM: Int? = null,
    val targetDurationSec: Int? = null,
    val sortOrder: Int,
    // Added in Fit; older files simply lack it and import with the Settings default.
    val restSeconds: Int? = null,
    // Added with cardio details; older files lack them.
    val targetSpeedKmh: Double? = null,
    val targetInclinePct: Double? = null,
)

@Serializable
data class SessionDto(
    val id: Long,
    val workoutId: Long? = null,
    val date: String,
    val status: SessionStatus,
    val startedAt: String,
    val completedAt: String? = null,
    // Added later; older files lack them.
    val notes: String? = null,
    val rpe: Double? = null,
    val title: String? = null,
    val source: String? = null,
)

@Serializable
data class SetDto(
    val id: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val setNumber: Int,
    val weightKg: Double? = null,
    val repsCompleted: Int? = null,
    val distanceM: Int? = null,
    val durationSec: Int? = null,
    val status: SetStatus,
    // Cardio details, added later; older files lack them.
    val speedKmh: Double? = null,
    val inclinePct: Double? = null,
    val avgHr: Int? = null,
    val kcal: Int? = null,
    val rpe: Double? = null,
)

fun BackupData.toFile(exportedAt: Instant, appVersion: String) = BackupFile(
    formatVersion = BACKUP_FORMAT_VERSION,
    exportedAt = exportedAt.toString(),
    appVersion = appVersion,
    exercises = exercises.map {
        ExerciseDto(
            it.id, it.name, it.type, it.cardioFixedDimension, it.fixedValue, it.level, it.distanceDisplayKm,
            it.weightIncrementKg, it.libraryId,
        )
    },
    workouts = workouts.map { WorkoutDto(it.id, it.name) },
    workoutExercises = workoutExercises.map {
        WorkoutExerciseDto(
            it.id, it.workoutId, it.exerciseId, it.targetSets, it.targetReps, it.targetWeightKg,
            it.targetDistanceM, it.targetDurationSec, it.sortOrder, it.restSeconds,
            it.targetSpeedKmh, it.targetInclinePct,
        )
    },
    sessions = sessions.map {
        SessionDto(
            it.id, it.workoutId, it.date.toString(), it.status, it.startedAt.toString(), it.completedAt?.toString(),
            it.notes, it.rpe, it.title, it.source,
        )
    },
    sets = sets.map {
        SetDto(
            it.id, it.sessionId, it.exerciseId, it.setNumber, it.weightKg, it.repsCompleted, it.distanceM, it.durationSec, it.status,
            it.speedKmh, it.inclinePct, it.avgHr, it.kcal, it.rpe,
        )
    },
    meals = lianji?.meals?.map {
        MealDto(it.id, it.date.toString(), it.meal, it.name, it.unit, it.qty, it.kcal, it.proteinG, it.carbsG, it.fatG, it.src)
    },
    bodyLogs = lianji?.bodyLogs?.map { BodyLogDto(it.date.toString(), it.weightKg, it.bodyFatPct, it.waistCm, it.steps, it.notes) },
    profile = lianji?.profile?.let {
        ProfileDto(it.sex, it.age, it.heightCm, it.goal, it.level, it.daysPerWeek, it.activity, it.equipment, it.injuries, it.notes)
    },
    coachNotes = lianji?.coachNotes?.map { CoachNoteDto(it.id, it.text, it.createdAt.toString()) },
    myFoods = myFoods?.map {
        MyFoodDto(it.id, it.name, it.foodGroup, it.aka, it.kcal, it.p, it.c, it.f, it.fiber, it.sugar, it.na, it.portions, it.createdAt, it.updatedAt)
    },
    progression = progression?.map { ProgressionDto(it.exerciseId, it.rule, it.repsMin, it.repsMax) },
    warmups = warmups?.map { WarmupDto(it.id, it.sessionId, it.exerciseId, it.position, it.weightKg, it.reps, it.done, it.auto) },
)

/** Throws [java.time.DateTimeException] if a date or instant string is malformed. */
fun BackupFile.toData() = BackupData(
    exercises = exercises.map {
        Exercise(
            it.id, it.name, it.type, it.cardioFixedDimension, it.fixedValue, it.level, it.distanceDisplayKm,
            it.weightIncrementKg, it.libraryId,
        )
    },
    workouts = workouts.map { Workout(it.id, it.name) },
    workoutExercises = workoutExercises.map {
        WorkoutExercise(
            it.id, it.workoutId, it.exerciseId, it.targetSets, it.targetReps, it.targetWeightKg,
            it.targetDistanceM, it.targetDurationSec, it.sortOrder, it.restSeconds,
            it.targetSpeedKmh, it.targetInclinePct,
        )
    },
    sessions = sessions.map {
        WorkoutSession(
            it.id, it.workoutId, LocalDate.parse(it.date), it.status,
            Instant.parse(it.startedAt), it.completedAt?.let(Instant::parse), it.notes, it.rpe, it.title, it.source,
        )
    },
    sets = sets.map {
        ExerciseSet(
            it.id, it.sessionId, it.exerciseId, it.setNumber, it.weightKg, it.repsCompleted, it.distanceM, it.durationSec, it.status,
            it.speedKmh, it.inclinePct, it.avgHr, it.kcal, it.rpe,
        )
    },
    lianji = if (meals == null && bodyLogs == null && profile == null && coachNotes == null) null else LianjiBackup(
        meals = meals.orEmpty().map {
            MealItem(it.id, LocalDate.parse(it.date), it.meal, it.name, it.unit, it.qty, it.kcal, it.proteinG, it.carbsG, it.fatG, it.src)
        },
        bodyLogs = bodyLogs.orEmpty().map {
            BodyLog(LocalDate.parse(it.date), it.weightKg, it.bodyFatPct, it.waistCm, it.steps, it.notes, modifiedAt = 0, dirty = true)
        },
        profile = profile?.let {
            Profile(1, it.sex, it.age, it.heightCm, it.goal, it.level, it.daysPerWeek, it.activity, it.equipment, it.injuries, it.notes,
                modifiedAt = 0, dirty = true)
        },
        coachNotes = coachNotes.orEmpty().map { CoachNote(it.id, it.text, Instant.parse(it.createdAt)) },
    ),
    myFoods = myFoods?.map {
        MyFood(it.id, it.name, it.group, it.aka, it.kcal, it.p, it.c, it.f, it.fiber, it.sugar, it.na, it.portions, it.createdAt, it.updatedAt)
    },
    progression = progression?.map { ExerciseProgression(it.exerciseId, it.rule, it.repsMin, it.repsMax) },
    warmups = warmups?.map { WarmupSet(it.id, it.sessionId, it.exerciseId, it.position, it.weightKg, it.reps, it.done, it.auto) },
)
