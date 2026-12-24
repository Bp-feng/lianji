package com.gymlog.app.data.ai

import com.gymlog.app.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/**
 * The address on this phone where the browser comes back to after a sign-in: http://127.0.0.1:1455/auth/callback, or
 * another port when that one is taken. Only this phone can reach it, but any page or app on it can, so whatever is not the
 * call waited for is turned away and the wait goes on.
 */
internal class LoopbackListener(preferred: Int = 1455) : Closeable {
    /** What the browser shows, with a link [back] to the app (its words). */
    class Page(val title: String, val text: String, val back: String, val status: String = "200 OK")

    private val socket: ServerSocket = runCatching { listen(preferred) }.getOrElse { listen(0) }
    private val host = "127.0.0.1:${socket.localPort}"
    val redirectUri: String = "http://$host$PATH"

    /**
     * Waits for the call that [read] takes: it is given what follows the "?" and returns what came of it, or null for a
     * call that isn't the right one. The browser is shown [page]'s page for either. Ends once, and stops listening then,
     * also when it is cancelled.
     */
    suspend fun <T : Any> await(read: (String) -> T?, page: (T?) -> Page): T = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { close() }
        val found = AtomicBoolean()
        thread(isDaemon = true, name = "sign-in") {
            while (true) {
                val c = try {
                    socket.accept()
                } catch (_: IOException) {
                    break
                }
                // Each on its own: a browser may open a connection that it then says nothing on.
                thread(isDaemon = true, name = "sign-in-call") {
                    val got = try {
                        c.use { answer(it, read, page) }
                    } catch (_: IOException) {
                        null
                    }
                    if (got != null && found.compareAndSet(false, true)) {
                        close()
                        waiting.resume(got)
                    }
                }
            }
        }
    }

    override fun close() = socket.close()

    private fun <T : Any> answer(c: Socket, read: (String) -> T?, page: (T?) -> Page): T? {
        c.soTimeout = 10_000
        val lines = head(c.getInputStream()) ?: return null
        val request = lines.first().split(' ')
        val hosts = lines.drop(1).filter { it.substringBefore(':').equals("host", ignoreCase = true) }.map { it.substringAfter(':').trim() }
        val target = request.getOrNull(1).orEmpty()
        val (got, shown) = when {
            // With another name for this phone, or anything but a plain visit, it isn't the browser coming back.
            request.size != 3 || request[0] != "GET" || hosts != listOf(host) -> null to reply("400 Bad Request", "")
            target.substringBefore('?') != PATH -> null to reply("404 Not Found", "")
            else -> read(target.substringAfter('?', "")).let { it to page(it).let { p -> reply(p.status, html(p)) } }
        }
        c.getOutputStream().write(shown)
        return got
    }

    companion object {
        private const val PATH = "/auth/callback"
        private const val MAX_HEAD = 32 * 1024

        private fun listen(port: Int) = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), port))
        }

        /** The request's lines up to the empty one; null when it breaks off or goes on too long. */
        private fun head(input: InputStream): List<String>? {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val b = input.read()
                if (b < 0 || head.length >= MAX_HEAD) return null
                head.append(b.toChar())
            }
            return head.removeSuffix("\r\n\r\n").split("\r\n")
        }

        private fun reply(status: String, html: String): ByteArray {
            val body = html.toByteArray()
            return (
                "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n" +
                    // The page's address has the code in it: it isn't kept, no other site is told, and nothing else is loaded.
                    "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n" +
                    "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII) + body
        }

        private fun html(p: Page) = """
            <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <meta name="color-scheme" content="light dark"><title>${p.title}</title>
            <style>body{font-family:sans-serif;max-width:26rem;margin:20vh auto 0;padding:0 24px;line-height:1.6}h1{font-size:1.4rem}
            a{display:inline-block;margin-top:12px;padding:10px 22px;border-radius:99px;background:#2347d5;color:#fff;text-decoration:none}</style>
            </head><body><h1>${p.title}</h1><p>${p.text}</p><a href="${BuildConfig.APPLICATION_ID}:/back">${p.back}</a></body></html>
        """.trimIndent()
    }
}
