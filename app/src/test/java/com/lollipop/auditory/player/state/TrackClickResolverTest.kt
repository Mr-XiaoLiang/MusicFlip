package com.lollipop.auditory.player.state

import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackClickResolverTest {

    private fun track(id: String) = Track(
        id = id,
        title = id,
        artist = "",
        album = "",
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("https://example.com/$id"),
    )

    private val queue = PlayQueue("local/all", "全部", tracks = listOf(track("a"), track("b"), track("c")))

    @Test
    fun replacePolicyStartsClickedQueue() {
        val command = TrackClickResolver.resolveClick(
            policy = TrackClickPolicy.REPLACE,
            queue = queue,
            index = 2,
            currentTrackId = "a",
            hasActiveQueue = true,
        )

        assertTrue(command is PlayerCommand.Play)
        assertEquals(queue, (command as PlayerCommand.Play).queue)
        assertEquals(2, command.startIndex)
    }

    @Test
    fun enqueuePolicyAppendsSingleTrackWithoutInterruptingCurrent() {
        val command = TrackClickResolver.resolveClick(
            policy = TrackClickPolicy.ENQUEUE,
            queue = queue,
            index = 1,
            currentTrackId = "a",
            hasActiveQueue = true,
        )

        assertEquals(PlayerCommand.Enqueue(track("b"), EnqueuePosition.END), command)
    }

    @Test
    fun enqueuePolicyStartsPlaybackWhenQueueIsEmpty() {
        val command = TrackClickResolver.resolveClick(
            policy = TrackClickPolicy.ENQUEUE,
            queue = queue,
            index = 1,
            currentTrackId = null,
            hasActiveQueue = false,
        )

        assertEquals(PlayerCommand.Play(queue, 1), command)
    }

    @Test
    fun clickingCurrentTrackTogglesPlaybackInsteadOfDuplicating() {
        val command = TrackClickResolver.resolveClick(
            policy = TrackClickPolicy.ENQUEUE,
            queue = queue,
            index = 0,
            currentTrackId = "a",
            hasActiveQueue = true,
        )

        assertEquals(PlayerCommand.TogglePlay, command)
    }
}
