package com.lollipop.auditory.player.ui

import android.content.Context
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlin.random.Random

enum class CoverMaskKind {
    CIRCLE,
    ARCH,
    DIAGONAL,
    ROUNDED,
    CUT_CORNER,
    LEAF,
    NONE,
}

enum class CoverMaskStyle {
    RANDOM,
    CIRCLE,
    ARCH,
    DIAGONAL,
    ROUNDED,
    CUT_CORNER,
    LEAF,
    NONE,
}

object CoverMaskPrefs {

    private const val PREFS_NAME = "musicflip_cover_mask"
    private const val KEY_STYLE = "style"

    fun currentStyle(context: Context): CoverMaskStyle {
        val name = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STYLE, CoverMaskStyle.RANDOM.name)
        return runCatching { CoverMaskStyle.valueOf(name.orEmpty()) }
            .getOrDefault(CoverMaskStyle.RANDOM)
    }

    fun saveStyle(context: Context, style: CoverMaskStyle) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STYLE, style.name)
            .apply()
    }

    fun nextStyle(current: CoverMaskStyle): CoverMaskStyle {
        val values = CoverMaskStyle.entries
        return values[(values.indexOf(current) + 1) % values.size]
    }

}

fun queueMaskKinds(
    count: Int,
    style: CoverMaskStyle,
    seed: Int,
): List<CoverMaskKind> {
    if (count <= 0) return emptyList()
    if (style == CoverMaskStyle.NONE) return List(count) { CoverMaskKind.NONE }
    if (style != CoverMaskStyle.RANDOM) {
        return List(count) { CoverMaskKind.valueOf(style.name) }
    }
    val candidates = CoverMaskKind.entries.filter { it != CoverMaskKind.NONE }
    val random = Random(seed)
    val result = ArrayList<CoverMaskKind>(count)
    for (i in 0 until count) {
        val pool = candidates.filter { it != result.lastOrNull() }
        result.add(pool[random.nextInt(pool.size)])
    }
    return result
}

fun CoverMaskKind.toShape(): Shape = when (this) {
    CoverMaskKind.CIRCLE -> CircleShape
    CoverMaskKind.ARCH -> GenericShape { size, _ -> archPath(size) }
    CoverMaskKind.DIAGONAL -> GenericShape { size, _ -> diagonalPath(size) }
    CoverMaskKind.ROUNDED -> RoundedCornerShape(14.dp)
    CoverMaskKind.CUT_CORNER -> GenericShape { size, _ -> cutCornerPath(size) }
    CoverMaskKind.LEAF -> GenericShape { size, _ -> leafPath(size) }
    CoverMaskKind.NONE -> GenericShape { size, _ -> addRect(Rect(0f, 0f, size.width, size.height)) }
}

/** 拱门：上方半圆 + 下方矩形 */
private fun Path.archPath(size: Size) {
    val w = size.width
    val h = size.height
    val r = w / 2f
    moveTo(0f, h)
    lineTo(0f, r)
    arcTo(
        rect = Rect(0f, 0f, w, w),
        startAngleDegrees = 180f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    lineTo(w, h)
    close()
}

/** 斜切平行四边形 */
private fun Path.diagonalPath(size: Size) {
    val w = size.width
    val h = size.height
    val inset = w * 0.16f
    moveTo(inset, 0f)
    lineTo(w, 0f)
    lineTo(w - inset, h)
    lineTo(0f, h)
    close()
}

/** 页面折角：右上角斜切 */
private fun Path.cutCornerPath(size: Size) {
    val w = size.width
    val h = size.height
    val cut = w * 0.26f
    moveTo(0f, 0f)
    lineTo(w - cut, 0f)
    lineTo(w, cut)
    lineTo(w, h)
    lineTo(0f, h)
    close()
}

/** 叶形：左上与右下为圆角，其余为直角 */
private fun Path.leafPath(size: Size) {
    val w = size.width
    val h = size.height
    val r = minOf(w, h) * 0.34f
    moveTo(r, 0f)
    lineTo(w, 0f)
    lineTo(w, h - r)
    quadraticTo(w, h, w - r, h)
    lineTo(0f, h)
    lineTo(0f, r)
    quadraticTo(0f, 0f, r, 0f)
    close()
}
