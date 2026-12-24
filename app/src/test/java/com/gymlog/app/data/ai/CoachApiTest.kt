package com.gymlog.app.data.ai

import com.gymlog.app.data.core.FoodLibrary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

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
        // The function couldn't reach the AI company: not this phone's network.
        assertEquals("upstream_error", CoachApi.errorFor(502, "{\"error\":\"network\",\"message\":\"x\"}").code)
        assertTrue(CoachApi.message("no_balance").contains("余额"))
    }

    @Test
    fun `a busy or broken AI company isn't called a broken connection`() {
        assertEquals("AI 服务繁忙或出了故障，稍后再试。", CoachApi.message("upstream_error"))
        for (status in listOf(500, 502, 503, 529)) {
            val e = ChatCompletionsCall.statusError(AiProvider.DEEPSEEK, status, "")
            assertEquals("DeepSeek 服务繁忙或出了故障，稍后再试。", CoachApi.message(e))
        }
    }

    @Test
    fun `only those with a model to pick are asked to check it`() {
        assertEquals("OpenRouter 不接受这个请求，看看设置里的型号对不对。", CoachApi.message("bad_request", AiProvider.OPENROUTER.label))
        assertTrue("型号" in CoachApi.message("bad_request", AiProvider.CLAUDE.label))
        assertEquals("DeepSeek 不接受这个请求。再试一次，一直不行的话可能要更新 App。", CoachApi.message("bad_request", AiProvider.DEEPSEEK.label))
        assertEquals("AI 服务不接受这个请求。再试一次，一直不行的话可能要更新 App。", CoachApi.message("bad_request"))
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
    fun `the function's note under an answer that isn't whole is the reason, not part of the answer`() {
        for ((note, code) in CoachApi.NOTES) {
            HangsUp(HangsUp.whole("200 OK", "### 做得好的\n深蹲稳步上升。$note")).use { s ->
                val texts = mutableListOf<String>()
                assertEquals(code, (ask(s.url, texts).exceptionOrNull() as CoachApi.CoachError).code)
                assertEquals("### 做得好的\n深蹲稳步上升。", texts.last())
            }
        }
        HangsUp(HangsUp.whole("200 OK", "深蹲稳步上升。（很好。）")).use { s -> assertEquals("深蹲稳步上升。（很好。）", ask(s.url).getOrThrow()) }
        // The notes are known word for word: all that the function has in it.
        val function = File("../supabase/functions/coach/index.ts").readText()
        val written = Regex(""""((?:\\n)+（[^"]+）)"""").findAll(function).map { it.groupValues[1].replace("\\n", "\n") }.toSet()
        assertEquals(written, CoachApi.NOTES.keys)
    }

    @Test
    fun `stopping closes the connection on a thread of its own, and a close that fails harms nothing`() {
        // The screens stop requests on Android's main thread, where nothing may be written to a connection.
        val closing = LinkedBlockingQueue<Thread>()
        val uncaught = AtomicReference<Throwable>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            val stop = CoachApi.Abort()
            stop.attach { closing.put(Thread.currentThread()); throw IOException("already closed") }
            stop.abort()
            assertTrue(stop.aborted)
            val closer = closing.poll(5, TimeUnit.SECONDS)!!
            closer.join(5_000)
            assertNotSame(Thread.currentThread(), closer)
            assertNull(uncaught.get())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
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
