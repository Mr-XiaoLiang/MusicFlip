package com.lollipop.auditory.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFilteringTest {

    private fun song(
        id: Long,
        duration: Long = 180_000L,
        folder: String = "Music",
        path: String = "/storage/emulated/0/$folder/song$id.flac",
    ) = AudioInfo(
        id = id,
        audioTitle = "song$id",
        artist = "artist",
        artistId = 1L,
        album = "album",
        albumArtist = "artist",
        composer = "",
        duration = duration,
        size = 1000L,
        path = path,
        folderName = folder,
        fileName = "song$id.flac",
        albumId = 1L,
        dateAdded = 0L,
        trackNumber = 1,
        year = 2020,
        isRecording = AudioFiltering.isRecordingFolder(folder, path),
    )

    @Test
    fun detectsRecordingFoldersByFolderNameOrPath() {
        assertTrue(AudioFiltering.isRecordingFolder("Recordings", "/storage/emulated/0/Recordings/a.m4a"))
        assertTrue(AudioFiltering.isRecordingFolder("录音", "/storage/emulated/0/录音/a.m4a"))
        assertTrue(AudioFiltering.isRecordingFolder("", "/storage/emulated/0/Voice Recorder/a.m4a"))
        assertFalse(AudioFiltering.isRecordingFolder("Music", "/storage/emulated/0/Music/a.flac"))
        assertFalse(AudioFiltering.isRecordingFolder("", ""))
    }

    @Test
    fun defaultFiltersKeepAllTracks() {
        val songs = listOf(song(1), song(2, duration = 10_000L, folder = "Recordings"))
        assertEquals(songs, AudioFiltering.apply(songs, LibraryFilters()))
    }

    @Test
    fun filterRecordingsRemovesRecordingFolderTracks() {
        val songs = listOf(song(1), song(2, folder = "Recordings"))
        val result = AudioFiltering.apply(songs, LibraryFilters(filterRecordings = true))
        assertEquals(listOf(1L), result.map { it.id })
    }

    @Test
    fun filterShortAudioRemovesUnderThirtySecondsButKeepsUnknownDuration() {
        val songs = listOf(
            song(1, duration = 29_999L),
            song(2, duration = 30_000L),
            song(3, duration = 0L),
        )
        val result = AudioFiltering.apply(songs, LibraryFilters(filterShortAudio = true))
        assertEquals(listOf(2L, 3L), result.map { it.id })
    }

    @Test
    fun bothFiltersCombine() {
        val songs = listOf(
            song(1, duration = 10_000L, folder = "Recordings"),
            song(2, duration = 10_000L),
            song(3, duration = 120_000L, folder = "Recordings"),
            song(4, duration = 120_000L),
        )
        val result = AudioFiltering.apply(
            songs,
            LibraryFilters(filterRecordings = true, filterShortAudio = true),
        )
        assertEquals(listOf(4L), result.map { it.id })
    }

}
