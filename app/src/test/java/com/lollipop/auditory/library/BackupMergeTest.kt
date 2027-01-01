package com.lollipop.auditory.library

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupMergeTest {

    private fun track(id: String) = Track(
        id = id,
        title = "t$id",
        artist = "a",
        album = "b",
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("http://example.com/$id"),
    )

    private fun playlistBackup(id: String, vararg trackIds: String) = PlaylistBackup(
        id = id,
        name = "playlist-$id",
        createdAt = 1L,
        updatedAt = 2L,
        tracks = trackIds.map(::track),
    )

    @Test
    fun `missing playlists become creates and existing ones get appended`() {
        val existing = listOf(
            com.lollipop.auditory.library.Playlist(
                id = "p1",
                name = "existing",
                createdAt = 1L,
                updatedAt = 2L,
                tracks = listOf(track("t1")),
            ),
        )
        val incoming = listOf(
            playlistBackup("p1", "t1", "t2"),
            playlistBackup("p2", "t3"),
        )
        val (creates, appends) = BackupMerge.mergePlaylists(existing, incoming)
        assertEquals(1, creates.size)
        assertEquals("playlist-p2", creates[0].name)
        assertEquals(listOf("t3"), creates[0].tracks.map { it.id })
        assertEquals(1, appends.size)
        assertEquals("p1", appends[0].playlistId)
        assertEquals(listOf("t2"), appends[0].tracks.map { it.id })
    }

    @Test
    fun `favorites are deduplicated by track id`() {
        val incoming = listOf(
            com.lollipop.auditory.library.FavoriteRecord(track("t1"), 1L),
            com.lollipop.auditory.library.FavoriteRecord(track("t2"), 2L),
        )
        val merged = BackupMerge.mergeFavorites(setOf("t1"), incoming)
        assertEquals(listOf("t2"), merged.map { it.track.id })
    }

    @Test
    fun `counters only raise lower local counts`() {
        val existing = listOf(
            com.lollipop.auditory.library.PlayCounterRecord(track("t1"), 5, 100L),
            com.lollipop.auditory.library.PlayCounterRecord(track("t2"), 9, 100L),
        )
        val incoming = listOf(
            com.lollipop.auditory.library.PlayCounterRecord(track("t1"), 3, 200L),
            com.lollipop.auditory.library.PlayCounterRecord(track("t2"), 12, 200L),
            com.lollipop.auditory.library.PlayCounterRecord(track("t3"), 2, 200L),
            com.lollipop.auditory.library.PlayCounterRecord(track("t4"), 0, 200L),
        )
        val merges = BackupMerge.mergeCounters(existing, incoming)
        assertEquals(listOf("t2", "t3"), merges.map { it.track.id })
        assertEquals(12, merges[0].targetCount)
        assertEquals(9, merges[0].currentCount)
    }

}
