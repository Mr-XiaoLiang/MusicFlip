package com.lollipop.auditory.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsOffsetTest {

    @Test
    fun `clamp keeps offset within five seconds`() {
        assertEquals(-5000L, LyricsOffset.clamp(-9000L))
        assertEquals(5000L, LyricsOffset.clamp(9000L))
        assertEquals(1500L, LyricsOffset.clamp(1500L))
    }

    @Test
    fun `step moves by half second and clamps at bounds`() {
        assertEquals(500L, LyricsOffset.step(0L, forward = true))
        assertEquals(-500L, LyricsOffset.step(0L, forward = false))
        assertEquals(5000L, LyricsOffset.step(4800L, forward = true))
        assertEquals(-5000L, LyricsOffset.step(-4800L, forward = false))
    }

    @Test
    fun `label renders whole and fractional seconds`() {
        assertEquals("0", LyricsOffset.label(0L))
        assertEquals("1", LyricsOffset.label(1000L))
        assertEquals("-1.5", LyricsOffset.label(-1500L))
        assertEquals("0.5", LyricsOffset.label(500L))
    }

}
