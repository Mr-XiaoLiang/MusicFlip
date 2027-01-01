package com.lollipop.auditory.page.detail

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.home.HomeSectionErrorRow
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.currentTrackIdState
import com.lollipop.auditory.player.state.hasActiveQueueState
import com.lollipop.auditory.recommend.SimilarContent
import com.lollipop.auditory.recommend.SimilarPageState
import com.lollipop.auditory.recommend.SimilarityReason
import com.lollipop.auditory.recommend.SimilarityRepository
import com.lollipop.auditory.recommend.SimilaritySeedType
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.rememberTrackInteractionState

@Composable
fun SimilarDetail(
    innerPadding: PaddingValues,
    navController: NavController,
    seedTypeRaw: String,
    seedId: String,
) {
    val seedType = SimilaritySeedType.fromRouteValue(seedTypeRaw)
    val controller = LocalPlayerController.current
    val currentTrackId by controller.currentTrackIdState()
    val hasActiveQueue by controller.hasActiveQueueState()
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val interaction = rememberTrackInteractionState()
    var reloadKey by remember { mutableIntStateOf(0) }
    val stateFlow = remember(seedType, seedId, reloadKey) {
        seedType?.let { SimilarityRepository.state(it, seedId) }
    }
    val state: SimilarPageState = if (stateFlow != null) {
        val collected by stateFlow.collectAsStateWithLifecycle(initialValue = SimilarPageState.Loading)
        collected
    } else {
        SimilarPageState.InvalidSeed(SimilaritySeedType.TRACK)
    }

    val similarTitle = stringResource(R.string.similar_title)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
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
                    title = similarTitle,
                    subtitle = similarSubtitle(state),
                    onBack = { navController.popBackStack() },
                )
            }
            when (val current = state) {
                SimilarPageState.Loading -> {
                    item {
                        Text(
                            text = stringResource(R.string.similar_loading),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                is SimilarPageState.InvalidSeed -> {
                    item {
                        Text(
                            text = stringResource(R.string.similar_invalid_seed),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                SimilarPageState.Empty -> {
                    item {
                        Text(
                            text = stringResource(R.string.similar_empty),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                is SimilarPageState.Error -> {
                    item {
                        HomeSectionErrorRow(onRetry = { reloadKey++ })
                    }
                }
                is SimilarPageState.Content -> {
                    when (val content = current.content) {
                        is SimilarContent.Tracks -> {
                            item {
                                SectionTextTitle(stringResource(R.string.similar_section_tracks))
                            }
                            val queue = PlayQueue(
                                id = "similar/track/$seedId",
                                title = similarTitle,
                                tracks = content.items.map { it.song.asTrack() },
                            )
                            itemsIndexed(
                                items = content.items,
                                key = { index, item -> "similar-track-$index-${item.song.id}" },
                            ) { index, item ->
                                val track = item.song.asTrack()
                                SimilarTrackRow(
                                    track = track,
                                    reason = stringResource(similarReasonRes(item.reason)),
                                    queue = queue,
                                    index = index,
                                    currentTrackId = currentTrackId,
                                    controller = controller,
                                    policy = policy,
                                    hasActiveQueue = hasActiveQueue,
                                    interaction = interaction,
                                    navController = navController,
                                )
                            }
                        }
                        is SimilarContent.Artists -> {
                            item {
                                SectionTextTitle(stringResource(R.string.similar_section_artists))
                            }
                            itemsIndexed(
                                items = content.items,
                                key = { index, item -> "similar-artist-$index-${item.artistId}" },
                            ) { _, item ->
                                SimilarCollectionRow(
                                    title = item.name.ifBlank { stringResource(R.string.unknown_artist) },
                                    subtitle = pluralStringResource(
                                        R.plurals.track_count,
                                        item.songs.size,
                                        item.songs.size,
                                    ),
                                    reason = stringResource(similarReasonRes(item.reason)),
                                    onClick = { navController.navigate(AppRoute.artist(item.artistId)) },
                                )
                            }
                        }
                        is SimilarContent.Albums -> {
                            item {
                                SectionTextTitle(stringResource(R.string.similar_section_albums))
                            }
                            itemsIndexed(
                                items = content.items,
                                key = { index, item -> "similar-album-$index-${item.albumId}" },
                            ) { _, item ->
                                SimilarCollectionRow(
                                    title = item.title.ifBlank { stringResource(R.string.unknown_album) },
                                    subtitle = item.artist.ifBlank { stringResource(R.string.unknown_artist) },
                                    reason = stringResource(similarReasonRes(item.reason)),
                                    onClick = { navController.navigate(AppRoute.album(item.albumId)) },
                                )
                            }
                        }
                    }
                }
            }
        }
        interaction.Render()
    }
}

@Composable
private fun similarSubtitle(state: SimilarPageState): String? {
    val content = (state as? SimilarPageState.Content)?.content ?: return null
    return when (content) {
        is SimilarContent.Tracks -> stringResource(
            R.string.similar_subtitle_track,
            content.seedTitle.ifBlank { stringResource(R.string.placeholder_untitled) },
        )
        is SimilarContent.Artists -> stringResource(
            R.string.similar_subtitle_artist,
            content.seedTitle.ifBlank { stringResource(R.string.unknown_artist) },
        )
        is SimilarContent.Albums -> stringResource(
            R.string.similar_subtitle_album,
            content.seedTitle.ifBlank { stringResource(R.string.unknown_album) },
        )
    }
}

@Composable
private fun SectionTextTitle(title: String) {
    Text(
        text = title,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SimilarTrackRow(
    track: Track,
    reason: String,
    queue: PlayQueue,
    index: Int,
    currentTrackId: String?,
    controller: com.lollipop.auditory.player.state.PlayerController,
    policy: TrackClickPolicy,
    hasActiveQueue: Boolean,
    interaction: com.lollipop.auditory.ui.TrackInteractionState,
    navController: NavController,
) {
    val menuExpanded = interaction.pendingMenu?.first?.id == track.id
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {
                        interaction.onClick(
                            queue = queue,
                            index = index,
                            controller = controller,
                            policy = policy,
                            currentTrackId = currentTrackId,
                            hasActiveQueue = hasActiveQueue,
                        )
                    },
                    onLongClick = { interaction.onLongClick(track, queue) },
                )
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.displayName,
                    fontSize = 15.sp,
                    fontWeight = if (track.id == currentTrackId) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = reason,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { interaction.onDismissMenu() },
            ) {
                TrackActionMenuItems(
                    track = track,
                    onDismiss = { interaction.onDismissMenu() },
                    onFindSimilar = {
                        navController.navigate(AppRoute.similar(SimilaritySeedType.TRACK.routeValue, track.id))
                    },
                ) { action ->
                    interaction.handleAction(action, controller)
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
        )
    }
}

@Composable
private fun SimilarCollectionRow(
    title: String,
    subtitle: String,
    reason: String,
    onClick: () -> Unit,
) {
    Column {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick)
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = reason,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
        )
    }
}

private fun similarReasonRes(reason: SimilarityReason): Int = when (reason) {
    SimilarityReason.SAME_ARTIST -> R.string.similar_reason_same_artist
    SimilarityReason.SAME_ALBUM -> R.string.similar_reason_same_album
    SimilarityReason.SAME_GENRE -> R.string.similar_reason_same_genre
    SimilarityReason.CO_OCCURRENCE -> R.string.similar_reason_cooccurrence
    SimilarityReason.SIMILAR_YEAR -> R.string.similar_reason_similar_year
    SimilarityReason.SIMILAR_FORMAT -> R.string.similar_reason_similar_format
    SimilarityReason.SAME_ARTIST_OTHER_ALBUM -> R.string.similar_reason_same_artist_album
}
