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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.AppLanguage
import com.lollipop.auditory.data.SortOrder
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.data.store.SettingsStore
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.model.LocalAudioViewModel
import com.lollipop.auditory.player.audio.AudioOutputInfo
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
import com.lollipop.auditory.ui.SortMenuButton
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.rememberTrackInteractionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
internal fun TrackListColumn(
    innerPadding: PaddingValues,
    title: String,
    subtitle: String,
    navController: NavController,
    queue: PlayQueue,
    currentTrackId: String?,
    controller: com.lollipop.auditory.player.state.PlayerController,
    extraHeaderAction: (@Composable () -> Unit)? = null,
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
                    extraAction = extraHeaderAction,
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
                                TrackActionMenuItems(track = track) { action ->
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
    val songs by LocalAudioViewModel.current.songs.collectAsStateWithLifecycle()
    val songSortOrder by AppContainer.get().settings.songSortOrder
        .collectAsStateWithLifecycle(SortOrder.Songs.BY_TITLE_ASC)
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val title = stringResource(R.string.detail_songs_title)
    val subtitle = pluralStringResource(R.plurals.songs_tap_to_play, songs.size, songs.size)
    val queue = PlayQueue("local/all", title, tracks = songs.map { it.asTrack() })
    TrackListColumn(
        innerPadding = innerPadding,
        title = title,
        subtitle = subtitle,
        navController = navController,
        queue = queue,
        currentTrackId = playerState.currentTrack?.id,
        controller = controller,
        extraHeaderAction = {
            SortMenuButton(
                options = SortOrder.Songs.entries.toTypedArray(),
                selected = songSortOrder,
                onSelect = { order ->
                    AppContainer.appScope.launch { AppContainer.get().settings.setSongSortOrder(order) }
                },
            )
        },
    )
}

@Composable
fun AlbumDetail(innerPadding: PaddingValues, navController: NavController, albumId: Long) {
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val filtered = songs.filter { it.albumId == albumId }
    val unknownAlbum = stringResource(R.string.unknown_album)
    val title = filtered.firstOrNull()?.album.ifNullOrBlank { unknownAlbum }
    val artist = filtered.firstOrNull()?.artist.orEmpty()
    val countText = pluralStringResource(R.plurals.track_count, filtered.size, filtered.size)
    val queue = PlayQueue("local/album/$albumId", title, artist, filtered.map { it.asTrack() })
    TrackListColumn(
        innerPadding = innerPadding,
        title = title,
        subtitle = listOf(artist, countText).filter { it.isNotBlank() }.joinToString(" · "),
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
    val unknownArtist = stringResource(R.string.unknown_artist)
    val title = filtered.firstOrNull()?.artist.ifNullOrBlank { unknownArtist }
    val queue = PlayQueue("local/artist/$artistId", title, "", filtered.map { it.asTrack() })
    TrackListColumn(
        innerPadding = innerPadding,
        title = title,
        subtitle = pluralStringResource(R.plurals.track_count, filtered.size, filtered.size),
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
private fun audioOutputSummary(info: AudioOutputInfo): String {
    val parts = mutableListOf<String>()
    parts.add(info.deviceName ?: stringResource(R.string.output_device_default))
    if (info.supportedSampleRates.isNotEmpty()) {
        val rates = info.supportedSampleRates.sorted().joinToString("/") { "${it / 1000}k" }
        parts.add(stringResource(R.string.output_summary_supports, rates))
    }
    if (info.bitPerfectSupported) {
        parts.add(stringResource(R.string.output_summary_bit_perfect))
    }
    return parts.joinToString(" · ")
}

@Composable
fun SettingsDetail(innerPadding: PaddingValues, navController: NavController) {
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val outputInfo by LocalAudioOutputMonitor.current.info.collectAsStateWithLifecycle()
    val settings = AppContainer.get().settings
    val localeStore = AppContainer.get().locale
    val language by localeStore.language.collectAsStateWithLifecycle(AppLanguage.SYSTEM)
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
                    title = stringResource(R.string.action_settings),
                    onBack = { navController.popBackStack() },
                )
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_playback))
            }
            PreferencesGroupLazy {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_click_policy_title),
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_click_policy_summary),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp),
                    ) {
                        listOf(
                            TrackClickPolicy.REPLACE to stringResource(R.string.settings_click_policy_replace),
                            TrackClickPolicy.ENQUEUE to stringResource(R.string.settings_click_policy_enqueue),
                        ).forEach { (option, label) ->
                            val selected = policy == option
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        AppContainer.appScope.launch { settings.setTrackClickPolicy(option) }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (selected) "■" else "□",
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_output))
            }
            item {
                val trackRate = playerState.currentTrack?.sampleRate ?: 0
                val matched = trackRate > 0 && outputInfo.preferredMixerRates.contains(trackRate)
                val status = when {
                    trackRate <= 0 -> stringResource(R.string.output_status_unknown_rate)
                    outputInfo.bitPerfectSupported && matched -> stringResource(
                        R.string.output_status_bit_perfect,
                        trackRate / 1000,
                    )
                    outputInfo.bitPerfectSupported -> stringResource(
                        R.string.output_status_bit_perfect_resample,
                        trackRate / 1000,
                    )
                    else -> stringResource(R.string.output_status_system_mix, trackRate / 1000)
                }
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(
                        text = audioOutputSummary(outputInfo),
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
                    name = stringResource(R.string.settings_offload_title),
                    summary = stringResource(R.string.settings_offload_summary),
                    isChecked = playerState.offloadEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetOffloadEnabled(enabled))
                        AppContainer.appScope.launch { settings.put(SettingsStore.Keys.OFFLOAD_ENABLED, enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesSwitch(
                    name = stringResource(R.string.settings_gapless_title),
                    summary = stringResource(R.string.settings_gapless_summary),
                    isChecked = playerState.gaplessOffloadEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetGaplessOffloadEnabled(enabled))
                        AppContainer.appScope.launch { settings.put(SettingsStore.Keys.GAPLESS_OFFLOAD_ENABLED, enabled) }
                    },
                )
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_appearance))
            }
            PreferencesGroupLazy {
                PreferencesSwitch(
                    name = stringResource(R.string.settings_full_cover_title),
                    summary = stringResource(R.string.settings_full_cover_summary),
                    isChecked = !maskEnabled,
                    onCheckedChange = { fullCover ->
                        AppContainer.appScope.launch { settings.put(SettingsStore.Keys.MASK_ENABLED, !fullCover) }
                    },
                )
                PreferencesDivider()
                PreferencesIntent(
                    name = stringResource(R.string.settings_home_manage_title),
                    summary = stringResource(R.string.settings_home_manage_summary),
                    onClick = { navController.navigate(AppRoute.HOME_MANAGE) },
                )
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_language))
            }
            PreferencesGroupLazy {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_language_title),
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_language_summary),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column {
                        listOf(
                            AppLanguage.SYSTEM to stringResource(R.string.language_follow_system),
                            AppLanguage.ZH_CN to stringResource(R.string.language_simplified_chinese),
                            AppLanguage.EN to stringResource(R.string.language_english),
                        ).forEach { (option, label) ->
                            val selected = language == option
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        AppContainer.appScope.launch { localeStore.setLanguage(option) }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (selected) "■" else "□",
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_about))
            }
            PreferencesGroupLazy {
                PreferencesIntent(
                    name = stringResource(R.string.settings_about_title),
                    summary = stringResource(R.string.settings_about_summary),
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
                    title = stringResource(R.string.about_title),
                    onBack = { navController.popBackStack() },
                )
                Text(
                    text = stringResource(R.string.about_description),
                    fontFamily = NotoVariableFontFamily,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun HomeManageDetail(innerPadding: PaddingValues, navController: NavController) {
    val settings = AppContainer.get().settings
    val hiddenSections by settings.homeHiddenSections.collectAsStateWithLifecycle(emptySet())
    val sectionOrder by settings.homeSectionOrder.collectAsStateWithLifecycle(HomeSectionId.entries.toList())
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
                    title = stringResource(R.string.settings_home_manage_title),
                    onBack = { navController.popBackStack() },
                )
            }
            item {
                SettingsSectionHeader(stringResource(R.string.home_manage_section_order))
                Text(
                    text = stringResource(R.string.home_manage_order_note),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                HomeSectionOrderEditor(
                    order = sectionOrder,
                    hidden = hiddenSections,
                    onMove = { nextOrder ->
                        AppContainer.appScope.launch { settings.saveHomeSectionOrder(nextOrder) }
                    },
                    onToggleVisible = { section, visible ->
                        AppContainer.appScope.launch { settings.setHomeSectionVisible(section, visible) }
                    },
                )
            }
        }
    }
}

private fun String?.ifNullOrBlank(default: () -> String): String =
    if (this.isNullOrBlank()) default() else this
