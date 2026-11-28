package com.gymlog.app.data.core

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.LianjiDao
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile
import java.time.LocalDate
import java.time.ZoneId

// The phone's tables as 练迹's rules read them: the same conversion as the web's rowsToDocs (in the
// CORE block), from the Room rows instead of the cloud's. What the web reads from a cloud column the
// phone doesn't keep comes from what it was made of: a workout's minutes from its start and end (the
// app sends duration_min that way, and the web sets completed_at from its minutes).

/**
 * Library ids of cardio machines and the names 练迹 gives them (CORE's FIT_CARDIO). The energy rules
 * look the name up for its MET. CoreRowsTest checks this against the CORE block.
 */
val FIT_CARDIO = mapOf(
    "treadmill-run" to "跑步机",
    "treadmill-incline-walk" to "爬坡",
    "elliptical" to "椭圆机",
    "stationary-bike" to "动感单车",
    "rowing-machine" to "划船机",
    "stair-climber" to "登山机",
    "air-bike" to "动感单车",
    "jump-rope" to "跳绳",
)

private fun round1(v: Double) = CoreFormat.jsRound(v * 10) / 10

/**
 * A finished workout: strength exercises with their done sets that have reps, one cardio entry per
 * done cardio set. Timed holds count for nothing here (on the web they only go into the notes).
 * Strength names are the phone's own; nothing that reads names uses this yet (the 总览 will).
 */
fun coreWorkout(session: WorkoutSession, sets: List<ExerciseSet>, exercises: Map<Long, Exercise>): CoreWorkout {
    val done = sets.filter { it.status != SetStatus.PENDING }
    val strength = mutableListOf<CoreExercise>()
    val cardio = mutableListOf<CoreCardio>()
    for ((exerciseId, list) in done.groupBy { it.exerciseId }) {
        val e = exercises[exerciseId] ?: continue
        val inOrder = list.sortedBy { it.setNumber }
        when (e.type) {
            ExerciseType.CARDIO -> inOrder.forEach { s ->
                val sec = s.durationSec ?: e.fixedValue.takeIf { e.cardioFixedDimension == CardioFixedDimension.TIME }
                val m = s.distanceM ?: e.fixedValue.takeIf { e.cardioFixedDimension == CardioFixedDimension.DISTANCE }
                cardio += CoreCardio(
                    type = e.libraryId?.let(FIT_CARDIO::get) ?: e.name,
                    min = sec?.takeIf { it != 0 }?.let { round1(it / 60.0) },
                    speed = s.speedKmh,
                    km = m?.takeIf { it != 0 }?.let { CoreFormat.jsRound(it / 10.0) / 100 },
                    incline = s.inclinePct,
                    hr = s.avgHr?.toDouble(),
                    kcal = s.kcal?.toDouble(),
                )
            }
            ExerciseType.TIMED -> Unit
            ExerciseType.WEIGHT -> {
                val out = inOrder.filter { (it.repsCompleted ?: 0) > 0 }
                    .map { CoreSet(w = it.weightKg ?: 0.0, r = it.repsCompleted!!.toDouble(), rpe = it.rpe) }
                if (out.isNotEmpty()) strength += CoreExercise(e.name, sets = out)
            }
        }
    }
    val started = session.startedAt.toEpochMilli()
    val minutes = session.completedAt?.let { (it.toEpochMilli() - started) / 60_000 }?.toDouble()
    return CoreWorkout(
        date = session.date,
        exercises = strength,
        cardio = cardio,
        duration = minutes,
        rpe = session.rpe,
        createdAt = started,
    )
}

fun coreBody(b: BodyLog) = CoreBody(b.date, b.weightKg, b.bodyFatPct, b.waistCm, b.steps?.toDouble())

fun coreFood(m: MealItem) = CoreFood(m.meal, m.name, m.unit, m.qty, m.kcal, m.proteinG, m.carbsG, m.fatG)

fun coreProfile(p: Profile?) = CoreProfile(
    sex = p?.sex,
    age = p?.age?.toDouble(),
    height = p?.heightCm,
    goal = p?.goal,
    level = p?.level,
    days = p?.daysPerWeek?.toDouble(),
    activity = p?.activity,
)

/** [meals] (in the order logged) as one entry per day, oldest day first. */
fun coreMealDays(meals: List<MealItem>): List<CoreMealDay> =
    meals.groupBy { it.date }.toSortedMap().map { (date, items) -> CoreMealDay(date, items.map(::coreFood)) }

/** Everything on the phone, ready for the rules. */
suspend fun LianjiDao.coreSource(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): CoreSource {
    val exercises = exercises().associateBy { it.id }
    val setsBySession = doneSets().groupBy { it.sessionId }
    return CoreSource(
        workouts = finishedSessions().map { coreWorkout(it, setsBySession[it.id].orEmpty(), exercises) },
        body = bodyLogs().map(::coreBody),
        meals = coreMealDays(allMeals()),
        profile = coreProfile(profile()),
        today = today,
        zone = zone,
    )
}
