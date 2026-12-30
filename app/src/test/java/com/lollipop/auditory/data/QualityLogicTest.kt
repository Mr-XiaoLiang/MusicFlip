package com.lollipop.auditory.data

import com.lollipop.auditory.library.PlaylistEditing
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.QueueEditing
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.ui.MonetColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class QualityLogicTest {

    @Test
    fun autoFitFontSizeConvergesAndRespectsBounds() {
        val limit = 48f
        val solved = AutoFitFontSize.solve(minSp = 12f, maxSp = 120f) { it <= limit }

        assertTrue(solved <= limit)
        assertTrue(solved >= limit - 1f)
        assertEquals(120f, AutoFitFontSize.solve(12f, 120f) { true })
        assertEquals(12f, AutoFitFontSize.solve(12f, 120f) { false })
    }

    @Test
    fun monetHashColorsAreDeterministicAndSpreadAcrossHueWheel() {
        val first = MonetColor.generateMonetColors(null, 123456, false)
        val second = MonetColor.generateMonetColors(null, 123456, false)
        assertEquals(first.primary, second.primary)
        assertEquals(first.secondary, second.secondary)

        val hues = (0..180).map { index ->
            val color = MonetColor.generateMonetColors(null, index * 19_873 + 7, false).primary
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val delta = max - min
            when {
                delta == 0 -> 0f
                max == r -> ((g - b).toFloat() / delta) % 6f * 60f
                max == g -> ((b - r).toFloat() / delta + 2f) * 60f
                else -> ((r - g).toFloat() / delta + 4f) * 60f
            }.let { if (it < 0f) it + 360f else it }
        }
        val buckets = hues.map { (it / 30f).toInt() % 12 }.toSet()
        assertTrue("Color hues should cover at least 8 of 12 buckets, got ${buckets.size}", buckets.size >= 8)
        assertTrue(hues.any { it >= 300f || it < 60f })
    }

    @Test
    fun playlistEditingMoveIsStableAndClamped() {
        val tracks = listOf("a", "b", "c", "d").map(::track)
        assertEquals(
            listOf("a", "d", "b", "c"),
            PlaylistEditing.move(tracks, 3, 1).map { it.id },
        )
        assertEquals(tracks, PlaylistEditing.move(tracks, -1, 2))
        assertEquals(tracks, PlaylistEditing.move(tracks, 0, 99))
        assertEquals(listOf("b", "a", "c", "d"), PlaylistEditing.move(tracks, 0, 1).map { it.id })
    }

    @Test
    fun queueModeTracksPreservesAllTracksInEveryMode() {
        val tracks = (0..20).map { track("t$it") }
        listOf(PlayMode.SEQUENTIAL, PlayMode.SHUFFLE, PlayMode.REPEAT_ALL, PlayMode.REPEAT_ONE).forEach { mode ->
            val edited = QueueEditing.modeTracks(tracks, mode, Random(42))
            assertEquals(tracks.size, edited.size)
            assertEquals(tracks.toSet(), edited.toSet())
            if (mode != PlayMode.SHUFFLE) {
                assertEquals(tracks.first().id, edited.first().id)
            }
        }
    }

    @Test
    fun autoFitFontSizeIsMonotonic() {
        var previous = 12f
        (1..40).forEach { width ->
            val size = AutoFitFontSize.solve(12f, 120f) { it <= width * 3f }
            assertTrue(size >= previous - 0.001f)
            previous = size
        }
    }

    private fun track(id: String) = Track(
        id = id,
        title = id,
        artist = "",
        album = "",
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("https://example.com/$id"),
    )
}
