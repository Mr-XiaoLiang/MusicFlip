package com.lollipop.auditory.player.state

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedTest {

    @Test
    fun `label renders integers without decimal part`() {
        assertEquals("1", PlaybackSpeed.label(1.0f))
        assertEquals("2", PlaybackSpeed.label(2.0f))
        assertEquals("3", PlaybackSpeed.label(3.0f))
    }

    @Test
    fun `label renders fractional speeds`() {
        assertEquals("0.5", PlaybackSpeed.label(0.5f))
        assertEquals("0.75", PlaybackSpeed.label(0.75f))
        assertEquals("1.25", PlaybackSpeed.label(1.25f))
        assertEquals("1.5", PlaybackSpeed.label(1.5f))
    }

    @Test
    fun `nearest snaps arbitrary values to a preset`() {
        assertEquals(1.0f, PlaybackSpeed.nearest(1.04f), 0.001f)
        assertEquals(1.25f, PlaybackSpeed.nearest(1.2f), 0.001f)
        assertEquals(3.0f, PlaybackSpeed.nearest(5.0f), 0.001f)
        assertEquals(0.5f, PlaybackSpeed.nearest(0.0f), 0.001f)
    }

    @Test
    fun `clamp keeps speed within supported range`() {
        assertEquals(0.5f, PlaybackSpeed.clamp(0.1f), 0.001f)
        assertEquals(3.0f, PlaybackSpeed.clamp(9.0f), 0.001f)
        assertEquals(1.5f, PlaybackSpeed.clamp(1.5f), 0.001f)
    }

}
