package com.lollipop.auditory.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayStatsLogicTest {

    private fun track(id: String) = Track(
        id = id,
        title = id,
        artist = "",
        album = "",
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("https://example.com/$id"),
    )

    @Test
    fun counterIncrementsFromZeroAndStaysPositive() {
        assertEquals(1, PlayStatsLogic.nextCount(0))
        assertEquals(2, PlayStatsLogic.nextCount(1))
        assertEquals(1, PlayStatsLogic.nextCount(-3))
    }

    @Test
    fun favoriteToggleFlipsState() {
        assertTrue(PlayStatsLogic.toggleFavorite(false))
        assertFalse(PlayStatsLogic.toggleFavorite(true))
    }

    @Test
    fun dedupeRecentKeepsLatestOccurrenceFirstAndRespectsLimit() {
        val records = listOf(
            PlayHistoryRecord(track("a"), playedAt = 500L),
            PlayHistoryRecord(track("b"), playedAt = 400L),
            PlayHistoryRecord(track("a"), playedAt = 300L),
            PlayHistoryRecord(track("c"), playedAt = 200L),
            PlayHistoryRecord(track("b"), playedAt = 100L),
        )

        assertEquals(
            listOf("a", "b", "c"),
            PlayStatsLogic.dedupeRecent(records, limit = 10).map { it.track.id },
        )
        assertEquals(
            listOf("a", "b"),
            PlayStatsLogic.dedupeRecent(records, limit = 2).map { it.track.id },
        )
        assertEquals(emptyList<PlayHistoryRecord>(), PlayStatsLogic.dedupeRecent(records, limit = 0))
    }
}
