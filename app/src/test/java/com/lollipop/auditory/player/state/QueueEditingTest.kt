package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class QueueEditingTest {

    private fun track(id: String) = Track(
        id = id,
        title = id,
        artist = "",
        album = "",
        duration = 1000L,
        playback = PlaybackDescriptor.Remote("https://example.com/$id"),
    )

    @Test
    fun enqueueNextInsertsAfterCurrentTrack() {
        val active = listOf(track("a"), track("b"), track("c"))
        val incoming = listOf(track("x"), track("y"))

        val (nextActive, nextOriginal) = QueueEditing.enqueue(
            active = active,
            original = active,
            incoming = incoming,
            position = EnqueuePosition.NEXT,
            currentTrackId = "b",
        )

        assertEquals(listOf("a", "b", "x", "y", "c"), nextActive.map { it.id })
        assertEquals(nextActive, nextOriginal)
        assertEquals("b", nextActive[1].id)
    }

    @Test
    fun enqueueEndAppendsToBothOrders() {
        val active = listOf(track("c"), track("a"), track("b"))
        val original = listOf(track("a"), track("b"), track("c"))

        val (nextActive, nextOriginal) = QueueEditing.enqueue(
            active = active,
            original = original,
            incoming = listOf(track("x")),
            position = EnqueuePosition.END,
            currentTrackId = "c",
        )

        assertEquals(listOf("c", "a", "b", "x"), nextActive.map { it.id })
        assertEquals(listOf("a", "b", "c", "x"), nextOriginal.map { it.id })
    }

    @Test
    fun enqueueIntoEmptyQueueReplacesQueue() {
        val incoming = listOf(track("a"), track("b"))

        val (nextActive, nextOriginal) = QueueEditing.enqueue(
            active = emptyList(),
            original = emptyList(),
            incoming = incoming,
            position = EnqueuePosition.NEXT,
            currentTrackId = null,
        )

        assertEquals(incoming, nextActive)
        assertEquals(incoming, nextOriginal)
    }

    @Test
    fun shuffleKeepsAllTracksAndAvoidsSameFirstTrack() {
        val original = List(12) { track("t$it") }

        val shuffled = QueueEditing.modeTracks(original, PlayMode.SHUFFLE, Random(7))

        assertEquals(original.size, shuffled.size)
        assertEquals(original.toSet(), shuffled.toSet())
        assertEquals(false, shuffled.first().id == original.first().id)
        assertEquals(original, QueueEditing.modeTracks(original, PlayMode.SEQUENTIAL, Random(7)))
    }
}
