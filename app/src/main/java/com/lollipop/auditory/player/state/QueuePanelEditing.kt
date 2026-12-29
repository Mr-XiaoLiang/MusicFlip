package com.lollipop.auditory.player.state

import kotlin.math.roundToInt

/** 队列面板拖拽排序的目标位置计算，与手势实现解耦。 */
object QueuePanelEditing {

    fun targetIndex(
        from: Int,
        dragDeltaPx: Float,
        rowHeightPx: Float,
        size: Int,
    ): Int {
        if (size <= 1 || rowHeightPx <= 0f) return from.coerceIn(0, size - 1.coerceAtLeast(0))
        val step = (dragDeltaPx / rowHeightPx).roundToInt()
        return (from + step).coerceIn(0, size - 1)
    }

    fun dismissThresholdPx(densityPxPerDp: Float): Float = 72f * densityPxPerDp

}
