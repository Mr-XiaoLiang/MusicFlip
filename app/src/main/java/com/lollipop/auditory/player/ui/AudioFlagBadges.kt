package com.lollipop.auditory.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.AudioEvaluation
import com.lollipop.auditory.player.AudioFlag
import com.lollipop.auditory.ui.MonetColor.getOnColor
import com.lollipop.auditory.ui.RobotoVariableFontFamily

@Composable
fun AudioFlagBadges(
    track: Track,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val flags = remember(track.id, track.sampleRate, track.bitDepth, track.bitrate, track.mimeType, track.title) {
        AudioEvaluation.evaluate(track)
    }
    if (flags.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        flags.forEachIndexed { index, flag ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AudioFlagBadge(flag = flag, color = color)
                if (index != flags.lastIndex) {
                    // 用 Canvas 绘制分隔点，避免字符字形自带的左右留白不均
                    Canvas(
                        modifier = Modifier
                            .padding(start = 5.dp)
                            .size(3.dp),
                    ) {
                        drawCircle(color = color.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioFlagBadge(flag: AudioFlag, color: Color) {
    val baseStyle = TextStyle(
        fontFamily = RobotoVariableFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
    )
    when (flag) {
        is AudioFlag.Excellent -> {
            // 阴刻：实心矩形 + 反色镂空文字
            Box(
                modifier = Modifier
                    .background(color, RectangleShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = flag.value.uppercase(),
                    style = baseStyle.copy(
                        fontWeight = FontWeight.Bold,
                        color = color.getOnColor(),
                    ),
                )
            }
        }

        is AudioFlag.Good -> {
            // 阳刻：直角线框
            Box(
                modifier = Modifier
                    .border(1.dp, color, RectangleShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = flag.value.uppercase(),
                    style = baseStyle.copy(color = color),
                )
            }
        }

        is AudioFlag.Ordinary -> {
            // 普通：纯文字
            Text(
                text = flag.value.uppercase(),
                modifier = Modifier.padding(vertical = 1.dp),
                style = baseStyle.copy(color = color.copy(alpha = 0.9f)),
            )
        }
    }
}
