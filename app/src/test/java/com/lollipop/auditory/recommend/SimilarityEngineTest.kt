package com.lollipop.auditory.recommend

import com.lollipop.auditory.data.AudioInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarityEngineTest {

    private fun song(
        id: Long,
        artistId: Long = 1L,
        artist: String = "artist1",
        albumId: Long = 1L,
        album: String = "album1",
        genre: String = "Pop",
        year: Int = 2020,
        duration: Long = 200_000L,
    ) = AudioInfo(
        id = id,
        audioTitle = "song$id",
        artist = artist,
        artistId = artistId,
        album = album,
        albumArtist = artist,
        composer = "",
        duration = duration,
        size = 1000L,
        path = "/storage/emulated/0/Music/song$id.flac",
        folderName = "Music",
        fileName = "song$id.flac",
        albumId = albumId,
        dateAdded = 0L,
        trackNumber = id.toInt(),
        year = year,
        sampleRate = 44100,
        bitDepth = 16,
        bitrate = 1_000_000,
        mimeType = "audio/flac",
        genre = genre,
    )

    @Test
    fun similarTracksRankSameArtistAndExcludeSeed() {
        val seed = song(1, artistId = 1, albumId = 1)
        val sameArtist = song(2, artistId = 1, albumId = 2)
        val sameGenre = song(3, artistId = 2, artist = "artist2", albumId = 3, album = "album3")
        val unrelated = song(4, artistId = 4, artist = "artist4", albumId = 4, album = "album4", genre = "Metal", year = 1990)
        val context = SimilarityContext(songs = listOf(seed, sameArtist, sameGenre, unrelated))

        val result = SimilarityEngine.similarTracks(seed, context)

        assertTrue(result.isNotEmpty())
        assertFalse(result.any { it.song.id == seed.id })
        assertEquals(2L, result.first().song.id)
        assertTrue(result.any { it.song.id == 3L })
    }

    @Test
    fun similarTracksReturnEmptyWhenNoCandidate() {
        val seed = song(1, genre = "", albumId = 1, artistId = 1, year = 0)
        val context = SimilarityContext(songs = listOf(seed))
        assertTrue(SimilarityEngine.similarTracks(seed, context).isEmpty())
    }

    @Test
    fun similarArtistsUseGenreAndExcludeSeed() {
        val songs = listOf(
            song(1, artistId = 1, artist = "A", albumId = 1, album = "a1", genre = "Jazz"),
            song(2, artistId = 2, artist = "B", albumId = 2, album = "b1", genre = "Jazz"),
            song(3, artistId = 3, artist = "C", albumId = 3, album = "c1", genre = "Metal", year = 1990),
        )
        val result = SimilarityEngine.similarArtists(1, SimilarityContext(songs = songs))
        assertTrue(result.isNotEmpty())
        assertEquals(2L, result.first().artistId)
        assertTrue(result.none { it.artistId == 1L })
    }

    @Test
    fun similarAlbumsIncludeSameArtistOtherAlbumAndExcludeSeed() {
        val songs = listOf(
            song(1, artistId = 1, albumId = 1, album = "a1", genre = "Pop"),
            song(2, artistId = 1, albumId = 2, album = "a2", genre = "Pop"),
            song(3, artistId = 2, artist = "B", albumId = 3, album = "b1", genre = "Pop"),
        )
        val result = SimilarityEngine.similarAlbums(1, SimilarityContext(songs = songs))
        assertTrue(result.isNotEmpty())
        assertTrue(result.none { it.albumId == 1L })
        assertTrue(result.any { it.albumId == 2L })
    }

    @Test
    fun invalidSeedReturnsEmpty() {
        val context = SimilarityContext(songs = listOf(song(1)))
        assertTrue(SimilarityEngine.similarArtists(0L, context).isEmpty())
        assertTrue(SimilarityEngine.similarAlbums(0L, context).isEmpty())
    }

}
