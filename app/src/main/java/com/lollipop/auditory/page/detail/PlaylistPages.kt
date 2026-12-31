package com.lollipop.auditory.page.detail

import com.lollipop.auditory.player.state.currentTrackIdState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.data.CoverRepository
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.Playlist
import com.lollipop.auditory.library.PlaylistEditing
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.library.asVideoTrack
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.state.VideoRepository
import com.lollipop.auditory.ui.AddPlusIcon
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.MonetColor
import com.lollipop.auditory.ui.MonetColor.getOnColor
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.CollectionActionMenuItems
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.rememberTrackInteractionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun PlaylistDetail(
    innerPadding: PaddingValues,
    navController: NavController,
    playlistId: String,
) {
    val repository = AppContainer.get().playlistRepository
    val playlist by repository.observe(playlistId).collectAsStateWithLifecycle(null)
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val videos by VideoRepository.videos.collectAsStateWithLifecycle()
    val controller = LocalPlayerController.current
    val currentTrackId by controller.currentTrackIdState()
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val hasActiveQueue by remember(controller) {
        controller.state.map { it.queue.tracks.isNotEmpty() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val interaction = rememberTrackInteractionState()

    var manageMode by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var addTab by remember { mutableIntStateOf(0) }
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val fallbackTitle = stringResource(R.string.playlists_title)
    val queueSubtitle = pluralStringResource(R.plurals.track_count, playlist?.size ?: 0, playlist?.size ?: 0)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        val songColumns = metroSongColumns(maxWidth)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = gutter + innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = gutter + innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                ),
            contentPadding = pagePadding(innerPadding, 0.dp),
        ) {
            item {
                MagazineMasthead(
                    title = playlist?.name ?: fallbackTitle,
                    subtitle = queueSubtitle,
                    onBack = { navController.popBackStack() },
                    onAction = { manageMode = !manageMode },
                    actionLabel = if (manageMode) {
                        stringResource(R.string.action_done)
                    } else {
                        stringResource(R.string.action_manage)
                    },
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Text(
                        text = stringResource(R.string.playlist_add_tracks),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clickable { showAdd = true },
                    )
                    Text(
                        text = stringResource(R.string.action_rename),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clickable {
                            renameText = playlist?.name.orEmpty()
                            showRename = true
                        },
                    )
                    Text(
                        text = stringResource(R.string.playlist_delete_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clickable { showDeleteConfirm = true },
                    )
                }
            }
            val tracks = playlist?.tracks.orEmpty()
            if (tracks.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.playlist_empty_hint),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            } else if (manageMode) {
                itemsIndexed(tracks, key = { index, track -> "$playlistId-$index-${track.id}" }) { index, track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = track.artist,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.action_move_up),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable {
                                    AppContainer.appScope.launch { repository.moveTrack(playlistId, index, (index - 1).coerceAtLeast(0)) }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.action_move_down),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable {
                                    AppContainer.appScope.launch {
                                        repository.moveTrack(playlistId, index, (index + 1).coerceAtMost(tracks.lastIndex))
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.action_remove),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable { AppContainer.appScope.launch { repository.removeTrack(playlistId, track.id) } }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))
                }
            } else {
                val chunks = tracks.chunked(songColumns)
                itemsIndexed(chunks, key = { index, _ -> index }) { _, chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        chunk.forEach { track ->
                            MetroSongTile(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val queue = playlist?.asQueue(queueSubtitle)
                                    val index = tracks.indexOfFirst { it.id == track.id }
                                    if (queue != null && index >= 0) {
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
                                onLongClick = {
                                    playlist?.asQueue(queueSubtitle)?.let { interaction.onLongClick(track, it) }
                                },
                                menuExpanded = interaction.pendingMenu?.first?.id == track.id,
                                onMenuDismiss = { interaction.onDismissMenu() },
                                menuItems = {
                                    TrackActionMenuItems(
                                        track = track,
                                        onFindSimilar = {
                                            navController.navigate(
                                                com.lollipop.auditory.router.AppRoute.similar(
                                                    com.lollipop.auditory.recommend.SimilaritySeedType.TRACK.routeValue,
                                                    track.id,
                                                )
                                            )
                                        },
                                    ) { action ->
                                        interaction.handleAction(action, controller)
                                    }
                                },
                            )
                        }
                        repeat(songColumns - chunk.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    if (showAdd) {
        val videoFallbackArtist = stringResource(R.string.section_videos)
        val candidates = when (addTab) {
            0 -> songs.map { it.asTrack() }
            else -> videos.map { it.asVideoTrack(videoFallbackArtist) }
        }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.playlist_add_tracks), color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(
                            text = stringResource(R.string.playlist_add_tracks_tab_songs, songs.size),
                            fontSize = 14.sp,
                            fontWeight = if (addTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clickable { addTab = 0 },
                        )
                        Text(
                            text = stringResource(R.string.playlist_add_tracks_tab_videos, videos.size),
                            fontSize = 14.sp,
                            fontWeight = if (addTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clickable { addTab = 1 },
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(candidates, key = { it.id }) { track ->
                            Text(
                                text = stringResource(R.string.track_name_and_artist, track.displayName, track.artist),
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        AppContainer.appScope.launch { repository.addTracks(playlistId, listOf(track)) }
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { DialogActionButton(stringResource(R.string.action_done)) { showAdd = false } },
        )
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(stringResource(R.string.playlist_rename_title), color = MaterialTheme.colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(stringResource(R.string.playlist_name_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                )
            },
            confirmButton = {
                DialogActionButton(stringResource(R.string.action_save)) {
                    val name = renameText.trim()
                    if (name.isNotEmpty()) {
                        AppContainer.appScope.launch { repository.rename(playlistId, name) }
                    }
                    showRename = false
                }
            },
            dismissButton = { DialogActionButton(stringResource(R.string.action_cancel)) { showRename = false } },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.playlist_delete_title), color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = stringResource(R.string.playlist_delete_message, playlist?.name.orEmpty()),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            confirmButton = {
                DialogActionButton(stringResource(R.string.action_delete)) {
                    showDeleteConfirm = false
                    AppContainer.appScope.launch {
                        repository.delete(playlistId)
                        navController.popBackStack()
                    }
                }
            },
            dismissButton = { DialogActionButton(stringResource(R.string.action_cancel)) { showDeleteConfirm = false } },
        )
    }
    interaction.Render()
}
