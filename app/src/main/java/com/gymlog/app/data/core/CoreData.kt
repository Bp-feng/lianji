package com.gymlog.app.data.core

import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.floor

// 练迹's rules ported from the web page's CORE block (网页版/fitness-tracker.html, lianjiCore). The
// data here is the page's view: workouts as documents with named exercises, the body log, food per
// day and the profile. Every function is checked against app/src/test/resources/golden/expected.json,
// which the page's own code produced (网页版/core-tests/golden.mjs), so the phone and the web page
// can't compute different numbers. Keep the JavaScript's quirks: they are what the web shows.

/** [fs]: the App's own mark for the set (EASY, HARD, PARTIAL, FAILED), on workouts logged in the App. */
data class CoreSet(val w: Double?, val r: Double?, val rpe: Double? = null, val fs: String? = null)

data class CoreExercise(
    val name: String, val group: String? = null, val sets: List<CoreSet>,
    /** Read-only local link, preserved even when a user has renamed the exercise. */
    val libraryId: String? = null,
)

/** A completed isometric set, kept separate from reps and the web statistics. */
data class CoreHold(val name: String, val libraryId: String?, val rpe: Double?, val status: String)

data class CoreCardio(
    val type: String?,
    val min: Double? = null,
    val speed: Double? = null,
    val km: Double? = null,
    val incline: Double? = null,
    val hr: Double? = null,
    val kcal: Double? = null,
    /** Two different machines can have the same generic cardio name. */
    val libraryId: String? = null,
)

data class CoreWorkout(
    val date: LocalDate,
    val title: String? = null,
    val exercises: List<CoreExercise> = emptyList(),
    val cardio: List<CoreCardio> = emptyList(),
    val duration: Double? = null,
    val rpe: Double? = null,
    val createdAt: Long? = null,
    /** "fit" for a workout logged in the App. */
    val src: String? = null,
    val notes: String? = null,
    /** The phone's own id, so the 总览 can open it; null for workouts that aren't on the phone. */
    val sessionId: Long? = null,
    val holds: List<CoreHold> = emptyList(),
)

data class CoreBody(
    val date: LocalDate,
    val weight: Double? = null,
    val bodyFat: Double? = null,
    val waist: Double? = null,
    val steps: Double? = null,
    val notes: String? = null,
)

/** One food: [kcal] and macros per serving, [qty] servings. */
data class CoreFood(
    val meal: String?,
    val name: String?,
    val unit: String? = null,
    val qty: Double? = null,
    val kcal: Double? = null,
    val p: Double? = null,
    val c: Double? = null,
    val f: Double? = null,
)

data class CoreMealDay(val date: LocalDate, val items: List<CoreFood>)

data class CoreProfile(
    val sex: String? = null,
    val age: Double? = null,
    val height: Double? = null,
    val goal: String? = null,
    val level: String? = null,
    val days: Double? = null,
    val activity: String? = null,
    val equipment: String? = null,
    val injuries: String? = null,
    val notes: String? = null,
)

/**
 * Everything the rules read, plus "today" and the time zone. Dates are local calendar days; the
 * page measures some spans in milliseconds between local midnights, so the zone matters around
 * daylight-saving changes (see [dayFraction]).
 */
class CoreSource(
    workouts: List<CoreWorkout>,
    body: List<CoreBody>,
    val meals: List<CoreMealDay>,
    val profile: CoreProfile,
    val today: LocalDate,
    val zone: ZoneId = ZoneId.systemDefault(),
    /** Exercise names and groups; the rules that look at exercises need the real ones (LianjiNames.load). */
    val names: LianjiNames = LianjiNames.NONE,
) {
    /** Newest first; the same day by creation time, newest first (the page's W()). */
    val workouts: List<CoreWorkout> =
        workouts.sortedWith(compareByDescending<CoreWorkout> { it.date }.thenByDescending { it.createdAt ?: 0L })

    /** Oldest first (the page's B()). */
    val body: List<CoreBody> = body.sortedBy { it.date }

    /** Whole days from [a] to [b] (the page's daysBetween). */
    fun daysBetween(a: LocalDate, b: LocalDate): Long = ChronoUnit.DAYS.between(a, b)

    /** Days between two local midnights as the page measures them: ms / 86 400 000, so 0.958… across a DST change. */
    fun dayFraction(a: LocalDate, b: LocalDate): Double =
        Duration.between(a.atStartOfDay(zone), b.atStartOfDay(zone)).toMillis() / 864e5
}

object CoreFormat {
    private val symbols = DecimalFormatSymbols(Locale.ROOT).apply { groupingSeparator = ','; decimalSeparator = '.' }

    /** Italian writes 2.070 and 3,3: "2,070 kcal" would read as two kcal. */
    private val italianSymbols = DecimalFormatSymbols(Locale.ROOT).apply { groupingSeparator = '.'; decimalSeparator = ',' }

    /** JavaScript's Math.round: halves go up, also for negatives. */
    fun jsRound(x: Double): Double = floor(x + 0.5)

    /** The page's fmt: zh-CN grouping, at most [d] decimals (halves away from zero), — when there is no number. Italian separators in Italian. */
    fun fmt(n: Double?, d: Int = 1): String = format(n, d, if (appLang == Lang.IT) italianSymbols else symbols)

    /** [fmt] with a decimal point whatever the language: for text that is stored (a meal's unit) or typed into again. */
    fun fmtStored(n: Double?, d: Int = 1): String = format(n, d, symbols)

    private fun format(n: Double?, d: Int, symbols: DecimalFormatSymbols): String {
        if (n == null || !n.isFinite()) return "—"
        val v = BigDecimal.valueOf(n).setScale(d, RoundingMode.HALF_UP)
        val f = DecimalFormat(if (d > 0) "#,##0." + "#".repeat(d) else "#,##0", symbols)
        f.roundingMode = RoundingMode.HALF_UP
        return f.format(v)
    }

    fun fmtInt(n: Double?): String = fmt(jsRound(n?.takeIf { it.isFinite() } ?: 0.0), 0)

    fun r10(x: Double) = jsRound(x / 10) * 10
    fun r5(x: Double) = jsRound(x / 5) * 5

    /** One decimal, never negative; 0 when there is no number (the page's r1). */
    fun r1(v: Double?): Double = if (v == null || !v.isFinite()) 0.0 else maxOf(0.0, jsRound(v * 10) / 10)

    /** A number from what a user or the AI wrote: "12,5" counts as 12.5; anything else null (the page's num). */
    fun num(v: Any?): Double? = when (v) {
        null -> null
        is Number -> v.toDouble().takeIf { it.isFinite() }
        is String -> if (v.isEmpty()) null else v.replaceFirst(',', '.').trim().let { s -> if (s.isEmpty()) 0.0 else s.toDoubleOrNull() }
            ?.takeIf { it.isFinite() }
        else -> null
    }
}
