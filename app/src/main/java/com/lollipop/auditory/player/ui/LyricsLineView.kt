package com.lollipop.auditory.player.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lollipop.auditory.data.LyricLine
import com.lollipop.auditory.data.LyricsParser
import com.lollipop.auditory.data.LyricsRepository
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.ui.NotoVariableFontFamily
import kotlinx.coroutines.flow.map

/** 播放页内嵌歌词：按进度显示当前行与下一行；无歌词时不占位。 */
@Composable
fun LyricsLineView(
    track: Track,
    controller: PlayerController,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val treeUri by AppContainer.get().settings.lyricsTreeUri
        .collectAsStateWithLifecycle(initialValue = "")
    var lines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    LaunchedEffect(track.id, track.artworkKey, treeUri) {
        lines = LyricsRepository.load(context, track, treeUri)
    }
    val positionMs by remember(controller) {
        controller.state.map { it.positionMs }
    }.collectAsStateWithLifecycle(initialValue = 0L)
    val index = LyricsParser.indexAt(lines, positionMs)
    if (index < 0) return
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = lines[index].text,
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (index + 1 < lines.size) {
            Text(
                text = lines[index + 1].text,
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
