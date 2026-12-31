package com.lollipop.auditory.home

import com.lollipop.auditory.recommend.SimilaritySeedType
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.R
import com.lollipop.auditory.data.AlbumInfo
import com.lollipop.auditory.data.ArtistInfo
import com.lollipop.auditory.data.SortOrderResolver
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.LibraryGroup
import com.lollipop.auditory.library.LocalLibraryKernel
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.library.QueueRequest
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.LibraryLoadState
import com.lollipop.auditory.ui.CollectionActionMenuItems
import com.lollipop.auditory.ui.LibraryGroupActionMenuItems
import com.lollipop.auditory.ui.MagazineCardItem
import com.lollipop.auditory.ui.MagazineCardRail
import com.lollipop.auditory.ui.MagazineLineSectionTitle
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.TrackActionMenuItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * 本地曲库派生的分区组件共用基类：四个及以上的分区共享 LocalLibraryKernel 快照与投影缓存，
 * 但各自独立构建状态流、独立激活与独立重试；读订阅不会触发内核刷新。
 */
abstract class LocalKernelSectionComponent<T : Any>(
    id: HomeSectionId,
    appContext: Context,
) : BaseHomeSectionComponent<T>(id, appContext) {

    override fun retryInternal() {
        LocalLibraryKernel.retry(appContext)
    }

    protected fun kernelState(
        snapshot: LocalLibraryKernel.Snapshot,
        loadState: LibraryLoadState,
        data: T,
        isEmpty: (T) -> Boolean,
    ): HomeSectionState<T> {
        if (!isEmpty(data)) {
            return HomeSectionState.Content(data, refreshing = loadState is LibraryLoadState.Loading)
        }
        return when (loadState) {
            is LibraryLoadState.Failed -> HomeSectionState.Error(
                kind = classifySectionError(loadState.message),
                message = loadState.message,
            )
            LibraryLoadState.Loading, LibraryLoadState.Idle -> HomeSectionState.Loading
            LibraryLoadState.Ready -> HomeSectionState.Empty
        }
    }
}

class AlbumsHomeComponent(appContext: Context) :
    LocalKernelSectionComponent<List<AlbumInfo>>(HomeSectionId.ALBUMS, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<AlbumInfo>>> {
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
            AppContainer.get().settings.albumSortOrder,
        ) { snapshot, loadState, order ->
            val albums = if (snapshot.songs.isEmpty()) {
                emptyList()
            } else {
                SortOrderResolver.sortAlbums(LocalLibraryKernel.albumProjection(snapshot), order)
            }
            kernelState(snapshot, loadState, albums) { it.isEmpty() }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            HomeSectionShell(
                title = stringResource(R.string.section_albums),
                state = state,
                onRetry = { retry() },
            ) { content ->
                val albums = content.data as? List<*> ?: emptyList<Any>()
                val items = albums.filterIsInstance<AlbumInfo>().map { album ->
                    val albumTracks = album.songs.map { it.asTrack() }
                    MagazineCardItem(
                        key = "album-${album.id}",
                        title = album.title,
                        subtitle = album.artist,
                        seed = album.id.hashCode(),
                        track = album.songs.firstOrNull()?.asTrack(),
                        menuItems = { dismiss ->
                            CollectionActionMenuItems(
                                tracks = albumTracks,
                                controller = host.controller,
                                onDismiss = dismiss,
                                onFindSimilar = {
                                    host.navController.navigate(
                                        AppRoute.similar(SimilaritySeedType.ALBUM.routeValue, album.id.toString())
                                    )
                                },
                            )
                        },
                    )
                }
                MagazineCardRail(
                    items = items,
                    onClick = { card ->
                        val albumId = card.key.removePrefix("album-").toLongOrNull()
                        if (albumId != null) host.navController.navigate(AppRoute.album(albumId))
                    },
                )
            }
        }
    }
}

class ArtistsHomeComponent(appContext: Context) :
    LocalKernelSectionComponent<List<ArtistInfo>>(HomeSectionId.ARTISTS, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<ArtistInfo>>> {
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
            AppContainer.get().settings.artistSortOrder,
        ) { snapshot, loadState, order ->
            val artists = if (snapshot.songs.isEmpty()) {
                emptyList()
            } else {
                SortOrderResolver.sortArtists(LocalLibraryKernel.artistProjection(snapshot), order)
            }
            kernelState(snapshot, loadState, artists) { it.isEmpty() }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            HomeSectionShell(
                title = stringResource(R.string.section_artists),
                state = state,
                onRetry = { retry() },
            ) { content ->
                val artists = (content.data as? List<*>)?.filterIsInstance<ArtistInfo>().orEmpty()
                val items = artists.map { artist ->
                    val artistTracks = artist.songs.map { it.asTrack() }
                    MagazineCardItem(
                        key = "artist-${artist.id}",
                        title = artist.name,
                        seed = artist.id.hashCode(),
                        track = artist.songs.firstOrNull()?.asTrack(),
                        menuItems = { dismiss ->
                            CollectionActionMenuItems(
                                tracks = artistTracks,
                                controller = host.controller,
                                onDismiss = dismiss,
                                onFindSimilar = {
                                    host.navController.navigate(
                                        AppRoute.similar(SimilaritySeedType.ARTIST.routeValue, artist.id.toString())
                                    )
                                },
                            )
                        },
                    )
                }
                MagazineCardRail(
                    items = items,
                    onClick = { card ->
                        val artistId = card.key.removePrefix("artist-").toLongOrNull()
                        if (artistId != null) host.navController.navigate(AppRoute.artist(artistId))
                    },
                )
            }
        }
    }
}

private data class LocalGroupEntry(
    val id: String,
    val title: String,
    val trackCount: Int,
    val collectionType: String,
    val collectionId: String,
)

class FoldersHomeComponent(appContext: Context) :
    LocalKernelSectionComponent<List<LocalLibraryKernel.FolderProjection>>(HomeSectionId.FOLDERS, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<LocalLibraryKernel.FolderProjection>>> {
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
        ) { snapshot, loadState ->
            val folders = if (snapshot.songs.isEmpty()) emptyList() else LocalLibraryKernel.folderProjection(snapshot)
            kernelState(snapshot, loadState, folders) { it.isEmpty() }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            HomeSectionShell(
                title = stringResource(R.string.section_folders),
                state = state,
                onRetry = { retry() },
            ) { content ->
                val groups = (content.data as? List<*>)
                    ?.filterIsInstance<LocalLibraryKernel.FolderProjection>()
                    .orEmpty()
                    .map { projection ->
                        LocalGroupEntry(
                            id = projection.path,
                            title = projection.folderName,
                            trackCount = projection.songs.size,
                            collectionType = "folder",
                            collectionId = projection.path,
                        )
                    }
                    .sortedBy { it.title }
                LocalGroupRail(entries = groups, host = host)
            }
        }
    }
}

class GenresHomeComponent(appContext: Context) :
    LocalKernelSectionComponent<List<LocalLibraryKernel.GenreProjection>>(HomeSectionId.GENRES, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<LocalLibraryKernel.GenreProjection>>> {
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
        ) { snapshot, loadState ->
            val genres = if (snapshot.songs.isEmpty()) emptyList() else LocalLibraryKernel.genreProjection(snapshot)
            kernelState(snapshot, loadState, genres) { it.isEmpty() }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            val unknownGenre = stringResource(R.string.unknown_genre)
            HomeSectionShell(
                title = stringResource(R.string.section_genres),
                state = state,
                onRetry = { retry() },
            ) { content ->
                val entries = (content.data as? List<*>)
                    ?.filterIsInstance<LocalLibraryKernel.GenreProjection>()
                    .orEmpty()
                    .map { projection ->
                        val title = projection.genre.ifBlank { unknownGenre }
                        LocalGroupEntry(
                            id = title,
                            title = title,
                            trackCount = projection.songs.size,
                            collectionType = "genre",
                            collectionId = title,
                        )
                    }
                    .sortedBy { it.title }
                LocalGroupRail(entries = entries, host = host)
            }
        }
    }
}

class YearsHomeComponent(appContext: Context) :
    LocalKernelSectionComponent<List<LocalLibraryKernel.YearProjection>>(HomeSectionId.YEARS, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<LocalLibraryKernel.YearProjection>>> {
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
        ) { snapshot, loadState ->
            val years = if (snapshot.songs.isEmpty()) emptyList() else LocalLibraryKernel.yearProjection(snapshot)
            kernelState(snapshot, loadState, years) { it.isEmpty() }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            val unknownYear = stringResource(R.string.unknown_year)
            HomeSectionShell(
                title = stringResource(R.string.section_years),
                state = state,
                onRetry = { retry() },
            ) { content ->
                val entries = (content.data as? List<*>)
                    ?.filterIsInstance<LocalLibraryKernel.YearProjection>()
                    .orEmpty()
                    .map { projection ->
                        val title = if (projection.year > 0) projection.year.toString() else unknownYear
                        LocalGroupEntry(
                            id = title,
                            title = title,
                            trackCount = projection.songs.size,
                            collectionType = "year",
                            collectionId = title,
                        )
                    }
                    .sortedByDescending { it.title }
                LocalGroupRail(entries = entries, host = host)
            }
        }
    }
}

@Composable
private fun LocalGroupRail(entries: List<LocalGroupEntry>, host: HomeSectionHost) {
    val library = LocalLibraryRegistry.current.get("local") ?: return
    val groups = entries.map { entry ->
        LibraryGroup(
            id = entry.id,
            title = entry.title,
            subtitle = pluralStringResource(R.plurals.track_count, entry.trackCount, entry.trackCount),
            request = QueueRequest("local", entry.collectionType, entry.collectionId),
        )
    }
    MagazineCardRail(
        items = groups.map { group ->
            MagazineCardItem(
                key = "${group.request.collectionType}-${group.id}",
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
            val group = groups.firstOrNull {
                "${it.request.collectionType}-${it.id}" == card.key
            }
            if (group != null) {
                host.navController.navigate(
                    AppRoute.collection(
                        group.request.sourceId,
                        group.request.collectionType,
                        group.request.collectionId.orEmpty(),
                    )
                )
            }
        },
    )
}

class SongsHomeComponent(appContext: Context) :
    LocalKernelSectionComponent<List<Track>>(HomeSectionId.SONGS, appContext) {

    override fun buildFlow(): Flow<HomeSectionState<List<Track>>> {
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
            AppContainer.get().settings.songSortOrder,
        ) { snapshot, loadState, order ->
            val tracks = if (snapshot.songs.isEmpty()) {
                emptyList()
            } else {
                SortOrderResolver.sortSongs(snapshot.songs, order).map { it.asTrack() }
            }
            kernelState(snapshot, loadState, tracks) { it.isEmpty() }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        val title = R.string.section_songs
        when (state) {
            is HomeSectionState.Empty -> Unit
            is HomeSectionState.Loading -> item(key = sectionItemKey(id, "skeleton")) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    MagazineLineSectionTitle(
                        title = stringResource(title),
                        onClick = { host.navController.navigate(AppRoute.SONGS) },
                    )
                    HomeSectionSkeleton(height = 210.dp)
                }
            }
            is HomeSectionState.Error -> item(key = sectionItemKey(id, "error")) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    MagazineLineSectionTitle(
                        title = stringResource(title),
                        onClick = { host.navController.navigate(AppRoute.SONGS) },
                    )
                    HomeSectionErrorRow(onRetry = { retry() })
                }
            }
            is HomeSectionState.Content -> {
                val tracks = (state.data as? List<*>)?.filterIsInstance<Track>().orEmpty()
                if (tracks.isEmpty()) return
                item(key = sectionItemKey(id, "header")) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(24.dp))
                        MagazineLineSectionTitle(
                            title = stringResource(title),
                            onClick = { host.navController.navigate(AppRoute.SONGS) },
                        )
                    }
                }
                val queue = com.lollipop.auditory.library.PlayQueue(
                    id = "local/all",
                    title = appContext.getString(R.string.queue_local_title),
                    tracks = tracks,
                )
                val chunks = tracks.chunked(host.songColumns.coerceAtLeast(1))
                itemsIndexed(
                    items = chunks,
                    key = { index, chunk -> sectionItemKey(id, "chunk-$index-${chunk.first().id}") },
                ) { _, chunk ->
                    val currentTrackId = host.currentTrackId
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
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val index = queue.tracks.indexOfFirst { it.id == track.id }
                                    if (index >= 0) {
                                        host.interaction.onClick(
                                            queue = queue,
                                            index = index,
                                            controller = host.controller,
                                            policy = host.policy,
                                            currentTrackId = currentTrackId,
                                            hasActiveQueue = host.hasActiveQueue,
                                        )
                                    }
                                },
                                onLongClick = { host.interaction.onLongClick(track, queue) },
                                menuExpanded = host.interaction.pendingMenu?.first?.id == track.id,
                                onMenuDismiss = { host.interaction.onDismissMenu() },
                                menuItems = {
                                    TrackActionMenuItems(
                                        track = track,
                                        onFindSimilar = {
                                            host.navController.navigate(
                                                AppRoute.similar(SimilaritySeedType.TRACK.routeValue, track.id)
                                            )
                                        },
                                    ) { action ->
                                        host.interaction.handleAction(action, host.controller)
                                    }
                                },
                            )
                        }
                        repeat(host.songColumns - chunk.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
