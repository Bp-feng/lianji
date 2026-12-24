package com.gymlog.app.data.core

import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.num
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.max
import kotlin.math.min

// The AI's training plans (the plan task's answer), ported from the CORE block: normFitPlans cleans
// the answer up for the preview, fitPlanFile turns it into the plans saved for the App. CoreGoldenTest
// checks both against what the page's own code gives for the same answers.

/** A lift or a timed hold ([durationSec] instead of reps) in one day of the AI's plan. */
data class PlanLift(
    val name: String,
    val sets: Int,
    val reps: Int?,
    val weightKg: Double?,
    val durationSec: Int?,
    val restSeconds: Int?,
    val note: String,
)

data class PlanCardio(val name: String, val min: Int, val speed: Double?, val incline: Double?)

/** One day of the AI's plan; a rest day has neither lifts nor cardio. */
data class PlanDay(val name: String, val exercises: List<PlanLift>, val cardio: List<PlanCardio>, val cardioNote: String) {
    val restDay: Boolean get() = exercises.isEmpty() && cardio.isEmpty()
}

/**
 * One entry of a plan as saved for the App (fitPlanFile): a lift, a timed hold ([durationSec]) or
 * cardio ([cardioMin] minutes, with speed and incline). [libraryId] is the library entry 练迹 knows
 * the name as, if any.
 */
data class PlanItem(
    val name: String,
    val libraryId: String?,
    val sets: Int,
    val reps: Int?,
    val weightKg: Double?,
    val durationSec: Int?,
    val restSeconds: Int?,
    val cardioMin: Int? = null,
    val speedKmh: Double? = null,
    val inclinePct: Double? = null,
)

data class PlanSpec(val name: String, val items: List<PlanItem>)

/** Cardio names -> library id: the first id 练迹 gives each name (LJ2FIT_CARDIO). */
val LJ2FIT_CARDIO: Map<String, String> = buildMap { FIT_CARDIO.forEach { (id, name) -> if (name !in this) put(name, id) } }

/** A JSON value as JavaScript sees it: string, number (Double), boolean, or what String() makes of the rest. */
internal fun jsValue(e: JsonElement?): Any? = when (e) {
    null, is JsonNull -> null
    is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.doubleOrNull
    is JsonArray -> e.joinToString(",") { jsValue(it)?.let(::jsString) ?: "" }
    is JsonObject -> "[object Object]"
}

/** String(x||'') for a JSON value. */
private fun text(e: JsonElement?): String = jsValue(e)?.let(::jsString) ?: ""

private fun JsonElement?.field(k: String): JsonElement? = (this as? JsonObject)?.get(k)

private fun clampI(v: Double, a: Int, b: Int): Int = min(b.toDouble(), max(a.toDouble(), jsRound(v))).toInt()

/**
 * The plan task's answer, cleaned up as the page does (normFitPlans): at most 7 days with unique
 * names of up to 16 characters, at most 20 lifts and 4 cardio items a day, every number in range;
 * an exercise named twice in a day becomes one with the sets added; a hold ([names]) given reps
 * instead of seconds gets seconds.
 */
fun normFitPlans(answer: JsonElement?, names: LianjiNames): List<PlanDay> {
    val plans = answer.field("plans") as? JsonArray ?: return emptyList()
    val seen = HashSet<String>()
    return plans.take(7).mapNotNull { pl ->
        var name = text(pl.field("name")).trim().take(16)
        val items = mutableListOf<PlanLift>()
        (pl.field("exercises") as? JsonArray)?.take(20)?.forEach { e ->
            val nm = text(e.field("name")).trim().take(30)
            val sets = num(jsValue(e.field("sets")))
            val reps = num(jsValue(e.field("reps")))
            val counted = reps != null && reps > 0
            // A hold given reps instead of seconds: reps that can be seconds are taken as such, else 30 s.
            val dur = num(jsValue(e.field("durationSec")))?.takeIf { it > 0 }
                ?: if (counted && names.canon(nm) in names.timed) reps.takeIf { it >= 10 } ?: 30.0 else null
            val w = num(jsValue(e.field("weightKg")))
            val rest = num(jsValue(e.field("restSeconds")))
            val timed = dur != null
            if (nm.isEmpty() || sets == null || sets <= 0 || !(timed || counted)) return@forEach
            val item = PlanLift(
                name = nm,
                sets = clampI(sets, 1, 20),
                reps = if (timed) null else clampI(reps!!, 1, 100),
                weightKg = if (timed) null else w?.takeIf { it in 0.0..1000.0 }?.let { jsRound(it * 4) / 4 },
                durationSec = dur?.let { clampI(it, 5, 3600) },
                restSeconds = rest?.takeIf { it >= 0 }?.let { clampI(it, 0, 900) },
                note = text(e.field("note")).trim().take(40),
            )
            val at = items.indexOfFirst { it.name == item.name }
            if (at >= 0) {
                val same = items[at]
                items[at] = same.copy(
                    sets = min(20, same.sets + item.sets),
                    note = listOf(same.note, item.note).filter { it.isNotEmpty() }.joinToString("；").take(60),
                )
            } else {
                items += item
            }
        }
        if (name.isEmpty()) return@mapNotNull null
        var k = 2
        val base = name
        while (name in seen) name = "${base.take(13)} ${k++}"
        seen += name
        val cardio = (pl.field("cardio") as? JsonArray)?.take(4)?.mapNotNull { c ->
            val nm = text(c.field("name")).trim().take(12)
            val mi = num(jsValue(c.field("min")))
            val sp = num(jsValue(c.field("speed")))
            val inc = num(jsValue(c.field("incline")))
            if (nm.isEmpty() || mi == null || mi <= 0) return@mapNotNull null
            PlanCardio(
                name = nm,
                min = clampI(mi, 5, 300),
                speed = sp?.takeIf { it > 0 && it <= 25 }?.let { jsRound(it * 10) / 10 },
                incline = inc?.takeIf { it >= -5 && it <= 30 }?.let { jsRound(it * 2) / 2 },
            )
        } ?: emptyList()
        val c = pl.field("cardio")
        val note = text(if (c is JsonPrimitive && c.isString) c else pl.field("cardioNote")).trim().take(80)
        PlanDay(name, items, cardio, note)
    }
}

/**
 * The plans saved for the App (fitPlanFile): rest days left out, each lift with its library id,
 * cardio after the lifts as one set of so many minutes.
 */
fun fitPlanFile(days: List<PlanDay>, names: LianjiNames): List<PlanSpec> = days.filter { !it.restDay }.map { pl ->
    PlanSpec(
        pl.name,
        pl.exercises.map { e -> PlanItem(e.name, names.libId[e.name], e.sets, e.reps, e.weightKg, e.durationSec, e.restSeconds) } +
            pl.cardio.map { c -> PlanItem(c.name, LJ2FIT_CARDIO[c.name], 1, null, null, null, null, c.min, c.speed, c.incline) },
    )
}
