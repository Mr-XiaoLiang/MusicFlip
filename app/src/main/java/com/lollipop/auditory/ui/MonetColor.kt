package com.lollipop.auditory.ui

import android.graphics.Color
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.palette.graphics.Palette
import kotlin.math.pow

object MonetColor {

    // 0x45d9f3b 是一个常用的无符号 32 位质数，常用于哈希打乱
    private fun scramble(n: Int): Int {
        var x = n
        x = ((x shr 16) xor x) * 0x45d9f3b
        x = ((x shr 16) xor x) * 0x45d9f3b
        x = (x shr 16) xor x
        return x and 0x7FFFFFFF
    }

    private fun getPaletteHue(palette: Palette): Float {
        // 提取核心色相 (H)
        // 优先使用整体氛围更接近的柔和色与主导色，最后再回退到活跃色与默认灰
        val targetColor = palette.getMutedColor(
            palette.getDominantColor(
                palette.getVibrantColor(
                    Color.GRAY
                )
            )
        )

        val hsv = FloatArray(3)
        Color.colorToHSV(targetColor, hsv)

        return hsv[0]
    }

    private fun hslToArgb(h: Float, s: Float, l: Float): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val light = l.coerceIn(0f, 1f)
        val c = (1f - kotlin.math.abs(2f * light - 1f)) * sat
        val x = c * (1f - kotlin.math.abs((hue / 60f) % 2f - 1f))
        val m = light - c / 2f
        val sector = (hue / 60f).toInt()
        val (r, g, b) = when (sector) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val red = ((r + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val green = ((g + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val blue = ((b + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun angularDistance(a: Float, b: Float): Float {
        val diff = kotlin.math.abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    // 黄、绿、青在相同明度下感知亮度更高，容易显得刺眼，需要按色相做降饱和与压暗
    private fun yellowWeight(h: Float): Float = (1f - angularDistance(h, 52f) / 45f).coerceIn(0f, 1f)

    private fun greenWeight(h: Float): Float = (1f - angularDistance(h, 125f) / 55f).coerceIn(0f, 1f)

    private fun cyanWeight(h: Float): Float = (1f - angularDistance(h, 190f) / 45f).coerceIn(0f, 1f)

    private fun calmSaturation(h: Float, s: Float): Float {
        val damping = 1f - 0.24f * yellowWeight(h) - 0.15f * greenWeight(h) - 0.08f * cyanWeight(h)
        return (s * damping).coerceIn(0.10f, 0.40f)
    }

    fun generateMonetColors(palette: Palette?, hash: Int, isDarkMode: Boolean): MonetPair {
        // 对原始 Hash 进行搅匀，得到稳定的伪随机种子
        val finalHash = scramble(hash)

        val h1 = if (palette != null) {
            getPaletteHue(palette)
        } else {
            (finalHash % 360).toFloat()
        }

        // 采用 HSL 约束饱和度与明度，整体低饱和、中间调，接近莫奈的柔和色感
        val sBase = if (isDarkMode) 0.20f else 0.24f
        val lBase = if (isDarkMode) 0.24f else 0.70f

        val s1Raw = (sBase + ((finalHash / 360) % 13) / 100f).coerceIn(sBase, 0.38f)
        val l1Raw = lBase + ((finalHash / 11160) % 9) / 100f
        val s1 = calmSaturation(h1, s1Raw)
        val l1 = if (isDarkMode) {
            l1Raw.coerceIn(0.24f, 0.33f)
        } else {
            (l1Raw - 0.05f * yellowWeight(h1)).coerceIn(0.60f, 0.80f)
        }

        val primary = hslToArgb(h1, s1, l1)
        val secondary = generateSecondary(finalHash, isDarkMode, h1, s1Raw, l1)

        return MonetPair(primary = primary, secondary = secondary)
    }

    private fun generateSecondary(
        hash: Int,
        isDarkMode: Boolean,
        h1: Float,
        s1Raw: Float,
        l1: Float
    ): Int {
        // 邻近色偏移，色相小幅旋转，形成柔和的光影层次
        val direction = if (((hash / 178560) and 1) == 0) {
            1f
        } else {
            -1f
        }
        val offsetAngle = 16f + ((hash / 357120) % 15)
        val h2 = (h1 + (direction * offsetAngle) + 360f) % 360f

        // 次级色略低于基础色饱和度，亮色模式更深、暗色模式略亮，保持层次但不抢眼
        val s2Raw = (s1Raw * 0.85f + ((hash / 42120) % 4) / 100f).coerceIn(0.14f, 0.34f)
        val s2 = calmSaturation(h2, s2Raw)
        val l2 = if (isDarkMode) {
            (l1 + 0.06f).coerceIn(0.28f, 0.40f)
        } else {
            (l1 - 0.08f - ((hash / 8035200) % 4) / 100f).coerceIn(0.55f, 0.70f)
        }

        return hslToArgb(h2, s2, l2)
    }

    fun androidx.compose.ui.graphics.Color.getOnColor(): androidx.compose.ui.graphics.Color {
        // 计算相对亮度 (Relative Luminance)
        val luminance = 0.2126f * linearize(red) + 0.7152f * linearize(green) + 0.0722f * linearize(blue)
        return if (luminance > 0.20f) {
            androidx.compose.ui.graphics.Color(0xFF2D2D2D) // 浅色背景用深灰（纸张感）
        } else {
            androidx.compose.ui.graphics.Color(0xFFC6C2BA) // 深色背景用柔和浅灰（压暗防刺眼）
        }
    }

    private fun linearize(channel: Float): Float {
        return if (channel <= 0.03928f) {
            channel / 12.92f
        } else {
            ((channel + 0.055f) / 1.055f).pow(2.4f)
        }
    }

    fun createNeutralTheme(isDarkMode: Boolean): ColorScheme {
        val bg = if (isDarkMode) {
            androidx.compose.ui.graphics.Color.Black
        } else {
            androidx.compose.ui.graphics.Color(0xFFF3F0E8)
        }
        val on = if (isDarkMode) {
            androidx.compose.ui.graphics.Color(0xFFC6C2BA)
        } else {
            bg.getOnColor()
        }
        val accent = if (isDarkMode) {
            androidx.compose.ui.graphics.Color(0xFF4E6A63)
        } else {
            androidx.compose.ui.graphics.Color(0xFF3F6D63)
        }
        val base = if (isDarkMode) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = accent,
            onPrimary = accent.getOnColor(),
            secondary = accent,
            onSecondary = accent.getOnColor(),
            tertiary = bg,
            onTertiary = on,
            background = bg,
            onBackground = on,
            surface = bg,
            onSurface = on,
            surfaceVariant = bg,
            onSurfaceVariant = on,
            surfaceContainer = bg,
            surfaceContainerHigh = bg,
            surfaceContainerHighest = bg,
            surfaceContainerLow = bg,
            surfaceContainerLowest = bg,
            inverseSurface = on,
            inverseOnSurface = bg,
        )
    }

    private fun blend(base: androidx.compose.ui.graphics.Color, tint: androidx.compose.ui.graphics.Color, amount: Float): androidx.compose.ui.graphics.Color {
        val t = amount.coerceIn(0f, 1f)
        return androidx.compose.ui.graphics.Color(
            red = base.red * (1f - t) + tint.red * t,
            green = base.green * (1f - t) + tint.green * t,
            blue = base.blue * (1f - t) + tint.blue * t,
            alpha = 1f,
        )
    }

    fun createTheme(palette: Palette?, hash: Int, isDarkMode: Boolean): ColorScheme {
        val color = generateMonetColors(palette = palette, hash = hash, isDarkMode = isDarkMode)
        val accent = if (isDarkMode) {
            blend(color.secondaryColor, androidx.compose.ui.graphics.Color.Black, 0.30f)
        } else {
            color.secondaryColor
        }
        val paper = if (isDarkMode) {
            androidx.compose.ui.graphics.Color.Black
        } else {
            androidx.compose.ui.graphics.Color(0xFFF4F1EA)
        }
        val ink = if (isDarkMode) {
            androidx.compose.ui.graphics.Color(0xFFC6C2BA)
        } else {
            androidx.compose.ui.graphics.Color(0xFF1F1F1D)
        }
        val tinted = if (isDarkMode) paper else blend(paper, color.primaryColor, 0.12f)
        val container = blend(tinted, color.primaryColor, if (isDarkMode) 0.10f else 0.08f)
        val strong = if (isDarkMode) {
            blend(color.primaryColor, androidx.compose.ui.graphics.Color.Black, 0.30f)
        } else {
            color.primaryColor
        }
        val base = if (isDarkMode) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = strong,
            onPrimary = strong.getOnColor(),
            secondary = accent,
            onSecondary = accent.getOnColor(),
            tertiary = container,
            onTertiary = ink,
            background = tinted,
            onBackground = ink,
            surface = tinted,
            onSurface = ink,
            surfaceVariant = container,
            onSurfaceVariant = ink,
            surfaceContainer = container,
            surfaceContainerHigh = container,
            surfaceContainerHighest = container,
            surfaceContainerLow = tinted,
            surfaceContainerLowest = tinted,
            inverseSurface = ink,
            inverseOnSurface = tinted,
        )
    }

    class MonetPair(
        val primary: Int,
        val secondary: Int
    ) {

        val primaryColor = androidx.compose.ui.graphics.Color(primary)
        val secondaryColor = androidx.compose.ui.graphics.Color(secondary)

    }

}