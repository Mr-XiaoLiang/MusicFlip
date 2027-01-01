package com.lollipop.auditory.output.network

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket

/** GENA 事件回调服务器：接收渲染器 NOTIFY 并返回最近一次事件的属性表。 */
class DlnaEventServer(
    private val onEvent: (Map<String, String>) -> Unit,
) {

    private var serverSocket: ServerSocket? = null
    private var thread: Thread? = null

    val port: Int get() = serverSocket?.localPort ?: 0

    fun start(): Boolean {
        if (serverSocket != null) return true
        return runCatching {
            val socket = ServerSocket(0)
            serverSocket = socket
            thread = Thread({
                while (!socket.isClosed) {
                    try {
                        val client = socket.accept()
                        handle(client)
                    } catch (_: Throwable) {
                        if (socket.isClosed) break
                    }
                }
            }, "MusicFlipGENA").apply { isDaemon = true; start() }
            true
        }.getOrDefault(false)
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        thread?.interrupt()
        thread = null
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 3000
                val input = BufferedInputStream(client.getInputStream())
                val requestLine = readLine(input) ?: return
                var contentLength = 0
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isBlank()) break
                    if (line.startsWith("CONTENT-LENGTH:", true)) {
                        contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                }
                val body = if (contentLength > 0) {
                    val bytes = ByteArray(contentLength.coerceAtMost(256 * 1024))
                    var read = 0
                    while (read < bytes.size) {
                        val n = input.read(bytes, read, bytes.size - read)
                        if (n <= 0) break
                        read += n
                    }
                    String(bytes, 0, read, Charsets.UTF_8)
                } else ""
                val out = client.getOutputStream()
                out.write("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
                out.flush()
                if (requestLine.contains("NOTIFY", true)) {
                    val lastChange = DlnaSoap.extractTag(body, "LastChange")
                    if (!lastChange.isNullOrBlank()) {
                        val decoded = lastChange
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace("&apos;", "'")
                            .replace("&amp;", "&")
                        onEvent(DlnaModels.parseLastChange(decoded))
                    }
                }
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            if (b == '\r'.code) continue
            sb.append(b.toChar())
            if (sb.length > 8192) return sb.toString()
        }
    }

}
