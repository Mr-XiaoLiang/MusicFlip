package com.lollipop.auditory.page

import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.library.asVideoTrack
import com.lollipop.auditory.state.VideoRepository
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerStateRepository
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.ui.MagazineCardItem
import com.lollipop.auditory.ui.MagazineCardRail
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MagazineSectionTitle
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineColumns
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.rememberTrackInteractionState
import kotlinx.coroutines.launch

@Composable
fun HomePage(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val videos by VideoRepository.videos.collectAsStateWithLifecycle()
    val playlists by AppContainer.get().playlistRepository.observeAll().collectAsStateWithLifecycle(emptyList())
    val playlistRepository = AppContainer.get().playlistRepository
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val interaction = rememberTrackInteractionState()
    val localQueueTitle = stringResource(R.string.queue_local_title)
    val videoSectionTitle = stringResource(R.string.section_videos)
    val localQueue = remember(songs, localQueueTitle) {
        PlayQueue("local/all", localQueueTitle, tracks = songs.map { it.asTrack() })
    }
    val videoQueue = remember(videos, videoSectionTitle) {
        PlayQueue(
            "video/all",
            videoSectionTitle,
            tracks = videos.map { it.asVideoTrack(videoSectionTitle) },
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        val songColumns = metroSongColumns(maxWidth)
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = gutter + innerPadding.calculateStartPadding(layoutDirection),
                    end = gutter + innerPadding.calculateEndPadding(layoutDirection),
                ),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 24.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
        ) {
            item {
                MagazineMasthead(
                    title = stringResource(R.string.home_title),
                    subtitle = pluralStringResource(R.plurals.home_subtitle, songs.size, songs.size),
                    onAction = { navController.navigate(AppRoute.SETTINGS) },
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                MagazineSectionTitle(title = stringResource(R.string.section_albums))
            }
            item {
                val albums = songs.groupBy { it.albumId }
                    .map { (id, list) ->
                        AlbumEntry(id, list.firstOrNull()?.album.orEmpty(), list.firstOrNull()?.artist.orEmpty())
                    }
                    .filter { it.title.isNotBlank() }
                MagazineCardRail(
                    items = albums.map { album ->
                        MagazineCardItem(
                            key = "album-${album.id}",
                            title = album.title,
                            subtitle = album.artist,
                            seed = album.id.hashCode(),
                            track = localQueue.tracks.firstOrNull { it.artworkKey == "local://album/${album.id}" },
                        )
                    },
                    onClick = { card ->
                        val albumId = card.key.removePrefix("album-").toLongOrNull()
                        if (albumId != null) {
                            navController.navigate(AppRoute.album(albumId))
                        }
                    },
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                MagazineSectionTitle(title = stringResource(R.string.section_artists))
            }
            item {
                val artists = songs.groupBy { it.artistId }
                    .map { (id, list) -> ArtistEntry(id, list.firstOrNull()?.artist.orEmpty()) }
                    .filter { it.name.isNotBlank() }
                MagazineCardRail(
                    items = artists.map { artist ->
                        MagazineCardItem(
                            key = "artist-${artist.id}",
                            title = artist.name,
                            seed = artist.id.hashCode(),
                            track = localQueue.tracks.firstOrNull { it.artist == artist.name },
                        )
                    },
                    onClick = { card ->
                        val artistId = card.key.removePrefix("artist-").toLongOrNull()
                        if (artistId != null) {
                            navController.navigate(AppRoute.artist(artistId))
                        }
                    },
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                MagazineSectionTitle(
                    title = stringResource(R.string.section_playlists),
                    actionLabel = stringResource(R.string.action_all),
                    onAction = { navController.navigate(AppRoute.PLAYLISTS) },
                )
            }
            item {
                val addKey = "__add_playlist__"
                MagazineCardRail(
                    items = playlists.map { playlist ->
                        val countText = pluralStringResource(R.plurals.track_count, playlist.size, playlist.size)
                        MagazineCardItem(
                            key = playlist.id,
                            title = playlist.name,
                            subtitle = countText,
                            seed = playlist.id.hashCode(),
                            track = playlist.tracks.firstOrNull { it.artworkKey != null },
                        )
                    } + MagazineCardItem(
                        key = addKey,
                        title = "",
                        subtitle = stringResource(R.string.playlist_create),
                        seed = addKey.hashCode(),
                        isAddAction = true,
                    ),
                    onClick = { card ->
                        if (card.key == "__add_playlist__") {
                            newPlaylistName = ""
                            showCreatePlaylist = true
                        } else {
                            navController.navigate(AppRoute.playlist(card.key))
                        }
                    },
                )
            }

            if (videoQueue.tracks.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    MagazineSectionTitle(title = videoSectionTitle)
                }
                item {
                    MagazineCardRail(
                        items = videoQueue.tracks.map { track ->
                            MagazineCardItem(
                                key = "video-${track.id}",
                                title = track.displayName,
                                subtitle = track.artist,
                                seed = track.colorHash,
                                track = track,
                            )
                        },
                        onClick = { card ->
                            val index = videoQueue.tracks.indexOfFirst { it.id == card.track?.id }
                            if (index >= 0) {
                                controller.send(PlayerCommand.Play(videoQueue, index))
                            }
                        },
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                MagazineSectionTitle(
                    title = stringResource(R.string.section_songs),
                    actionLabel = stringResource(R.string.action_all),
                    onAction = { navController.navigate(AppRoute.SONGS) },
                )
            }

            val chunked = localQueue.tracks.chunked(songColumns)
            items(chunked, key = { chunk -> chunk.first().id }) { chunk ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                ) {
                    chunk.forEach { track ->
                        MetroSongTile(
                            track = track,
                            isCurrent = track.id == playerState.currentTrack?.id,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val index = localQueue.tracks.indexOfFirst { it.id == track.id }
                                if (index >= 0) {
                                    interaction.onClick(
                                        queue = localQueue,
                                        index = index,
                                        controller = controller,
                                        policy = policy,
                                        currentTrackId = playerState.currentTrack?.id,
                                        hasActiveQueue = playerState.queue.tracks.isNotEmpty(),
                                    )
                                }
                            },
                            onLongClick = { interaction.onLongClick(track, localQueue) },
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

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text(stringResource(R.string.playlist_create), color = MaterialTheme.colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text(stringResource(R.string.playlist_name_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newPlaylistName.trim()
                    if (name.isNotEmpty()) {
                        AppContainer.appScope.launch {
                            val created = playlistRepository.create(name)
                            showCreatePlaylist = false
                            newPlaylistName = ""
                            navController.navigate(AppRoute.playlist(created.id))
                        }
                    }
                }) {
                    Text(
                        stringResource(R.string.action_create),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) {
                    Text(
                        stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
        )
    }
}

private data class AlbumEntry(val id: Long, val title: String, val artist: String)
private data class ArtistEntry(val id: Long, val name: String)
