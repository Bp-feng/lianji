package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.nio.file.Files
import java.time.Instant
import java.util.Collections
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Keeps the ChatGPT profile in memory. */
internal class MemoryStore : ChatGptStore {
    override val hostId = "urn:uuid:00000000-0000-4000-8000-000000000000"
    var profile = ChatGptProfile()
    override fun load() = profile
    override fun save(p: ChatGptProfile) {
        profile = p
    }
}

/** Signing in to ChatGPT, asking with that sign-in while it lasts, and signing out, with [FakeOpenAi] and a browser made of a few lines. */
class ChatGptAccountTest {
    private val openAi = FakeOpenAi()
    private val dir: File = Files.createTempDirectory("chatgpt").toFile()
    private val vault = KeyVault(dir, TestBox())
    private val store = MemoryStore()
    private var changes = 0
    private val account = account(openAi.url)

    private fun account(url: String) = ChatGptAccount(vault, store, ChatGptAuth(url) { openAi.now }, { openAi.now }) { changes++ }

    @After
    fun cleanUp() {
        openAi.close()
        dir.deleteRecursively()
    }

    private val tokens get() = vault.load(AiProvider.CHATGPT)?.let(ChatGptTokens::of)

    /** The pages OpenAI was asked for and what the browser showed in the end. */
    private val pages = Collections.synchronizedList(mutableListOf<String>())
    private val shown = Collections.synchronizedList(mutableListOf<String>())
    private var backs = 0

    private fun get(url: String): String = (URL(url).openConnection() as HttpURLConnection).run {
        val ok = responseCode in 200..299
        (if (ok) inputStream else errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
    }

    private suspend fun signInWith(a: ChatGptAccount, anew: Boolean = false, agree: Boolean = true, limit: Duration = 1.minutes, browser: (String) -> Unit = { page ->
        shown += get(openAi.browse(page, agree))
    }) {
        val tabs = mutableListOf<Thread>()
        try {
            a.signIn(anew, limit, open = { page ->
                pages += page
                tabs += thread(isDaemon = true) { browser(page) }
            }, back = { backs++ })
        } finally {
            tabs.forEach { it.join(10_000) } // until it has shown its page
        }
    }

    private fun signIn(anew: Boolean = false, agree: Boolean = true) = runBlocking { signInWith(account, anew, agree) }

    private fun failure(run: () -> Unit): CoachError = try {
        run()
        throw AssertionError("nothing was thrown")
    } catch (e: CoachError) {
        e
    }

    private fun asked(page: String) = FakeOpenAi.params(page.substringAfter('?'))

    @Test
    fun `signing in keeps the tokens sealed and the account by its name`() {
        store.profile = ChatGptProfile(told = true)
        signIn()
        assertEquals(ChatGptProfile("oaiapp_1", "sub-user-1", "user-1@example.com", planUse = true, told = true), store.profile)
        assertEquals("access-3" to "refresh-3", tokens?.access to tokens?.refresh)
        assertTrue(changes > 0)
        assertEquals(1, backs)
        assertTrue(shown.single(), "马上就好" in shown.single() && "回到练迹" in shown.single())
        for (f in dir.walk().filter { it.isFile }) assertFalse(f.name, "access-3" in f.readBytes().toString(Charsets.ISO_8859_1))
        // The code is good for one time, so all else that is needed was there before it was used.
        assertEquals(listOf("GET /.well-known/jwks.json", "POST /api/accounts/oauth/token"), openAi.paths())
        assertEquals("access-3", account.withToken { it })
        assertEquals(2, openAi.seen.size)
    }

    @Test
    fun `the next sign-in is for the same account, unless another is wanted`() {
        signIn()
        assertTrue(account.signOut())
        assertNull(tokens)
        assertEquals("oaiapp_1" to "user-1@example.com", store.profile.clientId to store.profile.email)
        signIn()
        asked(pages[1]).let {
            assertEquals(listOf("oaiapp_1", "user-1@example.com", null), listOf(it["client_id"], it["login_hint"], it["prompt"]))
            assertEquals(asked(pages[0])["ext_agent_host_id"], it["ext_agent_host_id"])
            assertNotEquals(asked(pages[0])["state"], it["state"])
        }
        assertTrue(account.signOut())
        openAi.user = "user-2"
        signIn(anew = true)
        asked(pages[2]).let { assertEquals("dynamic_agent_client" to null, it["client_id"] to it["login_hint"]) }
        assertEquals("sub-user-2" to "user-2@example.com", store.profile.subject to store.profile.email)
        assertNotEquals("oaiapp_1", store.profile.clientId)
    }

    @Test
    fun `a no leaves everything as it was`() {
        assertEquals("chatgpt_declined", failure { signIn(agree = false) }.code)
        assertEquals(ChatGptProfile() to null, store.profile to tokens)
        assertTrue(shown.single(), "没有登录" in shown.single())
        signIn()
        val before = store.profile to tokens
        assertEquals("chatgpt_declined", failure { signIn(agree = false) }.code)
        assertEquals("chatgpt_declined", failure { signIn(anew = true, agree = false) }.code)
        assertEquals(before, store.profile to tokens)
        assertEquals(4, backs)
        // Something else than a no.
        val e = failure { runBlocking { signInWith(account) { get(asked(it).getValue("redirect_uri") + "?error=server_error&state=" + asked(it)["state"]).let(shown::add) } } }
        assertEquals("chatgpt_not_signed_in", e.code)
        assertTrue(shown.last(), "登录没有完成" in shown.last())
    }

    @Test
    fun `nobody comes back`() {
        val e = failure { runBlocking { signInWith(account, limit = 200.milliseconds) {} } }
        assertEquals("chatgpt_timeout" to "ChatGPT", e.code to e.provider)
        assertEquals(0, backs)
        assertTrue(LoopbackListenerTest.nobodyListens())
    }

    @Test
    fun `given up halfway, nothing is kept and nobody listens any more`() = runBlocking {
        val opened = CompletableDeferred<String>()
        val job = launch(Dispatchers.IO) { signInWith(account) { opened.complete(it) } }
        opened.await()
        job.cancelAndJoin()
        assertTrue(LoopbackListenerTest.nobodyListens())
        assertEquals(ChatGptProfile() to null, store.profile to tokens)
    }

    @Test
    fun `another account on the same client ID is turned away, and the one signed in stays`() {
        signIn()
        val before = store.profile to tokens
        openAi.user = "user-2"
        assertEquals("chatgpt_other_account", failure { signIn() }.code)
        assertEquals(before, store.profile to tokens)
        // The tokens it brought are given back; the others still work.
        assertEquals("refresh-5", openAi.seen.last().form["token"])
        assertFalse(openAi.hasRefresh("refresh-5"))
        assertTrue(openAi.hasRefresh(tokens?.refresh))
        // Asked for as another account, it takes the place of the first, whose tokens are given back then.
        val old = tokens?.refresh
        signIn(anew = true)
        assertEquals("sub-user-2", store.profile.subject)
        assertFalse(openAi.hasRefresh(old))
        assertTrue(openAi.hasRefresh(tokens?.refresh))
    }

    @Test
    fun `signing in again to the same account doesn't end the new sign-in with the old one`() {
        signIn()
        store.profile = store.profile.copy(models = listOf(ChatGptModel("m", "M")))
        signIn()
        assertTrue(openAi.hasRefresh(tokens?.refresh))
        assertFalse(openAi.paths().any { it.endsWith("/revoke") })
        assertEquals(1, store.profile.models.size)
    }

    @Test
    fun `when the code can't be used, the next try goes on with the same client ID`() {
        openAi.instead = { if (it.path.endsWith("/token")) 500 to "" else null }
        assertEquals("upstream_error", failure { signIn() }.code)
        assertEquals(ChatGptProfile(clientId = "oaiapp_1") to null, store.profile to tokens)
        openAi.instead = { null }
        signIn()
        // Nobody was signed in yet, so there is nobody to ask for by name, nor anything to be allowed again.
        asked(pages[1]).let { assertEquals(listOf("oaiapp_1", null, null), listOf(it["client_id"], it["login_hint"], it["prompt"])) }
        assertEquals("oaiapp_1" to "sub-user-1", store.profile.clientId to store.profile.subject)
        // While somebody is signed in, a new account that fails touches nothing.
        val before = store.profile to tokens
        openAi.user = "user-2"
        openAi.instead = { if (it.path.endsWith("/token")) 500 to "" else null }
        assertEquals("upstream_error", failure { signIn(anew = true) }.code)
        assertEquals(before, store.profile to tokens)
    }

    @Test
    fun `an ID token that doesn't hold signs nobody in`() {
        openAi.claims = { it + ("nonce" to "another") }
        assertEquals("chatgpt_not_signed_in", failure { signIn() }.code)
        assertNull(tokens)
        assertNull(store.profile.subject)
    }

    @Test
    fun `a client ID that OpenAI has forgotten is given up`() {
        signIn()
        account.told()
        assertTrue(account.signOut())
        openAi.instead = { if (it.path.endsWith("/token")) 401 to """{"error":"invalid_client"}""" else null }
        assertEquals("chatgpt_not_signed_in", failure { signIn() }.code)
        assertEquals(ChatGptProfile(told = true), store.profile)
        openAi.instead = { null }
        signIn()
        assertEquals("dynamic_agent_client", asked(pages.last())["client_id"])
        // The same when it comes out while asking.
        openAi.forgetClients()
        openAi.now = openAi.now.plusSeconds(3600)
        val e = failure { account.withToken { it } }
        assertEquals("chatgpt_signed_out" to true, e.code to e.unsent)
        assertEquals(ChatGptProfile(told = true) to null, store.profile to tokens)
    }

    @Test
    fun `without the use of the plan they are signed in but nothing is asked, and the next time they are asked again`() {
        openAi.allowsPlan = false
        signIn()
        assertEquals("sub-user-1" to false, store.profile.subject to store.profile.planUse)
        val e = failure { account.withToken { throw AssertionError("asked") } }
        assertEquals("chatgpt_no_plan_use" to true, e.code to e.unsent)
        openAi.allowsPlan = true
        signIn()
        assertEquals("consent", asked(pages.last())["prompt"])
        assertTrue(store.profile.planUse)
        assertEquals(tokens?.access, account.withToken { it })
    }

    @Test
    fun `the token is renewed when it is about to run out, not before OpenAI allows it`() {
        signIn()
        val start = openAi.now
        fun at(seconds: Long): String {
            openAi.now = start.plusSeconds(seconds)
            return account.withToken { it }
        }
        assertEquals("access-3", at(0))
        assertEquals("access-3", at(3539))
        assertEquals("access-4", at(3541))
        assertEquals("refresh-4", tokens?.refresh)
        // Its last minute, but OpenAI wants it kept a little longer.
        val t = tokens!!
        vault.save(AiProvider.CHATGPT, t.copy(renewFrom = t.expiresAt.minusSeconds(10)).toJson())
        assertEquals("access-4", at(3541 + 3570))
        assertEquals("access-5", at(3541 + 3595))
        // Run out: renewed whatever was said.
        vault.save(AiProvider.CHATGPT, tokens!!.copy(renewFrom = openAi.now.plusSeconds(99_999)).toJson())
        assertEquals("access-6", at(3541 + 3595 + 3600))
    }

    @Test
    fun `a token that is turned down is renewed once`() {
        signIn()
        openAi.runOut()
        val used = mutableListOf<String>()
        val answer = account.withToken { t ->
            used += t
            if (used.size == 1) throw CoachError("key_rejected") else "ok"
        }
        assertEquals("ok" to listOf("access-3", "access-4"), answer to used)
        used.clear()
        assertEquals("key_rejected", failure { account.withToken { t -> used += t; throw CoachError("key_rejected") } }.code)
        assertEquals(listOf("access-4", "access-5"), used)
        // Any other failure is no reason to renew it.
        used.clear()
        assertEquals("chatgpt_limit", failure { account.withToken { t -> used += t; throw CoachError("chatgpt_limit") } }.code)
        assertEquals(listOf("access-5"), used)
    }

    @Test
    fun `questions at the same time renew it once`() = runBlocking {
        signIn()
        openAi.now = openAi.now.plusSeconds(3590)
        val used = (1..8).map { async(Dispatchers.IO) { account.withToken { it } } }.awaitAll()
        assertEquals(setOf("access-4"), used.toSet())
        assertEquals(1, openAi.seen.count { it.form["grant_type"] == "refresh_token" })
        // All of them turned down: one new token does for all as well.
        val again = (1..8).map { async(Dispatchers.IO) { account.withToken { if (it == "access-4") throw CoachError("key_rejected") else it } } }.awaitAll()
        assertEquals(setOf("access-5"), again.toSet())
        assertEquals(2, openAi.seen.count { it.form["grant_type"] == "refresh_token" })
    }

    @Test
    fun `with no connection or OpenAI down the sign-in stays`() {
        signIn()
        val before = store.profile to tokens
        openAi.now = openAi.now.plusSeconds(3600)
        val e = failure { account("http://127.0.0.1:1").withToken { it } }
        assertEquals("unreachable" to true, e.code to e.unsent)
        for ((answer, code) in listOf((500 to "") to "upstream_error", (429 to "") to "rate_limited", (403 to "") to "forbidden", (200 to "<html>") to "upstream_error")) {
            openAi.instead = { answer }
            assertEquals(code to true, failure { account.withToken { it } }.let { it.code to it.unsent })
        }
        assertEquals(before, store.profile to tokens)
        openAi.instead = { null }
        assertEquals("access-4", account.withToken { it })
    }

    @Test
    fun `ended by OpenAI, it is signed out here but known for the next time`() {
        signIn()
        openAi.disconnect()
        val e = failure { account.withToken { throw CoachError("key_rejected") } }
        assertEquals("chatgpt_signed_out" to true, e.code to e.unsent)
        assertNull(tokens)
        assertEquals("oaiapp_1" to "user-1@example.com", store.profile.clientId to store.profile.email)
        assertEquals("no_key", failure { account.withToken { it } }.code)
    }

    @Test
    fun `the use of the plan can be taken back later`() {
        signIn()
        openAi.now = openAi.now.plusSeconds(3600)
        openAi.instead = { if (it.path.endsWith("/token")) 200 to """{"access_token":"a","refresh_token":"r","scope":"openid email"}""" else null }
        assertEquals("chatgpt_no_plan_use", failure { account.withToken { it } }.code)
        assertFalse(store.profile.planUse)
        assertEquals("r", tokens?.refresh)
    }

    @Test
    fun `signing out works without a connection too, and says that OpenAI wasn't told`() {
        assertTrue(account.signOut()) // nobody was signed in
        signIn()
        val refresh = tokens?.refresh
        assertTrue(account.signOut())
        assertFalse(openAi.hasRefresh(refresh))
        signIn()
        assertFalse(account("http://127.0.0.1:1").signOut())
        assertNull(tokens)
        assertEquals("oaiapp_1", store.profile.clientId)
    }

    @Test
    fun `back from the browser, a moment without a connection doesn't lose the sign-in`() {
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        var late: FakeOpenAi? = null
        try {
            runBlocking {
                account("http://127.0.0.1:$port").signIn(anew = false, open = { page ->
                    thread(isDaemon = true) {
                        val q = asked(page)
                        get("${q["redirect_uri"]}?error=&state=other") // not ours: the wait goes on
                        // OpenAI is there only after the browser has come back.
                        thread(isDaemon = true) {
                            Thread.sleep(1500)
                            late = FakeOpenAi(port)
                        }
                        get("${q["redirect_uri"]}?code=c&client_id=oaiapp_9&state=${q["state"]}")
                    }
                }, back = {})
            }
        } catch (e: CoachError) {
            // Reached: this one doesn't know the code, which is what it says.
            assertEquals("chatgpt_not_signed_in", e.code)
        }
        assertEquals(listOf("GET /.well-known/jwks.json", "POST /api/accounts/oauth/token"), late?.paths())
        late?.close()
    }

    @Test
    fun `the model is the one chosen while the plan has it, else the first`() {
        assertNull(account.model("sol"))
        account.saveModels(listOf(ChatGptModel("sol", "GPT Sol"), ChatGptModel("luna", "GPT Luna")))
        assertEquals(listOf("sol", "luna", "sol"), listOf("", "luna", "gone").map(account::model))
    }
}
