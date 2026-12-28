package com.lollipop.auditory.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerController
import kotlin.math.roundToInt

private const val SEGMENT_COUNT = 48

@Composable
fun SegmentedProgress(
    positionMs: Long,
    durationMs: Long,
    controller: PlayerController,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val activeColor = MaterialTheme.colorScheme.onSurface
    val inactiveColor = activeColor.copy(alpha = 0.28f)
    val gapPx = with(density) { 4.dp.toPx() }
    val activeHeightPx = with(density) { 4.dp.toPx() }
    val inactiveHeightPx = with(density) { 2.dp.toPx() }
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val fraction = if (dragFraction >= 0f) dragFraction else {
        if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }

    fun seekAt(x: Float, width: Float) {
        if (width <= 0f || durationMs <= 0L) return
        val target = (x / width).coerceIn(0f, 1f)
        dragFraction = target
        controller.send(PlayerCommand.Seek((target * durationMs).toLong()))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    seekAt(offset.x, size.width.toFloat())
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> seekAt(offset.x, size.width.toFloat()) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        seekAt(change.position.x, size.width.toFloat())
                    },
                    onDragEnd = { dragFraction = -1f },
                    onDragCancel = { dragFraction = -1f },
                )
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val segmentWidth = (size.width - gapPx * (SEGMENT_COUNT - 1)) / SEGMENT_COUNT
            val centerY = size.height / 2f
            val activeSegments = (fraction * SEGMENT_COUNT).roundToInt()
            for (i in 0 until SEGMENT_COUNT) {
                val left = i * (segmentWidth + gapPx)
                val isActive = i <= activeSegments
                val h = if (isActive) activeHeightPx else inactiveHeightPx
                drawRoundRect(
                    color = if (isActive) activeColor else inactiveColor,
                    topLeft = Offset(left, centerY - h / 2f),
                    size = Size(segmentWidth, h),
                    cornerRadius = CornerRadius(h / 2f),
                )
            }
        }
    }
}
