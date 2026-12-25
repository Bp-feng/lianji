package com.gymlog.app.data

import com.gymlog.app.data.ai.AiProvider
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachTasks
import com.gymlog.app.data.core.CoreGoldenTest
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.core.FoodLibrary
import com.gymlog.app.data.core.gramUnit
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** The app in English: what it says itself has no Chinese left in it. */
class LanguageTest {
    private val before = Locale.getDefault()

    // Characters and punctuation.
    private val chinese = Regex("[\\u3000-\\u303f\\u3400-\\u9fff\\uff01-\\uff5e]")

    @Before
    fun english() = Locale.setDefault(Locale.UK)

    @After
    fun back() = Locale.setDefault(before)

    private fun assertEnglish(vararg said: Any?) = said.forEach { assertTrue("Chinese in: $it", !chinese.containsMatchIn(it.toString())) }

    @Test
    fun `the overview, the food page and the coach`() {
        for (src in CoreGoldenTest().sources()) {
            assertEnglish(headerDate(src.today), stats(src), volumeChart(src), weightChart(src), liftRows(src), groupBars(src), coachSees(src))
            tips(src).forEach { assertEnglish(it) }
            (0L..6L).map { src.today.minusDays(it) }.forEach { assertEnglish(energyCard(src, it), dietSummary(src, it)) }
            // A workout's title is the user's own.
            recentRows(src).forEach { assertEnglish(it.copy(title = "")) }
            src.workouts.forEach { assertEnglish(autoTitle(src, it)) }
        }
        energyHow().forEach { assertEnglish(it) }
        assertEnglish(quickQuestions(), tiers(), checkFirst(1), checkFirst(2))
        listOf(
            null, "signed_out", "set_up_ai", "ai_off", "not_declared", "rate_limited", "session_expired", "refused", "empty_completion", "invalid_json",
            "prompt_too_large", "image_rejected", "no_balance", "network", "data_unavailable", "upstream_error", "bad_request",
            "truncated", "unfinished", "unreachable", "no_consent", "no_key", "key_rejected", "forbidden",
            "chatgpt_signed_out", "chatgpt_no_plan_use", "chatgpt_limit", "chatgpt_not_eligible", "chatgpt_not_signed_in", "chatgpt_declined",
            "chatgpt_other_account", "chatgpt_clock", "chatgpt_timeout", "chatgpt_no_browser",
        ).forEach { code ->
            assertEnglish(CoachApi.message(code))
            AiProvider.entries.forEach { assertEnglish(CoachApi.message(code, it.label)) }
        }
    }

    @Test
    fun `the AI is asked to answer in English`() {
        val day = LocalDate.parse("2026-12-04")
        assertTrue("in English" in CoachTasks.food("a bowl of rice", day).getValue("text").toString())
        assertTrue("in English" in CoachTasks.chat(listOf("user" to "How am I doing?"), "quick", day).getValue("history").toString())
        // The function's own review is Chinese, so the review is asked for as a question.
        assertEquals("\"chat\"", CoachTasks.review(day).getValue("task").toString())
    }

    @Test
    fun `every food the app offers`() {
        FoodLibrary.parse(File("src/main/assets/foods.json").readText()).forEach { assertEnglish(term(it.name), term(it.unit)) }
        val db = FoodDb.parse(File("src/main/assets/food-db.json").readText())
        registerFoodTerms(db.foods.associate { it.name to it.en })
        db.groups.forEach { assertEnglish(term(it)) }
        db.sources.forEach { assertEnglish(it.en) }
        db.foods.forEach { f ->
            assertEnglish(term(f.name))
            f.portions.forEach { assertEnglish(term(it.label), term(gramUnit(it.g * 2, it.label))) }
        }
        assertEquals("2 pieces (100 g)", term("2 个（100 g）"))
        assertEquals("½ piece (125 g)", term("半根（125 g）"))
        assertEquals("1 tbsp", term("1 汤匙"))
        assertEquals("150 g", term("150 g"))
    }

    @Test
    fun `every exercise in the library, with its how-to`() {
        val text = File("src/main/assets/library/exercises.json").readText()
        val zh = ExerciseLibrary.parse(text)
        val en = ExerciseLibrary.parse(text, File("src/main/assets/library/guide-en.txt").readText())
        en.categories.forEach { assertEnglish(term(it.name)) }
        en.entries.forEach { e ->
            (e.aliases + e.name).forEach { assertEquals(e.nameEn, exerciseTerm(it)) }
            (e.equipment + e.primaryMuscles + e.secondaryMuscles).forEach { assertEnglish(term(it)) }
            (e.steps + e.tips).forEach { assertEnglish(it) }
            assertEquals("steps of ${e.id}", zh[e.id]!!.steps.size, e.steps.size)
            assertEquals("tips of ${e.id}", zh[e.id]!!.tips.size, e.tips.size)
        }
    }

    @Test
    fun `strings xml has the same texts in both languages`() {
        fun texts(dir: String) = Regex("<(string|plurals) name=\"(\\w+)\"([^>]*)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
            .findAll(File("src/main/res/$dir/strings.xml").readText())
            .filter { "translatable=\"false\"" !in it.groupValues[3] }
            .associate { it.groupValues[2] to it.groupValues[4] }
        val en = texts("values")
        assertEquals(en.keys, texts("values-zh").keys)
        en.values.forEach { assertEnglish(it) }
    }
}
