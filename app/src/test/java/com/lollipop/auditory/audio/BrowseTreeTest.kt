package com.lollipop.auditory.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseTreeTest {

    private fun track(id: String, artist: String, album: String) =
        com.lollipop.auditory.library.Track(
            id = id,
            title = "t$id",
            artist = artist,
            album = album,
            duration = 1L,
            playback = com.lollipop.auditory.library.PlaybackDescriptor.Remote("http://example.com/$id"),
        )

    private val tracks = listOf(
        track("a1", "A", "X"),
        track("a2", "A", "X"),
        track("b1", "B", "Y"),
    )
    private val playlists = listOf(BrowsePlaylist("p1", "MyList", tracks))

    @Test
    fun `root exposes five categories`() {
        val children = BrowseTree.children(BrowseTree.ROOT_ID, tracks, playlists, 0, 100)
        assertEquals(5, children.size)
        assertTrue(children.all { it.browsable })
    }

    @Test
    fun `albums and artists group tracks by metadata`() {
        val albums = BrowseTree.children(BrowseTree.ALBUMS_ID, tracks, playlists, 0, 100)
        assertEquals(listOf(BrowseTree.ALBUM_PREFIX + "X", BrowseTree.ALBUM_PREFIX + "Y"), albums.map { it.mediaId })
        val artists = BrowseTree.children(BrowseTree.ARTISTS_ID, tracks, playlists, 0, 100)
        assertEquals(2, artists.size)
        val albumChildren = BrowseTree.children(BrowseTree.ALBUM_PREFIX + "X", tracks, playlists, 0, 100)
        assertEquals(listOf("a1", "a2"), albumChildren.map { it.mediaId })
    }

    @Test
    fun `playlists expose their own tracks`() {
        val playlistChildren = BrowseTree.children(BrowseTree.PLAYLISTS_ID, tracks, playlists, 0, 100)
        assertEquals(listOf(BrowseTree.PLAYLIST_PREFIX + "p1"), playlistChildren.map { it.mediaId })
        val items = BrowseTree.children(BrowseTree.PLAYLIST_PREFIX + "p1", tracks, playlists, 0, 100)
        assertEquals(3, items.size)
        assertTrue(items.all { !it.browsable })
    }

    @Test
    fun `paging slices children without duplicates`() {
        val first = BrowseTree.children(BrowseTree.SONGS_ID, tracks, playlists, 0, 2)
        val second = BrowseTree.children(BrowseTree.SONGS_ID, tracks, playlists, 1, 2)
        assertEquals(listOf("a1", "a2"), first.map { it.mediaId })
        assertEquals(listOf("b1"), second.map { it.mediaId })
        assertEquals(emptyList<String>(), BrowseTree.children(BrowseTree.SONGS_ID, tracks, playlists, 2, 2).map { it.mediaId })
    }

    @Test
    fun `item resolves leaves and folders`() {
        assertEquals("a1", BrowseTree.item("a1", tracks, playlists)?.track?.id)
        assertEquals(BrowseTree.PLAYLIST_PREFIX + "p1", BrowseTree.item(BrowseTree.PLAYLIST_PREFIX + "p1", tracks, playlists)?.mediaId)
        assertEquals(null, BrowseTree.item("missing", tracks, playlists))
    }

}
