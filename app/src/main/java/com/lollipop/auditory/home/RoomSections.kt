package com.lollipop.auditory.home

import com.lollipop.auditory.recommend.SimilaritySeedType
import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lollipop.auditory.R
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.data.VideoInfo
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.FavoriteRecord
import com.lollipop.auditory.library.LibraryGroup
import com.lollipop.auditory.library.LocalLibraryKernel
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.library.PlayHistoryRecord
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Playlist
import com.lollipop.auditory.library.QueueRequest
import com.lollipop.auditory.library.SmartPlaylists
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.library.asVideoTrack
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.LibraryLoadState
import com.lollipop.auditory.state.VideoRepository
import com.lollipop.auditory.ui.CollectionActionMenuItems
import com.lollipop.auditory.ui.LibraryGroupActionMenuItems
import com.lollipop.auditory.ui.MagazineCardItem
import com.lollipop.auditory.ui.MagazineCardRail
import com.lollipop.auditory.ui.TrackActionMenuItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class FavoritesHomeComponent(appContext: Context) :
    BaseHomeSectionComponent<List<FavoriteRecord>>(HomeSectionId.FAVORITES, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<FavoriteRecord>>> {
        return AppContainer.get().favoriteRepository.observeAll()
            .map<List<FavoriteRecord>, HomeSectionState<List<FavoriteRecord>>> { records ->
                // 空收藏保留提示卡片以提供入口，因此以内容态携带空列表而非折叠为空态
                HomeSectionState.Content(records)
            }
            .catch { error ->
                emit(
                    HomeSectionState.Error(
                        kind = classifySectionError(error.message),
                        message = error.message,
                    )
                )
            }
            .flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            HomeSectionShell(
                title = stringResource(R.string.section_favorites),
                state = state,
                headerAction = { host.navController.navigate(AppRoute.FAVORITES) },
                onRetry = { retry() },
            ) { content ->
                val favorites = (content.data as? List<*>)
                    ?.filterIsInstance<FavoriteRecord>()
                    .orEmpty()
                val favoriteTitle = stringResource(R.string.section_favorites)
                val favoriteQueue = PlayQueue(
                    "favorites/all",
                    favoriteTitle,
                    tracks = favorites.map { it.track },
                )
                val favoriteCards = if (favorites.isEmpty()) {
                    listOf(
                        MagazineCardItem(
                            key = "__favorites__",
                            title = favoriteTitle,
                            subtitle = pluralStringResource(R.plurals.track_count, 0, 0),
                            seed = favoriteTitle.hashCode(),
                        ),
                    )
                } else {
                    favorites.take(12).map { favorite ->
                        MagazineCardItem(
                            key = "favorite-${favorite.track.id}",
                            title = favorite.track.displayName,
                            subtitle = favorite.track.artist,
                            seed = favorite.track.colorHash,
                            track = favorite.track,
                            menuItems = { dismiss ->
                                TrackActionMenuItems(
                                    track = favorite.track,
                                    onDismiss = dismiss,
                                    onFindSimilar = {
                                        host.navController.navigate(
                                            AppRoute.similar(SimilaritySeedType.TRACK.routeValue, favorite.track.id)
                                        )
                                    },
                                ) { action ->
                                    host.interaction.handleAction(action, favorite.track, favoriteQueue, host.controller)
                                }
                            },
                        )
                    }
                }
                MagazineCardRail(
                    items = favoriteCards,
                    onClick = { card ->
                        if (card.key == "__favorites__") {
                            host.navController.navigate(AppRoute.FAVORITES)
                        } else {
                            val index = favoriteQueue.tracks.indexOfFirst { it.id == card.track?.id }
                            if (index >= 0) {
                                host.interaction.onClick(
                                    queue = favoriteQueue,
                                    index = index,
                                    controller = host.controller,
                                    policy = host.policy,
                                    currentTrackId = host.currentTrackId,
                                    hasActiveQueue = host.hasActiveQueue,
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

class RecentHomeComponent(appContext: Context) :
    BaseHomeSectionComponent<List<PlayHistoryRecord>>(HomeSectionId.RECENT, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<PlayHistoryRecord>>> {
        return AppContainer.get().playHistoryRepository.observeRecent(12)
            .map<List<PlayHistoryRecord>, HomeSectionState<List<PlayHistoryRecord>>> { records ->
                if (records.isEmpty()) HomeSectionState.Empty else HomeSectionState.Content(records)
            }
            .catch { error ->
                emit(
                    HomeSectionState.Error(
                        kind = classifySectionError(error.message),
                        message = error.message,
                    )
                )
            }
            .flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            HomeSectionShell(
                title = stringResource(R.string.section_recent),
                state = state,
                headerAction = { host.navController.navigate(AppRoute.HISTORY) },
                onRetry = { retry() },
            ) { content ->
                val recent = (content.data as? List<*>)
                    ?.filterIsInstance<PlayHistoryRecord>()
                    .orEmpty()
                val recentTitle = stringResource(R.string.section_recent)
                val recentQueue = PlayQueue(
                    "history/recent",
                    recentTitle,
                    tracks = recent.map { it.track },
                )
                MagazineCardRail(
                    items = recent.map { entry ->
                        MagazineCardItem(
                            key = "recent-${entry.track.id}",
                            title = entry.track.displayName,
                            subtitle = entry.track.artist,
                            seed = entry.track.colorHash,
                            track = entry.track,
                            menuItems = { dismiss ->
                                TrackActionMenuItems(
                                    track = entry.track,
                                    onDismiss = dismiss,
                                    onFindSimilar = {
                                        host.navController.navigate(
                                            AppRoute.similar(SimilaritySeedType.TRACK.routeValue, entry.track.id)
                                        )
                                    },
                                ) { action ->
                                    host.interaction.handleAction(action, entry.track, recentQueue, host.controller)
                                }
                            },
                        )
                    },
                    onClick = { card ->
                        val index = recentQueue.tracks.indexOfFirst { it.id == card.track?.id }
                        if (index >= 0) {
                            host.interaction.onClick(
                                queue = recentQueue,
                                index = index,
                                controller = host.controller,
                                policy = host.policy,
                                currentTrackId = host.currentTrackId,
                                hasActiveQueue = host.hasActiveQueue,
                            )
                        }
                    },
                )
            }
        }
    }
}

class PlaylistsHomeComponent(appContext: Context) :
    BaseHomeSectionComponent<List<Playlist>>(HomeSectionId.PLAYLISTS, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<Playlist>>> {
        return AppContainer.get().playlistRepository.observeAll()
            .map<List<Playlist>, HomeSectionState<List<Playlist>>> { playlists ->
                HomeSectionState.Content(playlists)
            }
            .catch { error ->
                emit(
                    HomeSectionState.Error(
                        kind = classifySectionError(error.message),
                        message = error.message,
                    )
                )
            }
            .flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            var showCreate by remember { mutableStateOf(false) }
            var newPlaylistName by remember { mutableStateOf("") }
            HomeSectionShell(
                title = stringResource(R.string.section_playlists),
                state = state,
                headerAction = { host.navController.navigate(AppRoute.PLAYLISTS) },
                onRetry = { retry() },
            ) { content ->
                val playlists = (content.data as? List<*>)
                    ?.filterIsInstance<Playlist>()
                    .orEmpty()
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
                            menuItems = { dismiss ->
                                CollectionActionMenuItems(
                                    tracks = playlist.tracks,
                                    controller = host.controller,
                                    onDismiss = dismiss,
                                )
                            },
                        )
                    } + MagazineCardItem(
                        key = addKey,
                        title = "",
                        subtitle = stringResource(R.string.playlist_create),
                        seed = addKey.hashCode(),
                        isAddAction = true,
                    ),
                    onClick = { card ->
                        if (card.key == addKey) {
                            newPlaylistName = ""
                            showCreate = true
                        } else {
                            host.navController.navigate(AppRoute.playlist(card.key))
                        }
                    },
                )
            }
            if (showCreate) {
                AlertDialog(
                    onDismissRequest = { showCreate = false },
                    title = {
                        Text(
                            stringResource(R.string.playlist_create),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    text = {
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            label = {
                                Text(
                                    stringResource(R.string.playlist_name_label),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            singleLine = true,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val name = newPlaylistName.trim()
                            if (name.isNotEmpty()) {
                                AppContainer.appScope.launch {
                                    val created = AppContainer.get().playlistRepository.create(name)
                                    showCreate = false
                                    newPlaylistName = ""
                                    host.navController.navigate(AppRoute.playlist(created.id))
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
                        TextButton(onClick = { showCreate = false }) {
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
    }
}

class SmartHomeComponent(appContext: Context) :
    BaseHomeSectionComponent<List<SmartHomeComponent.SmartGroup>>(HomeSectionId.SMART, appContext) {

    data class SmartGroup(
        val id: String,
        val titleRes: Int,
        val tracks: List<Track>,
    )

    private data class GroupSpec(
        val id: String,
        val titleRes: Int,
        val flow: Flow<List<AudioInfo>>,
    )

    override fun retryInternal() {
        LocalLibraryKernel.retry(appContext)
        restartCollection()
    }

    override fun buildFlow(): Flow<HomeSectionState<List<SmartGroup>>> = channelFlow {
        val groups = linkedMapOf<String, SmartGroup>()
        val groupLock = Any()
        val kernel = LocalLibraryKernel
        val container = AppContainer.get()
        val historyFlow = container.playHistoryRepository.observeRecent(200)
        val countersFlow = container.playCounterRepository.observeTop(100)
        val favoritesFlow = container.favoriteRepository.observeAll()
        val specs = listOf(
            GroupSpec(
                id = SmartPlaylists.RECENTLY_ADDED,
                titleRes = R.string.smart_recently_added,
                flow = kernel.snapshot.map { snapshot -> SmartPlaylists.recentlyAdded(snapshot.songs) },
            ),
            GroupSpec(
                id = SmartPlaylists.MOST_PLAYED,
                titleRes = R.string.smart_most_played,
                flow = combine(kernel.snapshot, countersFlow) { snapshot, counters ->
                    SmartPlaylists.mostPlayed(snapshot.songs, counters)
                },
            ),
            GroupSpec(
                id = SmartPlaylists.FORGOTTEN,
                titleRes = R.string.smart_forgotten,
                flow = combine(kernel.snapshot, historyFlow) { snapshot, history ->
                    SmartPlaylists.forgotten(snapshot.songs, history, System.currentTimeMillis())
                },
            ),
            GroupSpec(
                id = SmartPlaylists.FAVORITES,
                titleRes = R.string.section_favorites,
                flow = combine(kernel.snapshot, favoritesFlow) { snapshot, favorites ->
                    favorites.mapNotNull { localSong(snapshot.songs, it.track.id) }
                },
            ),
            GroupSpec(
                id = SmartPlaylists.RECENT_PLAYED,
                titleRes = R.string.section_recent,
                flow = combine(kernel.snapshot, historyFlow) { snapshot, history ->
                    history.mapNotNull { localSong(snapshot.songs, it.track.id) }
                },
            ),
        )
        fun publish() {
            val snapshot = synchronized(groupLock) {
                SMART_ORDER.mapNotNull { id -> groups[id] }
            }
            trySend(smartState(snapshot))
        }
        trySend(HomeSectionState.Loading)
        specs.forEach { spec ->
            launch {
                spec.flow.catch {
                    synchronized(groupLock) { groups.remove(spec.id) }
                    publish()
                }.collect { songs ->
                    synchronized(groupLock) {
                        if (songs.isEmpty()) {
                            groups.remove(spec.id)
                        } else {
                            groups[spec.id] = SmartGroup(spec.id, spec.titleRes, songs.map { it.asTrack() })
                        }
                    }
                    publish()
                }
            }
        }
        launch {
            kernel.state.collect { publish() }
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    private fun smartState(groups: List<SmartGroup>): HomeSectionState<List<SmartGroup>> {
        if (groups.isNotEmpty()) return HomeSectionState.Content(groups)
        return when (val loadState = LocalLibraryKernel.state.value) {
            is LibraryLoadState.Failed -> HomeSectionState.Error(
                kind = classifySectionError(loadState.message),
                message = loadState.message,
            )
            LibraryLoadState.Loading, LibraryLoadState.Idle -> HomeSectionState.Loading
            LibraryLoadState.Ready -> HomeSectionState.Empty
        }
    }

    private fun localSong(songs: List<AudioInfo>, trackId: String): AudioInfo? {
        val id = trackId.removePrefix("local://").toLongOrNull() ?: return null
        return songs.firstOrNull { it.id == id }
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            val library = LocalLibraryRegistry.current.get("smart")
            val unknown = R.string.section_smart_playlists
            HomeSectionShell(
                title = stringResource(unknown),
                state = state,
                onRetry = { retry() },
            ) { content ->
                if (library == null) return@HomeSectionShell
                val groups = (content.data as? List<*>)
                    ?.filterIsInstance<SmartGroup>()
                    .orEmpty()
                    .map { group ->
                        LibraryGroup(
                            id = group.id,
                            title = stringResource(group.titleRes),
                            subtitle = pluralStringResource(
                                R.plurals.track_count,
                                group.tracks.size,
                                group.tracks.size,
                            ),
                            request = QueueRequest("smart", "smart", group.id),
                        )
                    }
                MagazineCardRail(
                    items = groups.map { group ->
                        MagazineCardItem(
                            key = "smart-${group.id}",
                            title = group.title,
                            subtitle = group.subtitle,
                            seed = group.id.hashCode(),
                            menuItems = { dismiss ->
                                LibraryGroupActionMenuItems(
                                    group = group,
                                    library = library,
                                    controller = host.controller,
                                    onDismiss = dismiss,
                                )
                            },
                        )
                    },
                    onClick = { card ->
                        val group = groups.firstOrNull { "smart-${it.id}" == card.key } ?: return@MagazineCardRail
                        host.navController.navigate(
                            AppRoute.collection("smart", "smart", group.request.collectionId.orEmpty())
                        )
                    },
                )
            }
        }
    }

    private companion object {
        val SMART_ORDER = listOf(
            SmartPlaylists.RECENTLY_ADDED,
            SmartPlaylists.MOST_PLAYED,
            SmartPlaylists.FORGOTTEN,
            SmartPlaylists.FAVORITES,
            SmartPlaylists.RECENT_PLAYED,
        )
    }
}

class VideosHomeComponent(appContext: Context) :
    BaseHomeSectionComponent<List<VideoInfo>>(HomeSectionId.VIDEOS, appContext) {

    override fun retryInternal() {
        VideoRepository.retry(appContext)
    }

    override fun buildFlow(): Flow<HomeSectionState<List<VideoInfo>>> {
        return combine(VideoRepository.videos, VideoRepository.state) { videos, loadState ->
            when {
                videos.isNotEmpty() -> HomeSectionState.Content(
                    videos,
                    refreshing = loadState is LibraryLoadState.Loading,
                )
                loadState is LibraryLoadState.Failed -> HomeSectionState.Error(
                    kind = classifySectionError(loadState.message),
                    message = loadState.message,
                )
                loadState is LibraryLoadState.Loading || loadState is LibraryLoadState.Idle -> HomeSectionState.Loading
                else -> HomeSectionState.Empty
            }
        }.distinctUntilChanged()
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            val title = stringResource(R.string.section_videos)
            HomeSectionShell(
                title = title,
                state = state,
                onRetry = { retry() },
            ) { content ->
                val videos = (content.data as? List<*>)
                    ?.filterIsInstance<VideoInfo>()
                    .orEmpty()
                val videoQueue = PlayQueue(
                    id = "video/all",
                    title = title,
                    tracks = videos.map { it.asVideoTrack(title) },
                )
                MagazineCardRail(
                    items = videoQueue.tracks.map { track ->
                        MagazineCardItem(
                            key = "video-${track.id}",
                            title = track.displayName,
                            subtitle = track.artist,
                            seed = track.colorHash,
                            track = track,
                            menuItems = { dismiss ->
                                TrackActionMenuItems(
                                    track = track,
                                    onDismiss = dismiss,
                                    onFindSimilar = {
                                        host.navController.navigate(
                                            AppRoute.similar(SimilaritySeedType.TRACK.routeValue, track.id)
                                        )
                                    },
                                ) { action ->
                                    host.interaction.handleAction(action, track, videoQueue, host.controller)
                                }
                            },
                        )
                    },
                    onClick = { card ->
                        val index = videoQueue.tracks.indexOfFirst { it.id == card.track?.id }
                        if (index >= 0) {
                            host.interaction.onClick(
                                queue = videoQueue,
                                index = index,
                                controller = host.controller,
                                policy = host.policy,
                                currentTrackId = host.currentTrackId,
                                hasActiveQueue = host.hasActiveQueue,
                            )
                        }
                    },
                )
            }
        }
    }
}
