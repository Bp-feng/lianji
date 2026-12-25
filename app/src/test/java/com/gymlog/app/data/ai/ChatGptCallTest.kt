package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.ai.FakeOpenAi.Companion.COMPLETED
import com.gymlog.app.data.ai.FakeOpenAi.Companion.event
import com.gymlog.app.data.ai.FakeOpenAi.Companion.words
import com.gymlog.app.data.core.AiTurn
import com.gymlog.app.data.core.CoreGoldenTest
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** Asking on the user's ChatGPT plan: what is sent, what comes back and what its errors mean, against [FakeOpenAi]. */
class ChatGptCallTest {
    private val openAi = FakeOpenAi()
    private val dir: File = Files.createTempDirectory("chatgpt").toFile()
    private val vault = KeyVault(dir, TestBox())
    private val store = MemoryStore()
    private val account = ChatGptAccount(vault, store, ChatGptAuth(openAi.url) { openAi.now }, { openAi.now })
    private val call = ChatGptCall(account, "${openAi.url}/v1")
    private val question = AiRequest(listOf(AiTurn("user", "卧推卡住了"), AiTurn("assistant", "说说组数"), AiTurn("user", "每周两次胸")))

    @After
    fun cleanUp() {
        openAi.close()
        dir.deleteRecursively()
    }

    /** As after a sign-in, with the models known already. */
    private fun signedIn(models: Boolean = true) {
        val a = ChatGptAuth.Attempt(null, "http://127.0.0.1:1455/auth/callback")
        val auth = ChatGptAuth(openAi.url) { openAi.now }
        val yes = auth.readCallback(a, openAi.browse(auth.authorizeUrl(a, store.hostId)).substringAfter('?')) as ChatGptAuth.Callback.Yes
        vault.save(AiProvider.CHATGPT, auth.exchange(a, yes, auth.keys()).first.toJson())
        store.profile = ChatGptProfile(yes.clientId, "sub-user-1", "user-1@example.com", planUse = true)
        if (models) call.loadModels()
        openAi.seen.clear()
    }

    private fun ask(req: AiRequest = question, model: String = "", texts: MutableList<String> = mutableListOf(), stopped: () -> Boolean = { false }) =
        call.ask(req, "", model, { texts += it }, stopped, null)

    private fun failure(run: () -> Unit): CoachError = try {
        run()
        throw AssertionError("nothing was thrown")
    } catch (e: CoachError) {
        e
    }

    private fun read(stream: String, texts: MutableList<String> = mutableListOf()) = ChatGptCall.readStream(stream.byteInputStream(), { texts += it }, { false })

    @Test
    fun `a question goes out as OpenAI wants it for a plan`() {
        signedIn()
        val texts = mutableListOf<String>()
        assertEquals("卧推110×3，很好。", ask(texts = texts))
        assertEquals(listOf("卧推", "卧推110×3，", "卧推110×3，很好。"), texts)
        val sent = openAi.seen.single()
        assertEquals("POST /v1/responses", "${sent.method} ${sent.path}")
        assertEquals("Bearer access-3", sent.headers["authorization"])
        assertEquals("text/event-stream", sent.headers["accept"])
        // Whole: anything more, such as a limit on the length, a temperature or an earlier answer's ID, is refused there.
        assertEquals(
            Json.parseToJsonElement(
                """{"model":"gpt-6.2-sol","input":[{"role":"user","content":"卧推卡住了"},{"role":"assistant","content":"说说组数"},{"role":"user","content":"每周两次胸"}],
                   "reasoning":{"effort":"medium"},"store":false,"stream":true}""",
            ),
            sent.json,
        )
    }

    @Test
    fun `photos go with the last question, and the tier is how long it thinks`() {
        val photos = ChatGptCall.body(AiRequest(listOf(AiTurn("user", "之前"), AiTurn("user", "这一盘")), listOf("QUJD", "REVG"), json = true), "m")
        assertEquals(
            Json.parseToJsonElement(
                """[{"role":"user","content":"之前"},{"role":"user","content":[
                    {"type":"input_image","image_url":"data:image/jpeg;base64,QUJD","detail":"auto"},
                    {"type":"input_image","image_url":"data:image/jpeg;base64,REVG","detail":"auto"},{"type":"input_text","text":"这一盘"}]}]""",
            ),
            photos["input"],
        )
        fun effort(tier: String) = ChatGptCall.body(question.copy(tier = tier), "m")["reasoning"].toString()
        assertEquals(listOf("low", "medium", "high").map { """{"effort":"$it"}""" }, listOf("quick", "default", "complex").map(::effort))
    }

    @Test
    fun `the models are the ones ChatGPT shows, and the first is used until one is chosen`() {
        signedIn(models = false)
        ask()
        assertEquals(listOf("GET /v1/models", "POST /v1/responses"), openAi.paths()) // looked up once
        assertEquals(listOf(ChatGptModel("gpt-6.2-sol", "GPT-6.2 Sol"), ChatGptModel("gpt-6.2-luna", "GPT-6.2 Luna")), store.profile.models)
        ask(model = "gpt-6.2-luna")
        ask(model = "gone")
        assertEquals(listOf("gpt-6.2-sol", "gpt-6.2-luna", "gpt-6.2-sol"), openAi.seen.drop(1).map { it.json.text("model") })
        // A name is nice to have.
        openAi.models = """{"models":[{"slug":"a","visibility":"list"},{"display_name":"no slug","visibility":"list"},{"slug":"b"},7]}"""
        assertEquals(listOf(ChatGptModel("a", "a")), call.loadModels())
    }

    @Test
    fun `without models nothing is asked`() {
        signedIn(models = false)
        openAi.models = """{"models":[]}"""
        failure { ask() }.let { assertEquals("bad_request" to true, it.code to it.unsent) }
        openAi.models = "<html>"
        failure { ask() }.let { assertEquals("upstream_error" to true, it.code to it.unsent) }
        openAi.instead = { if (it.path == "/v1/models") 503 to "" else null }
        failure { ask() }.let { assertEquals("upstream_error" to true, it.code to it.unsent) }
        assertFalse(openAi.paths().any { it.endsWith("/responses") })
    }

    @Test
    fun `a model that is gone is looked up again before the next question`() {
        signedIn()
        openAi.instead = { if (it.path == "/v1/responses") 404 to """{"error":{"code":"model_not_found","message":"x"}}""" else null }
        assertEquals("bad_request", failure { ask() }.code)
        assertTrue(store.profile.models.isEmpty())
        openAi.instead = { null }
        openAi.models = """{"models":[{"slug":"new","display_name":"New","visibility":"list"}]}"""
        ask()
        assertEquals("new", openAi.seen.last().json.text("model"))
    }

    @Test
    fun `a token turned down is renewed and the question asked again`() {
        signedIn()
        openAi.runOut()
        assertEquals("卧推110×3，很好。", ask())
        assertEquals(listOf("POST /v1/responses", "POST /api/accounts/oauth/token", "POST /v1/responses"), openAi.paths())
        openAi.disconnect()
        failure { ask() }.let { assertEquals("chatgpt_signed_out" to "ChatGPT", it.code to it.provider) }
        assertNull(vault.load(AiProvider.CHATGPT))
    }

    @Test
    fun `OpenAI's errors become the app's codes`() {
        signedIn()
        fun err(code: String) = """{"error":{"code":"$code","message":"m","type":"t"}}"""
        for ((answer, code) in listOf(
            (429 to err("subscription_sharing_v2_usage_limit_exceeded")) to "chatgpt_limit",
            (429 to err("subscription_sharing_usage_limit_exceeded")) to "chatgpt_limit",
            (403 to err("subscription_sharing_user_not_eligible")) to "chatgpt_not_eligible",
            (403 to err("subscription_sharing_v2_user_not_eligible")) to "chatgpt_not_eligible",
            (403 to err("chatpass_v2_scope_not_authorized")) to "chatgpt_no_plan_use",
            (400 to err("subscription_sharing_unsupported_capability")) to "bad_request",
            (403 to err("subscription_sharing_route_not_supported")) to "bad_request",
            (404 to err("model_not_found")) to "bad_request",
            (400 to """{"detail":"Unsupported parameter: temperature"}""") to "bad_request",
            (400 to err("context_length_exceeded")) to "prompt_too_large",
            (413 to "") to "prompt_too_large",
            (429 to err("rate_limit_exceeded")) to "rate_limited",
            (429 to "") to "rate_limited",
            (403 to err("unsupported_country_region_territory")) to "forbidden",
            (403 to "<html>") to "forbidden",
            (400 to err("invalid_image")) to "image_rejected",
            (503 to err("subscription_sharing_v2_usage_unavailable")) to "upstream_error",
            (503 to err("subscription_sharing_user_unavailable")) to "upstream_error",
            (500 to err("server_error")) to "upstream_error",
            (502 to "<html>") to "upstream_error",
            (401 to err("subscription_sharing_invalid_user")) to "key_rejected",
            (401 to "") to "key_rejected",
        )) {
            openAi.instead = { if (it.path == "/v1/responses") answer else null }
            val e = failure { ask() }
            assertEquals("$answer", code to "ChatGPT", e.code to e.provider)
            assertFalse("$answer", e.unsent) // it got there: one of the day's
        }
        // The token goes to OpenAI and nowhere else.
        FakeOpenAi().use { elsewhere ->
            openAi.instead = { if (it.path == "/v1/responses") 302 to "${elsewhere.url}/v1/responses" else null }
            failure { ask() }
            assertTrue(elsewhere.seen.isEmpty())
        }
    }

    @Test
    fun `each of ChatGPT's errors has words of its own`() {
        val codes = listOf(
            "no_consent", "no_key", "key_rejected", "forbidden", "chatgpt_signed_out", "chatgpt_no_plan_use", "chatgpt_limit", "chatgpt_not_eligible",
            "chatgpt_not_signed_in", "chatgpt_declined", "chatgpt_other_account", "chatgpt_clock", "chatgpt_timeout", "chatgpt_no_browser",
        )
        val words = codes.map { CoachApi.message(it, "ChatGPT") }
        assertEquals(codes.size, words.toSet().size)
        for (w in words) assertFalse(w, "Key" in w || w == CoachApi.message("?", "ChatGPT"))
        assertTrue(CoachError("chatgpt_limit").atLimit)
        assertFalse(CoachError("rate_limited").atLimit)
    }

    @Test
    fun `the answer is whole only when OpenAI says so`() {
        assertEquals("好的", read("retry: 3000\n\n: ping\n\n" + words("好", "的") + COMPLETED + words("后面的")))
        val texts = mutableListOf<String>()
        assertEquals("unfinished", failure { read(words("好", "的"), texts) }.code)
        assertEquals("好的", texts.last())
        fun ends(type: String, rest: String) = event("""{"type":"$type",$rest}""")
        for ((end, code) in listOf(
            ends("response.incomplete", """"response":{"incomplete_details":{"reason":"max_output_tokens"}}""") to "truncated",
            ends("response.incomplete", """"response":{"incomplete_details":{"reason":"content_filter"}}""") to "refused",
            ends("response.incomplete", """"response":{}""") to "unfinished",
            ends("response.refusal.delta", """"delta":"I can't"""") to "refused",
            ends("response.failed", """"response":{"error":{"code":"subscription_sharing_v2_usage_limit_exceeded","message":"m"}}""") to "chatgpt_limit",
            ends("response.failed", """"response":{"error":{"code":"server_error","message":"m"}}""") to "upstream_error",
            ends("response.failed", """"response":{"error":null}""") to "upstream_error",
            ends("error", """"code":"rate_limit_exceeded","message":"m"""") to "rate_limited",
            ends("error", """"error":{"code":"context_length_exceeded","message":"m"}""") to "prompt_too_large",
        )) {
            texts.clear()
            val e = failure { read(words("好", "的") + end + COMPLETED, texts) }
            assertEquals(end, code, e.code)
            assertEquals("好的", texts.last())
        }
        signedIn()
        openAi.stream = COMPLETED
        assertEquals("empty_completion", failure { ask() }.code)
    }

    @Test
    fun `a second message is a paragraph of its own`() {
        assertEquals("先看一下。\n\n卧推\n加重", read(words("先看", "一下。") + words("卧推", "\\n加重", output = 3) + COMPLETED))
    }

    @Test
    fun `stopped, it ends without asking or reading on`() {
        signedIn()
        assertEquals("cancelled", failure { ask(stopped = { true }) }.code)
        assertTrue(openAi.seen.isEmpty())
        var stop = false
        assertEquals("cancelled", failure { call.ask(question, "", "", { stop = true }, { stop }, null) }.code)
    }

    @Test
    fun `the check asks for the models only`() {
        signedIn()
        store.profile = store.profile.copy(models = emptyList())
        call.check("", "")
        assertEquals(listOf("GET /v1/models"), openAi.paths())
        assertEquals(2, store.profile.models.size)
        openAi.disconnect()
        assertEquals("chatgpt_signed_out", failure { call.check("", "") }.code)
        assertEquals("no_key", failure { call.check("", "") }.code)
    }

    /** From the task body to OpenAI and back, as the screens ask it. */
    @Test
    fun `the coach's tasks run on the plan and count only when they were asked`() = runBlocking {
        signedIn()
        val today = LocalDate.parse("2026-11-27")
        val prefs = object : AiPrefsStore {
            var prefs = AiPrefs(mode = AiMode.OWN_KEY, provider = AiProvider.CHATGPT, consented = setOf("chatgpt"))
            override fun load() = prefs
            override fun save(prefs: AiPrefs) {
                this.prefs = prefs
            }
        }
        val ai = DirectAi(
            prefs, vault, source = { CoreGoldenTest().sources()[0] }, latestReview = { null },
            call = { DirectAi.callFor(it, openAi.url) { account } }, now = { today },
        )
        assertEquals("卧推110×3，很好。", ai.ask(CoachTasks.chat(listOf("user" to "怎么办？"), "complex", today)))
        assertEquals(1, prefs.prefs.usedToday(today))
        val input = openAi.seen.last().json.getValue("input").toString()
        assertTrue("怎么办？" in input && "深蹲" in input) // the question, with the user's records
        assertEquals("""{"effort":"high"}""", openAi.seen.last().json["reasoning"].toString())

        // A no from OpenAI still was a question; a sign-in that has ended was none.
        openAi.instead = { if (it.path == "/v1/responses") 429 to """{"error":{"code":"subscription_sharing_v2_usage_limit_exceeded"}}""" else null }
        assertEquals("chatgpt_limit", (runCatching { ai.ask(CoachTasks.review(today)) }.exceptionOrNull() as CoachError).code)
        assertEquals(2, prefs.prefs.usedToday(today))
        openAi.instead = { null }
        openAi.disconnect()
        assertEquals("chatgpt_signed_out", (runCatching { ai.ask(CoachTasks.review(today)) }.exceptionOrNull() as CoachError).code)
        assertEquals(2, prefs.prefs.usedToday(today))
        assertEquals("no_key", (runCatching { ai.ask(CoachTasks.review(today)) }.exceptionOrNull() as CoachError).code)
        prefs.prefs = prefs.prefs.copy(consented = emptySet())
        assertEquals("set_up_ai", (runCatching { ai.ask(CoachTasks.review(today)) }.exceptionOrNull() as CoachError).code)
        assertEquals(2, prefs.prefs.usedToday(today))
    }
}
