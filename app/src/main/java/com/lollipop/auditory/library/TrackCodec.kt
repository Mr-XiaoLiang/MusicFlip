package com.lollipop.auditory.library

/**
 * [Track] 列表的纯文本编解码，用于 MediaSession 自定义命令传递队列快照。
 * 不依赖 Android Parcelable，可在 JVM 单元测试中直接验证往返一致性。
 */
object TrackCodec {

    private const val FIELD_SEPARATOR = '\u001F'
    private const val RECORD_SEPARATOR = '\u001E'
    private const val ESCAPE = '\\'
    private const val ESCAPED_SEPARATOR = 's'
    private const val ESCAPED_RECORD = 'r'
    private const val ESCAPED_ESCAPE = 'b'

    fun encode(tracks: List<Track>): String {
        return tracks.joinToString(RECORD_SEPARATOR.toString()) { track ->
            val (kind, target) = when (val playback = track.playback) {
                is PlaybackDescriptor.Local -> "L" to playback.uri.toString()
                is PlaybackDescriptor.Remote -> "R" to playback.url
            }
            listOf(
                track.id,
                track.title,
                track.artist,
                track.album,
                track.duration.toString(),
                track.sampleRate.toString(),
                track.bitDepth.toString(),
                track.bitrate.toString(),
                track.mimeType,
                if (track.artworkKey == null) "0" else "1",
                track.artworkKey.orEmpty(),
                kind,
                target,
            ).joinToString(FIELD_SEPARATOR.toString()) { escape(it) }
        }
    }

    fun decode(encoded: String): List<Track> {
        if (encoded.isEmpty()) return emptyList()
        return encoded.split(RECORD_SEPARATOR).mapNotNull { record ->
            val fields = record.split(FIELD_SEPARATOR)
            if (fields.size != 13) return@mapNotNull null
            val id = unescape(fields[0])
            val duration = fields[4].toLongOrNull() ?: 0L
            val sampleRate = fields[5].toIntOrNull() ?: 0
            val bitDepth = fields[6].toIntOrNull() ?: 0
            val bitrate = fields[7].toIntOrNull() ?: 0
            val artworkKey = if (fields[9] == "1") unescape(fields[10]) else null
            val target = unescape(fields[12])
            val playback = when (fields[11]) {
                "R" -> PlaybackDescriptor.Remote(target)
                else -> {
                    val uri = runCatching { android.net.Uri.parse(target) }.getOrNull()
                        ?: return@mapNotNull null
                    PlaybackDescriptor.Local(uri)
                }
            }
            Track(
                id = id,
                title = unescape(fields[1]),
                artist = unescape(fields[2]),
                album = unescape(fields[3]),
                duration = duration,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
                bitrate = bitrate,
                mimeType = unescape(fields[8]),
                artworkKey = artworkKey,
                playback = playback,
            )
        }
    }

    private fun escape(value: String): String {
        return buildString(value.length) {
            for (char in value) {
                when (char) {
                    ESCAPE -> append(ESCAPE).append(ESCAPED_ESCAPE)
                    FIELD_SEPARATOR -> append(ESCAPE).append(ESCAPED_SEPARATOR)
                    RECORD_SEPARATOR -> append(ESCAPE).append(ESCAPED_RECORD)
                    else -> append(char)
                }
            }
        }
    }

    private fun unescape(value: String): String {
        return buildString(value.length) {
            var index = 0
            while (index < value.length) {
                val char = value[index]
                if (char == ESCAPE && index + 1 < value.length) {
                    when (value[index + 1]) {
                        ESCAPED_ESCAPE -> append(ESCAPE)
                        ESCAPED_SEPARATOR -> append(FIELD_SEPARATOR)
                        ESCAPED_RECORD -> append(RECORD_SEPARATOR)
                        else -> append(value[index + 1])
                    }
                    index += 2
                } else {
                    append(char)
                    index++
                }
            }
        }
    }

}
