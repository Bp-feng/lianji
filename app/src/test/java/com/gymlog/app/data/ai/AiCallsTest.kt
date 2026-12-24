package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.core.AiTurn
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The own-key calls (AiCalls.kt, ClaudeCall.kt) against a fake AI company on this computer: what each
 * company is sent, how its stream is read, an answer that is cut off or declined, its errors, stopping,
 * and the free key check. No real key and nothing leaves the computer.
 */
class AiCallsTest {
    /** One request the fake company saw. */
    class Seen(val method: String, val path: String, val query: String?, val headers: Map<String, String>, val body: String) {
        val json: JsonObject get() = Json.parseToJsonElement(body).jsonObject
    }

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val pool = Executors.newCachedThreadPool()
    private val seen = CopyOnWriteArrayList<Seen>()
    private val release = CountDownLatch(1)
    @Volatile private var answer: (Seen, HttpExchange) -> Unit = { _, ex -> reply(ex, 500, "{}") }
    private val base get() = "http://127.0.0.1:${server.address.port}"

    init {
        server.createContext("/") { ex ->
            val s = Seen(
                ex.requestMethod, ex.requestURI.path, ex.requestURI.query,
                ex.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") },
                ex.requestBody.readBytes().toString(Charsets.UTF_8),
            )
            seen += s
            try {
                answer(s, ex)
            } catch (_: Exception) {
            } finally {
                ex.close()
            }
        }
        server.executor = pool
        server.start()
    }

    @After
    fun stop() {
        release.countDown()
        server.stop(0)
        pool.shutdownNow()
    }

    private fun reply(ex: HttpExchange, status: Int, body: String, type: String = "application/json") {
        ex.responseHeaders.add("Content-Type", type)
        ex.responseHeaders.add("x-should-retry", "false")
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.write(bytes)
    }

    /**
     * A stream sent in [pieces] (cut anywhere, even inside a character), each flushed on its own. After
     * piece [hangAfter] it waits (up to 20 s) before going on; with [keepAlive], sending ": keep-alive"
     * lines meanwhile, as DeepSeek and OpenRouter do while the model thinks.
     */
    private fun stream(ex: HttpExchange, pieces: List<ByteArray>, hangAfter: Int = -1, keepAlive: Boolean = false) {
        ex.responseHeaders.add("Content-Type", "text/event-stream")
        ex.sendResponseHeaders(200, 0)
        pieces.forEachIndexed { i, p ->
            ex.responseBody.write(p)
            ex.responseBody.flush()
            if (i == hangAfter) {
                if (!keepAlive) release.await(20, TimeUnit.SECONDS)
                else repeat(200) {
                    if (release.await(100, TimeUnit.MILLISECONDS)) return@forEachIndexed
                    ex.responseBody.write(": keep-alive\n\n".toByteArray())
                    ex.responseBody.flush()
                }
            }
        }
    }

    private fun cut(all: String, vararg at: Int): List<ByteArray> {
        val b = all.toByteArray(Charsets.UTF_8)
        val cuts = listOf(0) + at.filter { it < b.size } + b.size
        return cuts.zipWithNext { a, z -> b.copyOfRange(a, z) }
    }

    // ------------------------------------------------------------------ DeepSeek and OpenRouter

    private fun sse(o: String) = "data: $o\n\n"
    private fun delta(d: String, finish: String? = null) =
        sse("""{"choices":[{"index":0,"delta":$d,"finish_reason":${finish?.let { "\"$it\"" } ?: "null"}}]}""")
    private fun chatStream(finish: String = "stop") = ": keep-alive\n\n" + delta("""{"reasoning_content":"先想想…"}""") +
        delta("""{"content":"卧推"}""") + ": OPENROUTER PROCESSING\n\n" + delta("""{"content":"110×3，"}""") +
        delta("""{"content":"很好。"}""", finish) + "data: [DONE]\n\n"

    // The calls as the debug builds' test server gets them (DirectAi.callFor): the companies' own paths.
    private val deepSeek get() = callFor(AiProvider.DEEPSEEK, base)
    private val openRouter get() = callFor(AiProvider.OPENROUTER, base)
    private fun callFor(p: AiProvider, base: String) = DirectAi.callFor(p, base) { error("not ChatGPT") }
    private val question = listOf(AiTurn("user", "看看我的卧推"), AiTurn("assistant", "好"), AiTurn("user", "继续"))

    private fun ask(call: AiCall, req: AiRequest, model: String = "", abort: CoachApi.Abort? = null, texts: MutableList<String>? = null): String =
        call.ask(req, "test-key", model, { texts?.add(it) }, { abort?.aborted == true }, abort)

    private fun failure(block: () -> Unit): CoachError {
        try {
            block()
        } catch (e: CoachError) {
            return e
        }
        fail("no CoachError")
        throw AssertionError()
    }

    @Test
    fun `no company is told about the phone`() {
        answer = { _, ex -> reply(ex, 400, "{}") }
        for (p in AiProvider.entries - AiProvider.CHATGPT) {
            seen.clear()
            failure { ask(callFor(p, base), AiRequest(question), model = "claude-opus-5-5") }
            failure { callFor(p, base).check("test-key", "claude-opus-5-5") }
            assertEquals(2, seen.size)
            for (s in seen) {
                val said = "$p: ${s.headers}"
                // Android's own User-Agent names the phone's model and system.
                assertTrue(said, s.headers["user-agent"].orEmpty().let { it == USER_AGENT || (p == AiProvider.CLAUDE && it.startsWith("AnthropicClientImpl/Java ")) })
                // The Anthropic SDK has headers of its own for the system and the processor.
                assertEquals(said, emptySet<String>(), listOf("os", "os-version", "arch").mapNotNull { s.headers["x-stainless-$it"] }.toSet() - "unknown")
                assertFalse(said, s.headers.values.any { System.getProperty("os.version")!! in it })
            }
        }
    }

    @Test
    fun `DeepSeek is asked as the coach function asks it, and only the answer is read`() {
        answer = { _, ex -> stream(ex, cut(chatStream(), 7, 60, 61, 150, 151)) }
        val texts = mutableListOf<String>()
        assertEquals("卧推110×3，很好。", ask(deepSeek, AiRequest(question, tier = "default"), texts = texts))
        assertEquals(listOf("卧推", "卧推110×3，", "卧推110×3，很好。"), texts)
        val s = seen.single()
        assertEquals("POST" to "/chat/completions", s.method to s.path)
        assertEquals("Bearer test-key", s.headers["authorization"])
        val b = s.json
        assertEquals("deepseek-flash", b["model"]!!.jsonPrimitive.content)
        assertEquals("low", b["reasoning_effort"]!!.jsonPrimitive.content)
        assertEquals("enabled", b["thinking"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(64000, b["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals(JsonPrimitive(true), b["stream"])
        assertEquals("user,assistant,user", b["messages"]!!.jsonArray.joinToString(",") { it.jsonObject["role"]!!.jsonPrimitive.content })
    }

    @Test
    fun `DeepSeek tiers pick the function's models, photos go first as data URLs`() {
        answer = { _, ex -> stream(ex, cut(chatStream())) }
        ask(deepSeek, AiRequest(listOf(AiTurn("user", "这顿饭多少卡")), images = listOf("QUJD"), tier = "quick", json = true))
        var b = seen.last().json
        assertEquals("deepseek-flash", b["model"]!!.jsonPrimitive.content)
        assertEquals("disabled", b["thinking"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertFalse("reasoning_effort" in b)
        assertEquals(16000, b["max_tokens"]!!.jsonPrimitive.content.toInt())
        val last = b["messages"]!!.jsonArray.last().jsonObject["content"]!!.jsonArray
        assertEquals("data:image/jpeg;base64,QUJD", last[0].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        assertEquals("这顿饭多少卡", last[1].jsonObject["text"]!!.jsonPrimitive.content)

        ask(deepSeek, AiRequest(question, tier = "complex"))
        b = seen.last().json
        assertEquals("deepseek-v4-pro" to "high", b["model"]!!.jsonPrimitive.content to b["reasoning_effort"]!!.jsonPrimitive.content)
        ask(deepSeek, AiRequest(question, images = listOf("QUJD"), tier = "complex"))
        assertEquals("deepseek-flash", seen.last().json["model"]!!.jsonPrimitive.content)
    }

    @Test
    fun `DeepSeek's JSON format is on for a plan or food estimate only`() {
        answer = { _, ex -> stream(ex, cut(chatStream())) }
        fun format() = seen.last().json["response_format"]?.jsonObject?.get("type")?.jsonPrimitive?.content
        ask(deepSeek, AiRequest(question, json = true))
        assertEquals("json_object", format())
        ask(deepSeek, AiRequest(question))
        assertNull(format())
        ask(openRouter, AiRequest(question, json = true), model = "openrouter/auto")
        assertNull(format()) // not every model there takes it
    }

    @Test
    fun `an answer that didn't end normally is an error that says why, after its words`() {
        for ((finish, code, why) in listOf(
            Triple("length", "truncated", "回答太长，被截断了。可以再试一次。"),
            Triple("content_filter", "refused", "AI 没有回答这个请求，换个说法或稍后再试。"),
            Triple("insufficient_system_resource", "unfinished", "DeepSeek 服务繁忙，回答没写完，稍后再试。"),
            Triple("aborted", "unfinished", "DeepSeek 服务繁忙，回答没写完，稍后再试。"),
        )) {
            answer = { _, ex -> stream(ex, cut(chatStream(finish))) }
            val texts = mutableListOf<String>()
            val e = failure { ask(deepSeek, AiRequest(question), texts = texts) }
            assertEquals(finish, code to why, e.code to CoachApi.message(e))
            assertEquals("卧推110×3，很好。", texts.last())
        }
        answer = { _, ex -> stream(ex, cut(delta("""{"reasoning_content":"想了很久"}""", "length") + "data: [DONE]\n\n")) }
        assertEquals("truncated", failure { ask(deepSeek, AiRequest(question)) }.code)
        answer = { _, ex -> stream(ex, cut(delta("""{"reasoning_content":"想了想"}""", "stop") + "data: [DONE]\n\n")) }
        assertEquals("empty_completion", failure { ask(deepSeek, AiRequest(question)) }.code)
    }

    @Test
    fun `a stream that just ends is an unfinished answer`() {
        val words = delta("""{"content":"卧推"}""") + delta("""{"content":"110×3"}""")
        for (end in listOf("", delta("{}", "error"))) {
            answer = { _, ex -> stream(ex, cut(words + end)) }
            val texts = mutableListOf<String>()
            val e = failure { ask(openRouter, AiRequest(question), model = "openrouter/auto", texts = texts) }
            assertEquals("unfinished" to "卧推110×3", e.code to texts.last())
        }
        // Some models behind OpenRouter say [DONE] without a reason.
        answer = { _, ex -> stream(ex, cut(words + "data: [DONE]\n\n")) }
        assertEquals("卧推110×3", ask(openRouter, AiRequest(question), model = "openrouter/auto"))

        answer = { _, ex -> stream(ex, cut(claudeStream().substringBefore("event: message_delta"))) }
        assertEquals("unfinished", failure { ask(claude, AiRequest(question), model = "claude-opus-5-5") }.code)
    }

    @Test
    fun `company errors become the app's codes, naming the company`() {
        for ((status, code) in listOf(401 to "key_rejected", 402 to "no_balance", 403 to "forbidden", 404 to "bad_request",
            422 to "bad_request", 429 to "rate_limited", 503 to "upstream_error")) {
            answer = { _, ex -> reply(ex, status, """{"error":{"message":"x$status"}}""") }
            val e = failure { ask(openRouter, AiRequest(question), model = "openrouter/auto") }
            assertEquals("$status", code, e.code)
            assertEquals("OpenRouter", e.provider)
            assertTrue(e.message!!.contains("x$status"))
        }
        answer = { _, ex -> reply(ex, 402, """{"error":{"message":"Insufficient Balance"}}""") }
        val e = failure { ask(deepSeek, AiRequest(question)) }
        assertEquals("你的 DeepSeek 账户余额用完了，到 DeepSeek 网站充值后再试。", CoachApi.message(e))
        // OpenRouter's error inside a stream that has started.
        answer = { _, ex -> stream(ex, cut(delta("""{"content":"卧"}""") + """data: {"error":{"code":502,"message":"provider down"},"choices":[{"index":0,"delta":{"content":""},"finish_reason":"error"}]}""" + "\n\n")) }
        assertEquals("upstream_error", failure { ask(openRouter, AiRequest(question), model = "openrouter/auto") }.code)
        // Nothing listening: nothing was sent.
        for (p in AiProvider.entries - AiProvider.CHATGPT) { // which has a test of its own: ChatGptCallTest
            val e = failure { ask(callFor(p, "http://127.0.0.1:1"), AiRequest(question), model = "claude-opus-5-5") }
            assertEquals("$p", "unreachable" to "网络连不上，检查一下网络再试。", e.code to CoachApi.message(e))
        }
    }

    @Test
    fun `a reply that breaks off halfway is an error the screens know`() {
        // The view models catch only CoachError: anything else would end the app.
        HangsUp(HangsUp.halfway("401 Unauthorized", """{"error":{"mess""")).use { s ->
            val call = callFor(AiProvider.DEEPSEEK, s.url)
            assertEquals("key_rejected", failure { ask(call, AiRequest(question)) }.code) // its status still says why
            assertEquals("key_rejected", failure { call.check("test-key", "") }.code)
        }
        HangsUp(HangsUp.halfway("200 OK", """{"is_available":""")).use { s ->
            assertEquals("network", failure { callFor(AiProvider.DEEPSEEK, s.url).check("test-key", "") }.code)
        }
        HangsUp(HangsUp.halfway("200 OK", delta("""{"content":"卧推"}"""))).use { s ->
            val texts = mutableListOf<String>()
            val e = failure { ask(callFor(AiProvider.OPENROUTER, s.url), AiRequest(question), model = "openrouter/auto", texts = texts) }
            assertEquals("network" to listOf("卧推"), e.code to texts) // the words that came were shown
        }
    }

    @Test
    fun `OpenRouter gets the chosen model and the tier as its reasoning effort`() {
        answer = { _, ex -> stream(ex, cut(chatStream())) }
        assertEquals("卧推110×3，很好。", ask(openRouter, AiRequest(question, tier = "complex"), model = "anthropic/claude-sonnet-5.5"))
        val b = seen.last().json
        assertEquals("/api/v1/chat/completions", seen.last().path)
        assertEquals("anthropic/claude-sonnet-5.5", b["model"]!!.jsonPrimitive.content)
        assertEquals("high", b["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals(JsonPrimitive(true), b["reasoning"]!!.jsonObject["exclude"])
        assertFalse("max_tokens" in b)
        ask(openRouter, AiRequest(question, tier = "quick"), model = "openrouter/auto")
        assertEquals("low", seen.last().json["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        ask(openRouter, AiRequest(question), model = "openrouter/auto")
        assertEquals("medium", seen.last().json["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
    }

    // On the phone, Abort also closes the connection under a read that is waiting (Android's
    // HttpURLConnection is OkHttp; CoachApi relies on the same); a desktop JVM's doesn't, so this checks
    // the stop between lines, with the keep-alive lines the companies send while the model thinks.
    @Test
    fun `stopping ends a stream that is waiting for words at once`() {
        val first = delta("""{"content":"卧推"}""")
        answer = { _, ex -> stream(ex, cut(first + delta("""{"content":"很好"}"""), first.toByteArray().size), hangAfter = 0, keepAlive = true) }
        val abort = CoachApi.Abort()
        val t0 = System.nanoTime()
        val e = failure {
            ask(deepSeek, AiRequest(question), abort = abort, texts = object : ArrayList<String>() {
                override fun add(element: String): Boolean {
                    Thread { Thread.sleep(200); abort.abort() }.start()
                    return super.add(element)
                }
            })
        }
        assertEquals("cancelled", e.code)
        assertTrue(System.nanoTime() - t0 < 5_000_000_000)
    }

    @Test
    fun `the key check asks no AI`() {
        answer = { s, ex -> reply(ex, 200, if (s.path == "/user/balance") """{"is_available":true,"balance_infos":[]}""" else """{"data":{"label":"x"}}""") }
        deepSeek.check("test-key", "")
        openRouter.check("test-key", "openrouter/auto")
        assertEquals(listOf("GET /user/balance", "GET /api/v1/key"), seen.map { "${it.method} ${it.path}" })
        assertEquals("Bearer test-key", seen.last().headers["authorization"])
        answer = { _, ex -> reply(ex, 200, """{"is_available":false,"balance_infos":[]}""") }
        assertEquals("no_balance", failure { deepSeek.check("test-key", "") }.code)
        answer = { _, ex -> reply(ex, 401, """{"error":{"message":"Authentication Fails"}}""") }
        assertEquals("key_rejected", failure { deepSeek.check("test-key", "") }.code)
    }

    // ------------------------------------------------------------------ Claude, through the SDK

    private fun ev(type: String, data: String) = "event: $type\ndata: $data\n\n"
    private fun claudeStream(stop: String = "end_turn", vararg words: String = arrayOf("卧推", "110×3，", "很好。")) =
        ev("message_start", """{"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":1}}}""") +
            ev("ping", """{"type":"ping"}""") +
            ev("content_block_start", """{"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}""") +
            ev("content_block_delta", """{"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"先想想"}}""") +
            ev("content_block_stop", """{"type":"content_block_stop","index":0}""") +
            ev("content_block_start", """{"type":"content_block_start","index":1,"content_block":{"type":"text","text":""}}""") +
            words.joinToString("") { ev("content_block_delta", """{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"$it"}}""") } +
            ev("content_block_stop", """{"type":"content_block_stop","index":1}""") +
            ev("message_delta", """{"type":"message_delta","delta":{"stop_reason":"$stop","stop_sequence":null},"usage":{"output_tokens":5}}""") +
            ev("message_stop", """{"type":"message_stop"}""")

    private val claude get() = callFor(AiProvider.CLAUDE, base)

    @Test
    fun `Claude is asked through the SDK as the coach function asks it`() {
        answer = { _, ex -> stream(ex, cut(claudeStream(), 50, 51, 400, 401, 402)) }
        val texts = mutableListOf<String>()
        val photo = AiRequest(listOf(AiTurn("user", "这顿饭多少卡")), images = listOf("QUJD"), tier = "complex")
        assertEquals("卧推110×3，很好。", ask(claude, photo, model = "claude-opus-5-5", texts = texts))
        assertEquals(listOf("卧推", "卧推110×3，", "卧推110×3，很好。"), texts)
        val s = seen.single()
        assertEquals("POST" to "/v1/messages", s.method to s.path)
        // The SDK sends an API key as a bearer token.
        assertEquals("Bearer test-key", s.headers["authorization"])
        assertTrue(s.headers["anthropic-beta"].orEmpty().contains("server-side-fallback-2026-07-01"))
        val b = s.json
        assertEquals("claude-opus-5-5", b["model"]!!.jsonPrimitive.content)
        assertEquals(32000, b["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals("high", b["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals(JsonPrimitive("default"), b["fallbacks"])
        assertEquals(JsonPrimitive(true), b["stream"])
        val content = b["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        assertEquals("image", content[0].jsonObject["type"]!!.jsonPrimitive.content)
        val source = content[0].jsonObject["source"]!!.jsonObject
        assertEquals(listOf("base64", "image/jpeg", "QUJD"), listOf("type", "media_type", "data").map { source[it]!!.jsonPrimitive.content })
        assertEquals("这顿饭多少卡", content[1].jsonObject["text"]!!.jsonPrimitive.content)

        ask(claude, AiRequest(question, tier = "quick", json = true), model = "claude-haiku-5-5")
        val b2 = seen.last().json
        assertEquals("claude-haiku-5-5", b2["model"]!!.jsonPrimitive.content)
        assertEquals(16000, b2["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals("low", b2["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals(listOf("user", "assistant", "user"), b2["messages"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content })
        assertEquals("继续", b2["messages"]!!.jsonArray.last().jsonObject["content"].let { c ->
            (c as? JsonPrimitive)?.content ?: c!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        })
    }

    @Test
    fun `Claude's declined or cut-off answers are errors with codes, like its others`() {
        for ((stop, code) in listOf("refusal" to "refused", "max_tokens" to "truncated", "model_context_window_exceeded" to "truncated")) {
            answer = { _, ex -> stream(ex, cut(claudeStream(stop))) }
            val texts = mutableListOf<String>()
            val e = failure { ask(claude, AiRequest(question), model = "claude-opus-5-5", texts = texts) }
            assertEquals(code to "Claude (Anthropic)", e.code to e.provider)
            assertEquals("卧推110×3，很好。", texts.last())
        }

        fun err(type: String, msg: String) = """{"type":"error","error":{"type":"$type","message":"$msg"}}"""
        for ((status, body, code) in listOf(
            Triple(401, err("authentication_error", "invalid x-api-key"), "key_rejected"),
            Triple(400, err("invalid_request_error", "Your credit balance is too low to access the Anthropic API."), "no_balance"),
            Triple(400, err("invalid_request_error", "max_tokens: too large"), "bad_request"),
            Triple(404, err("not_found_error", "model: claude-nope"), "bad_request"),
            Triple(403, err("permission_error", "no"), "forbidden"),
            Triple(429, err("rate_limit_error", "slow down"), "rate_limited"),
        )) {
            answer = { _, ex -> reply(ex, status, body) }
            val e = failure { ask(claude, AiRequest(question), model = "claude-opus-5-5") }
            assertEquals("$status $body", code, e.code)
            assertEquals("Claude (Anthropic)", e.provider)
        }
        // An error event inside a stream that has started (e.g. overloaded).
        answer = { _, ex -> stream(ex, cut(claudeStream().substringBefore("event: content_block_stop") + ev("error", """{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}"""))) }
        assertEquals("upstream_error", failure { ask(claude, AiRequest(question), model = "claude-opus-5-5") }.code)
    }

    @Test
    fun `stopping Claude ends the stream at once`() {
        val all = claudeStream()
        val firstWords = all.indexOf("卧推") + 40
        answer = { _, ex -> stream(ex, cut(all, all.substring(0, firstWords).toByteArray(Charsets.UTF_8).size), hangAfter = 0) }
        val abort = CoachApi.Abort()
        val t0 = System.nanoTime()
        val e = failure {
            ask(claude, AiRequest(question), model = "claude-opus-5-5", abort = abort, texts = object : ArrayList<String>() {
                override fun add(element: String): Boolean {
                    Thread { Thread.sleep(200); abort.abort() }.start()
                    return super.add(element)
                }
            })
        }
        assertEquals("cancelled", e.code)
        assertTrue(System.nanoTime() - t0 < 5_000_000_000)
    }

    @Test
    fun `a key with a line break in it is a rejected key`() {
        for (call in listOf(deepSeek, openRouter, claude)) {
            assertEquals("key_rejected", failure { call.ask(AiRequest(question), "sk-one\ntwo", "claude-opus-5-5", {}, { false }, null) }.code)
            assertEquals("key_rejected", failure { call.check("sk-one\ntwo", "claude-opus-5-5") }.code)
        }
        assertTrue(seen.isEmpty())
    }

    @Test
    fun `Claude's key check looks the model up`() {
        answer = { _, ex -> reply(ex, 200, """{"id":"claude-opus-5-5","type":"model","display_name":"Claude Opus 5.5","created_at":"2026-01-01T00:00:00Z"}""") }
        claude.check("test-key", "claude-opus-5-5")
        assertEquals("GET /v1/models/claude-opus-5-5", seen.single().let { "${it.method} ${it.path}" })
        assertEquals("Bearer test-key", seen.single().headers["authorization"])
        answer = { _, ex -> reply(ex, 404, """{"type":"error","error":{"type":"not_found_error","message":"model: claude-nope"}}""") }
        assertEquals("bad_request", failure { claude.check("test-key", "claude-nope") }.code)
        answer = { _, ex -> reply(ex, 401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""") }
        assertEquals("key_rejected", failure { claude.check("bad", "claude-opus-5-5") }.code)
    }
}
