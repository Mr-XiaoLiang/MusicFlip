package com.lollipop.auditory.page.detail

import com.lollipop.auditory.player.state.currentTrackIdState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MagazineSectionTitle
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.rememberTrackInteractionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
private fun StatsTrackGrid(
    tracks: List<Track>,
    queue: PlayQueue,
    currentTrackId: String?,
    controller: PlayerController,
    badgeForTrack: @Composable (Track) -> String? = { null },
    onFindSimilar: ((Track) -> Unit)? = null,
) {
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val hasActiveQueue by remember(controller) {
        controller.state.map { it.queue.tracks.isNotEmpty() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val interaction = rememberTrackInteractionState()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = metroSongColumns(maxWidth)
        val chunks = tracks.chunked(columns)
        Column(modifier = Modifier.fillMaxWidth()) {
            chunks.forEach { chunk ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    chunk.forEach { track ->
                        MetroSongTile(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            badge = badgeForTrack(track),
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
                                TrackActionMenuItems(
                                    track = track,
                                    onFindSimilar = onFindSimilar?.let { callback -> { callback(track) } },
                                ) { action ->
                                    interaction.handleAction(action, controller)
                                }
                            },
                        )
                    }
                    repeat(columns - chunk.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        interaction.Render()
    }
}

@Composable
fun FavoritesDetail(innerPadding: PaddingValues, navController: NavController) {
    val favorites by AppContainer.get().favoriteRepository.observeAll()
        .collectAsStateWithLifecycle(emptyList())
    val controller = LocalPlayerController.current
    val currentTrackId by controller.currentTrackIdState()
    val title = stringResource(R.string.section_favorites)
    val tracks = favorites.map { it.track }
    val queue = PlayQueue("favorites/all", title, tracks = tracks)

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
                    title = title,
                    subtitle = pluralStringResource(R.plurals.track_count, tracks.size, tracks.size),
                    onBack = { navController.popBackStack() },
                )
                if (tracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.favorites_empty),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (tracks.isNotEmpty()) {
                item {
                    StatsTrackGrid(
                        tracks = tracks,
                        queue = queue,
                        currentTrackId = currentTrackId,
                        controller = controller,
                        onFindSimilar = { track ->
                            navController.navigate(
                                com.lollipop.auditory.router.AppRoute.similar(
                                    com.lollipop.auditory.recommend.SimilaritySeedType.TRACK.routeValue,
                                    track.id,
                                )
                            )
                        },
                    )
                }
            }
        }
    }
}

private enum class HistorySortMode { TIME, COUNT }

@Composable
fun HistoryDetail(innerPadding: PaddingValues, navController: NavController) {
    val recent by AppContainer.get().playHistoryRepository.observeRecent(200)
        .collectAsStateWithLifecycle(emptyList())
    val counts by AppContainer.get().playCounterRepository.observeTop(200)
        .collectAsStateWithLifecycle(emptyList())
    val countByTrack = remember(counts) { counts.associateBy({ it.track.id }, { it.playCount }) }
    val playedAtByTrack = remember(recent, counts) {
        buildMap {
            counts.forEach { put(it.track.id, it.lastPlayedAt) }
            recent.forEach { put(it.track.id, it.playedAt) }
        }
    }
    val allTracks = remember(recent, counts) {
        (recent.map { it.track } + counts.map { it.track }).distinctBy { it.id }
    }
    val controller = LocalPlayerController.current
    val currentTrackId by controller.currentTrackIdState()
    var showClearConfirm by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(HistorySortMode.TIME) }
    val title = stringResource(R.string.section_history)
    val displayTracks = remember(allTracks, sortMode, countByTrack, playedAtByTrack) {
        when (sortMode) {
            HistorySortMode.TIME -> allTracks.sortedByDescending { playedAtByTrack[it.id] ?: 0L }
            HistorySortMode.COUNT -> allTracks.sortedWith(
                compareByDescending<Track> { countByTrack[it.id] ?: 0 }
                    .thenByDescending { playedAtByTrack[it.id] ?: 0L }
            )
        }
    }
    val historyQueue = PlayQueue("history/list", title, tracks = displayTracks)
    val modeLabel = stringResource(
        if (sortMode == HistorySortMode.TIME) R.string.history_sort_time else R.string.history_sort_count
    )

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
                    title = title,
                    subtitle = pluralStringResource(R.plurals.track_count, displayTracks.size, displayTracks.size),
                    onBack = { navController.popBackStack() },
                    onAction = {
                        sortMode = if (sortMode == HistorySortMode.TIME) {
                            HistorySortMode.COUNT
                        } else {
                            HistorySortMode.TIME
                        }
                    },
                    actionLabel = modeLabel,
                    extraAction = if (displayTracks.isNotEmpty()) {
                        {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable { showClearConfirm = true }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = androidx.compose.ui.Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.action_clear),
                                    fontFamily = NotoVariableFontFamily,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
                if (displayTracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.history_empty),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (displayTracks.isNotEmpty()) {
                item {
                    StatsTrackGrid(
                        tracks = displayTracks,
                        queue = historyQueue,
                        currentTrackId = currentTrackId,
                        controller = controller,
                        onFindSimilar = { track ->
                            navController.navigate(
                                com.lollipop.auditory.router.AppRoute.similar(
                                    com.lollipop.auditory.recommend.SimilaritySeedType.TRACK.routeValue,
                                    track.id,
                                )
                            )
                        },
                        badgeForTrack = { track ->
                            countByTrack[track.id]?.let { count ->
                                pluralStringResource(R.plurals.play_count_badge, count, count)
                            }
                        },
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = {
                Text(stringResource(R.string.history_clear_dialog_title), color = MaterialTheme.colorScheme.onSurface)
            },
            text = {
                Text(stringResource(R.string.history_clear_dialog_message), color = MaterialTheme.colorScheme.onSurface)
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    AppContainer.appScope.launch {
                        val container = AppContainer.get()
                        container.playHistoryRepository.clear()
                    }
                }) {
                    Text(
                        stringResource(R.string.action_clear),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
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
