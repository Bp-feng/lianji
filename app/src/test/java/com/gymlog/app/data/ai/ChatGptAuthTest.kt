package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.ChatGptAuth.Attempt
import com.gymlog.app.data.ai.ChatGptAuth.Callback
import com.gymlog.app.data.ai.CoachApi.CoachError
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** What goes to OpenAI for a sign-in and what is believed of its answers, against a stand-in for it ([FakeOpenAi]). */
class ChatGptAuthTest {
    private val openAi = FakeOpenAi()
    private var now: Instant = Instant.now()
    private val auth = ChatGptAuth(openAi.url) { now }
    private val redirect = "http://127.0.0.1:1455/auth/callback"

    @After
    fun stop() = openAi.close()

    private fun failure(run: () -> Unit): CoachError = try {
        run()
        throw AssertionError("nothing was thrown")
    } catch (e: CoachError) {
        e
    }

    /** The browser's part, up to the address it comes back to. */
    private fun visit(a: Attempt, email: String? = null, askAgain: Boolean = false, agree: Boolean = true): Callback =
        auth.readCallback(a, openAi.browse(auth.authorizeUrl(a, "urn:uuid:1", email, askAgain), agree).substringAfter('?'))!!

    private fun signIn(a: Attempt = Attempt(null, redirect)): Triple<ChatGptTokens, ChatGptAuth.Who, String> {
        val yes = visit(a) as Callback.Yes
        val (tokens, who) = auth.exchange(a, yes, auth.keys())
        return Triple(tokens, who, yes.clientId)
    }

    @Test
    fun `the first sign-in asks for a client ID, the next ones go on with it`() {
        val first = Attempt(null, redirect)
        val q = FakeOpenAi.params(auth.authorizeUrl(first, "urn:uuid:1", "someone@example.com").substringAfter('?'))
        assertEquals("dynamic_agent_client", q["client_id"])
        assertEquals("Lianji", q["agent_name_hint"])
        assertEquals("urn:uuid:1", q["ext_agent_host_id"])
        assertEquals(redirect, q["redirect_uri"])
        assertEquals("https://api.openai.com/v1", q["resource"])
        assertEquals("openid profile email offline_access resource.invoke chatgpt.tokens.use.direct", q["scope"])
        assertEquals(ChatGptAuth.challenge(first.verifier) to "S256", q["code_challenge"] to q["code_challenge_method"])
        // No account is known yet, and nothing was left out before.
        assertFalse("login_hint" in q || "prompt" in q)

        val next = FakeOpenAi.params(auth.authorizeUrl(Attempt("oaiapp_1", redirect), "urn:uuid:1", "someone+1@example.com", askAgain = true).substringAfter('?'))
        assertEquals("oaiapp_1", next["client_id"])
        assertFalse("agent_name_hint" in next)
        assertEquals("someone+1@example.com" to "consent", next["login_hint"] to next["prompt"])
    }

    @Test
    fun `every attempt has secrets of its own, and the verifier stays here`() {
        val a = Attempt(null, redirect)
        val b = Attempt(null, redirect)
        val all = listOf(a.state, a.nonce, a.verifier, b.state, b.nonce, b.verifier)
        assertEquals(6, all.toSet().size)
        all.forEach { assertTrue(it, Regex("[A-Za-z0-9_-]{43}").matches(it)) }
        assertFalse(a.verifier in auth.authorizeUrl(a, "urn:uuid:1"))
        // RFC 7636's own example.
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", ChatGptAuth.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test
    fun `only the browser that this app sent out is listened to`() {
        val a = Attempt(null, redirect)
        assertEquals(Callback.Yes("c 1", "oaiapp_1"), auth.readCallback(a, "code=c+1&scope=openid%20email&state=${a.state}&client_id=oaiapp_1"))
        for (q in listOf(
            "", "code=c&client_id=oaiapp_1", "code=c&client_id=oaiapp_1&state=", "code=c&client_id=oaiapp_1&state=${a.state}x",
            "code=c&client_id=oaiapp_1&state=${a.state}&state=${a.state}", "error=access_denied", "error=access_denied&state=other", "state=%zz&code=c",
        )) {
            assertNull(q, auth.readCallback(a, q))
        }
        assertEquals(Callback.No("access_denied"), auth.readCallback(a, "error=access_denied&error_description=no&state=${a.state}"))
        // An error counts even when a code comes along with it.
        assertEquals(Callback.No("server_error"), auth.readCallback(a, "code=c&error=server_error&client_id=oaiapp_1&state=${a.state}"))
    }

    @Test
    fun `the client ID belongs to the sign-in`() {
        val first = Attempt(null, redirect)
        for (q in listOf(
            "code=c", "code=c&client_id=", "code=c&client_id=dynamic_agent_client", "code=c&client_id=a&client_id=b", "code=c&client_id=a%26b", "client_id=oaiapp_1", "code=&client_id=oaiapp_1",
            "code=c&code=d&client_id=oaiapp_1",
        )) {
            assertTrue(q, auth.readCallback(first, "$q&state=${first.state}") is Callback.No)
        }
        val next = Attempt("oaiapp_1", redirect)
        val yes = Callback.Yes("c", "oaiapp_1")
        assertEquals(yes, auth.readCallback(next, "code=c&state=${next.state}"))
        assertEquals(yes, auth.readCallback(next, "code=c&client_id=oaiapp_1&state=${next.state}"))
        assertTrue(auth.readCallback(next, "code=c&client_id=oaiapp_2&state=${next.state}") is Callback.No)
    }

    @Test
    fun `the code becomes tokens, and they say whose they are`() {
        val (tokens, who, client) = signIn()
        assertEquals(ChatGptAuth.Who("sub-user-1", "user-1@example.com"), who)
        assertTrue(tokens.planUse)
        assertEquals("access-3" to "refresh-3", tokens.access to tokens.refresh)
        assertEquals(now.plusSeconds(3600), tokens.expiresAt)
        assertEquals(openAi.now.plusSeconds(3000).epochSecond, tokens.renewFrom?.epochSecond)
        val asked = openAi.seen.last()
        assertEquals("POST /api/accounts/oauth/token", "${asked.method} ${asked.path}")
        assertEquals("application/x-www-form-urlencoded", asked.headers["content-type"])
        assertEquals(setOf("grant_type", "client_id", "code", "code_verifier", "redirect_uri", "resource"), asked.form.keys)
        assertEquals(client, asked.form["client_id"])
        // There is no secret to send, and none is made up.
        assertFalse("authorization" in asked.headers)
        // They are kept as text and read again just the same (to the second).
        val kept = tokens.copy(expiresAt = Instant.ofEpochSecond(tokens.expiresAt.epochSecond))
        assertEquals(kept, ChatGptTokens.of(tokens.toJson()))
        val bare = ChatGptTokens("a", null, Instant.ofEpochSecond(5))
        assertEquals(bare, ChatGptTokens.of(bare.toJson()))
        for (s in listOf("", "{}", "[]", "sk-key", """{"access":"a"}""", """{"expires":5}""")) assertNull(s, ChatGptTokens.of(s))
    }

    @Test
    fun `without the use of the plan it is a sign-in all the same`() {
        openAi.allowsPlan = false
        val (tokens, who) = signIn()
        assertFalse(tokens.planUse)
        assertEquals("sub-user-1", who.subject)
    }

    @Test
    fun `an ID token is only believed when OpenAI signed it for this app and this sign-in`() {
        val other = FakeOpenAi.newKey()
        val good = openAi.signing
        val head = openAi.header
        fun turnedDown(why: String, change: () -> Unit) {
            change()
            val e = failure { signIn() }
            assertEquals(why, "chatgpt_not_signed_in", e.code)
            openAi.signing = good
            openAi.known = mapOf("key-1" to good)
            openAi.header = head
            openAi.claims = { it }
        }
        turnedDown("another key") { openAi.signing = other }
        turnedDown("a key it doesn't have") { openAi.header = head.replace("key-1", "key-2") }
        turnedDown("no key named") { openAi.header = """{"alg":"RS256"}""" }
        turnedDown("no keys at all") { openAi.known = emptyMap() }
        turnedDown("not signed") { openAi.header = head.replace("RS256", "none") }
        turnedDown("signed with a shared secret") { openAi.header = head.replace("RS256", "HS256") }
        turnedDown("no JSON") { openAi.header = "RS256" }
        fun claim(k: String, v: Any?) = turnedDown("$k = $v") { openAi.claims = { it + (k to v) } }
        claim("iss", "https://auth.example.com")
        claim("iss", null)
        claim("aud", listOf("oaiapp_x"))
        claim("aud", "oaiapp_x")
        claim("aud", null)
        claim("azp", "oaiapp_x")
        claim("nonce", "another")
        claim("nonce", null)
        claim("sub", null)
        claim("sub", "")
        claim("exp", null)
        claim("iat", null)
        turnedDown("for two, without saying which") { openAi.claims = { it + ("aud" to (it.getValue("aud") as List<*>) + "oaiapp_x") } }

        // These hold.
        openAi.claims = { it + ("aud" to (it.getValue("aud") as List<*>).single()) }
        signIn()
        openAi.claims = { it + mapOf("aud" to (it.getValue("aud") as List<*>) + "oaiapp_x", "azp" to (it.getValue("aud") as List<*>).first()) }
        signIn()
        openAi.claims = { it - "email" }
        assertNull(signIn().second.email)
        openAi.claims = { it }
        openAi.known = mapOf("key-0" to other, "key-1" to good)
        signIn()
    }

    @Test
    fun `a phone clock that is far ahead gets a message of its own`() {
        now = openAi.now.plusSeconds(3604)
        signIn()
        now = openAi.now.plusSeconds(3606)
        assertEquals("chatgpt_clock", failure { signIn() }.code)
        // Behind it harms nothing: only OpenAI's own clock ends the tokens.
        now = openAi.now.minusSeconds(100_000)
        signIn()
    }

    @Test
    fun `a code works once and only with what this app kept to itself`() {
        val a = Attempt(null, redirect)
        val yes = visit(a) as Callback.Yes
        val keys = auth.keys()
        assertEquals("chatgpt_not_signed_in", failure { auth.exchange(Attempt(null, redirect), yes, keys) }.code) // another verifier
        assertEquals("chatgpt_not_signed_in", failure { auth.exchange(a, yes, keys) }.code) // and now it is used up
    }

    @Test
    fun `what the token address answers instead says what to do`() {
        val a = Attempt(null, redirect)
        val yes = visit(a) as Callback.Yes
        val keys = auth.keys()
        for ((answer, code) in listOf(
            (400 to """{"error":"invalid_grant"}""") to "chatgpt_not_signed_in",
            (400 to """{"error":{"code":"invalid_request","message":"x"}}""") to "chatgpt_not_signed_in",
            (400 to "") to "chatgpt_not_signed_in",
            (302 to "http://127.0.0.1:1/") to "chatgpt_not_signed_in", // the code goes nowhere else
            (401 to """{"error":"invalid_client"}""") to ChatGptAuth.CLIENT_GONE,
            (403 to """{"error":{"code":"unsupported_country_region_territory"}}""") to "forbidden",
            (403 to "<html>") to "forbidden",
            (429 to "") to "rate_limited",
            (500 to "<html>") to "upstream_error",
            (503 to "") to "upstream_error",
            (200 to "<html>") to "chatgpt_not_signed_in",
            (200 to """{"access_token":"a"}""") to "chatgpt_not_signed_in",
            (200 to """{"access_token":"a","id_token":"x.y"}""") to "chatgpt_not_signed_in",
            (200 to """{"access_token":"a","id_token":"!.!.!"}""") to "chatgpt_not_signed_in",
        )) {
            openAi.instead = { if (it.path.endsWith("/token")) answer else null }
            val e = failure { auth.exchange(a, yes, keys) }
            assertEquals("$answer", code to "ChatGPT", e.code to e.provider)
        }
        openAi.instead = { 503 to "" }
        assertEquals("upstream_error", failure { auth.keys() }.code)
        // Nothing out there at all: it is worth another try as it is.
        assertEquals("unreachable", failure { ChatGptAuth("http://127.0.0.1:1").exchange(a, yes, keys) }.code)
        HangsUp(HangsUp.halfway("200 OK", """{"access_""")).use { s -> assertEquals("network", failure { ChatGptAuth(s.url).keys() }.code) }
    }

    @Test
    fun `tokens are renewed with the refresh token, which works once`() {
        val (first, _, client) = signIn()
        val second = auth.refresh(client, first)
        assertNotEquals(first.access, second.access)
        assertNotEquals(first.refresh, second.refresh)
        assertTrue(second.planUse)
        assertEquals(setOf("grant_type", "client_id", "refresh_token", "resource"), openAi.seen.last().form.keys)
        assertEquals("chatgpt_signed_out", failure { auth.refresh(client, first) }.code) // reused
        assertEquals("chatgpt_signed_out", failure { auth.refresh(client, second.copy(refresh = null)) }.code)
        openAi.disconnect()
        assertEquals("chatgpt_signed_out", failure { auth.refresh(client, second) }.code)
        // What the answer leaves out stays as it was.
        openAi.instead = { 200 to """{"access_token":"next"}""" }
        val third = auth.refresh(client, second)
        assertEquals(ChatGptTokens("next", second.refresh, now.plusSeconds(3600), null, second.scopes), third)
        openAi.instead = { 200 to """{"access_token":"next","scope":"openid","expires_in":60,"earliest_refresh_at":"2026-12-24T10:00:00Z"}""" }
        val fourth = auth.refresh(client, second)
        assertFalse(fourth.planUse)
        assertEquals(now.plusSeconds(60) to Instant.parse("2026-12-24T10:00:00Z"), fourth.expiresAt to fourth.renewFrom)
    }

    @Test
    fun `only OpenAI's own word ends a sign-in`() {
        val (tokens, _, client) = signIn()
        for ((answer, code) in listOf(
            (400 to """{"error":"invalid_grant"}""") to "chatgpt_signed_out",
            (401 to """{"error":{"code":"refresh_token_expired"}}""") to "chatgpt_signed_out",
            (401 to """{"error":{"code":"refresh_token_invalidated"}}""") to "chatgpt_signed_out",
            (401 to """{"error":"invalid_client"}""") to ChatGptAuth.CLIENT_GONE,
            (400 to """{"error":"invalid_request"}""") to "upstream_error",
            (403 to "") to "forbidden",
            (429 to "") to "rate_limited",
            (500 to "") to "upstream_error",
            (200 to "<html>a hotel's sign-in page</html>") to "upstream_error",
            (302 to "http://127.0.0.1:1/") to "upstream_error",
        )) {
            openAi.instead = { answer }
            assertEquals("$answer", code, failure { auth.refresh(client, tokens) }.code)
        }
        openAi.instead = { null }
        auth.refresh(client, tokens) // none of that used it up
    }

    @Test
    fun `signing out is told to OpenAI, at the address it names itself`() {
        val (tokens, _, client) = signIn()
        assertTrue(openAi.hasRefresh(tokens.refresh))
        assertTrue(auth.revoke(client, tokens.refresh!!))
        assertFalse(openAi.hasRefresh(tokens.refresh))
        assertEquals(setOf("token", "token_type_hint", "client_id"), openAi.seen.last().form.keys)

        // Not certain: told that it isn't.
        openAi.instead = { if (it.path.endsWith("/revoke")) 400 to "{}" else null }
        assertFalse(auth.revoke(client, "r"))
        FakeOpenAi().use { elsewhere ->
            openAi.instead = { 200 to """{"revocation_endpoint":"${elsewhere.url}/api/accounts/oauth/revoke"}""" }
            assertFalse(auth.revoke(client, "r"))
            assertTrue(elsewhere.seen.isEmpty()) // the token goes to OpenAI and nowhere else
        }
        assertFalse(ChatGptAuth("http://127.0.0.1:1").revoke(client, "r"))
        // A second try when the first one goes wrong at its end.
        var tries = 0
        openAi.instead = { if (it.path.endsWith("/revoke") && ++tries == 1) 503 to "" else null }
        assertTrue(auth.revoke(client, "r"))
        assertEquals(2, tries)
    }
}
