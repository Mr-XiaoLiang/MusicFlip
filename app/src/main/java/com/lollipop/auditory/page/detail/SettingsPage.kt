package com.lollipop.auditory.page.detail

import com.lollipop.auditory.player.state.gaplessEnabledState
import com.lollipop.auditory.player.state.offloadEnabledState
import com.lollipop.auditory.player.state.playbackSpeedState
import com.lollipop.auditory.player.state.silenceSkipEnabledState
import com.lollipop.auditory.player.state.volumeNormalizationEnabledState
import com.lollipop.auditory.player.state.currentTrackSampleRateState
import com.lollipop.auditory.player.state.currentTrackIdState
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.AppLanguage
import com.lollipop.auditory.data.LyricsRepository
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
import com.lollipop.auditory.output.OutputConnectionState
import com.lollipop.auditory.output.OutputErrorCode
import com.lollipop.auditory.output.OutputRouteKind
import com.lollipop.auditory.output.OutputStatus
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlaybackSpeed
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.state.BackupCoordinator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
internal fun SettingsSectionHeader(title: String) {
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
internal fun audioOutputSummary(info: AudioOutputInfo): String {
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
    val currentTrackId by controller.currentTrackIdState()
    val currentTrackSampleRate by controller.currentTrackSampleRateState()
    val offloadEnabled by controller.offloadEnabledState()
    val gaplessOffloadEnabled by controller.gaplessEnabledState()
    val playbackSpeed by controller.playbackSpeedState()
    val silenceSkipEnabled by controller.silenceSkipEnabledState()
    val volumeNormalizationEnabled by controller.volumeNormalizationEnabledState()
    val outputInfo by LocalAudioOutputMonitor.current.info.collectAsStateWithLifecycle()
    val settings = AppContainer.get().settings
    val localeStore = AppContainer.get().locale
    val language by localeStore.language.collectAsStateWithLifecycle(AppLanguage.SYSTEM)
    val policy by settings.trackClickPolicy.collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val maskEnabled by settings.maskEnabled.collectAsStateWithLifecycle(SettingsStore.Defaults.MASK_ENABLED)
    val bitPerfectEnabled by settings.bitPerfectEnabled
        .collectAsStateWithLifecycle(SettingsStore.Defaults.BIT_PERFECT_ENABLED)
    val filterRecordings by settings.filterRecordings
        .collectAsStateWithLifecycle(SettingsStore.Defaults.FILTER_RECORDINGS)
    val filterShortAudio by settings.filterShortAudio
        .collectAsStateWithLifecycle(SettingsStore.Defaults.FILTER_SHORT_AUDIO)
    val lyricsTreeUri by settings.lyricsTreeUri
        .collectAsStateWithLifecycle(SettingsStore.Defaults.LYRICS_TREE_URI)
    val outputStatus by AppContainer.get().playbackState.outputStatus
        .collectAsStateWithLifecycle(OutputStatus())
    val context = LocalContext.current
    fun showToast(message: String) {
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
    }
    val backupCoordinator = remember { BackupCoordinator(context.applicationContext) }
    val backupExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        AppContainer.appScope.launch {
            val result = backupCoordinator.exportTo(uri)
            showToast(
                context.getString(
                    if (result.isSuccess) R.string.backup_export_done else R.string.backup_export_failed,
                ),
            )
        }
    }
    val backupImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        AppContainer.appScope.launch {
            val result = backupCoordinator.importFrom(uri)
            result.onSuccess { summary ->
                showToast(context.getString(R.string.backup_import_done,
                    summary.playlistsCreated,
                    summary.playlistTracksAdded,
                    summary.favoritesAdded,
                    summary.historyImported,
                    summary.countersMerged,
                ))
            }.onFailure {
                showToast(context.getString(R.string.backup_import_failed))
            }
        }
    }
    val lyricsFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val granted = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                true
            }.getOrDefault(false)
            if (granted) {
                AppContainer.appScope.launch {
                    settings.setLyricsTreeUri(uri.toString())
                    LyricsRepository.clearCache()
                }
            } else {
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.settings_lyrics_folder_failed),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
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
                PreferencesDivider()
                PreferencesSwitch(
                    name = stringResource(R.string.settings_silence_skip_title),
                    summary = stringResource(R.string.settings_silence_skip_summary),
                    isChecked = silenceSkipEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetSilenceSkipEnabled(enabled))
                        AppContainer.appScope.launch { settings.setSilenceSkipEnabled(enabled) }
                    },
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_playback_speed_title),
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_playback_speed_summary),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
                    ) {
                        PlaybackSpeed.options.forEach { option ->
                            val selected = playbackSpeed == option
                            Row(
                                modifier = Modifier
                                    .clickable {
                                        controller.send(PlayerCommand.SetPlaybackSpeed(option))
                                        AppContainer.appScope.launch { settings.setPlaybackSpeed(option) }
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
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.player_speed_label, PlaybackSpeed.label(option)),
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
                val trackRate = currentTrackSampleRate
                val deviceStatus = when {
                    trackRate <= 0 -> stringResource(R.string.output_status_unknown_rate)
                    outputInfo.bitPerfectSupported && outputInfo.preferredMixerRates.contains(trackRate) ->
                        stringResource(R.string.output_status_bit_perfect, trackRate / 1000)
                    outputInfo.bitPerfectSupported ->
                        stringResource(R.string.output_status_bit_perfect_resample, trackRate / 1000)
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
                        text = deviceStatus,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.output_actual_status_title),
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = outputActualText(outputStatus, bitPerfectEnabled),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            PreferencesGroupLazy {
                PreferencesSwitch(
                    name = stringResource(R.string.settings_offload_title),
                    summary = stringResource(R.string.settings_offload_summary),
                    isChecked = offloadEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetOffloadEnabled(enabled))
                        AppContainer.appScope.launch { settings.setOffloadEnabled(enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesSwitch(
                    name = stringResource(R.string.settings_gapless_title),
                    summary = stringResource(R.string.settings_gapless_summary),
                    isChecked = gaplessOffloadEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetGaplessOffloadEnabled(enabled))
                        AppContainer.appScope.launch { settings.setGaplessOffloadEnabled(enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesSwitch(
                    name = stringResource(R.string.settings_bit_perfect_title),
                    summary = stringResource(R.string.settings_bit_perfect_summary),
                    isChecked = bitPerfectEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetBitPerfectEnabled(enabled))
                        AppContainer.appScope.launch { settings.setBitPerfectEnabled(enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesSwitch(
                    name = stringResource(R.string.settings_volume_norm_title),
                    summary = stringResource(R.string.settings_volume_norm_summary),
                    isChecked = volumeNormalizationEnabled,
                    onCheckedChange = { enabled ->
                        controller.send(PlayerCommand.SetVolumeNormalizationEnabled(enabled))
                        AppContainer.appScope.launch { settings.setVolumeNormalizationEnabled(enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesIntent(
                    name = stringResource(R.string.settings_cast_title),
                    summary = stringResource(R.string.settings_cast_summary),
                    onClick = { navController.navigate(AppRoute.CAST) },
                )
                PreferencesDivider()
                PreferencesIntent(
                    name = stringResource(R.string.output_info_entry_title),
                    summary = stringResource(R.string.output_info_entry_summary),
                    onClick = { navController.navigate(AppRoute.OUTPUT_INFO) },
                )
                PreferencesDivider()
                PreferencesIntent(
                    name = stringResource(R.string.cover_guide_entry_title),
                    summary = stringResource(R.string.cover_guide_entry_summary),
                    onClick = { navController.navigate(AppRoute.COVER_GUIDE) },
                )
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_library))
            }
            PreferencesGroupLazy {
                PreferencesSwitch(
                    name = stringResource(R.string.settings_filter_recordings_title),
                    summary = stringResource(R.string.settings_filter_recordings_summary),
                    isChecked = filterRecordings,
                    onCheckedChange = { enabled ->
                        AppContainer.appScope.launch { settings.setFilterRecordings(enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesSwitch(
                    name = stringResource(R.string.settings_filter_short_audio_title),
                    summary = stringResource(R.string.settings_filter_short_audio_summary),
                    isChecked = filterShortAudio,
                    onCheckedChange = { enabled ->
                        AppContainer.appScope.launch { settings.setFilterShortAudio(enabled) }
                    },
                )
                PreferencesDivider()
                PreferencesIntent(
                    name = stringResource(R.string.settings_lyrics_folder_title),
                    summary = if (lyricsTreeUri.isBlank()) {
                        stringResource(R.string.lyrics_folder_none) + " · " +
                            stringResource(R.string.settings_lyrics_folder_summary)
                    } else {
                        stringResource(R.string.lyrics_folder_selected)
                    },
                    onClick = { lyricsFolderPicker.launch(null) },
                )
                if (lyricsTreeUri.isNotBlank()) {
                    PreferencesDivider()
                    PreferencesIntent(
                        name = stringResource(R.string.action_clear_selection),
                        summary = stringResource(R.string.settings_lyrics_folder_summary),
                        onClick = {
                            AppContainer.appScope.launch {
                                settings.setLyricsTreeUri("")
                                LyricsRepository.clearCache()
                            }
                        },
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_data))
            }
            PreferencesGroupLazy {
                PreferencesIntent(
                    name = stringResource(R.string.settings_backup_export_title),
                    summary = stringResource(R.string.settings_backup_export_summary),
                    onClick = {
                        val fileName = "musicflip-backup-" +
                            SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json"
                        backupExporter.launch(fileName)
                    },
                )
                PreferencesDivider()
                PreferencesIntent(
                    name = stringResource(R.string.settings_backup_import_title),
                    summary = stringResource(R.string.settings_backup_import_summary),
                    onClick = { backupImporter.launch(arrayOf("application/json", "text/plain")) },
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
                        AppContainer.appScope.launch { settings.setMaskEnabled(!fullCover) }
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
                SettingsSectionHeader(stringResource(R.string.settings_section_permission))
            }
            PreferencesGroupLazy {
                PreferencesIntent(
                    name = stringResource(R.string.settings_permission_title),
                    summary = stringResource(R.string.settings_permission_summary),
                    onClick = { navController.navigate(AppRoute.PERMISSIONS) },
                )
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
private fun outputActualText(status: OutputStatus, bitPerfectEnabled: Boolean): String {
    return when (status.route) {
        OutputRouteKind.NETWORK -> {
            val stateRes = when (status.connectionState) {
                OutputConnectionState.DISCOVERING -> R.string.output_connection_discovering
                OutputConnectionState.CONNECTING -> R.string.output_connection_connecting
                OutputConnectionState.CONNECTED -> R.string.output_connection_connected
                OutputConnectionState.STREAMING -> R.string.output_connection_streaming
                OutputConnectionState.PAUSED -> R.string.output_connection_paused
                OutputConnectionState.ERROR -> R.string.output_connection_error
                else -> R.string.output_connection_connected
            }
            stringResource(R.string.output_actual_network_status, stringResource(stateRes))
        }
        OutputRouteKind.BIT_PERFECT -> {
            if (status.bitPerfectActive) {
                val format = status.negotiatedFormat
                stringResource(
                    R.string.output_actual_bit_perfect_enabled,
                    format?.encoding ?: stringResource(R.string.output_encoding_pcm16),
                    format?.sampleRate ?: status.actualSampleRate,
                    format?.bitDepth ?: status.actualBitDepth,
                )
            } else {
                stringResource(
                    R.string.output_actual_error,
                    stringResource(outputErrorRes(status.errorCode ?: OutputErrorCode.UNKNOWN)),
                )
            }
        }
        else -> {
            val code = status.errorCode
            if (bitPerfectEnabled && code != null) {
                stringResource(R.string.output_actual_error, stringResource(outputErrorRes(code)))
            } else {
                stringResource(R.string.output_actual_standard_status)
            }
        }
    }
}

