package com.lollipop.auditory.data

import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Playlist
import com.lollipop.auditory.library.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAndSortLogicTest {

    private fun track(id: String, title: String, artist: String = "", album: String = "") = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("https://example.com/$id"),
    )

    @Test
    fun searchMatchesCaseInsensitivelyAcrossFields() {
        val tracks = listOf(
            track("1", "Bohemian Rhapsody", "Queen", "A Night at the Opera"),
            track("2", "晴天", "周杰伦", "叶惠美"),
            track("3", "Imagine", "John Lennon", "Imagine"),
        )

        assertEquals(listOf("1"), SearchMatcher.filterTracks(tracks, "QUEEN").map { it.id })
        assertEquals(listOf("2"), SearchMatcher.filterTracks(tracks, "叶惠美").map { it.id })
        assertEquals(listOf("3"), SearchMatcher.filterTracks(tracks, "iMa").map { it.id })
        assertEquals(listOf("1", "3"), SearchMatcher.filterTracks(tracks, "a").map { it.id })
        assertTrue(SearchMatcher.filterTracks(tracks, "  ").isEmpty())
        assertTrue(SearchMatcher.matches(" test ", "xxx", "TESTING"))
        assertFalse(SearchMatcher.matches("", "anything"))
    }

    @Test
    fun searchPlaylistsByNameOrTrackContent() {
        val playlist = Playlist(
            id = "playlist-1",
            name = "夜间",
            createdAt = 1L,
            updatedAt = 2L,
            tracks = listOf(track("1", "晴天", "周杰伦")),
        )

        assertEquals(listOf(playlist), SearchMatcher.filterPlaylists(listOf(playlist), "夜间"))
        assertEquals(listOf(playlist), SearchMatcher.filterPlaylists(listOf(playlist), "周杰伦"))
        assertTrue(SearchMatcher.filterPlaylists(listOf(playlist), "不存在").isEmpty())
    }

    @Test
    fun sortTracksByTitleAndArtist() {
        val tracks = listOf(
            track("1", "Bravo", "Z"),
            track("2", "Alpha", "A"),
            track("3", "Charlie", "M"),
        )

        assertEquals(
            listOf("2", "1", "3"),
            SortOrderResolver.sortTracks(tracks, SortOrder.Songs.BY_TITLE_ASC).map { it.id },
        )
        assertEquals(
            listOf("2", "3", "1"),
            SortOrderResolver.sortTracks(tracks, SortOrder.Songs.BY_ARTIST_ASC).map { it.id },
        )
        assertEquals(
            listOf("3", "1", "2"),
            SortOrderResolver.sortTracks(tracks, SortOrder.Songs.BY_TITLE_DESC).map { it.id },
        )
    }
}
