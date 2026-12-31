package com.lollipop.auditory.recommend

import com.lollipop.auditory.data.AudioInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyDiscoveryEngineTest {

    private fun song(
        id: Long,
        title: String = "song$id",
        artistId: Long = id % 5 + 1,
        artist: String = "artist$artistId",
        albumId: Long = id % 5 + 1,
        album: String = "album$albumId",
        genre: String = "Pop",
        year: Int = 2020,
        duration: Long = 200_000L,
        dateAdded: Long = 0L,
    ) = AudioInfo(
        id = id,
        audioTitle = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumArtist = artist,
        composer = "",
        duration = duration,
        size = 1000L,
        path = "/storage/emulated/0/Music/$title.flac",
        folderName = "Music",
        fileName = "$title.flac",
        albumId = albumId,
        dateAdded = dateAdded,
        trackNumber = 1,
        year = year,
        sampleRate = 44100,
        bitDepth = 16,
        bitrate = 1_000_000,
        mimeType = "audio/flac",
        genre = genre,
    )

    private val now = 1_700_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun inputs(
        songs: List<AudioInfo>,
        date: String = "2026-12-31",
        version: Long = 1L,
    ) = DiscoveryInputs(
        songs = songs,
        favoriteTrackIds = setOf("local://1"),
        counters = listOf(
            DiscoveryCounter("local://1", 5, now - day),
            DiscoveryCounter("local://2", 3, now - 40 * day),
        ),
        history = listOf(
            DiscoveryHistory("local://1", now - day),
            DiscoveryHistory("local://2", now - 40 * day),
        ),
        playlistTrackIds = listOf(listOf("local://1", "local://3", "local://4")),
        localDate = date,
        snapshotVersion = version,
        nowMillis = now,
    )

    @Test
    fun sameDateAndVersionProduceSameResult() {
        val songs = (1L..20L).map { song(it, genre = if (it % 2 == 0L) "Rock" else "Pop") }
        val first = DailyDiscoveryEngine.recommend(inputs(songs))
        val second = DailyDiscoveryEngine.recommend(inputs(songs))
        assertEquals(first.map { it.trackId }, second.map { it.trackId })
        assertEquals(first.map { it.reason }, second.map { it.reason })
    }

    @Test
    fun respectsTargetSizeAndDiversityCaps() {
        val songs = (1L..24L).map {
            val genre = listOf("Pop", "Rock", "Jazz")[(it % 3).toInt()]
            song(it, artistId = it, albumId = it, genre = genre)
        }
        val result = DailyDiscoveryEngine.recommend(inputs(songs))
        assertEquals(12, result.size)
        assertEquals(result.size, result.map { it.trackId }.toSet().size)
        assertTrue(result.groupBy { it.song.artistId }.values.all { it.size <= 2 })
        assertTrue(result.groupBy { it.song.albumId }.values.all { it.size <= 1 })
        assertTrue(result.groupBy { it.song.genre }.values.all { it.size <= 4 })
    }

    @Test
    fun smallLibraryReturnsEmpty() {
        val songs = (1L..5L).map { song(it) }
        assertTrue(DailyDiscoveryEngine.recommend(inputs(songs)).isEmpty())
    }

    @Test
    fun emptyProfileStillProducesDiverseFallback() {
        val songs = (1L..16L).map { song(it, artistId = it, albumId = it, genre = "") }
        val inputs = DiscoveryInputs(
            songs = songs,
            favoriteTrackIds = emptySet(),
            counters = emptyList(),
            history = emptyList(),
            playlistTrackIds = emptyList(),
            localDate = "2026-12-31",
            snapshotVersion = 2L,
            nowMillis = now,
        )
        val result = DailyDiscoveryEngine.recommend(inputs)
        assertTrue(result.isNotEmpty())
        assertEquals(result.size, result.map { it.trackId }.toSet().size)
        assertTrue(result.size <= 12)
    }

    @Test
    fun reasonIsAssignedFromSignals() {
        val songs = (1L..12L).map { song(it, genre = if (it <= 6) "Pop" else "Jazz") }
        val result = DailyDiscoveryEngine.recommend(inputs(songs))
        assertTrue(result.all { it.reason in DiscoveryReason.entries })
        assertTrue(result.any { it.reason == DiscoveryReason.FAVORITE_ARTIST || it.reason == DiscoveryReason.FAVORITE_GENRE })
    }

}
