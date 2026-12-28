package com.lollipop.auditory.player.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.AudioEvaluation
import com.lollipop.auditory.player.AudioFlag
import com.lollipop.auditory.ui.MonetColor.getOnColor

@Composable
fun AudioFlagBadges(
    track: Track,
    modifier: Modifier = Modifier,
) {
    val flags = rememberFlags(track)
    if (flags.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        flags.forEach { flag ->
            AudioFlagBadge(flag)
        }
    }
}

@Composable
private fun rememberFlags(track: Track): List<AudioFlag> {
    return buildList {
        val rate = track.sampleRate
        val depth = track.bitDepth
        when {
            rate >= 192000 || depth >= 32 -> add(AudioEvaluation.MASTER)
            rate > 44100 && depth >= 24 -> add(AudioEvaluation.HI_RES)
            rate == 96000 -> add(AudioEvaluation.STUDIO)
            depth >= 24 -> add(AudioEvaluation.BIT_DEPTH_24)
            rate > 0 -> add(AudioEvaluation.ARCHIVE)
        }
        if (rate in 44101..48000 && depth < 24) {
            add(AudioEvaluation.HQ)
        }
    }
}

@Composable
private fun AudioFlagBadge(flag: AudioFlag) {
    val onColor = MaterialTheme.colorScheme.surface.getOnColor()
    val shape = RoundedCornerShape(3.dp)
    when (flag) {
        is AudioFlag.Excellent -> {
            Text(
                text = flag.value,
                modifier = Modifier
                    .clip(shape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = onColor,
            )
        }

        is AudioFlag.Good -> {
            Text(
                text = flag.value,
                modifier = Modifier
                    .clip(shape)
                    .border(0.8.dp, onColor, shape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = onColor,
            )
        }

        is AudioFlag.Ordinary -> {
            Text(
                text = flag.value,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = onColor,
            )
        }
    }
}
