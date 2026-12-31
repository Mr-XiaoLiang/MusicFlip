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
        val order = QueueOrder.of(listOf(track("a"), track("b"), track("c")))
        val incoming = listOf(track("x"), track("y"))

        val next = QueueEditing.enqueue(
            order = order,
            incoming = incoming,
            position = EnqueuePosition.NEXT,
            currentActiveIndex = 1,
        )

        assertEquals(listOf("a", "b", "x", "y", "c"), next.active.map { it.id })
        assertEquals(next.active, next.original)
        assertEquals("b", next.active[1].id)
    }

    @Test
    fun enqueueEndAppendsToBothOrders() {
        val order = QueueOrder(
            original = listOf(track("a"), track("b"), track("c")),
            origins = listOf(2, 0, 1),
        )

        val next = QueueEditing.enqueue(
            order = order,
            incoming = listOf(track("x")),
            position = EnqueuePosition.END,
            currentActiveIndex = 0,
        )

        assertEquals(listOf("c", "a", "b", "x"), next.active.map { it.id })
        assertEquals(listOf("a", "b", "c", "x"), next.original.map { it.id })
    }

    @Test
    fun enqueueIntoEmptyQueueReplacesQueue() {
        val incoming = listOf(track("a"), track("b"))

        val next = QueueEditing.enqueue(
            order = QueueOrder.of(emptyList()),
            incoming = incoming,
            position = EnqueuePosition.NEXT,
            currentActiveIndex = -1,
        )

        assertEquals(incoming, next.active)
        assertEquals(incoming, next.original)
    }

    @Test
    fun duplicateTracksCanBeMovedAndRemovedIndependently() {
        val order = QueueOrder.of(listOf(track("a"), track("b"), track("a"), track("c")))

        val moved = QueueEditing.move(order, from = 0, to = 2)
        assertEquals(listOf("b", "a", "a", "c"), moved.active.map { it.id })

        val removed = QueueEditing.remove(moved, index = 1)
        assertEquals(listOf("b", "a", "c"), removed.active.map { it.id })
        assertEquals(listOf("b", "a", "c"), removed.original.map { it.id })
    }

    @Test
    fun shuffleWithDuplicatesAllowsIndependentRemoval() {
        val order = QueueOrder.of(listOf(track("a"), track("a"), track("b")))
        val shuffled = QueueEditing.shuffle(order, Random(1))
        val removed = QueueEditing.remove(shuffled, index = 0)
        assertEquals(2, removed.active.size)
        assertEquals(2, removed.original.size)
        assertEquals(2, removed.origins.size)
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
