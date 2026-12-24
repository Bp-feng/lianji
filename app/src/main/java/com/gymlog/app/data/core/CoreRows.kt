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
import com.gymlog.app.data.lianji.TimedSet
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
    "ski-machine" to "滑雪机",
    "stair-climber" to "登山机",
    "air-bike" to "动感单车",
    "jump-rope" to "跳绳",
)

// Native additions. Keep the web snapshot and its first-match ordering unchanged.
val NATIVE_CARDIO = mapOf(
    "outdoor-run" to "跑步", "brisk-walk" to "快走", "outdoor-cycling" to "骑行",
    "lap-swimming" to "游泳", "freestyle-swim" to "自由泳", "breaststroke-swim" to "蛙泳",
    "hiking" to "徒步", "shadow-boxing" to "拳击", "step-jack" to "有氧操",
    "marching-in-place" to "原地踏步", "butt-kicks" to "原地后踢跑",
)
val APP_CARDIO = FIT_CARDIO + NATIVE_CARDIO

private fun round1(v: Double) = CoreFormat.jsRound(v * 10) / 10

/**
 * A finished workout, as the web's rowsToDocs makes it: exercises in the order their sets were
 * logged, strength ones under 练迹's names with their muscle group and their done sets that have
 * reps (with the App's set mark on workouts logged in the App), one cardio entry per done cardio
 * set. Timed holds are separate for the muscle map only (on the web they go into the notes). [sets] come
 * with when each last changed; [planName] is the name of the workout's plan, if it has one.
 */
fun coreWorkout(
    session: WorkoutSession,
    sets: List<TimedSet>,
    exercises: Map<Long, Exercise>,
    names: LianjiNames = LianjiNames.NONE,
    planName: String? = null,
): CoreWorkout {
    val fromFit = session.source != "web"
    val done = sets.filter { it.set.status != SetStatus.PENDING }
        .sortedWith(compareBy<TimedSet> { it.changedAt ?: 0L }.thenBy { it.set.setNumber })
    val strength = mutableListOf<CoreExercise>()
    val holds = mutableListOf<CoreHold>()
    val cardio = mutableListOf<CoreCardio>()
    for ((exerciseId, list) in done.map { it.set }.groupBy { it.exerciseId }) {
        val e = exercises[exerciseId] ?: continue
        val inOrder = list.sortedBy { it.setNumber }
        when (e.type) {
            ExerciseType.CARDIO -> inOrder.forEach { s ->
                val sec = s.durationSec ?: e.fixedValue.takeIf { e.cardioFixedDimension == CardioFixedDimension.TIME }
                val m = s.distanceM ?: e.fixedValue.takeIf { e.cardioFixedDimension == CardioFixedDimension.DISTANCE }
                cardio += CoreCardio(
                    type = e.libraryId?.let(APP_CARDIO::get) ?: e.name,
                    min = sec?.takeIf { it != 0 }?.let { round1(it / 60.0) },
                    speed = s.speedKmh,
                    km = m?.takeIf { it != 0 }?.let { CoreFormat.jsRound(it / 10.0) / 100 },
                    incline = s.inclinePct,
                    hr = s.avgHr?.toDouble(),
                    kcal = s.kcal?.toDouble(),
                    libraryId = e.libraryId,
                )
            }
            ExerciseType.TIMED -> inOrder.filter { (it.durationSec ?: 0) > 0 }.forEach {
                holds += CoreHold(e.name, e.libraryId, it.rpe, it.status.name)
            }
            ExerciseType.WEIGHT -> {
                val name = e.libraryId?.let(names.libName::get) ?: e.name
                val out = inOrder.filter { (it.repsCompleted ?: 0) > 0 }.map {
                    CoreSet(w = it.weightKg ?: 0.0, r = it.repsCompleted!!.toDouble(), rpe = it.rpe, fs = if (fromFit) it.status.name else null)
                }
                if (out.isNotEmpty()) strength += CoreExercise(name, names.libMap[name] ?: names.guessGroup(name) ?: "其他", out, e.libraryId)
            }
        }
    }
    val started = session.startedAt.toEpochMilli()
    val minutes = session.completedAt?.let { (it.toEpochMilli() - started) / 60_000 }?.toDouble()
    return CoreWorkout(
        date = session.date,
        title = session.title ?: planName ?: "",
        exercises = strength,
        holds = holds,
        cardio = cardio,
        duration = minutes,
        rpe = session.rpe,
        createdAt = started,
        src = if (fromFit) "fit" else null,
        sessionId = session.id,
    )
}

fun coreBody(b: BodyLog) = CoreBody(b.date, b.weightKg, b.bodyFatPct, b.waistCm, b.steps?.toDouble(), b.notes)

fun coreFood(m: MealItem) = CoreFood(m.meal, m.name, m.unit, m.qty, m.kcal, m.proteinG, m.carbsG, m.fatG)

fun coreProfile(p: Profile?) = CoreProfile(
    sex = p?.sex,
    age = p?.age?.toDouble(),
    height = p?.heightCm,
    goal = p?.goal,
    level = p?.level,
    days = p?.daysPerWeek?.toDouble(),
    activity = p?.activity,
    equipment = p?.equipment,
    injuries = p?.injuries,
    notes = p?.notes,
)

/** [meals] (in the order logged) as one entry per day, oldest day first. */
fun coreMealDays(meals: List<MealItem>): List<CoreMealDay> =
    meals.groupBy { it.date }.toSortedMap().map { (date, items) -> CoreMealDay(date, items.map(::coreFood)) }

/** Everything on the phone, ready for the rules. */
suspend fun LianjiDao.coreSource(
    names: LianjiNames,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): CoreSource {
    val exercises = exercises().associateBy { it.id }
    val plans = plans().associate { it.id to it.name }
    val setsBySession = doneSets().groupBy { it.set.sessionId }
    return CoreSource(
        workouts = finishedSessions().map { coreWorkout(it, setsBySession[it.id].orEmpty(), exercises, names, it.workoutId?.let(plans::get)) },
        body = bodyLogs().map(::coreBody),
        meals = coreMealDays(allMeals()),
        profile = coreProfile(profile()),
        today = today,
        zone = zone,
        names = names,
    )
}
