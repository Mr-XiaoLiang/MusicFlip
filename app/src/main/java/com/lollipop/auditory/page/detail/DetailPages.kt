package com.lollipop.auditory.page.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.data.store.SettingsStore
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.player.audio.LocalAudioOutputMonitor
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.PreferencesDivider
import com.lollipop.auditory.ui.PreferencesGroupLazy
import com.lollipop.auditory.ui.PreferencesIntent
import com.lollipop.auditory.ui.PreferencesSwitch
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.rememberTrackInteractionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val hasActiveQueue by remember(controller) {
        controller.state.map { it.queue.tracks.isNotEmpty() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val interaction = rememberTrackInteractionState()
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
                                    interaction.onClick(
                                        queue = queue,
                                        index = index,
                                        controller = controller,
                                        policy = policy,
                                        currentTrackId = currentTrackId,
                                        hasActiveQueue = hasActiveQueue,
                                    )
                                }
                            },
                            onLongClick = { interaction.onLongClick(track, queue) },
                            menuExpanded = interaction.pendingMenu?.first?.id == track.id,
                            onMenuDismiss = { interaction.onDismissMenu() },
                            menuItems = {
                                TrackActionMenuItems { action ->
                                    interaction.handleAction(action, controller)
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
        interaction.Render()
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
private fun SettingsSectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(6.dp)
                .background(MaterialTheme.colorScheme.onSurface),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun SettingsDetail(innerPadding: PaddingValues, navController: NavController) {
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val outputInfo by LocalAudioOutputMonitor.current.info.collectAsStateWithLifecycle()
    val settings = AppContainer.get().settings
    val policy by settings.trackClickPolicy.collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val maskEnabled by settings.maskEnabled.collectAsStateWithLifecycle(SettingsStore.Defaults.MASK_ENABLED)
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
                SettingsSectionHeader("播放行为")
            }
            PreferencesGroupLazy {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "曲目点击行为",
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "设置点击曲目后的默认操作；长按曲目可显式选择立即播放、下一首播放、加入队尾或加入歌单。",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) {
                        listOf(
                            TrackClickPolicy.REPLACE to "替换当前队列",
                            TrackClickPolicy.ENQUEUE to "加入当前队列",
                        ).forEach { (option, label) ->
                            Text(
                                text = if (policy == option) "■ $label" else "□ $label",
                                fontSize = 14.sp,
                                fontWeight = if (policy == option) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .clickable {
                                        AppContainer.appScope.launch { settings.setTrackClickPolicy(option) }
                                    }
                                    .padding(vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("音质与输出")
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
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(
                        text = outputInfo.summary,
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = status,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            PreferencesGroupLazy {
                PreferencesSwitch(
                    name = "音频卸载",
                    summary = "兼容设备上由硬件承担解码，熄屏长时间播放更省电",
                    isChecked = playerState.offloadEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetOffloadEnabled(enabled))
                        AppContainer.appScope.launch { settings.put(SettingsStore.Keys.OFFLOAD_ENABLED, enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesSwitch(
                    name = "无缝切歌约束",
                    summary = "默认开启以保证切歌无缝；关闭后放宽卸载条件以扩大省电覆盖",
                    isChecked = playerState.gaplessOffloadEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetGaplessOffloadEnabled(enabled))
                        AppContainer.appScope.launch { settings.put(SettingsStore.Keys.GAPLESS_OFFLOAD_ENABLED, enabled) }
                    },
                )
            }

            item {
                SettingsSectionHeader("界面外观")
            }
            PreferencesGroupLazy {
                PreferencesSwitch(
                    name = "无遮罩完整封面",
                    summary = "开启后播放页以完整形状展示封面，关闭则使用随机杂志遮罩",
                    isChecked = !maskEnabled,
                    onCheckedChange = { fullCover ->
                        AppContainer.appScope.launch { settings.put(SettingsStore.Keys.MASK_ENABLED, !fullCover) }
                    },
                )
            }

            item {
                SettingsSectionHeader("关于")
            }
            PreferencesGroupLazy {
                PreferencesIntent(
                    name = "关于 MusicFlip",
                    summary = "版本与应用说明",
                    onClick = { navController.navigate(AppRoute.ABOUT) },
                )
            }
        }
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
