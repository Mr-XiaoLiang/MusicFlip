package com.lollipop.auditory.page.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.data.SearchMatcher
import com.lollipop.auditory.data.SortOrder
import com.lollipop.auditory.data.SortOrderResolver
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Playlist
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.library.asVideoTrack
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.state.VideoRepository
import com.lollipop.auditory.ui.CollectionActionMenuItems
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MagazineSectionTitle
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.rememberTrackInteractionState

@Composable
fun SearchDetail(innerPadding: PaddingValues, navController: NavController) {
    val controller = LocalPlayerController.current
    val currentTrackId by remember(controller) {
        controller.state.map { it.currentTrack?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = controller.state.value.currentTrack?.id)
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val songSortOrder by AppContainer.get().settings.songSortOrder
        .collectAsStateWithLifecycle(SortOrder.Songs.BY_TITLE_ASC)
    val rawSongs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val videos by VideoRepository.videos.collectAsStateWithLifecycle()
    val playlists by AppContainer.get().playlistRepository.observeAll()
        .collectAsStateWithLifecycle(emptyList())
    var query by remember { mutableStateOf("") }
    val interaction = rememberTrackInteractionState()

    val songsTitle = stringResource(R.string.detail_songs_title)
    val videosTitle = stringResource(R.string.section_videos)
    val songs = remember(rawSongs, songSortOrder) { SortOrderResolver.sortSongs(rawSongs, songSortOrder) }
    val songQueue = remember(songs, songsTitle) {
        PlayQueue("local/all", songsTitle, tracks = songs.map { it.asTrack() })
    }
    val videoQueue = remember(videos, videosTitle) {
        PlayQueue("video/all", videosTitle, tracks = videos.map { it.asVideoTrack(videosTitle) })
    }
    val songResults = remember(songQueue.tracks, query) { SearchMatcher.filterTracks(songQueue.tracks, query) }
    val videoResults = remember(videoQueue.tracks, query) { SearchMatcher.filterTracks(videoQueue.tracks, query) }
    val playlistResults = remember(playlists, query) { SearchMatcher.filterPlaylists(playlists, query) }
    val hasResults = songResults.isNotEmpty() || videoResults.isNotEmpty() || playlistResults.isNotEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        val songColumns = metroSongColumns(maxWidth)
        val songChunks = remember(songResults, songColumns) { songResults.chunked(songColumns) }
        val videoChunks = remember(videoResults, songColumns) { videoResults.chunked(songColumns) }
        val layoutDirection = LocalLayoutDirection.current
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
                    title = stringResource(R.string.search_title),
                    onBack = { navController.popBackStack() },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_placeholder), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (query.isBlank()) {
                    Text(
                        text = stringResource(R.string.search_hint),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else if (!hasResults) {
                    Text(
                        text = stringResource(R.string.search_empty),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (songResults.isNotEmpty()) {
                item {
                    MagazineSectionTitle(
                        title = stringResource(R.string.section_songs),
                        actionLabel = stringResource(R.string.action_all),
                        onAction = { navController.navigate(AppRoute.SONGS) },
                    )
                }
                items(songChunks, key = { chunk -> "search-song-${chunk.first().id}" }) { chunk ->
                    SearchTrackRow(
                        tracks = chunk,
                        columns = songColumns,
                        queue = songQueue,
                        currentTrackId = currentTrackId,
                        controller = controller,
                        policy = policy,
                        interaction = interaction,
                        onFindSimilar = { track ->
                            navController.navigate(
                                AppRoute.similar(com.lollipop.auditory.recommend.SimilaritySeedType.TRACK.routeValue, track.id)
                            )
                        },
                    )
                }
            }

            if (videoResults.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    MagazineSectionTitle(title = stringResource(R.string.section_videos))
                }
                items(videoChunks, key = { chunk -> "search-video-${chunk.first().id}" }) { chunk ->
                    SearchTrackRow(
                        tracks = chunk,
                        columns = songColumns,
                        queue = videoQueue,
                        currentTrackId = currentTrackId,
                        controller = controller,
                        policy = policy,
                        interaction = interaction,
                        onFindSimilar = { track ->
                            navController.navigate(
                                AppRoute.similar(com.lollipop.auditory.recommend.SimilaritySeedType.TRACK.routeValue, track.id)
                            )
                        },
                    )
                }
            }

            if (playlistResults.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    MagazineSectionTitle(
                        title = stringResource(R.string.section_playlists),
                        actionLabel = stringResource(R.string.action_all),
                        onAction = { navController.navigate(AppRoute.PLAYLISTS) },
                    )
                }
                items(playlistResults, key = { "search-playlist-${it.id}" }) { playlist ->
                    SearchPlaylistRow(playlist = playlist, controller = controller, navController = navController)
                }
            }
        }
        interaction.Render()
    }
}

@Composable
private fun SearchTrackRow(
    tracks: List<Track>,
    columns: Int,
    queue: PlayQueue,
    currentTrackId: String?,
    controller: com.lollipop.auditory.player.state.PlayerController,
    policy: TrackClickPolicy,
    interaction: com.lollipop.auditory.ui.TrackInteractionState,
    onFindSimilar: (Track) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tracks.forEach { track ->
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
                            hasActiveQueue = controller.state.value.queue.tracks.isNotEmpty(),
                        )
                    }
                },
                onLongClick = { interaction.onLongClick(track, queue) },
                menuExpanded = interaction.pendingMenu?.first?.id == track.id,
                onMenuDismiss = { interaction.onDismissMenu() },
                menuItems = {
                    TrackActionMenuItems(
                        track = track,
                        onFindSimilar = { onFindSimilar(track) },
                    ) { action ->
                        interaction.handleAction(action, controller)
                    }
                },
            )
        }
        repeat((columns - tracks.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SearchPlaylistRow(
    playlist: Playlist,
    controller: com.lollipop.auditory.player.state.PlayerController,
    navController: NavController,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { navController.navigate(AppRoute.playlist(playlist.id)) },
                    onLongClick = { menuExpanded = true },
                )
                .padding(vertical = 12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = pluralStringResource(R.plurals.track_count, playlist.size, playlist.size),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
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
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
    }
}
