package com.gymlog.app.data.muscles

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * How tired each muscle is now, after openGym's recovery model (frontend/src/lib/recovery.ts and
 * recovery-view.js, AGPL-3.0; see NOTICE.md). A workout leaves each muscle its hard sets (a primary
 * mover's set counts 1, a supporting one 0.4; at most 12 a workout, past which more sets add no
 * growth); 8 of them are one unit. The units fade with the muscle's own half-life (24, 30 or 48 h)
 * and add up, and 1 − e^−x turns the total into a level from 0 to 1. A workout counts more when it
 * is more than the muscle is used to (this week's sets against the last four weeks', at most
 * double, at least half). Below 0.25 a muscle is ready, up to 0.5 recovering, above that tired.
 *
 * 练迹's sets carry no reps in reserve: a set's effort is read from its RPE when there is one
 * (10 − RPE in reserve), else 吃力 and 没做完 count as close to failure and the rest in full, as
 * openGym counts a set whose effort it can't tell.
 */

/** One workout as the model reads it: when, and its hard sets per region (already capped). */
data class MuscleLoad(val atMs: Long, val sets: Map<String, Double>)

const val SETS_PER_UNIT = 8.0
const val MAX_SETS_PER_SESSION = 12.0
const val CARDIO_MINUTES_PER_SET = 30.0
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
const val SCAN_DAYS = 30
private const val ACUTE_DAYS = 7
private const val CHRONIC_DAYS = 28
private const val NOVICE_WEEKLY_SETS = 4.0
private const val HARD_RIR = 3.0
private const val RIR_FLOOR = 0.3

const val READY_BELOW = 0.25
const val RECOVERING_BELOW = 0.5

enum class Fatigue { READY, RECOVERING, TIRED }

fun fatigueState(v: Double): Fatigue = when {
    v < READY_BELOW -> Fatigue.READY
    v <= RECOVERING_BELOW -> Fatigue.RECOVERING
    else -> Fatigue.TIRED
}

/** What a done set counts: 1 within 3 reps of failure, down to 0.3 six or more away. */
fun setEffort(rpe: Double?, status: String?): Double {
    val rir = rpe?.takeIf { it in 1.0..10.0 }?.let { 10 - it } ?: when (status) {
        "HARD" -> 1.0
        "FAILED", "PARTIAL" -> 0.0
        else -> null
    }
    if (rir == null || rir <= HARD_RIR) return 1.0
    if (rir >= 6) return RIR_FLOOR
    return 1 - (1 - RIR_FLOOR) * (rir - HARD_RIR) / (6 - HARD_RIR)
}

/**
 * A workout's load: for each exercise its region weights and the effort of each done set (a cardio
 * row: its minutes / 30). Capped at [MAX_SETS_PER_SESSION] per region.
 */
fun sessionLoad(atMs: Long, exercises: List<Pair<Map<String, Double>, List<Double>>>): MuscleLoad {
    val sums = HashMap<String, Double>()
    for ((weights, sets) in exercises) {
        val n = sets.sum()
        if (n <= 0) continue
        weights.forEach { (slug, w) -> sums[slug] = (sums[slug] ?: 0.0) + n * w }
    }
    return MuscleLoad(atMs, sums.mapValues { min(it.value, MAX_SETS_PER_SESSION) }.filterValues { it > 0 })
}

private fun halfLifeMs(slug: String) = (regionOf(slug)?.halfLifeHours ?: 30) * HOUR

/** Every region's level now, 0 (fresh) to below 1, from [loads] of the last [SCAN_DAYS] days. */
fun fatigueOf(loads: List<MuscleLoad>, nowMs: Long): Map<String, Double> {
    val pool = loads.filter { it.atMs <= nowMs && it.atMs > nowMs - (SCAN_DAYS + CHRONIC_DAYS) * DAY }.sortedBy { it.atMs }
    val events = HashMap<String, MutableList<Pair<Long, Double>>>()
    pool.forEachIndexed { i, s ->
        if (s.atMs <= nowMs - SCAN_DAYS * DAY) return@forEachIndexed
        for ((slug, sets) in s.sets) {
            var acute = 0.0
            var chronic = 0.0
            for (j in 0..i) {
                val age = s.atMs - pool[j].atMs
                if (age < 0 || age > CHRONIC_DAYS * DAY) continue
                val v = pool[j].sets[slug] ?: 0.0
                if (age <= ACUTE_DAYS * DAY) acute += v
                chronic += v
            }
            val gain = ((acute + NOVICE_WEEKLY_SETS) / (chronic / 4 + NOVICE_WEEKLY_SETS)).coerceIn(0.5, 2.0)
            events.getOrPut(slug) { mutableListOf() } += s.atMs to sets / SETS_PER_UNIT * gain
        }
    }
    return REGIONS.associate { r ->
        val list = events[r.slug].orEmpty()
        var v = 0.0
        var last = list.firstOrNull()?.first ?: nowMs
        for ((at, x) in list) {
            v *= 0.5.pow((at - last).toDouble() / halfLifeMs(r.slug))
            v += x
            last = at
        }
        v *= 0.5.pow(max(0L, nowMs - last).toDouble() / halfLifeMs(r.slug))
        r.slug to (1 - exp(-v))
    }
}

/** How long until a muscle at level [v] is ready again with no more training; null if it is. */
fun msUntilReady(v: Double, slug: String): Long? {
    if (!(v > READY_BELOW)) return null
    val v0 = -ln(1 - min(v, 1 - 1e-9))
    return max(0.0, halfLifeMs(slug) * log2(v0 / -ln(1 - READY_BELOW))).toLong()
}

/** The tired and recovering muscles and when each is ready, soonest first. */
data class ReadyAt(val slug: String, val ms: Long, val state: Fatigue)

fun readyTimes(fatigue: Map<String, Double>): List<ReadyAt> =
    fatigue.mapNotNull { (slug, v) -> msUntilReady(v, slug)?.takeIf { it > 0 }?.let { ReadyAt(slug, it, fatigueState(v)) } }
        .sortedWith(compareBy<ReadyAt> { it.ms }.thenBy { it.slug })

/** Hard sets per region over the last [days] days, unscaled: the week's balance. */
fun setsOver(loads: List<MuscleLoad>, nowMs: Long, days: Int = 7): Map<String, Double> {
    val out = HashMap<String, Double>()
    loads.filter { it.atMs <= nowMs && it.atMs > nowMs - days * DAY }
        .forEach { l -> l.sets.forEach { (k, v) -> out[k] = (out[k] ?: 0.0) + v } }
    return out
}
