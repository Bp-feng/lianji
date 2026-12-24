package com.gymlog.app.data.ai

import com.gymlog.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/** The address on this phone where the browser comes back to: who is let in, and what the browser is shown. */
class LoopbackListenerTest {
    companion object {
        /** Whether every listener has ended. (Its port may be another program's by now, so calling it wouldn't tell.) */
        fun nobodyListens(): Boolean = (1..100).any {
            if (it > 1) Thread.sleep(20)
            Thread.getAllStackTraces().keys.none { t -> t.name == "sign-in" }
        }
    }

    private val path = "/auth/callback"
    private val port get() = listener.redirectUri.substringAfter("127.0.0.1:").substringBefore('/').toInt()
    private lateinit var listener: LoopbackListener

    /** Says [raw] to the listener as it is and returns all it answers; "" when it just hangs up. */
    private fun say(raw: String): String = Socket(InetAddress.getLoopbackAddress(), port).use { s ->
        s.soTimeout = 5_000
        s.getOutputStream().write(raw.toByteArray())
        s.shutdownOutput()
        s.getInputStream().readBytes().toString(Charsets.UTF_8)
    }

    private fun visit(target: String, host: String = "127.0.0.1:$port", method: String = "GET") =
        say("$method $target HTTP/1.1\r\nHost: $host\r\nUser-Agent: test\r\nAccept: */*\r\n\r\n")

    /** Listens for "right" while [visits] are made; the answer it ended with. */
    private fun listen(preferred: Int = 0, visits: suspend () -> Unit): String = runBlocking(Dispatchers.IO) {
        LoopbackListener(preferred).use { l ->
            listener = l
            val got = async {
                l.await({ q -> q.takeIf { it.startsWith("right") } }) { ok ->
                    LoopbackListener.Page(if (ok != null) "好了" else "不对", "这个页面可以关掉了。", "回到练迹", if (ok != null) "200 OK" else "400 Bad Request")
                }
            }
            visits()
            withTimeout(10_000) { got.await() }.also { assertTrue(nobodyListens()) }
        }
    }

    @Test
    fun `the right call ends the wait and shows its page`() {
        var page = ""
        assertEquals("right&code=1", listen { page = visit("$path?right&code=1") })
        assertTrue(page, page.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue("好了" in page && "这个页面可以关掉了。" in page)
        assertTrue("""<a href="${BuildConfig.APPLICATION_ID}:/back">回到练迹</a>""" in page)
        // The address in the browser has the code in it: not kept, not passed on, nothing loaded.
        for (h in listOf("Cache-Control: no-store", "Referrer-Policy: no-referrer", "Content-Security-Policy: default-src 'none'", "Connection: close")) assertTrue(h, h in page)
        val body = page.substringAfter("\r\n\r\n")
        assertEquals(body.toByteArray().size, Regex("Content-Length: (\\d+)").find(page)!!.groupValues[1].toInt())
        assertFalse("code=1" in page)
    }

    @Test
    fun `anything else is turned away and the wait goes on`() {
        assertEquals("right", listen {
            assertTrue(visit("$path?wrong").startsWith("HTTP/1.1 400 "))
            assertTrue(visit(path).startsWith("HTTP/1.1 400 "))
            assertTrue(visit("/favicon.ico").startsWith("HTTP/1.1 404 "))
            assertTrue(visit("$path/?right").startsWith("HTTP/1.1 404 "))
            // A page elsewhere that has its name lead to this phone, and a form sent here.
            for (r in listOf(
                visit("$path?right", host = "evil.example:$port"), visit("$path?right", host = "localhost:$port"), visit("$path?right", host = "127.0.0.1"),
                visit("$path?right", method = "POST"), visit("http://127.0.0.1:$port$path?right"),
                say("GET $path?right HTTP/1.1\r\n\r\n"), say("GET $path?right HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nHost: evil.example\r\n\r\n"),
            )) {
                assertFalse(r, r.startsWith("HTTP/1.1 200 ") || "好了" in r)
            }
            assertEquals("", say("GET $path?right HTTP/1.1\r\nHost: 127.0.0.1:$port")) // breaks off
            val endless = runCatching { say("GET $path?right HTTP/1.1\r\nX: ${"x".repeat(40_000)}\r\n\r\n") }.getOrDefault("")
            assertFalse(endless, "好了" in endless)
            visit("$path?right")
        })
    }

    @Test
    fun `a connection that says nothing holds up nobody`() {
        assertEquals("right", listen {
            Socket(InetAddress.getLoopbackAddress(), port).use { visit("$path?right") }
        })
    }

    @Test
    fun `only this phone can reach it, and it ends with the wait`() {
        runBlocking(Dispatchers.IO) {
            val l = LoopbackListener(0).also { listener = it }
            val waiting = launch { l.await<String>({ null }) { LoopbackListener.Page("", "", "") } }
            assertTrue(visit(path).startsWith("HTTP/1.1 200")) // it is there
            assertFalse(Thread.getAllStackTraces().keys.none { it.name == "sign-in" })
            waiting.cancelAndJoin()
            assertTrue(nobodyListens())
        }
        // Another address of this computer's doesn't lead to it.
        val outside = InetAddress.getAllByName(InetAddress.getLocalHost().hostName).filterNot { it.isLoopbackAddress }
        LoopbackListener(0).use { l ->
            listener = l
            for (a in outside) assertTrue("$a", runCatching { Socket().use { it.connect(InetSocketAddress(a, port), 500) } }.isFailure)
        }
    }

    @Test
    fun `another port when the usual one is taken`() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { taken ->
            assertEquals("right", listen(taken.localPort) {
                assertNotEquals(taken.localPort, port)
                visit("$path?right")
            })
        }
    }
}
