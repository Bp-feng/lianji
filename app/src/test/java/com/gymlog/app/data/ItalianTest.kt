package com.gymlog.app.data

import com.gymlog.app.data.ai.AiProvider
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachTasks
import com.gymlog.app.data.core.CoreFormat
import com.gymlog.app.data.core.CoreGoldenTest
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.core.FoodLibrary
import com.gymlog.app.data.core.gramText
import com.gymlog.app.data.core.gramUnit
import com.gymlog.app.data.core.italianSource
import com.gymlog.app.data.core.servingText
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.ui.coach.checkFirst
import com.gymlog.app.ui.coach.coachSees
import com.gymlog.app.ui.coach.quickQuestions
import com.gymlog.app.ui.coach.tiers
import com.gymlog.app.ui.diet.dietSummary
import com.gymlog.app.ui.overview.autoTitle
import com.gymlog.app.ui.overview.energyCard
import com.gymlog.app.ui.overview.energyHow
import com.gymlog.app.ui.overview.groupBars
import com.gymlog.app.ui.overview.headerDate
import com.gymlog.app.ui.overview.liftRows
import com.gymlog.app.ui.overview.recentRows
import com.gymlog.app.ui.overview.stats
import com.gymlog.app.ui.overview.tips
import com.gymlog.app.ui.overview.volumeChart
import com.gymlog.app.ui.overview.weightChart
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** The app in Italian: what it says itself has no Chinese left in it, and isn't the English. */
class ItalianTest {
    private val before = Locale.getDefault()

    // Characters and punctuation.
    private val chinese = Regex("[\\u3000-\\u303f\\u3400-\\u9fff\\uff01-\\uff5e]")

    @Before
    fun italian() = Locale.setDefault(Locale.ITALY)

    @After
    fun back() = Locale.setDefault(before)

    private fun assertItalian(vararg said: Any?) = said.forEach { assertTrue("Chinese in: $it", !chinese.containsMatchIn(it.toString())) }

    @Test
    fun `the overview, the food page and the coach`() {
        for (src in CoreGoldenTest().sources()) {
            assertItalian(headerDate(src.today), stats(src), volumeChart(src), weightChart(src), liftRows(src), groupBars(src), coachSees(src))
            tips(src).forEach { assertItalian(it) }
            (0L..6L).map { src.today.minusDays(it) }.forEach { assertItalian(energyCard(src, it), dietSummary(src, it)) }
            // A workout's title is the user's own.
            recentRows(src).forEach { assertItalian(it.copy(title = "")) }
            src.workouts.forEach { assertItalian(autoTitle(src, it)) }
        }
        energyHow().forEach { assertItalian(it) }
        assertItalian(quickQuestions(), tiers(), checkFirst(1), checkFirst(2))
        listOf(
            null, "signed_out", "set_up_ai", "ai_off", "not_declared", "rate_limited", "session_expired", "refused", "empty_completion", "invalid_json",
            "prompt_too_large", "image_rejected", "no_balance", "network", "data_unavailable", "upstream_error", "bad_request",
            "truncated", "unfinished", "unreachable", "no_consent", "no_key", "key_rejected", "forbidden",
            "chatgpt_signed_out", "chatgpt_no_plan_use", "chatgpt_limit", "chatgpt_not_eligible", "chatgpt_not_signed_in", "chatgpt_declined",
            "chatgpt_other_account", "chatgpt_clock", "chatgpt_timeout", "chatgpt_no_browser",
        ).forEach { code ->
            assertItalian(CoachApi.message(code))
            AiProvider.entries.forEach { assertItalian(CoachApi.message(code, it.label)) }
        }
    }

    @Test
    fun `the date and the text in the code are Italian, not English`() {
        assertEquals("Venerdì 4 dicembre 2026", headerDate(LocalDate.parse("2026-12-04")))
        val italian = quickQuestions()
        Locale.setDefault(Locale.UK)
        assertNotEquals(quickQuestions(), italian)
    }

    @Test
    fun `numbers are written the Italian way, but stored units keep their point`() {
        assertEquals("2.070", CoreFormat.fmtInt(2070.0))
        assertEquals("3,3", CoreFormat.fmt(3.3))
        assertEquals("1,5 pezzi (75 g)", term("1.5 根（75 g）"))
        // What is saved with a meal, synced and read by the web page.
        assertEquals("1.5 根", servingText(1.5, "根"))
        assertEquals("7.5", gramText(7.5))
    }

    @Test
    fun `the AI is asked to answer in Italian`() {
        val day = LocalDate.parse("2026-12-04")
        val food = CoachTasks.food("una ciotola di riso", day).getValue("text").toString()
        assertTrue("in italiano" in food)
        assertTrue("in italiano" in CoachTasks.chat(listOf("user" to "Come sto andando?"), "quick", day).getValue("history").toString())
        // The function's own review is Chinese, so the review is asked for as a question, in Italian.
        val review = CoachTasks.review(day)
        assertEquals("\"chat\"", review.getValue("task").toString())
        assertTrue("I prossimi 7 giorni" in review.getValue("history").toString())
    }

    @Test
    fun `every food the app offers`() {
        FoodLibrary.parse(File("src/main/assets/foods.json").readText()).forEach { assertItalian(term(it.name), term(it.unit)) }
        val db = FoodDb.parse(File("src/main/assets/food-db.json").readText())
        registerFoodTerms(db.foods.associate { it.name to it.en }, db.foods.associate { it.name to it.it })
        db.groups.forEach { assertItalian(term(it)) }
        db.sources.forEach { assertTrue(it.it.isNotEmpty()); assertItalian(italianSource(it)) }
        db.foods.forEach { f ->
            assertTrue("no Italian for ${f.name}", f.it.isNotEmpty())
            assertItalian(term(f.name))
            f.portions.forEach { assertItalian(term(it.label), term(gramUnit(it.g * 2, it.label))) }
        }
        assertEquals("Uovo", term("鸡蛋"))
        assertEquals("2 pezzi (100 g)", term("2 个（100 g）"))
        assertEquals("½ pezzo (125 g)", term("半根（125 g）"))
        assertEquals("1 cucchiaio", term("1 汤匙"))
        assertEquals("150 g", term("150 g"))
    }

    @Test
    fun `every exercise in the library, with its how-to`() {
        val text = File("src/main/assets/library/exercises.json").readText()
        val zh = ExerciseLibrary.parse(text)
        val lib = ExerciseLibrary.parse(text, File("src/main/assets/library/guide-it.txt").readText())
        lib.categories.forEach { assertItalian(term(it.name)) }
        val names = mutableSetOf<String>()
        lib.entries.forEach { e ->
            val name = exerciseTerm(e.name)
            assertItalian(name)
            assertTrue("two exercises called $name", names.add(name))
            e.aliases.forEach { assertEquals(name, exerciseTerm(it)) }
            (e.equipment + e.primaryMuscles + e.secondaryMuscles).forEach { assertItalian(term(it)) }
            (e.steps + e.tips).forEach { assertItalian(it) }
            assertEquals("steps of ${e.id}", zh[e.id]!!.steps.size, e.steps.size)
            assertEquals("tips of ${e.id}", zh[e.id]!!.tips.size, e.tips.size)
        }
    }

    @Test
    fun `strings xml has the same texts and placeholders as the English`() {
        fun texts(dir: String) = Regex("<(string|plurals) name=\"(\\w+)\"([^>]*)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
            .findAll(File("src/main/res/$dir/strings.xml").readText())
            .filter { "translatable=\"false\"" !in it.groupValues[3] }
            .associate { it.groupValues[2] to it.groupValues[4] }
        val en = texts("values")
        val italian = texts("values-it")
        assertEquals(en.keys, italian.keys)
        italian.values.forEach { assertItalian(it) }
        val placeholder = Regex("%(\\d\\$)?[-0-9]*[sdf%]")
        en.forEach { (key, text) ->
            fun of(s: String) = placeholder.findAll(s).map { it.value }.toSet()
            assertEquals("placeholders of $key", of(text), of(italian.getValue(key)))
        }
    }
}
