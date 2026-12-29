package com.lollipop.auditory.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackCodecTest {

    @Test
    fun remoteTrackRoundTripPreservesFieldsAndEscapes() {
        val title = "标题\\含\u001F分隔与\u001E记录"
        val original = Track(
            id = "remote://42",
            title = title,
            artist = "Artist \\ Name",
            album = "专辑",
            duration = 372_000L,
            sampleRate = 192_000,
            bitDepth = 24,
            bitrate = 9_600_000,
            mimeType = "audio/flac",
            artworkKey = "remote://cover/42",
            playback = PlaybackDescriptor.Remote("https://example.com/audio.flac?a=1&b=2"),
        )

        val decoded = TrackCodec.decode(TrackCodec.encode(listOf(original)))

        assertEquals(listOf(original), decoded)
    }

    @Test
    fun decodeSkipsMalformedRecords() {
        val valid = Track(
            id = "remote://1",
            title = "正常曲目",
            artist = "",
            album = "",
            duration = 1000L,
            playback = PlaybackDescriptor.Remote("https://example.com/1.flac"),
        )
        val encoded = TrackCodec.encode(listOf(valid)) + "\u001Ebroken\u001Frecord"

        assertEquals(listOf(valid), TrackCodec.decode(encoded))
    }

    @Test
    fun emptyArtworkKeyRoundTripsAsNull() {
        val track = Track(
            id = "remote://2",
            title = "无封面",
            artist = "Artist",
            album = "Album",
            duration = 2000L,
            artworkKey = null,
            playback = PlaybackDescriptor.Remote("https://example.com/2.flac"),
        )

        val decoded = TrackCodec.decode(TrackCodec.encode(listOf(track)))

        assertEquals(1, decoded.size)
        assertEquals(null, decoded.first().artworkKey)
        assertTrue(decoded.first().id == "remote://2")
    }
}
