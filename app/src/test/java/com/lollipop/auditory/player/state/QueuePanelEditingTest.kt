package com.lollipop.auditory.player.state

import org.junit.Assert.assertEquals
import org.junit.Test

class QueuePanelEditingTest {

    @Test
    fun targetIndexFollowsRowHeightAndClampsToBounds() {
        assertEquals(3, QueuePanelEditing.targetIndex(1, 120f, 60f, 6))
        assertEquals(0, QueuePanelEditing.targetIndex(2, -500f, 60f, 6))
        assertEquals(5, QueuePanelEditing.targetIndex(2, 500f, 60f, 6))
        assertEquals(1, QueuePanelEditing.targetIndex(1, 20f, 60f, 6))
        assertEquals(0, QueuePanelEditing.targetIndex(0, 30f, 0f, 6))
    }

    @Test
    fun dismissThresholdScalesWithDensity() {
        assertEquals(144f, QueuePanelEditing.dismissThresholdPx(2f), 0.001f)
    }
}
