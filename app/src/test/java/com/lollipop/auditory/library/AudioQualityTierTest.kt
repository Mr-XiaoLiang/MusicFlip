package com.lollipop.auditory.library

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioQualityTierTest {

    @Test
    fun classifiesDsdAndVeryHighSampleRateAsMaster() {
        assertEquals(AudioQualityTier.MASTER, AudioQualityTier.of(track(mimeType = "audio/dsf")))
        assertEquals(
            AudioQualityTier.MASTER,
            AudioQualityTier.of(track(mimeType = "audio/wav", sampleRate = 192_000, bitDepth = 24)),
        )
    }

    @Test
    fun classifiesHighResolutionLossless() {
        assertEquals(
            AudioQualityTier.HI_RES,
            AudioQualityTier.of(track(mimeType = "audio/flac", sampleRate = 96_000, bitDepth = 24)),
        )
        assertEquals(
            AudioQualityTier.HI_RES,
            AudioQualityTier.of(track(mimeType = "audio/flac", sampleRate = 48_000, bitDepth = 24)),
        )
    }

    @Test
    fun classifiesCdQualityLosslessIncludingFlacRips() {
        assertEquals(
            AudioQualityTier.CD,
            AudioQualityTier.of(track(mimeType = "audio/flac", sampleRate = 44_100, bitDepth = 16)),
        )
        assertEquals(
            AudioQualityTier.CD,
            AudioQualityTier.of(track(mimeType = "audio/wav", sampleRate = 48_000, bitDepth = 16)),
        )
    }

    @Test
    fun classifiesLossyByBitrate() {
        assertEquals(
            AudioQualityTier.HIGH_LOSSY,
            AudioQualityTier.of(track(mimeType = "audio/mpeg", bitrate = 320_000)),
        )
        assertEquals(
            AudioQualityTier.STANDARD,
            AudioQualityTier.of(track(mimeType = "audio/mpeg", bitrate = 128_000)),
        )
    }

    @Test
    fun fallsBackToFileExtensionAndKeepsUnknownNeutral() {
        val unknown = AudioQualityTier.of(track(title = "Untitled"))
        assertEquals(AudioQualityTier.STANDARD, unknown)
        assertEquals(
            AudioQualityTier.CD,
            AudioQualityTier.of(track(title = "track.flac")),
        )
        assertEquals(
            AudioQualityTier.MASTER,
            AudioQualityTier.of(track(title = "master.dff")),
        )
    }

    private fun track(
        title: String = "Song",
        mimeType: String = "",
        sampleRate: Int = 0,
        bitDepth: Int = 0,
        bitrate: Int = 0,
    ): Track = Track(
        id = "local://$title",
        title = title,
        artist = "",
        album = "",
        duration = 1000L,
        sampleRate = sampleRate,
        bitDepth = bitDepth,
        bitrate = bitrate,
        mimeType = mimeType,
        playback = PlaybackDescriptor.Remote("https://example.com/$title"),
    )
}
