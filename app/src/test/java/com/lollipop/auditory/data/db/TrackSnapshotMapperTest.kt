package com.lollipop.auditory.data.db

import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackSnapshotMapperTest {

    @Test
    fun remoteTrackSnapshotRoundTrip() {
        val track = Track(
            id = "remote://9",
            title = "标题\\含特殊字符",
            artist = "Artist",
            album = "Album",
            duration = 180_000L,
            sampleRate = 96_000,
            bitDepth = 24,
            bitrate = 4_600_000,
            mimeType = "audio/flac",
            artworkKey = "remote://cover/9",
            playback = PlaybackDescriptor.Remote("https://example.com/9.flac"),
        )

        val entry = TrackSnapshotMapper.toEntry("playlist-1", 3, track)
        val restored = TrackSnapshotMapper.toTrack(entry)

        assertEquals("playlist-1", entry.playlistId)
        assertEquals(3, entry.position)
        assertEquals("R", entry.playbackKind)
        assertEquals(track, restored)
    }

    @Test
    fun unknownPlaybackKindReturnsNull() {
        val entry = PlaylistEntryEntity(
            playlistId = "playlist-1",
            position = 0,
            trackId = "x",
            title = "x",
            artist = "",
            album = "",
            duration = 0L,
            sampleRate = 0,
            bitDepth = 0,
            bitrate = 0,
            mimeType = "",
            artworkKey = null,
            playbackKind = "?",
            playbackTarget = "",
        )

        assertNull(TrackSnapshotMapper.toTrack(entry))
    }

    @Test
    fun historyAndFavoriteSnapshotsRoundTrip() {
        val track = Track(
            id = "remote://42",
            title = "历史曲目",
            artist = "Artist",
            album = "Album",
            duration = 245_000L,
            sampleRate = 192_000,
            bitDepth = 24,
            bitrate = 9_000_000,
            mimeType = "audio/flac",
            artworkKey = "remote://cover/42",
            playback = PlaybackDescriptor.Remote("https://example.com/42.flac"),
        )

        val history = TrackSnapshotMapper.toHistory(track, playedAt = 1_700L, durationPlayedMs = 0L)
        assertEquals(track.id, history.trackId)
        assertEquals(1_700L, history.playedAt)
        assertEquals("R", history.playbackKind)
        assertEquals(track, TrackSnapshotMapper.toTrack(history))

        val favorite = TrackSnapshotMapper.toFavorite(track, addedAt = 1_800L)
        assertEquals(track.id, favorite.trackId)
        assertEquals(1_800L, favorite.addedAt)
        assertEquals("R", favorite.playbackKind)
        assertEquals(track, TrackSnapshotMapper.toTrack(favorite))
    }
}
