package com.lollipop.auditory.library

import com.lollipop.auditory.data.AudioInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartPlaylistsTest {

    private fun song(id: Long, dateAdded: Long) = AudioInfo(
        id = id,
        audioTitle = "Song $id",
        artist = "",
        artistId = 0,
        album = "",
        albumArtist = "",
        composer = "",
        duration = 1000,
        size = 0,
        path = "",
        folderName = "",
        fileName = "",
        albumId = 0,
        dateAdded = dateAdded,
        trackNumber = 0,
        year = 0,
    )

    @Test
    fun recentlyAddedOrdersByDateDescending() {
        val songs = listOf(song(1, 100L), song(2, 300L), song(3, 200L))

        assertEquals(
            listOf(2L, 3L, 1L),
            SmartPlaylists.recentlyAdded(songs).map { it.id },
        )
        assertEquals(listOf(2L), SmartPlaylists.recentlyAdded(songs, limit = 1).map { it.id })
    }

    @Test
    fun mostPlayedUsesCounterOrderAndIgnoresUnknownIds() {
        val songs = listOf(song(1, 100L), song(2, 100L), song(3, 100L))
        val counters = listOf(
            PlayCounterRecord(
                track = Track("local://2", "t", "", "", 0L, playback = PlaybackDescriptor.Remote("x")),
                playCount = 5,
                lastPlayedAt = 100L,
            ),
            PlayCounterRecord(
                track = Track("local://1", "t", "", "", 0L, playback = PlaybackDescriptor.Remote("x")),
                playCount = 9,
                lastPlayedAt = 200L,
            ),
            PlayCounterRecord(
                track = Track("local://999", "t", "", "", 0L, playback = PlaybackDescriptor.Remote("x")),
                playCount = 100,
                lastPlayedAt = 300L,
            ),
        )

        assertEquals(
            listOf(1L, 2L),
            SmartPlaylists.mostPlayed(songs, counters).map { it.id },
        )
    }

    @Test
    fun forgottenExcludesRecentlyPlayedAndPrefersOldest() {
        val songs = listOf(song(1, 10L), song(2, 20L), song(3, 30L))
        val history = listOf(
            PlayHistoryRecord(
                track = Track("local://3", "t", "", "", 0L, playback = PlaybackDescriptor.Remote("x")),
                playedAt = 1_000L,
            ),
        )

        assertEquals(
            listOf(1L, 2L),
            SmartPlaylists.forgotten(songs, history, now = 1_000L, inactiveDays = 1).map { it.id },
        )
    }
}
