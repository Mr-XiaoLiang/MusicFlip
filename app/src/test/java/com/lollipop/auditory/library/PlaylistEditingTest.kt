package com.lollipop.auditory.library

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistEditingTest {

    private fun track(id: String) = Track(
        id = id,
        title = id,
        artist = "",
        album = "",
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("https://example.com/$id"),
    )

    @Test
    fun moveKeepsCurrentOrderAndBounds() {
        val tracks = listOf(track("a"), track("b"), track("c"), track("d"))

        assertEquals(listOf("a", "d", "b", "c"), PlaylistEditing.move(tracks, 3, 1).map { it.id })
        assertEquals(listOf("b", "c", "d", "a"), PlaylistEditing.move(tracks, 0, 3).map { it.id })
        assertEquals(tracks, PlaylistEditing.move(tracks, 1, 1))
        assertEquals(tracks, PlaylistEditing.move(tracks, -1, 2))
        assertEquals(tracks, PlaylistEditing.move(tracks, 0, 9))
    }

    @Test
    fun addRemoveAndInsertNext() {
        val tracks = listOf(track("a"), track("b"))

        assertEquals(
            listOf("a", "b", "c"),
            PlaylistEditing.add(tracks, listOf(track("c"))).map { it.id },
        )
        assertEquals(listOf("b"), PlaylistEditing.remove(tracks, "a").map { it.id })
        assertEquals(tracks, PlaylistEditing.remove(tracks, "unknown"))
        assertEquals(
            listOf("a", "x", "b"),
            PlaylistEditing.insertNext(tracks, track("x"), "a").map { it.id },
        )
        assertEquals(
            listOf("a", "b", "x"),
            PlaylistEditing.insertNext(tracks, track("x"), "unknown").map { it.id },
        )
    }

    @Test
    fun addSkipsTracksAlreadyInPlaylist() {
        val tracks = listOf(track("a"), track("b"))

        val result = PlaylistEditing.add(tracks, listOf(track("b"), track("c"), track("c")))

        assertEquals(listOf("a", "b", "c"), result.map { it.id })
    }

    @Test
    fun playlistAsQueueCarriesSnapshot() {
        val playlist = Playlist(
            id = "playlist://1",
            name = "夜间",
            createdAt = 1L,
            updatedAt = 2L,
            tracks = listOf(track("a"), track("b")),
        )

        val queue = playlist.asQueue("2 tracks")

        assertEquals("playlist://1", queue.id)
        assertEquals("夜间", queue.title)
        assertEquals("2 tracks", queue.subtitle)
        assertEquals(playlist.tracks, queue.tracks)
    }
}
