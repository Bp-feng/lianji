package com.gymlog.app.data.ai

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** A server on this computer that answers every request with [reply] as it stands, whole or not, and hangs up. */
internal class HangsUp(private val reply: String) : AutoCloseable {
    private val socket = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    val url get() = "http://127.0.0.1:${socket.localPort}"

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { c ->
                        readRequest(c.getInputStream())
                        c.getOutputStream().write(reply.toByteArray())
                    }
                } catch (_: IOException) {
                }
            }
        }
    }

    /** All of it: closed with something unread, the connection would be reset instead. */
    private fun readRequest(input: InputStream) {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val b = input.read()
            if (b < 0) return
            head.append(b.toChar())
        }
        val length = Regex("content-length: *(\\d+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)?.toInt() ?: 0
        input.readNBytes(length)
    }

    override fun close() = socket.close()

    companion object {
        fun whole(status: String, said: String) = "HTTP/1.1 $status\r\nContent-Length: ${said.toByteArray().size}\r\n\r\n$said"

        /** A chunked reply whose body stops after [said], before its end. */
        fun halfway(status: String, said: String): String {
            val size = said.toByteArray().size
            return "HTTP/1.1 $status\r\nTransfer-Encoding: chunked\r\n\r\n${size.toString(16)}\r\n$said\r\n"
        }
    }
}
