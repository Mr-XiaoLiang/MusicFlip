package com.lollipop.auditory.output.network

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.UUID
import kotlinx.coroutines.runBlocking

data class DlnaTrackSource(
    val track: Track,
    val uri: Uri,
    val mimeType: String,
)

/**
 * 本机 DLNA 媒体服务：仅监听当前局域网接口，使用随机令牌保护访问；
 * 支持源格式直接传输、WAV 转码缓存、封面与 HTTP Range。
 */
class LocalMediaServer(
    private val context: Context,
    private val renderer: DlnaRenderer,
    private val resolver: (String) -> DlnaTrackSource?,
) {

    private val token = UUID.randomUUID().toString().replace("-", "")
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val transcodeLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private val coverCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    val port: Int get() = serverSocket?.localPort ?: 0

    fun start(): Boolean {
        if (serverSocket != null) return true
        return runCatching {
            val socket = ServerSocket(0)
            serverSocket = socket
            Log.d("DlnaMediaServer", "started port=${socket.localPort} base=${'$'}{baseUrl()}")
            acceptThread = Thread({
                while (!socket.isClosed) {
                    try {
                        val client = socket.accept()
                        Thread({ handleClient(client) }, "MusicFlipDLNA-Client").start()
                    } catch (_: Throwable) {
                        if (socket.isClosed) break
                    }
                }
            }, "MusicFlipDLNA-Accept").apply { isDaemon = true; start() }
            true
        }.getOrDefault(false)
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread?.interrupt()
        acceptThread = null
    }

    fun baseUrl(): String {
        val ip = DlnaSoap.localIpAddress() ?: "127.0.0.1"
        return "http://$ip:$port"
    }

    fun mediaPlan(track: Track): MediaPlan {
        val source = resolver(track.id) ?: return MediaPlan(null, null, false)
        val mime = normalizeMime(source.mimeType.ifBlank { guessMime(source.uri, track) })
        val direct = isDirectSupported(mime)
        Log.d("DlnaMediaServer", "plan ${track.id} mime=$mime direct=$direct base=${'$'}{baseUrl()}")
        return if (direct) {
            MediaPlan(baseUrl() + "/media/$token/${Uri.encode(track.id)}?mode=direct", mime, false)
        } else {
            val rate = if (track.sampleRate == 48000) 48000 else 44100
            MediaPlan(baseUrl() + "/media/$token/${Uri.encode(track.id)}?mode=wav", "audio/wav", true)
        }
    }

    fun coverUrl(track: Track): String? {
        if (track.artworkKey.isNullOrBlank()) return null
        return baseUrl() + "/cover/$token/${Uri.encode(track.id)}"
    }

    private fun isDirectSupported(mime: String): Boolean {
        if (renderer.protocolInfo.isEmpty()) return false
        return renderer.protocolInfo.any { info ->
            info.protocol == "http-get" &&
                (info.mimeType.equals(mime, true) || (mime == "audio/wav" && info.mimeType in setOf("audio/x-wav", "audio/wav", "audio/L16")))
        }
    }

    private fun normalizeMime(mime: String): String = when (mime.lowercase()) {
        "audio/x-flac" -> "audio/flac"
        "audio/mp3" -> "audio/mpeg"
        "audio/x-wav" -> "audio/wav"
        "audio/mp4" -> "audio/mp4"
        else -> mime.lowercase()
    }

    private fun guessMime(uri: Uri, track: Track): String {
        val path = uri.lastPathSegment.orEmpty().ifBlank { track.title }
        return when (path.substringAfterLast('.', "").lowercase()) {
            "flac" -> "audio/flac"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a", "aac", "mp4" -> "audio/mp4"
            "ogg", "opus" -> "audio/ogg"
            else -> "audio/flac"
        }
    }

    private fun handleClient(client: Socket) {
        client.use { socket ->
            try {
                socket.soTimeout = 15_000
                val input = BufferedInputStream(socket.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val target = parts[1]
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isBlank()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
                Log.d("DlnaMediaServer", "request $method $target from ${socket.inetAddress?.hostAddress}")
                val path = target.substringBefore('?')
                val query = target.substringAfter('?', "")
                if (!path.startsWith("/media/$token/") && !path.startsWith("/cover/$token/")) {
                    respondEmpty(socket, 404)
                    return
                }
                if (path.startsWith("/cover/$token/")) {
                    val trackId = URLDecoder.decode(path.removePrefix("/cover/$token/"), "UTF-8")
                    serveCover(socket, method, trackId)
                    return
                }
                val trackId = URLDecoder.decode(path.removePrefix("/media/$token/"), "UTF-8")
                val mode = query.split('&').firstOrNull { it.startsWith("mode=") }?.substringAfter('=') ?: "direct"
                serveMedia(socket, method, trackId, mode, headers)
            } catch (_: Throwable) {
                runCatching { respondEmpty(socket, 500) }
            }
        }
    }

    private fun serveMedia(
        socket: Socket,
        method: String,
        trackId: String,
        mode: String,
        headers: Map<String, String>,
    ) {
        val source = resolver(trackId)
        if (source == null) {
            respondEmpty(socket, 404)
            return
        }
        if (mode == "wav") {
            val output = File(context.cacheDir, "dlna/${sanitize(trackId)}-${if (source.track.sampleRate == 48000) 48000 else 44100}.wav")
            val lock = transcodeLocks.computeIfAbsent(output.absolutePath) { Any() }
            synchronized(lock) {
                if (!output.isFile || output.length() <= 44L) {
                    runCatching { runBlocking { WavTranscoder.transcode(context, source.track, output) } }
                }
            }
            if (!output.isFile || output.length() <= 44L) {
                respondEmpty(socket, 500)
                return
            }
            serveFile(socket, method, output, "audio/wav", headers)
        } else {
            val input = runCatching { context.contentResolver.openInputStream(source.uri) }.getOrNull()
            if (input == null) {
                respondEmpty(socket, 404)
                return
            }
            input.use { stream ->
                val mime = normalizeMime(source.mimeType.ifBlank { guessMime(source.uri, source.track) })
                val afd = runCatching { context.contentResolver.openAssetFileDescriptor(source.uri, "r") }.getOrNull()
                val total = afd?.length?.takeIf { it > 0 } ?: -1L
                runCatching { afd?.close() }
                val requested = parseRangeHeader(headers["range"])
                val range = if (requested != null && total > 0) {
                    val start = requested.first.coerceIn(0, total - 1)
                    val end = (if (requested.second == Long.MAX_VALUE) total - 1 else requested.second).coerceAtMost(total - 1)
                    if (end >= start) start to end else null
                } else null
                val out = socket.getOutputStream()
                val header = buildString {
                    append(if (range != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $mime\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    if (total > 0) {
                        val start = range?.first ?: 0L
                        val end = range?.second ?: (total - 1)
                        append("Content-Length: ${end - start + 1}\r\n")
                        if (range != null) append("Content-Range: bytes $start-$end/$total\r\n")
                    }
                    appendDlnaHeaders(this)
                    append("Connection: close\r\n\r\n")
                }
                out.write(header.toByteArray(Charsets.US_ASCII))
                if (method != "HEAD") {
                    if (range != null) {
                        skipFully(stream, range.first)
                        copyLimited(stream, out, range.second - range.first + 1)
                    } else {
                        stream.copyTo(out, 16 * 1024)
                    }
                }
                out.flush()
            }
        }
    }

    private fun serveFile(
        socket: Socket,
        method: String,
        file: File,
        mimeType: String,
        headers: Map<String, String>,
    ) {
        RandomAccessFile(file, "r").use { raf ->
            val total = raf.length()
            val range = parseRangeHeader(headers["range"])
            val start = range?.first?.coerceIn(0, (total - 1).coerceAtLeast(0)) ?: 0L
            val end = range?.second?.coerceAtMost(total - 1) ?: (total - 1)
            val length = if (total == 0L) 0L else (end - start + 1).coerceAtLeast(0)
            val out = socket.getOutputStream()
            val header = buildString {
                append(if (range != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                append("Content-Type: $mimeType\r\n")
                append("Content-Length: $length\r\n")
                append("Accept-Ranges: bytes\r\n")
                if (range != null) append("Content-Range: bytes $start-$end/$total\r\n")
                appendDlnaHeaders(this)
                append("Connection: close\r\n\r\n")
            }
            out.write(header.toByteArray(Charsets.US_ASCII))
            if (method != "HEAD" && length > 0) {
                raf.seek(start)
                val buffer = ByteArray(16 * 1024)
                var remaining = length
                while (remaining > 0) {
                    val read = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
            out.flush()
        }
    }

    private fun serveCover(socket: Socket, method: String, trackId: String) {
        val bytes = coverCache[trackId] ?: runCatching { loadCover(trackId) }.getOrNull()?.also { coverCache[trackId] = it }
        if (bytes == null || bytes.isEmpty()) {
            respondEmpty(socket, 404)
            return
        }
        val out = socket.getOutputStream()
        val header = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        if (method != "HEAD") out.write(bytes)
        out.flush()
    }

    private fun loadCover(trackId: String): ByteArray? {
        val source = resolver(trackId) ?: return null
        val key = source.track.artworkKey
        val albumId = key?.removePrefix("local://album/")?.toLongOrNull()
        val resolver = context.contentResolver
        val bitmap = if (albumId != null && albumId > 0L) {
            runCatching {
                resolver.loadThumbnail(
                    android.content.ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId),
                    android.util.Size(512, 512),
                    null,
                )
            }.getOrNull()
        } else {
            runCatching { resolver.loadThumbnail(source.uri, android.util.Size(512, 512), null) }.getOrNull()
        }
        if (bitmap == null) return null
        val out = ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    private fun respondEmpty(socket: Socket, code: Int) {
        val out = socket.getOutputStream()
        val reason = when (code) { 404 -> "Not Found"; 500 -> "Internal Server Error"; else -> "Error" }
        out.write("HTTP/1.1 $code $reason\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private fun appendDlnaHeaders(sb: StringBuilder) {
        sb.append("transferMode.dlna.org: Streaming\r\n")
        sb.append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n")
    }

    private fun parseRangeHeader(value: String?): Pair<Long, Long>? {
        if (value.isNullOrBlank() || !value.startsWith("bytes=")) return null
        val spec = value.removePrefix("bytes=").substringBefore(',')
        val parts = spec.split('-')
        val start = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val end = parts.getOrNull(1)?.toLongOrNull() ?: Long.MAX_VALUE
        if (end < start) return null
        return start to end
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val buffer = ByteArray(8192)
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read <= 0) break
            remaining -= read
        }
    }

    private fun copyLimited(input: InputStream, out: java.io.OutputStream, limit: Long) {
        val buffer = ByteArray(16 * 1024)
        var remaining = limit
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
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

    private fun sanitize(id: String): String = id.replace(Regex("[^A-Za-z0-9._-]"), "_")

    data class MediaPlan(
        val url: String?,
        val mimeType: String?,
        val transcoded: Boolean,
    )

}
