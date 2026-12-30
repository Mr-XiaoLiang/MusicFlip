package com.lollipop.auditory.data.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSectionVisibilityTest {

    @Test
    fun decodeIgnoresUnknownAndDuplicateKeys() {
        assertEquals(
            setOf(HomeSectionId.ALBUMS, HomeSectionId.RECENT),
            HomeSectionVisibility.decode("albums,unknown,recent,albums, "),
        )
        assertEquals(emptySet<HomeSectionId>(), HomeSectionVisibility.decode(""))
        assertNull(HomeSectionId.fromKey("unknown"))
    }

    @Test
    fun encodeIsStableAndRoundTrips() {
        val hidden = setOf(HomeSectionId.SONGS, HomeSectionId.FAVORITES, HomeSectionId.VIDEOS)
        val raw = HomeSectionVisibility.encode(hidden)

        assertEquals("favorites,songs,videos", raw)
        assertEquals(hidden, HomeSectionVisibility.decode(raw))
    }

    @Test
    fun setVisibleAddsAndRemovesSection() {
        val initial = setOf(HomeSectionId.ALBUMS)

        assertFalse(HomeSectionVisibility.isVisible(initial, HomeSectionId.ALBUMS))
        assertTrue(HomeSectionVisibility.isVisible(initial, HomeSectionId.ARTISTS))

        val shown = HomeSectionVisibility.setVisible(initial, HomeSectionId.ALBUMS, true)
        assertEquals(emptySet<HomeSectionId>(), shown)

        val hidden = HomeSectionVisibility.setVisible(shown, HomeSectionId.RECENT, false)
        assertEquals(setOf(HomeSectionId.RECENT), hidden)
        assertEquals(hidden, HomeSectionVisibility.setVisible(hidden, HomeSectionId.RECENT, false))
    }

    @Test
    fun allHomeSectionsHaveDistinctKeys() {
        assertEquals(
            HomeSectionId.entries.size,
            HomeSectionId.entries.map { it.key }.toSet().size,
        )
    }

    @Test
    fun orderDecodeNormalizesAndAppendsNewSections() {
        val raw = "songs,albums,albums,unknown,favorites"

        val expected = listOf(HomeSectionId.ALBUMS, HomeSectionId.FAVORITES) +
            HomeSectionId.entries.filter { it !in setOf(HomeSectionId.ALBUMS, HomeSectionId.FAVORITES, HomeSectionId.SONGS) } +
            listOf(HomeSectionId.SONGS)
        assertEquals(expected, HomeSectionOrder.decode(raw))
        assertEquals(HomeSectionId.entries.toList(), HomeSectionOrder.decode(""))
    }

    @Test
    fun moveReordersButKeepsSongsLast() {
        val order = HomeSectionId.entries.toList()
        val songsIndex = order.lastIndex

        assertEquals(order, HomeSectionOrder.move(order, songsIndex, 0))
        assertEquals(-1, HomeSectionOrder.maxTargetIndex(order, songsIndex))

        val moved = HomeSectionOrder.move(order, from = 0, to = 4)
        assertEquals(HomeSectionId.RECENT, moved.first())
        assertEquals(HomeSectionId.SONGS, moved.last())
        assertEquals(order.size, moved.toSet().size)

        val clamped = HomeSectionOrder.move(order, from = 2, to = 99)
        assertEquals(HomeSectionId.SONGS, clamped.last())
        assertEquals(HomeSectionId.ALBUMS, clamped[clamped.lastIndex - 1])
        assertEquals(order.lastIndex - 1, HomeSectionOrder.maxTargetIndex(order, 2))
        assertEquals(1, HomeSectionOrder.dragTargetIndex(order, from = 0, dragDeltaPx = 120f, rowHeightPx = 100f))
        assertEquals(
            order.lastIndex - 1,
            HomeSectionOrder.dragTargetIndex(order, from = 0, dragDeltaPx = 10_000f, rowHeightPx = 100f),
        )
        assertEquals(
            songsIndex,
            HomeSectionOrder.dragTargetIndex(order, from = songsIndex, dragDeltaPx = -500f, rowHeightPx = 100f),
        )
    }

    @Test
    fun visibleSectionsRespectsOrderAndHiddenFilter() {
        val fullOrder = HomeSectionOrder.move(
            HomeSectionId.entries.toList(),
            from = HomeSectionId.entries.indexOf(HomeSectionId.VIDEOS),
            to = 0,
        )
        val hidden = setOf(HomeSectionId.VIDEOS, HomeSectionId.ALBUMS)

        val visible = HomeSectionOrder.visibleSections(fullOrder, hidden)

        assertEquals(fullOrder.filter { it !in hidden }, visible)
        assertEquals(HomeSectionOrder.encode(fullOrder), HomeSectionOrder.encode(HomeSectionOrder.decode(HomeSectionOrder.encode(fullOrder))))
    }
}
