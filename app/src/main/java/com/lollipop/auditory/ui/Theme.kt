package com.lollipop.auditory.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.lollipop.auditory.R
import com.lollipop.auditory.state.UIStateRepository


@OptIn(ExperimentalTextApi::class)
val NotoVariableFontFamily = FontFamily(
    // 1. 常规体 (W400)：映射到轴数值 400
    Font(
        resId = R.font.noto_serif_sc_variable_font_wght, // 你的单文件 TTF
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),

    // 2. 中粗体 (W500)：映射到轴数值 500
    Font(
        resId = R.font.noto_serif_sc_variable_font_wght, // 依然使用同一个单文件
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),

    // 3. 粗体 (W700)：映射到轴数值 700
    Font(
        resId = R.font.noto_serif_sc_variable_font_wght, // 依然使用同一个单文件
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

@OptIn(ExperimentalTextApi::class)
val RobotoVariableFontFamily = FontFamily(
    Font(
        resId = R.font.roboto_variable_font_wght,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.roboto_variable_font_wght,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.roboto_variable_font_wght,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

val AppTypography = androidx.compose.material3.Typography(
    // 标题类：自动匹配到 noto_bold.ttf
    titleLarge = TextStyle(
        fontFamily = NotoVariableFontFamily,
        fontWeight = FontWeight.Bold
    ),
    // 核心操作类：自动匹配到 noto_medium.ttf
    labelLarge = TextStyle(
        fontFamily = NotoVariableFontFamily,
        fontWeight = FontWeight.Medium
    ),
    // 普通正文类：自动匹配到 noto_regular.ttf
    bodyLarge = TextStyle(
        fontFamily = NotoVariableFontFamily,
        fontWeight = FontWeight.Normal
    )
)

val LocalTrackTheme = staticCompositionLocalOf<ColorScheme> {
    MonetColor.createNeutralTheme(false)
}

@Composable
fun MediaFlowTheme(
    content: @Composable () -> Unit
) {
    val colorScheme by UIStateRepository.playingTheme.collectAsState()
    CompositionLocalProvider(LocalTrackTheme provides colorScheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
            typography = AppTypography,
        )
    }
}



