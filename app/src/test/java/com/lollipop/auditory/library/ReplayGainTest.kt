package com.lollipop.auditory.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReplayGainTest {

    @Test
    fun `parse handles signed db strings`() {
        assertEquals(2.34f, ReplayGain.parseGainDb("+2.34 dB")!!, 0.001f)
        assertEquals(-1.2f, ReplayGain.parseGainDb("-1.2 dB")!!, 0.001f)
        assertEquals(-3.5f, ReplayGain.parseGainDb("−3.5db")!!, 0.001f)
        assertEquals(0f, ReplayGain.parseGainDb("0 dB")!!, 0.001f)
    }

    @Test
    fun `parse rejects invalid values`() {
        assertNull(ReplayGain.parseGainDb(null))
        assertNull(ReplayGain.parseGainDb(""))
        assertNull(ReplayGain.parseGainDb("unknown"))
        assertNull(ReplayGain.parseGainDb("+99 dB"))
    }

    @Test
    fun `toLinear converts decibel to linear factor`() {
        assertEquals(1f, ReplayGain.toLinear(0f), 0.001f)
        assertEquals(1.122f, ReplayGain.toLinear(1f), 0.01f)
        assertEquals(0.5f, ReplayGain.toLinear(-6.0206f), 0.01f)
        assertEquals(4f, ReplayGain.toLinear(60f), 0.01f)
    }

    @Test
    fun `gainFromTags matches vorbis and id3 keys`() {
        assertEquals(
            1.5f,
            ReplayGain.gainFromTags(listOf("REPLAYGAIN_TRACK_GAIN" to "+1.5 dB"))!!,
            0.001f,
        )
        assertEquals(
            2f,
            ReplayGain.gainFromTags(listOf("replaygain_track_gain" to "2.0 dB"))!!,
            0.001f,
        )
        assertNull(ReplayGain.gainFromTags(listOf("REPLAYGAIN_ALBUM_GAIN" to "+1.5 dB")))
    }

}
