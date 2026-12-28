package com.lollipop.auditory.page.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.player.audio.LocalAudioOutputMonitor
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerStateRepository
import com.lollipop.auditory.player.ui.CoverMaskPrefs
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.magazineGutter

@Composable
private fun TrackListColumn(
    innerPadding: PaddingValues,
    title: String,
    subtitle: String,
    navController: NavController,
    queue: PlayQueue,
    currentTrackId: String?,
    controller: com.lollipop.auditory.player.state.PlayerController,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        val songColumns = metroSongColumns(maxWidth)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = gutter + innerPadding.calculateStartPadding(
                        androidx.compose.ui.platform.LocalLayoutDirection.current
                    ),
                    end = gutter + innerPadding.calculateEndPadding(
                        androidx.compose.ui.platform.LocalLayoutDirection.current
                    ),
                ),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 24.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
        ) {
            item {
                MagazineMasthead(
                    title = title,
                    subtitle = subtitle,
                    onBack = { navController.popBackStack() },
                )
            }
            val chunks = queue.tracks.chunked(songColumns)
            items(chunks, key = { chunk -> chunk.first().id }) { chunk ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                ) {
                    chunk.forEach { track ->
                        MetroSongTile(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val index = queue.tracks.indexOfFirst { it.id == track.id }
                                if (index >= 0) {
                                    controller.send(PlayerCommand.Play(queue, index))
                                }
                            },
                        )
                    }
                    repeat(songColumns - chunk.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun SongsDetail(innerPadding: PaddingValues, navController: NavController) {
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val queue = PlayQueue("local/all", "全部歌曲", tracks = songs.map { it.asTrack() })
    TrackListColumn(
        innerPadding = innerPadding,
        title = "全部歌曲",
        subtitle = "${songs.size} 首 · 点击直接播放",
        navController = navController,
        queue = queue,
        currentTrackId = playerState.currentTrack?.id,
        controller = controller,
    )
}

@Composable
fun AlbumDetail(innerPadding: PaddingValues, navController: NavController, albumId: Long) {
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val filtered = songs.filter { it.albumId == albumId }
    val title = filtered.firstOrNull()?.album.ifNullOrBlank { "未知专辑" }
    val artist = filtered.firstOrNull()?.artist.orEmpty()
    val queue = PlayQueue("local/album/$albumId", title, artist, filtered.map { it.asTrack() })
    TrackListColumn(
        innerPadding = innerPadding,
        title = title,
        subtitle = listOf(artist, "${filtered.size} 首").filter { it.isNotBlank() }.joinToString(" · "),
        navController = navController,
        queue = queue,
        currentTrackId = playerState.currentTrack?.id,
        controller = controller,
    )
}

@Composable
fun ArtistsDetail(innerPadding: PaddingValues, navController: NavController, artistId: Long) {
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val filtered = songs.filter { it.artistId == artistId }
    val title = filtered.firstOrNull()?.artist.ifNullOrBlank { "未知歌手" }
    val queue = PlayQueue("local/artist/$artistId", title, "", filtered.map { it.asTrack() })
    TrackListColumn(
        innerPadding = innerPadding,
        title = title,
        subtitle = "${filtered.size} 首",
        navController = navController,
        queue = queue,
        currentTrackId = playerState.currentTrack?.id,
        controller = controller,
    )
}

@Composable
fun SettingsDetail(innerPadding: PaddingValues, navController: NavController) {
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val outputInfo by LocalAudioOutputMonitor.current.info.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var maskEnabled by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(CoverMaskPrefs.isMaskEnabled(context))
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = gutter + innerPadding.calculateStartPadding(
                        androidx.compose.ui.platform.LocalLayoutDirection.current
                    ),
                    end = gutter + innerPadding.calculateEndPadding(
                        androidx.compose.ui.platform.LocalLayoutDirection.current
                    ),
                ),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 24.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
        ) {
            item {
                MagazineMasthead(
                    title = "设置",
                    onBack = { navController.popBackStack() },
                )
            }
            item {
                val trackRate = playerState.currentTrack?.sampleRate ?: 0
                val matched = trackRate > 0 && outputInfo.preferredMixerRates.contains(trackRate)
                val status = when {
                    trackRate <= 0 -> "当前曲目采样率未知"
                    outputInfo.bitPerfectSupported && matched -> "原生直通 · ${trackRate / 1000}k"
                    outputInfo.bitPerfectSupported -> "支持原生直通 · 当前曲目 ${trackRate / 1000}k 需重采样"
                    else -> "当前曲目 ${trackRate / 1000}k · 经系统混音输出"
                }
                Column(modifier = Modifier.padding(vertical = 10.dp)) {
                    Text(
                        text = "输出设备",
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = outputInfo.summary,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = status,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            item {
                SettingsToggle(
                    title = "音频卸载",
                    summary = "兼容设备上由硬件承担解码，熄屏长时间播放更省电",
                    checked = playerState.offloadEnabled,
                    onToggle = { controller.send(PlayerCommand.SetOffloadEnabled(it)) },
                )
            }
            item {
                SettingsToggle(
                    title = "无缝切歌约束",
                    summary = "默认开启以保证切歌无缝；关闭后放宽卸载条件以扩大省电覆盖",
                    checked = playerState.gaplessOffloadEnabled,
                    onToggle = { controller.send(PlayerCommand.SetGaplessOffloadEnabled(it)) },
                )
            }
            item {
                SettingsToggle(
                    title = "无遮罩完整封面",
                    summary = "开启后播放页以完整形状展示封面，关闭则使用随机杂志遮罩",
                    checked = !maskEnabled,
                    onToggle = { fullCover ->
                        val next = !fullCover
                        maskEnabled = next
                        CoverMaskPrefs.setMaskEnabled(context, next)
                    },
                )
            }
            item {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "关于 MusicFlip",
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { navController.navigate(AppRoute.ABOUT) }
                        .padding(vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    summary: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = title,
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = summary,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (checked) "已开启" else "已关闭",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun AboutDetail(innerPadding: PaddingValues, navController: NavController) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = gutter + innerPadding.calculateStartPadding(
                        androidx.compose.ui.platform.LocalLayoutDirection.current
                    ),
                    end = gutter + innerPadding.calculateEndPadding(
                        androidx.compose.ui.platform.LocalLayoutDirection.current
                    ),
                ),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 24.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
        ) {
            item {
                MagazineMasthead(
                    title = "关于",
                    onBack = { navController.popBackStack() },
                )
                Text(
                    text = "MusicFlip 是一款以杂志式排版与手势操作为核心的本地音乐播放器。",
                    fontFamily = NotoVariableFontFamily,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private fun String?.ifNullOrBlank(default: () -> String): String =
    if (this.isNullOrBlank()) default() else this
