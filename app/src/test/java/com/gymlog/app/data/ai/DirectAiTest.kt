package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.core.AiTurn
import com.gymlog.app.data.core.CoreGoldenTest
import com.gymlog.app.data.lianji.CoachNote
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/**
 * The own-key mode on the phone (AiBackend.kt, AiSettings.kt, KeyVault.kt): the same task bodies the
 * app sends the coach function become word for word the prompts the function would build (golden
 * expected.json, fictional fixtures), and nothing is sent without consent, a key and requests left today.
 */
class DirectAiTest {
    private val golden = Json.parseToJsonElement(File("src/test/resources/golden/expected.json").readText()).jsonObject
    private val fixtures = golden.getValue("fixtures").jsonArray.map { it.jsonObject }
    private val sources = CoreGoldenTest().sources()
    private val today = LocalDate.parse("2026-11-27")

    private class MemoryPrefs(var prefs: AiPrefs) : AiPrefsStore {
        override fun load() = prefs
        override fun save(prefs: AiPrefs) {
            this.prefs = prefs
        }
    }

    /** AES-GCM with a key in memory: the Keystore's work, for tests on this computer. */
    private class TestBox : SecretBox {
        var forgotten = 0
        override fun forget() {
            forgotten++
        }
        private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun seal(plain: ByteArray): ByteArray {
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
            return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
        }
        override fun open(sealed: ByteArray): ByteArray {
            val n = sealed[0].toInt()
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 1, n)) }
            return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
        }
    }

    /** What the fake company was asked. */
    private class Asked(val provider: AiProvider, val req: AiRequest, val key: String, val model: String)

    private val dir: File = Files.createTempDirectory("ai-keys").toFile()
    private val box = TestBox()
    private val vault = KeyVault(dir, box)
    private val asked = mutableListOf<Asked>()
    private var fails: CoachError? = null

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun direct(prefs: AiPrefsStore, fixture: Int = 0, review: String? = null, day: LocalDate = today) = DirectAi(
        prefs, vault,
        source = { d -> assertEquals(today, d); sources[fixture] },
        latestReview = { review },
        call = { p ->
            object : AiCall {
                override fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String {
                    asked += Asked(p, req, key, model)
                    fails?.let { throw it }
                    onText("好")
                    return "好的。"
                }
                override fun check(key: String, model: String) {}
            }
        },
        now = { day },
    )

    private fun ready(p: AiProvider = AiProvider.DEEPSEEK, limit: Int = 30) = MemoryPrefs(
        AiPrefs(mode = AiMode.OWN_KEY, provider = p, dailyLimit = limit, consented = setOf(p.id)),
    ).also { vault.save(p, "  sk-test-1234  ") }

    private fun failure(block: suspend () -> Unit): CoachError {
        try {
            runBlocking { block() }
        } catch (e: CoachError) {
            return e
        }
        fail("no CoachError")
        throw AssertionError()
    }

    /** The page's taskInput result for [task] in fixture [i]. */
    private fun want(i: Int, task: String): Triple<List<AiTurn>, Boolean, String?> {
        val o = fixtures[i].getValue("output").jsonObject.getValue("prompts").jsonObject.getValue(task).jsonObject
        val input = o.getValue("input")
        val turns = if (input is JsonArray) {
            input.map { val t = it.jsonObject; AiTurn(t.getValue("role").jsonPrimitive.content, t.getValue("content").jsonPrimitive.content) }
        } else {
            listOf(AiTurn("user", input.jsonPrimitive.content))
        }
        return Triple(turns, o.getValue("json").jsonPrimitive.boolean, (o["tier"] as? JsonPrimitive)?.content)
    }

    private fun assertAsked(i: Int, task: String, got: AiRequest) {
        val (turns, json, tier) = want(i, task)
        assertEquals("$task turns", turns, got.turns)
        assertEquals("$task json", json, got.json)
        assertEquals("$task tier", tier ?: "default", got.tier)
    }

    @Test
    fun `the app's task bodies become the coach function's prompts, word for word`() = runBlocking {
        for (i in fixtures.indices) {
            val prefs = ready()
            val ai = direct(prefs, fixture = i, review = "### 做得好的\n深蹲稳步上升。\n### 需要注意\n卧推三周没有进步。")
            asked.clear()
            ai.ask(CoachTasks.chat(listOf("user" to "卧推卡在 70 kg 三周了，怎么办？"), "complex", today))
            ai.ask(CoachTasks.review(today))
            ai.ask(CoachTasks.plan(today))
            ai.ask(CoachTasks.food("牛肉面一大碗，卤蛋一个", today))
            ai.ask(CoachTasks.food("", today), images = listOf("QUJD"))
            assertAsked(i, "chat", asked[0].req)
            assertAsked(i, "review", asked[1].req)
            assertAsked(i, "planWithAdvice", asked[2].req)
            assertAsked(i, "food", asked[3].req)
            assertAsked(i, "foodPhoto", asked[4].req)
            assertEquals(listOf("QUJD"), asked[4].req.images)
            assertTrue(asked.all { it.key == "sk-test-1234" && it.provider == AiProvider.DEEPSEEK })
            assertEquals(5, prefs.prefs.usedToday(today))
        }
        // No weekly review yet: the plain plan prompt.
        asked.clear()
        direct(ready()).ask(CoachTasks.plan(today))
        assertAsked(0, "plan", asked.single().req)
    }

    @Test
    fun `in English or Italian the prompt stays Chinese and asks for the answer in that language`() = runBlocking {
        val before = Locale.getDefault()
        try {
            for ((locale, ask) in listOf(Locale.UK to "(Answer in English.)", Locale.ITALY to "(Rispondi in italiano.)")) {
                Locale.setDefault(locale)
                asked.clear()
                direct(ready()).ask(CoachTasks.review(today))
                val turns = asked.single().req.turns
                assertEquals(want(0, "chat").first.first().content.substringBefore("【"), turns.first().content.substringBefore("【"))
                assertTrue(turns.last().content.endsWith(ask))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `nothing is sent without consent or a key, and the company's model is used`() = runBlocking {
        val prefs = ready(AiProvider.CLAUDE)
        prefs.prefs = prefs.prefs.copy(consented = setOf("deepseek"))
        val e = failure { direct(prefs).ask(CoachTasks.plan(today)) }
        assertEquals("no_consent" to "Claude (Anthropic)", e.code to e.provider)
        assertTrue(CoachApi.message(e).contains("Claude (Anthropic)"))
        prefs.prefs = prefs.prefs.copy(consented = setOf("claude"))
        vault.delete(AiProvider.CLAUDE)
        assertEquals("no_key", failure { direct(prefs).ask(CoachTasks.plan(today)) }.code)
        assertTrue(asked.isEmpty())
        assertEquals(0, prefs.prefs.usedToday(today))

        vault.save(AiProvider.CLAUDE, "sk-ant-test")
        direct(prefs).ask(CoachTasks.plan(today))
        assertEquals("claude-opus-5-5" to "sk-ant-test", asked.last().model to asked.last().key)
        prefs.prefs = prefs.prefs.copy(provider = AiProvider.OPENROUTER, consented = setOf("openrouter"), openRouterModel = "openai/gpt-x")
        vault.save(AiProvider.OPENROUTER, "sk-or-test")
        direct(prefs).ask(CoachTasks.plan(today))
        assertEquals(Triple(AiProvider.OPENROUTER, "openai/gpt-x", "sk-or-test"), Triple(asked.last().provider, asked.last().model, asked.last().key))
        assertEquals("image_rejected", failure { direct(prefs).ask(CoachTasks.food("", today), images = List(5) { "QUJD" }) }.code)
        assertEquals("bad_request", failure { direct(prefs).ask(CoachTasks.parse("深蹲 100x5", today)) }.code)
    }

    @Test
    fun `the daily limit counts what was sent, failed or not, and starts again tomorrow`() = runBlocking {
        val prefs = ready(limit = 2)
        direct(prefs).ask(CoachTasks.plan(today))
        fails = CoachError("network")
        assertEquals("network", failure { direct(prefs).ask(CoachTasks.plan(today)) }.code)
        fails = null
        val e = failure { direct(prefs).ask(CoachTasks.plan(today)) }
        assertEquals("daily_limit", e.code)
        assertEquals(2, asked.size)
        assertEquals(2, prefs.prefs.usedToday(today))
        // Tomorrow (the fixture's data stays the same day: only the count's day moves).
        val tomorrow = direct(prefs, day = today.plusDays(1))
        assertEquals(0, prefs.prefs.usedToday(today.plusDays(1)))
        tomorrow.ask(CoachTasks.plan(today))
        assertEquals(1, prefs.prefs.usedToday(today.plusDays(1)))
        // 0 = no limit.
        prefs.prefs = prefs.prefs.copy(dailyLimit = 0)
        repeat(5) { direct(prefs).ask(CoachTasks.plan(today)) }
        assertEquals(8, asked.size)
        // A request stopped before it went out isn't counted.
        val used = prefs.prefs.usedCount
        assertEquals("cancelled", failure { direct(prefs).ask(CoachTasks.plan(today), abort = CoachApi.Abort().apply { abort() }) }.code)
        assertEquals(used, prefs.prefs.usedCount)
        // Nor is one that found no connection.
        fails = CoachError("unreachable")
        assertEquals("unreachable", failure { direct(prefs).ask(CoachTasks.plan(today)) }.code)
        assertEquals(used, prefs.prefs.usedCount)
        assertEquals(0, AiPrefs().giveBack(today).usedToday(today))
    }

    @Test
    fun `a cancelled request goes on at once, is stopped, and nothing comes of it`() = runBlocking {
        // As 停止 under the review and 取消 under a food estimate cancel theirs.
        val asked = CompletableDeferred<Unit>()
        val closed = CountDownLatch(1)
        val release = CountDownLatch(1)
        val heard = mutableListOf<String>()
        val ai = DirectAi(
            ready(), vault, source = { sources[0] }, latestReview = { null }, now = { today },
            call = {
                object : AiCall {
                    override fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String {
                        abort!!.attach { closed.countDown() }
                        asked.complete(Unit)
                        release.await(20, TimeUnit.SECONDS)
                        throw CoachError("network")
                    }
                    override fun check(key: String, model: String) {}
                }
            },
        )
        val request = launch(Dispatchers.Default) {
            try {
                heard += ai.ask(CoachTasks.review(today))
            } catch (e: CoachError) {
                heard += e.code
            }
        }
        asked.await()
        withTimeout(5_000) { request.cancelAndJoin() } // though the call is still waiting for its company
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        release.countDown()
        assertEquals(emptyList<String>(), heard)
    }

    @Test
    fun `a review over 10 days old doesn't go with a plan`() {
        val now = Instant.parse("2026-11-27T08:00:00Z")
        fun after(days: Long, minutes: Long = 0) =
            DirectAi.recentReview(CoachNote(text = "下周卧推 82.5 kg", createdAt = now.minus(Duration.ofDays(days)).minusSeconds(60 * minutes)), now)
        assertEquals(listOf("下周卧推 82.5 kg", "下周卧推 82.5 kg", null, null), listOf(after(0), after(10), after(10, minutes = 1), after(60)))
        assertNull(DirectAi.recentReview(null, now))
    }

    /** An AI that gives [answers] one after the other; an error is thrown. */
    private class Says(vararg val answers: Any) : AiBackend {
        var asked = 0
        override suspend fun ask(body: JsonObject, images: List<String>, onText: (String) -> Unit, abort: CoachApi.Abort?): String =
            when (val a = answers[asked++]) {
                is CoachError -> throw a
                else -> a.toString()
            }
    }

    @Test
    fun `an answer in the wrong shape is asked for once more, any other error isn't`() = runBlocking {
        suspend fun plans(ai: AiBackend) = ai.askJson(CoachTasks.plan(today)) { (it["plans"] as? JsonArray)?.size }
        val good = """{"plans":[1,2]}"""
        val blank = CoachError("empty_completion")
        for (first in listOf("我先说明一下：", """{"plans":[{"name":"周一 腿""", """{"days":[1,2]}""", blank)) {
            val ai = Says(first, good)
            assertEquals("$first", 2 to 2, plans(ai) to ai.asked)
        }
        val fine = Says("""{"plans":[]}""", good) // nothing planned is an answer too
        assertEquals(0 to 1, plans(fine) to fine.asked)
        for ((answers, code) in listOf(listOf("不行", """{"days":[]}""", good) to "invalid_json", listOf("不行", blank, good) to "empty_completion")) {
            val ai = Says(*answers.toTypedArray())
            assertEquals(code to 2, failure { plans(ai) }.code to ai.asked)
        }
        for (code in listOf("refused", "truncated", "unfinished", "network", "unreachable", "rate_limited", "daily_limit", "cancelled")) {
            val ai = Says(CoachError(code), good)
            assertEquals(code to 1, failure { plans(ai) }.code to ai.asked)
        }
    }

    @Test
    fun `daily limit values`() {
        val p = AiPrefs(dailyLimit = 1)
        val once = p.take(today)
        assertEquals(1, once.usedToday(today))
        try {
            once.take(today)
            fail("over the limit")
        } catch (e: CoachError) {
            assertEquals("daily_limit", e.code)
        }
        assertEquals(1, once.take(today.plusDays(1)).usedToday(today.plusDays(1)))
        assertEquals(0, AiPrefs.clampLimit(-3))
        assertEquals(200, AiPrefs.clampLimit(1000))
        assertEquals(30, AiPrefs().dailyLimit)
        assertEquals("claude-opus-5-5", AiPrefs().claudeModel)
        assertEquals("openrouter/auto", AiPrefs().openRouterModel)
        assertEquals(listOf("", "claude-opus-5-5", "openrouter/auto"), AiProvider.entries.map { AiPrefs(provider = it).model })
    }

    @Test
    fun `the switch follows the settings`() = runBlocking {
        val prefs = MemoryPrefs(AiPrefs(mode = AiMode.OFF))
        val went = mutableListOf<String>()
        fun backend(name: String) = object : AiBackend {
            override suspend fun ask(body: JsonObject, images: List<String>, onText: (String) -> Unit, abort: CoachApi.Abort?): String {
                went += name
                return name
            }
        }
        var signedIn = false
        val ai = Ai(prefs, backend("server"), backend("direct"), signedIn = { signedIn })
        assertEquals("ai_off", failure { ai.ask(CoachTasks.plan(today)) }.code)
        prefs.prefs = prefs.prefs.copy(mode = AiMode.SERVER)
        assertEquals("server", ai.ask(CoachTasks.plan(today)))
        prefs.prefs = prefs.prefs.copy(mode = AiMode.OWN_KEY)
        assertEquals("direct", ai.ask(CoachTasks.plan(today)))
        // Nothing picked yet: the server when signed in, off (asking to sign in or add a key) when not.
        prefs.prefs = prefs.prefs.copy(mode = null)
        assertEquals("signed_out", failure { ai.ask(CoachTasks.plan(today)) }.code)
        signedIn = true
        assertEquals("server", ai.ask(CoachTasks.plan(today)))
        assertEquals(listOf("server", "direct", "server"), went)
    }

    @Test
    fun `a build without a server has only off and the own key`() = runBlocking {
        val prefs = MemoryPrefs(AiPrefs())
        val went = mutableListOf<String>()
        fun backend(name: String) = object : AiBackend {
            override suspend fun ask(body: JsonObject, images: List<String>, onText: (String) -> Unit, abort: CoachApi.Abort?): String {
                went += name
                return name
            }
        }
        val ai = Ai(prefs, backend("server"), backend("direct"), signedIn = { true }, hasServer = false)
        // Nothing picked: off, asking for a key (not to sign in), even with an old session.
        assertEquals("set_up_ai", failure { ai.ask(CoachTasks.plan(today)) }.code)
        // The server picked in a build that had one: off.
        prefs.prefs = AiPrefs(mode = AiMode.SERVER)
        assertEquals("ai_off", failure { ai.ask(CoachTasks.plan(today)) }.code)
        prefs.prefs = AiPrefs(mode = AiMode.OWN_KEY)
        assertEquals("direct", ai.ask(CoachTasks.plan(today)))
        assertEquals(listOf("direct"), went)

        assertEquals(AiMode.OFF, AiPrefs().modeFor(signedIn = true, server = false))
        assertEquals(AiMode.OFF, AiPrefs(mode = AiMode.SERVER).modeFor(signedIn = true, server = false))
        assertEquals(AiMode.OWN_KEY, AiPrefs(mode = AiMode.OWN_KEY).modeFor(signedIn = false, server = false))
        assertEquals("set_up_ai", AiSetup().blocker(signedIn = false, server = false))
        assertEquals("ai_off", AiSetup(AiPrefs(mode = AiMode.OFF)).blocker(signedIn = false, server = false))
        val ready = AiSetup(AiPrefs(mode = AiMode.OWN_KEY, consented = setOf("deepseek")), setOf(AiProvider.DEEPSEEK))
        assertNull(ready.blocker(signedIn = false, server = false))
        assertEquals("在设置里打开 AI：填你自己的 Key。", CoachApi.message("set_up_ai"))
    }

    @Test
    fun `what keeps the AI from being asked, for the screens`() {
        val none = AiSetup()
        assertEquals("signed_out", none.blocker(signedIn = false))
        assertNull(none.blocker(signedIn = true))
        val off = AiSetup(AiPrefs(mode = AiMode.OFF))
        assertEquals("ai_off", off.blocker(signedIn = true))
        val server = AiSetup(AiPrefs(mode = AiMode.SERVER))
        assertEquals("signed_out", server.blocker(signedIn = false))
        assertNull(server.blocker(signedIn = true))
        val own = AiSetup(AiPrefs(mode = AiMode.OWN_KEY, provider = AiProvider.CLAUDE))
        assertEquals("set_up_ai", own.blocker(signedIn = true)) // no company picked yet
        assertEquals("no_consent", own.copy(prefs = own.prefs.copy(consented = setOf("deepseek"))).blocker(signedIn = true))
        val agreed = own.copy(prefs = own.prefs.copy(consented = setOf("claude")))
        assertEquals("no_key", agreed.blocker(signedIn = false))
        assertEquals("no_key", agreed.copy(withKey = setOf(AiProvider.DEEPSEEK)).blocker(signedIn = false))
        assertNull(agreed.copy(withKey = setOf(AiProvider.CLAUDE)).blocker(signedIn = false))
        assertEquals("在设置里打开 AI：登录账号用练迹的服务器，或者填你自己的 Key。", CoachApi.message("signed_out"))
    }

    @Test
    fun `keys are kept sealed, one per company, and only their last 4 characters shown`() {
        vault.save(AiProvider.DEEPSEEK, "  sk-deepseek-abcd1234 \n")
        assertEquals("sk-deepseek-abcd1234", vault.load(AiProvider.DEEPSEEK))
        assertEquals("…1234", vault.hint(AiProvider.DEEPSEEK))
        assertNull(vault.load(AiProvider.CLAUDE))
        val file = File(dir, "ai_key_deepseek.bin")
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("abcd1234"))
        assertEquals(listOf("ai_key_deepseek.bin"), dir.list()!!.toList())
        // A key that can't be opened (the phone's key store was reset) counts as none.
        file.writeBytes(byteArrayOf(12) + ByteArray(40))
        assertNull(vault.load(AiProvider.DEEPSEEK))
        vault.save(AiProvider.DEEPSEEK, "sk-new-9999")
        assertEquals("…9999", vault.hint(AiProvider.DEEPSEEK))
        // The sealing key itself goes with the last key, not before.
        vault.save(AiProvider.CLAUDE, "sk-ant-5678")
        vault.delete(AiProvider.DEEPSEEK)
        assertFalse(vault.has(AiProvider.DEEPSEEK))
        assertEquals(0, box.forgotten)
        vault.delete(AiProvider.CLAUDE)
        assertEquals(1, box.forgotten)
        assertTrue(dir.list()!!.isEmpty())
    }

    @Test
    fun `turns are read as the coach function reads them`() {
        val h = Json.parseToJsonElement(
            """[{"role":"user","content":"a"},{"role":"system","content":"x"},{"role":"assistant","content":"  "},{"role":"assistant","content":"b"},{"role":"user","content":3},"z",{"role":"user","content":"c"}]""",
        )
        assertEquals(listOf(AiTurn("user", "a"), AiTurn("assistant", "b"), AiTurn("user", "c")), DirectAi.turnsOf(h))
        assertEquals(emptyList<AiTurn>(), DirectAi.turnsOf(null))
    }

    @Test
    fun `own-key messages name the company`() {
        assertEquals("你的 OpenRouter 账户余额用完了，到 OpenRouter 网站充值后再试。", CoachApi.message("no_balance", "OpenRouter"))
        assertEquals("AI 的余额用完了，要在 DeepSeek（或 Anthropic）后台充值。", CoachApi.message("no_balance"))
        assertEquals("DeepSeek 不接受这个 Key。在设置里检查一下，或重新粘贴。", CoachApi.message("key_rejected", "DeepSeek"))
        assertEquals("服务器 AI 只对本人开放，请在设置里填自己的 Key。", CoachApi.message("owner_only"))
        assertEquals("owner_only", CoachApi.errorFor(403, """{"error":"owner_only","message":"x"}""").code)
    }
}
