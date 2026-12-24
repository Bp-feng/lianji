package com.gymlog.app.data.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * The AI's prompts built on the phone (CorePrompts) against what the page's own code wrote for the
 * fictional fixtures (golden/expected.json, "prompts" and "context", made by 网页版/core-tests/golden.mjs).
 * Word for word: the own-key mode must ask the AI exactly what the coach function asks.
 */
class CorePromptsTest {
    private val golden = Json.parseToJsonElement(File("src/test/resources/golden/expected.json").readText()).jsonObject
    private val fixtures = golden.getValue("fixtures").jsonArray.map { it.jsonObject }
    private val sources = CoreGoldenTest().sources()

    // The same question and weekly review golden.mjs uses (CHAT, ADVICE).
    private val chat = listOf(AiTurn("user", "卧推卡在 70 kg 三周了，怎么办？"))
    private val advice = "### 做得好的\n深蹲稳步上升。\n### 需要注意\n卧推三周没有进步。"

    /** Each task as golden.mjs asks it, built on the phone. */
    private fun built(src: CoreSource): Map<String, AiInput?> = mapOf(
        "chat" to src.taskInput("chat", history = chat, tier = "complex"),
        "review" to src.taskInput("review"),
        "plan" to src.taskInput("plan"),
        "planWithAdvice" to src.taskInput("plan", advice = advice),
        "food" to src.taskInput("food", text = "牛肉面一大碗，卤蛋一个"),
        "foodPhoto" to src.taskInput("food", text = "", hasImg = true),
    )

    /** The page's taskInput result: its input is the turns, or one question. */
    private fun want(o: JsonObject): AiInput {
        val input = o.getValue("input")
        val turns = if (input is JsonArray) {
            input.map { val t = it.jsonObject; AiTurn(t.getValue("role").jsonPrimitive.content, t.getValue("content").jsonPrimitive.content) }
        } else {
            listOf(AiTurn("user", input.jsonPrimitive.content))
        }
        return AiInput(turns, o.getValue("json").jsonPrimitive.boolean, (o["tier"] as? JsonPrimitive)?.contentOrNull)
    }

    /** Where two texts part, with a little of each around it. */
    private fun firstDifference(want: String, got: String): String {
        val i = want.indices.firstOrNull { it >= got.length || want[it] != got[it] } ?: want.length
        fun around(s: String) = s.substring(maxOf(0, i - 40), minOf(s.length, i + 40)).replace("\n", "⏎")
        return "at $i of ${want.length}/${got.length}:\n    want …${around(want)}…\n    got  …${around(got)}…"
    }

    private fun compare(label: String, want: AiInput, got: AiInput?, errors: MutableList<String>) {
        if (got == null) { errors += "$label: nothing built"; return }
        if (got.json != want.json) errors += "$label.json: want ${want.json}, got ${got.json}"
        if (got.tier != want.tier) errors += "$label.tier: want ${want.tier}, got ${got.tier}"
        if (got.turns.size != want.turns.size) errors += "$label: ${want.turns.size} turns wanted, ${got.turns.size} built"
        want.turns.zip(got.turns).forEachIndexed { i, (w, g) ->
            if (w.role != g.role) errors += "$label[$i].role: want ${w.role}, got ${g.role}"
            if (w.content != g.content) errors += "$label[$i] " + firstDifference(w.content, g.content)
        }
    }

    private fun checkAll(): List<String> {
        val errors = mutableListOf<String>()
        fixtures.zip(sources).forEach { (fx, src) ->
            val name = fx.getValue("name").jsonPrimitive.content
            val out = fx.getValue("output").jsonObject
            val context = com.gymlog.app.data.inLanguage(com.gymlog.app.data.Lang.ZH) { src.buildContext() }
            val wantContext = out.getValue("context").jsonPrimitive.content
            if (context != wantContext) errors += "$name.context " + firstDifference(wantContext, context)
            val prompts = out.getValue("prompts").jsonObject
            built(src).forEach { (task, got) -> compare("$name.$task", want(prompts.getValue(task).jsonObject), got, errors) }
        }
        return errors
    }

    @Test
    fun `every task's prompt is the page's, word for word`() {
        val errors = checkAll()
        if (errors.isNotEmpty()) fail(errors.size.toString() + " differences:\n" + errors.joinToString("\n"))
    }

    @Test
    fun `the prompts stay Chinese with the app in Italian or English`() {
        val before = Locale.getDefault()
        try {
            for (locale in listOf(Locale.ITALY, Locale.UK)) {
                Locale.setDefault(locale)
                val errors = checkAll()
                if (errors.isNotEmpty()) fail("$locale: " + errors.size + " differences:\n" + errors.joinToString("\n"))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `tiers and unknown tasks are handled as on the server`() {
        val src = sources.first()
        assertEquals("default", src.taskInput("chat", history = chat, tier = "very deep")?.tier)
        assertEquals("quick", src.taskInput("chat", history = chat, tier = "quick")?.tier)
        assertNull(src.taskInput("parse"))
        assertNull(src.taskInput("nothing"))
        // The chat as sent starts with a question and keeps the last 12 turns with words.
        val long = (0 until 15).map { AiTurn(if (it % 2 == 0) "assistant" else "user", "第 $it 条") } + AiTurn("assistant", "")
        val turns = src.taskInput("chat", history = long)!!.turns.drop(1)
        assertEquals("user", turns.first().role)
        assertEquals(12, turns.size)
        assertEquals("第 14 条", turns.last().content)
    }
}
