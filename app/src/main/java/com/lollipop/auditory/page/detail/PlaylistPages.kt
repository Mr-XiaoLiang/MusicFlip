package com.lollipop.auditory.page.detail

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
private fun pagePadding(innerPadding: PaddingValues, gutter: androidx.compose.ui.unit.Dp): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = gutter + innerPadding.calculateStartPadding(layoutDirection),
        end = gutter + innerPadding.calculateEndPadding(layoutDirection),
        top = innerPadding.calculateTopPadding() + 24.dp,
        bottom = innerPadding.calculateBottomPadding() + 32.dp,
    )
}

@Composable
private fun DialogActionButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun PlaylistCollectionCard(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val coverTrack = remember(playlist.tracks) {
        playlist.tracks.firstOrNull { it.artworkKey != null }
    }
    val cover by if (coverTrack != null) {
        CoverRepository.cover(context, coverTrack).collectAsStateWithLifecycle(initialValue = null)
    } else {
        remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    }
    var menuExpanded by remember { mutableStateOf(false) }
    val controller = LocalPlayerController.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = MonetColor.generateMonetColors(null, playlist.id.hashCode(), isDark)
    val bgColor = colors.primaryColor
    val contentColor = if (cover != null) {
        if (isDark) Color(0xFFD2CEC6) else Color(0xFFF6F3EC)
    } else {
        bgColor.getOnColor()
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuExpanded = true },
            ),
    ) {
        cover?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.16f else 0.12f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.52f),
                            0.46f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.58f),
                        ),
                    ),
            )
        }
        Text(
            text = playlist.name,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 23.sp,
            letterSpacing = (-0.03).sp,
            color = contentColor,
            textAlign = TextAlign.End,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = pluralStringResource(R.plurals.track_count, playlist.size, playlist.size),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
            fontSize = 12.sp,
            color = contentColor,
        )
        androidx.compose.material3.DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            CollectionActionMenuItems(
                tracks = playlist.tracks,
                controller = controller,
                onDismiss = { menuExpanded = false },
            )
        }
    }
}

@Composable
private fun AddPlaylistCollectionCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = MonetColor.generateMonetColors(null, "__add_playlist__".hashCode(), isDark)
    val bgColor = colors.primaryColor
    val contentColor = bgColor.getOnColor()
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(bgColor)
            .combinedClickable(onClick = onClick),
    ) {
        AddPlusIcon(
            color = contentColor,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
            iconSize = 30.dp,
        )
        Text(
            text = stringResource(R.string.playlist_create),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
            fontSize = 12.sp,
            color = contentColor,
        )
    }
}

@Composable
fun PlaylistsDetail(innerPadding: PaddingValues, navController: NavController) {
    val repository = AppContainer.get().playlistRepository
    val playlists by repository.observeAll().collectAsStateWithLifecycle(emptyList())
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = magazineGutter(maxWidth) + innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = magazineGutter(maxWidth) + innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                ),
            contentPadding = pagePadding(innerPadding, 0.dp),
        ) {
            item {
                MagazineMasthead(
                    title = stringResource(R.string.playlists_title),
                    subtitle = pluralStringResource(R.plurals.playlist_count, playlists.size, playlists.size),
                    onBack = { navController.popBackStack() },
                    onAction = { showCreate = true },
                    actionLabel = stringResource(R.string.action_new),
                )
            }
            if (playlists.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.playlists_empty),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            val columns = metroSongColumns(maxWidth)
            val cards: List<Playlist?> = playlists + listOf(null)
            val rows = cards.chunked(columns)
            items(rows, key = { row -> row.first()?.id ?: "__add_playlist__" }) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { playlist ->
                        if (playlist != null) {
                            PlaylistCollectionCard(
                                playlist = playlist,
                                modifier = Modifier.weight(1f),
                                onClick = { navController.navigate(AppRoute.playlist(playlist.id)) },
                            )
                        } else {
                            AddPlaylistCollectionCard(
                                modifier = Modifier.weight(1f),
                                onClick = { showCreate = true },
                            )
                        }
                    }
                    repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(stringResource(R.string.playlist_create), color = MaterialTheme.colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.playlist_name_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                )
            },
            confirmButton = {
                DialogActionButton(stringResource(R.string.action_create)) {
                    val name = newName.trim()
                    if (name.isNotEmpty()) {
                        AppContainer.appScope.launch {
                            val created = repository.create(name)
                            showCreate = false
                            newName = ""
                            navController.navigate(AppRoute.playlist(created.id))
                        }
                    }
                }
            },
            dismissButton = { DialogActionButton(stringResource(R.string.action_cancel)) { showCreate = false } },
        )
    }
}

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
    val playerState by controller.state.collectAsStateWithLifecycle()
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
                                isCurrent = track.id == playerState.currentTrack?.id,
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
                                            currentTrackId = playerState.currentTrack?.id,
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
                                    TrackActionMenuItems(track = track) { action ->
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
