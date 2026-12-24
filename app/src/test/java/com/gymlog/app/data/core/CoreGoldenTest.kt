package com.gymlog.app.data.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

/**
 * The Kotlin port against what the web page's own code computed for the fictional fixtures
 * (golden/expected.json, made by 网页版/core-tests/golden.mjs in Europe/Rome). Numbers must agree to
 * 1e-9 (relative), text exactly. When the page's rules change, regenerate expected.json and this
 * test says what to port.
 */
class CoreGoldenTest {
    private val golden = Json.parseToJsonElement(File("src/test/resources/golden/expected.json").readText()).jsonObject
    private val zone = ZoneId.of(golden.getValue("timezone").jsonPrimitive.content)
    private val names = LianjiNames.parse(File("src/main/assets/lianji-names.json").readText())

    // ---------------------------------------------------------------- fixture -> page data

    private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.list(k: String) = (this[k] as? JsonArray)?.map { it.jsonObject } ?: emptyList()
    private fun date(s: String?) = LocalDate.parse(s!!)

    private fun source(fx: JsonObject): CoreSource {
        val p = fx.getValue("profile").jsonObject
        return CoreSource(
            workouts = fx.list("workouts").map { w ->
                CoreWorkout(
                    date = date(w.s("date")),
                    title = w.s("title"),
                    exercises = w.list("exercises").map { e ->
                        CoreExercise(e.s("name") ?: "", e.s("group"), e.list("sets").map { CoreSet(it.d("w"), it.d("r"), it.d("rpe"), it.s("fs")) })
                    },
                    cardio = w.list("cardio").map { CoreCardio(it.s("type"), it.d("min"), it.d("speed"), it.d("km"), it.d("incline"), it.d("hr"), it.d("kcal")) },
                    duration = w.d("duration"),
                    rpe = w.d("rpe"),
                    createdAt = (w["createdAt"] as? JsonPrimitive)?.longOrNull,
                    notes = w.s("notes"),
                )
            },
            body = fx.list("body").map { CoreBody(date(it.s("date")), it.d("weight"), it.d("bodyFat"), it.d("waist"), it.d("steps"), it.s("notes")) },
            meals = fx.list("meals").map { m ->
                CoreMealDay(date(m.s("date")), m.list("items").map {
                    CoreFood(it.s("meal"), it.s("name"), it.s("unit"), it.d("qty"), it.d("kcal"), it.d("p"), it.d("c"), it.d("f"))
                })
            },
            profile = CoreProfile(
                p.s("sex"), p.d("age"), p.d("height"), p.s("goal"), p.s("level"), p.d("days"), p.s("activity"),
                p.s("equipment"), p.s("injuries"), p.s("notes"),
            ),
            today = date(fx.s("today")),
            zone = zone,
            names = names,
        )
    }

    // ---------------------------------------------------------------- results -> the page's JSON

    private fun n(v: Double) = JsonPrimitive(v)

    private fun json(k: CardioKcal?): JsonElement = k?.let {
        buildJsonObject {
            put("gross", it.gross); put("net", it.net); put("min", it.min); put("method", it.method)
            it.own?.let { o -> put("own", o) }
            it.assumed?.let { a -> put("assumed", a) }
        }
    } ?: JsonNull

    private fun json(e: WorkoutEnergy) = buildJsonObject {
        put("kcal", e.kcal)
        put("parts", buildJsonArray {
            e.parts.forEach { p ->
                add(buildJsonObject { put("name", p.name); put("min", p.min); put("kcal", p.kcal); p.own?.let { put("own", it) } })
            }
        })
    }

    private fun json(e: DayEnergy): JsonElement = if (e.missing.isNotEmpty()) {
        buildJsonObject { put("missing", JsonArray(e.missing.map { JsonPrimitive(it) })) }
    } else {
        buildJsonObject {
            put("kg", e.kg); put("bmr", e.bmr); put("neat", e.neat); put("ex", json(e.ex)); put("total", e.total)
            put("method", e.method); put("neatNote", e.neatNote); put("missing", JsonArray(emptyList()))
        }
    }

    private fun json(a: AdaptiveTdee?): JsonElement =
        a?.let { buildJsonObject { put("tdee", it.tdee); put("avgIn", it.avgIn); put("n", it.n); put("slopeWk", it.slopeWk) } } ?: JsonNull

    private fun json(t: IntakeTarget) = buildJsonObject { put("lo", t.lo); put("hi", t.hi); put("clamped", t.clamped); put("wk", t.wk) }

    private fun json(i: Intake) = buildJsonObject { put("kcal", i.kcal); put("p", i.p); put("c", i.c); put("f", i.f) }

    // ---------------------------------------------------------------- comparison

    private fun same(path: String, want: JsonElement, got: JsonElement, errors: MutableList<String>) {
        when {
            want is JsonObject && got is JsonObject -> (want.keys + got.keys).forEach { k ->
                same("$path.$k", want[k] ?: JsonNull, got[k] ?: JsonNull, errors)
            }
            want is JsonArray && got is JsonArray -> {
                if (want.size != got.size) errors += "$path: ${want.size} items, got ${got.size}"
                else want.indices.forEach { same("$path[$it]", want[it], got[it], errors) }
            }
            want is JsonPrimitive && got is JsonPrimitive && !want.isString && !got.isString &&
                want.doubleOrNull != null && got.doubleOrNull != null -> {
                val a = want.doubleOrNull!!
                val b = got.doubleOrNull!!
                if (abs(a - b) > 1e-9 * max(1.0, abs(a))) errors += "$path: $a, got $b"
            }
            want is JsonPrimitive && got is JsonPrimitive && want.booleanOrNull != null && !want.isString ->
                if (want.booleanOrNull != got.booleanOrNull) errors += "$path: $want, got $got"
            else -> if (want != got) errors += "$path: $want, got $got"
        }
    }

    private fun check(errors: List<String>) {
        if (errors.isNotEmpty()) fail(errors.size.toString() + " differences:\n" + errors.take(25).joinToString("\n"))
    }

    // ---------------------------------------------------------------- the tests

    private val fixtures get() = golden.getValue("fixtures").jsonArray.map { it.jsonObject }

    /** The fixtures' data, for LanguageTest. */
    internal fun sources() = fixtures.map { source(it.getValue("input").jsonObject) }

    @Test
    fun `energy, intake and food lists match the web page for every fixture`() {
        val errors = mutableListOf<String>()
        for (g in fixtures) {
            val name = g.getValue("name").jsonPrimitive.content
            val fx = g.getValue("input").jsonObject
            val out = g.getValue("output").jsonObject
            val src = source(fx)
            val today = src.today

            same("$name.energyWeek", out.getValue("energyWeek"), JsonArray(src.energyWeek().map {
                buildJsonObject { put("ds", it.ds.toString()); put("E", json(it.e)) }
            }), errors)
            same("$name.dayEnergyToday", out.getValue("dayEnergyToday"), json(src.dayEnergy(today)), errors)
            same("$name.adaptiveTDEE", out.getValue("adaptiveTDEE"), json(src.adaptiveTDEE()), errors)
            val base = src.tdeeBase()
            same("$name.tdeeBase", out.getValue("tdeeBase"), base?.let {
                buildJsonObject { put("avg", it.avg); put("formula", it.formula); put("ad", json(it.ad)); put("bmr", it.bmr); put("kg", it.kg) }
            } ?: JsonNull, errors)
            val goal = src.profile.goal
            same("$name.intake", out.getValue("intake"), base?.let {
                buildJsonObject {
                    put("target", json(intakeTarget(it.avg, it.bmr, goal)))
                    put("advice", intakeAdvice(it.avg, it.bmr, it.kg, goal))
                }
            } ?: JsonNull, errors)
            same("$name.cardio", out.getValue("cardio"), JsonArray(src.workouts.flatMap { w ->
                w.cardio.map { c ->
                    buildJsonObject {
                        put("date", w.date.toString())
                        // The item as the fixture wrote it: only the fields it has.
                        put("item", buildJsonObject {
                            c.type?.let { put("type", it) }
                            mapOf("min" to c.min, "speed" to c.speed, "km" to c.km, "incline" to c.incline, "hr" to c.hr, "kcal" to c.kcal)
                                .forEach { (k, v) -> v?.let { put(k, it) } }
                        })
                        put("met", cardioMET(c))
                        put("kcal", json(src.cardioKcal(c, src.weightOn(w.date))))
                    }
                }
            }), errors)
            same("$name.workoutEnergy", out.getValue("workoutEnergy"), JsonArray(src.workouts.map { w ->
                val e = src.workoutEnergy(w, src.weightOn(w.date) ?: 70.0)
                buildJsonObject {
                    put("date", w.date.toString())
                    w.title?.let { put("title", it) }
                    put("kcal", e.kcal)
                    put("parts", json(e).getValue("parts"))
                }
            }), errors)
            same("$name.dayIntakeToday", out.getValue("dayIntakeToday"), json(src.dayIntake(today)), errors)
            same("$name.frequentFoods", out.getValue("frequentFoods"), JsonArray(src.frequentFoods().map {
                buildJsonObject { put("name", it.name); put("unit", it.unit); put("kcal", it.kcal); put("p", it.p); put("c", it.c); put("f", it.f); put("n", it.n) }
            }), errors)
        }
        check(errors)
    }

    private fun json(s: CoreSet) = buildJsonObject {
        s.w?.let { put("w", it) }
        s.r?.let { put("r", it) }
        s.rpe?.let { put("rpe", it) }
        s.fs?.let { put("fs", it) }
    }

    private fun json(p: LiftPoint) = buildJsonObject {
        put("date", p.date.toString()); put("age", p.age); put("e1", p.e1); put("set", json(p.set)); put("topW", p.topW)
    }

    private fun json(m: Map<String, Int>) = buildJsonObject { m.forEach { (k, v) -> put(k, v) } }

    @Test
    fun `the overview's weeks, groups, lifts and tips match the web page for every fixture`() {
        val errors = mutableListOf<String>()
        for (g in fixtures) {
            val name = g.getValue("name").jsonPrimitive.content
            val out = g.getValue("output").jsonObject
            val src = source(g.getValue("input").jsonObject)

            same("$name.weekly", out.getValue("weekly"), JsonArray(src.weekly(12).map { w ->
                buildJsonObject {
                    put("start", w.start.toString()); put("key", w.start.toString()); put("vol", w.vol); put("sessions", w.sessions)
                    put("cardio", w.cardio); put("sets", json(w.sets)); put("current", w.current)
                }
            }), errors)
            // Groups in the order first met, as the page's object has them (the tips list them in that order).
            val gs = src.groupSets(7)
            same("$name.groupSets7", out.getValue("groupSets7"), json(gs), errors)
            if (out.getValue("groupSets7").jsonObject.keys.toList() != gs.keys.toList()) errors += "$name.groupSets7 order: ${gs.keys}"
            same("$name.sumVol", out.getValue("sumVol"), buildJsonObject { put("last7", src.sumVol(0, 6)); put("prev7", src.sumVol(7, 13)) }, errors)
            same("$name.lifts", out.getValue("lifts"), JsonArray(src.liftData().map { l ->
                val sm = liftSummary(l)
                buildJsonObject {
                    put("name", l.name)
                    put("ss", JsonArray(l.ss.map { json(it) }))
                    put("summary", buildJsonObject {
                        put("cur", json(sm.cur)); put("prev", sm.prev); put("delta", sm.delta); put("last", json(sm.last))
                    })
                }
            }), errors)
            same("$name.workoutLines", out.getValue("workoutLines"), JsonArray(src.workouts.map { JsonPrimitive(src.workoutLine(it)) }), errors)
            same("$name.tips", out.getValue("tips"), JsonArray(src.computeTips().map { t ->
                buildJsonObject { put("lv", t.lv); put("t", t.t); put("d", t.d); t.href?.let { put("href", it) } }
            }), errors)
        }
        check(errors)
    }

    @Test
    fun `names, groups, 1RM and set lines match the page's helpers`() {
        cases.getValue("canonName").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            assertEquals(c.toString(), want.jsonPrimitive.content, names.canon(input.jsonPrimitive.content))
        }
        cases.getValue("guessGroup").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            assertEquals(c.toString(), (want as? JsonPrimitive)?.contentOrNull, names.guessGroup(input.jsonPrimitive.content))
        }
        cases.getValue("e1rm").jsonArray.forEach { c ->
            val (w, r, want) = c.jsonArray.map { it.jsonPrimitive.doubleOrNull!! }
            assertEquals(c.toString(), want, e1rm(w, r), 1e-9)
        }
        fun set(o: JsonObject) = CoreSet(o.d("w"), o.d("r"), o.d("rpe"), o.s("fs"))
        cases.getValue("setE1").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            assertEquals(c.toString(), want.jsonPrimitive.doubleOrNull!!, setE1(set(input.jsonObject)), 1e-9)
        }
        cases.getValue("fmtSets").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            assertEquals(c.toString(), want.jsonPrimitive.content, fmtSets(input.jsonArray.map { set(it.jsonObject) }))
        }
    }

    private val cases get() = golden.getValue("cases").jsonObject

    @Test
    fun `formatting matches the page`() {
        cases.getValue("fmt").jsonArray.forEach { c ->
            val (v, d, want) = c.jsonArray
            assertEquals(c.toString(), want.jsonPrimitive.content, CoreFormat.fmt((v as? JsonPrimitive)?.doubleOrNull, d.jsonPrimitive.content.toInt()))
        }
    }

    @Test
    fun `intake targets match the page`() {
        val errors = mutableListOf<String>()
        cases.getValue("intakeTarget").jsonArray.forEachIndexed { i, c ->
            val a = c.jsonArray
            same("intakeTarget[$i]", a[3], json(intakeTarget(a[0].jsonPrimitive.doubleOrNull!!, a[1].jsonPrimitive.doubleOrNull!!, a[2].jsonPrimitive.content)), errors)
        }
        check(errors)
    }

    /** A JSON value as the Kotlin side receives it from the AI. */
    private fun value(e: JsonElement?): Any? = when {
        e == null || e is JsonNull -> null
        e is JsonPrimitive && e.isString -> e.content
        e is JsonPrimitive -> e.booleanOrNull ?: e.doubleOrNull
        else -> e.toString()
    }

    @Test
    fun `meal names and AI food items are cleaned up like on the page`() {
        cases.getValue("splitMealName").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            val (name, meal) = splitMealName(input.jsonPrimitive.content)
            assertEquals(c.toString(), want.jsonObject.getValue("name").jsonPrimitive.content, name)
            assertEquals(c.toString(), (want.jsonObject["meal"] as? JsonPrimitive)?.contentOrNull, meal)
        }
        cases.getValue("normMeal").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            assertEquals(c.toString(), (want as? JsonPrimitive)?.contentOrNull, normMeal(input.jsonPrimitive.content))
        }
        val errors = mutableListOf<String>()
        cases.getValue("normFood").jsonArray.forEachIndexed { i, c ->
            val (input, want) = c.jsonArray
            val o = input.jsonObject
            val f = normFood(value(o["name"]), value(o["unit"]), value(o["kcal"]), value(o["p"]), value(o["c"]), value(o["f"]), value(o["meal"]))
            same("normFood[$i]", want, buildJsonObject {
                put("name", f.name); put("unit", f.unit); put("kcal", f.kcal); put("p", f.p); put("c", f.c); put("f", f.f); put("meal", f.meal)
            }, errors)
        }
        check(errors)
    }

    private fun json(e: PlanLift) = buildJsonObject {
        put("name", e.name); put("sets", e.sets); put("reps", e.reps); put("weightKg", e.weightKg)
        put("durationSec", e.durationSec); put("restSeconds", e.restSeconds); put("note", e.note)
    }

    private fun json(d: PlanDay) = buildJsonObject {
        put("name", d.name)
        put("exercises", JsonArray(d.exercises.map { json(it) }))
        put("cardio", JsonArray(d.cardio.map { c -> buildJsonObject { put("name", c.name); put("min", c.min); put("speed", c.speed); put("incline", c.incline) } }))
        put("cardioNote", d.cardioNote)
    }

    private fun json(i: PlanItem) = buildJsonObject {
        put("name", i.name); put("libraryId", i.libraryId); put("sets", i.sets); put("reps", i.reps); put("weightKg", i.weightKg)
        put("durationSec", i.durationSec); put("restSeconds", i.restSeconds)
        if (i.cardioMin != null) { put("cardioMin", i.cardioMin); put("speedKmh", i.speedKmh); put("inclinePct", i.inclinePct) }
    }

    @Test
    fun `the AI's plans are cleaned up and saved for the App like on the page`() {
        val errors = mutableListOf<String>()
        val answers = cases.getValue("normFitPlans").jsonArray.map { it.jsonArray[0] }
        cases.getValue("normFitPlans").jsonArray.forEachIndexed { i, c ->
            same("normFitPlans[$i]", c.jsonArray[1], JsonArray(normFitPlans(c.jsonArray[0], names).map { json(it) }), errors)
        }
        cases.getValue("fitPlanFile").jsonArray.forEachIndexed { i, want ->
            val got = fitPlanFile(normFitPlans(answers[i], names), names)
            same("fitPlanFile[$i]", want, JsonArray(got.map { p -> buildJsonObject { put("name", p.name); put("exercises", JsonArray(p.items.map { json(it) })) } }), errors)
        }
        check(errors)
        // In the page's order: 动感单车 is the bike's name for two machines, and the first one counts.
        val cardio = cases.getValue("lj2fitCardio").jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.content }
        assertEquals(cardio, LJ2FIT_CARDIO.toList())
    }

    @Test
    fun `a chat is cut to what is sent like on the page`() {
        cases.getValue("chatTurns").jsonArray.forEach { c ->
            val (input, want) = c.jsonArray
            val history = (input as? JsonArray)?.mapNotNull { m ->
                val o = m as? JsonObject ?: return@mapNotNull null
                val role = (o["role"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
                val content = (o["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
                com.gymlog.app.data.ai.ChatMessage(role, content, (o["note"] as? JsonPrimitive)?.contentOrNull)
            } ?: emptyList()
            val wanted = want.jsonArray.map { it.jsonObject.s("role")!! to it.jsonObject.s("content")!! }
            assertEquals(c.toString(), wanted, com.gymlog.app.data.ai.chatTurns(history))
        }
    }
}
