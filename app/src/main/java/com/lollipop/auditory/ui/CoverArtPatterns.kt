package com.lollipop.auditory.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.lollipop.auditory.library.AudioQualityTier
import com.lollipop.auditory.ui.MonetColor.getOnColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 无封面曲目的矢量几何图案。
 * 以卡片底色的邻近色为主描边、以文字对比色的低透明度细线为辅，保持同色系层次；
 * 几何尺寸与描边宽度均按画布短边等比缩放并填满 1:1 方块，矢量路径在任意密度下均不模糊。
 */
@Composable
fun CoverArtPattern(
    tier: AudioQualityTier,
    baseColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val stroke = accentColor.copy(alpha = 0.76f)
    val fine = baseColor.getOnColor().copy(alpha = 0.14f)
    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height)
        val cx = size.width / 2f
        val cy = size.height / 2f
        val line = (s * 0.010f).coerceAtLeast(1f)
        val thin = (s * 0.0065f).coerceAtLeast(0.8f)
        when (tier) {
            AudioQualityTier.MASTER -> drawMaster(cx, cy, s, line, thin, stroke, fine)
            AudioQualityTier.HI_RES -> drawHiRes(cx, cy, s, line, thin, stroke, fine)
            AudioQualityTier.CD -> drawCd(cx, cy, s, line, thin, stroke, fine)
            AudioQualityTier.HIGH_LOSSY -> drawHighLossy(cx, cy, s, line, thin, stroke, fine)
            AudioQualityTier.STANDARD -> drawStandard(cx, cy, s, thin, stroke, fine)
        }
    }
}

/** 母带级：多重同心圆与放射刻度。 */
private fun DrawScope.drawMaster(
    cx: Float,
    cy: Float,
    s: Float,
    line: Float,
    thin: Float,
    stroke: Color,
    fine: Color,
) {
    val center = Offset(cx, cy)
    listOf(0.16f, 0.30f, 0.44f).forEach { ratio ->
        drawCircle(color = stroke, radius = s * ratio, center = center, style = Stroke(width = line))
    }
    drawCircle(color = stroke.copy(alpha = 0.45f), radius = s * 0.05f, center = center)
    drawCircle(color = fine, radius = s * 0.48f, center = center, style = Stroke(width = thin))
    for (index in 0 until 24) {
        val angle = index * 15f * PI.toFloat() / 180f
        val inner = s * 0.44f
        val outer = s * if (index % 2 == 0) 0.48f else 0.46f
        drawLine(
            color = stroke,
            start = Offset(cx + cos(angle) * inner, cy + sin(angle) * inner),
            end = Offset(cx + cos(angle) * outer, cy + sin(angle) * outer),
            strokeWidth = thin,
            cap = StrokeCap.Round,
        )
    }
}

/** 高解析无损：三层嵌套方框、对角细线与中心菱形。 */
private fun DrawScope.drawHiRes(
    cx: Float,
    cy: Float,
    s: Float,
    line: Float,
    thin: Float,
    stroke: Color,
    fine: Color,
) {
    listOf(0.94f, 0.70f, 0.46f).forEachIndexed { index, ratio ->
        val half = s * ratio / 2f
        drawRect(
            color = if (index == 0) stroke.copy(alpha = 0.58f) else stroke,
            topLeft = Offset(cx - half, cy - half),
            size = Size(half * 2f, half * 2f),
            style = Stroke(width = if (index == 0) thin else line),
        )
    }
    val outerHalf = s * 0.47f
    val innerHalf = s * 0.23f
    listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).forEach { (sx, sy) ->
        drawLine(
            color = fine,
            start = Offset(cx + sx * outerHalf, cy + sy * outerHalf),
            end = Offset(cx + sx * innerHalf, cy + sy * innerHalf),
            strokeWidth = thin,
        )
    }
    val d = s * 0.065f
    val diamond = Path().apply {
        moveTo(cx, cy - d)
        lineTo(cx + d, cy)
        lineTo(cx, cy + d)
        lineTo(cx - d, cy)
        close()
    }
    drawPath(path = diamond, color = stroke.copy(alpha = 0.62f), style = Stroke(width = line))
}

/** CD 级无损：双同心圆、中心圆孔与单条径向刻线。 */
private fun DrawScope.drawCd(
    cx: Float,
    cy: Float,
    s: Float,
    line: Float,
    thin: Float,
    stroke: Color,
    fine: Color,
) {
    val center = Offset(cx, cy)
    drawCircle(color = stroke, radius = s * 0.46f, center = center, style = Stroke(width = line))
    drawCircle(color = stroke.copy(alpha = 0.72f), radius = s * 0.34f, center = center, style = Stroke(width = thin))
    drawCircle(color = stroke.copy(alpha = 0.34f), radius = s * 0.085f, center = center)
    drawCircle(color = stroke, radius = s * 0.085f, center = center, style = Stroke(width = thin))
    drawLine(
        color = stroke,
        start = Offset(cx + s * 0.085f, cy),
        end = Offset(cx + s * 0.46f, cy),
        strokeWidth = line,
    )
    for (index in 0 until 4) {
        val angle = index * 90f * PI.toFloat() / 180f
        drawLine(
            color = fine,
            start = Offset(cx + cos(angle) * s * 0.46f, cy + sin(angle) * s * 0.46f),
            end = Offset(cx + cos(angle) * s * 0.49f, cy + sin(angle) * s * 0.49f),
            strokeWidth = thin,
        )
    }
}

/** 高码率有损：方形范围内的平行斜线与上下横线。 */
private fun DrawScope.drawHighLossy(
    cx: Float,
    cy: Float,
    s: Float,
    line: Float,
    thin: Float,
    stroke: Color,
    fine: Color,
) {
    val half = s * 0.47f
    val step = half / 3.5f
    var offset = -2f * half + step
    while (offset < 2f * half) {
        val x1 = maxOf(-half, -half - offset)
        val x2 = minOf(half, half - offset)
        if (x2 > x1) {
            drawLine(
                color = stroke,
                start = Offset(cx + x1, cy + x1 + offset),
                end = Offset(cx + x2, cy + x2 + offset),
                strokeWidth = thin,
            )
        }
        offset += step
    }
    drawLine(color = fine, start = Offset(cx - half, cy - half), end = Offset(cx + half, cy - half), strokeWidth = line)
    drawLine(color = fine, start = Offset(cx - half, cy + half), end = Offset(cx + half, cy + half), strokeWidth = line)
}

/** 标准或未识别：稀疏十字点阵与十字基线。 */
private fun DrawScope.drawStandard(
    cx: Float,
    cy: Float,
    s: Float,
    thin: Float,
    stroke: Color,
    fine: Color,
) {
    val step = s * 0.21f
    val arm = s * 0.026f
    val dotColor = stroke.copy(alpha = 0.58f)
    for (row in -2..2) {
        for (col in -2..2) {
            val px = cx + col * step
            val py = cy + row * step
            drawLine(
                color = dotColor,
                start = Offset(px - arm, py),
                end = Offset(px + arm, py),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = dotColor,
                start = Offset(px, py - arm),
                end = Offset(px, py + arm),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
        }
    }
    val extent = s * 0.47f
    drawLine(color = fine, start = Offset(cx - extent, cy), end = Offset(cx + extent, cy), strokeWidth = thin)
    drawLine(color = fine, start = Offset(cx, cy - extent), end = Offset(cx, cy + extent), strokeWidth = thin)
}
