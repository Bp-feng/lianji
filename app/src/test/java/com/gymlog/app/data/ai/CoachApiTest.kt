package com.gymlog.app.data.ai

import com.gymlog.app.data.core.FoodLibrary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The app's side of the coach function: request bodies, answers and errors, as the web page has them. */
class CoachApiTest {
    private val today = LocalDate.parse("2026-11-27")

    @Test
    fun `task bodies are what the coach function reads`() {
        val chat = CoachTasks.chat(listOf("user" to "卧推卡住了", "assistant" to "说说组数", "user" to "每周两次胸"), "complex", today)
        assertEquals(JsonPrimitive("chat"), chat["task"])
        assertEquals(JsonPrimitive("complex"), chat["tier"])
        assertEquals(JsonPrimitive("2026-11-27"), chat["today"])
        val h = chat.getValue("history").jsonArray
        assertEquals(3, h.size)
        assertEquals("assistant", h[1].jsonObject.getValue("role").jsonPrimitive.content)
        assertEquals("每周两次胸", h[2].jsonObject.getValue("content").jsonPrimitive.content)

        assertEquals(setOf("task", "text", "today"), CoachTasks.food("一碗面", today).keys)
        assertEquals(JsonPrimitive("parse"), CoachTasks.parse("深蹲 100x5", today)["task"])
        assertEquals(setOf("task", "today"), CoachTasks.review(today).keys)
        assertEquals(JsonPrimitive("plan"), CoachTasks.plan(today)["task"])
    }

    @Test
    fun `errors get the web page's codes`() {
        assertEquals("session_expired", CoachApi.errorFor(401, "{}").code)
        assertEquals("rate_limited", CoachApi.errorFor(429, "").code)
        assertEquals("prompt_too_large", CoachApi.errorFor(413, "{\"error\":\"prompt_too_large\"}").code)
        assertEquals("not_declared", CoachApi.errorFor(404, "not found").code)
        assertEquals("no_balance", CoachApi.errorFor(402, "{\"error\":\"no_balance\",\"message\":\"x\"}").code)
        assertEquals("data_unavailable", CoachApi.errorFor(502, "{\"error\":\"data_unavailable\"}").code)
        assertEquals("upstream_error", CoachApi.errorFor(500, "<html>").code)
        assertEquals("连接中断了，请再试一次。", CoachApi.message("upstream_error"))
        assertTrue(CoachApi.message("no_balance").contains("余额"))
    }

    private fun ask(url: String, texts: MutableList<String> = mutableListOf()) =
        runCatching { CoachApi(url, "key").ask(CoachTasks.plan(today), emptyList(), "token", { texts += it }) }

    @Test
    fun `a reply that breaks off halfway is an error the screens know`() {
        HangsUp(HangsUp.halfway("429 Too Many Requests", """{"error":"rate_""")).use { s ->
            assertEquals("rate_limited", (ask(s.url).exceptionOrNull() as CoachApi.CoachError).code)
        }
        HangsUp(HangsUp.halfway("200 OK", "### 做得好的")).use { s ->
            val texts = mutableListOf<String>()
            assertEquals("network", (ask(s.url, texts).exceptionOrNull() as CoachApi.CoachError).code)
            assertEquals("### 做得好的", texts.last())
        }
    }

    @Test
    fun `the JSON answer is found inside fences and words`() {
        assertEquals(JsonPrimitive(1), CoachApi.parseJson("```json\n{\"a\":1}\n```")["a"])
        assertEquals(JsonPrimitive(2), CoachApi.parseJson("好的，结果如下：{\"a\":2} 希望有帮助")["a"])
        val bad = runCatching { CoachApi.parseJson("没有 JSON") }.exceptionOrNull()
        assertEquals("invalid_json", (bad as CoachApi.CoachError).code)
    }

    @Test
    fun `a food estimate is cleaned up like on the web`() {
        val answer = Json.parseToJsonElement(
            """{"items":[{"name":"午饭：牛肉面","unit":"1 大碗（约 600 g）","kcal":550.4,"p":25,"c":80,"f":14,"meal":null},
               {"name":"","kcal":100},{"name":"白开水","kcal":0},{"name":"卤蛋","unit":"1 个","kcal":"80","p":7,"c":1,"f":5,"meal":"午饭"}],
               "meal":"中饭","date":"2026-11-26","note":"份量按一人份估"}""",
        ).jsonObject
        val e = foodEstimate(answer)
        assertEquals(listOf("牛肉面", "卤蛋"), e.items.map { it.name }) // no name or no kcal: dropped
        assertEquals(550.0, e.items[0].kcal, 0.0)
        assertEquals("午餐", e.items[0].meal) // from the name
        assertEquals("午餐", e.items[1].meal) // 午饭 -> 午餐
        assertEquals("午餐", e.meal)
        assertEquals(LocalDate.parse("2026-11-26"), e.date)
        assertEquals("份量按一人份估", e.note)
        val none = foodEstimate(Json.parseToJsonElement("""{"date":"昨天"}""").jsonObject)
        assertTrue(none.items.isEmpty())
        assertNull(none.date)
    }

    @Test
    fun `the web page's food list still ships with the app`() {
        val lib = FoodLibrary.parse(File("src/main/assets/foods.json").readText())
        assertEquals(44, lib.size) // the web page's FOODS
        assertEquals("米饭", lib.first().name)
    }
}
