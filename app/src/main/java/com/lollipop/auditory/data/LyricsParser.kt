package com.lollipop.auditory.data

/** 一行带时间轴的歌词。 */
data class LyricLine(
    val timeMs: Long,
    val text: String,
)

/** LRC 歌词解析与按播放进度定位的纯逻辑。 */
object LyricsParser {

    private val TIME_TAG = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    fun parse(source: String): List<LyricLine> {
        if (source.isBlank()) return emptyList()
        val result = mutableListOf<LyricLine>()
        source.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val matches = TIME_TAG.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = line.substring(matches.last().range.last + 1).trim()
            if (text.isEmpty()) return@forEach
            matches.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: return@forEach
                val seconds = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fractionRaw = match.groupValues[3]
                val fractionMs = when {
                    fractionRaw.isEmpty() -> 0L
                    fractionRaw.length == 1 -> fractionRaw.toLong() * 100L
                    fractionRaw.length == 2 -> fractionRaw.toLong() * 10L
                    else -> fractionRaw.take(3).toLong()
                }
                val timeMs = minutes * 60_000L + seconds * 1000L + fractionMs
                result.add(LyricLine(timeMs, text))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun indexAt(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }
}
