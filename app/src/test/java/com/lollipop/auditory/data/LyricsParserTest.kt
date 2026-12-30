package com.lollipop.auditory.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsParserTest {

    @Test
    fun parsesLrcWithMultipleTimestampsAndSkipsMetadata() {
        val lrc = """
            [ti:测试歌曲]
            [ar:歌手]
            [00:01.00][00:05.500]第一行
            [00:10.25]第二行
            [01:02.5]第三行
        """.trimIndent()

        val lines = LyricsParser.parse(lrc)

        assertEquals(4, lines.size)
        assertEquals(1_000L, lines[0].timeMs)
        assertEquals("第一行", lines[0].text)
        assertEquals(5_500L, lines[1].timeMs)
        assertEquals("第一行", lines[1].text)
        assertEquals(10_250L, lines[2].timeMs)
        assertEquals("第二行", lines[2].text)
        assertEquals(62_500L, lines[3].timeMs)
    }

    @Test
    fun indexAtFollowsPlaybackPosition() {
        val lines = listOf(
            LyricLine(1_000L, "A"),
            LyricLine(5_000L, "B"),
            LyricLine(10_000L, "C"),
        )

        assertEquals(-1, LyricsParser.indexAt(lines, 500L))
        assertEquals(0, LyricsParser.indexAt(lines, 1_000L))
        assertEquals(0, LyricsParser.indexAt(lines, 4_999L))
        assertEquals(1, LyricsParser.indexAt(lines, 7_000L))
        assertEquals(2, LyricsParser.indexAt(lines, 60_000L))
        assertEquals(-1, LyricsParser.indexAt(emptyList(), 0L))
    }
}
