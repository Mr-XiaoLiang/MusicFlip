package com.lollipop.auditory.player.ui

import android.content.Context
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlin.random.Random

enum class CoverMaskKind {
    CIRCLE,
    ARCH,
    DIAGONAL,
    ROUNDED,
    ELLIPSE,
    OVERLAP,
    NONE,
}

enum class CoverMaskStyle {
    RANDOM,
    CIRCLE,
    ARCH,
    DIAGONAL,
    ROUNDED,
    ELLIPSE,
    OVERLAP,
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
    CoverMaskKind.ROUNDED -> RoundedCornerShape(16.dp)
    CoverMaskKind.ELLIPSE -> GenericShape { size, _ -> ellipsePath(size) }
    CoverMaskKind.OVERLAP -> GenericShape { size, _ -> overlapPath(size) }
    CoverMaskKind.NONE -> RoundedCornerShape(4.dp)
}

private fun androidx.compose.ui.graphics.Path.archPath(size: Size) {
    val r = size.width / 2f
    moveTo(0f, size.height)
    lineTo(0f, r)
    arcTo(
        rect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.width),
        startAngleDegrees = 180f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    lineTo(size.width, size.height)
    close()
}

private fun androidx.compose.ui.graphics.Path.diagonalPath(size: Size) {
    val inset = size.width * 0.18f
    moveTo(inset, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - inset, size.height)
    lineTo(0f, size.height)
    close()
}

private fun androidx.compose.ui.graphics.Path.ellipsePath(size: Size) {
    addOval(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
}

private fun androidx.compose.ui.graphics.Path.overlapPath(size: Size) {
    val r = size.width * 0.42f
    moveTo(0f, size.height)
    lineTo(0f, size.height * 0.42f)
    arcTo(
        rect = androidx.compose.ui.geometry.Rect(
            size.width * 0.08f,
            size.height * 0.04f,
            size.width * 0.08f + r * 2f,
            size.height * 0.04f + r * 2f,
        ),
        startAngleDegrees = 180f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    lineTo(size.width, size.height)
    close()
}
