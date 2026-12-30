package com.lollipop.auditory.page

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import com.lollipop.auditory.data.AlbumInfo
import com.lollipop.auditory.data.ArtistInfo
import com.lollipop.auditory.data.SortOrder
import com.lollipop.auditory.data.SortOrderResolver
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.data.store.HomeSectionOrder
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.LibraryGroup
import com.lollipop.auditory.library.LibrarySection
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.library.MusicLibrary
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.library.asVideoTrack
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.state.VideoRepository
import com.lollipop.auditory.ui.CollectionActionMenuItems
import com.lollipop.auditory.ui.LibraryGroupActionMenuItems
import com.lollipop.auditory.model.LocalAudioViewModel
import com.lollipop.auditory.ui.MagazineCardItem
import com.lollipop.auditory.ui.MagazineCardRail
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MagazineSectionTitle
import com.lollipop.auditory.ui.MetroSongTile
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.TrackActionMenuItems
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.SortMenuButton
import com.lollipop.auditory.ui.metroSongColumns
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
    val favorites by AppContainer.get().favoriteRepository.observeAll().collectAsStateWithLifecycle(emptyList())
    val recent by AppContainer.get().playHistoryRepository.observeRecent(12)
        .collectAsStateWithLifecycle(emptyList())
    val playlistRepository = AppContainer.get().playlistRepository
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val hiddenSections by AppContainer.get().settings.homeHiddenSections
        .collectAsStateWithLifecycle(emptySet())
    val sectionOrder by AppContainer.get().settings.homeSectionOrder
        .collectAsStateWithLifecycle(HomeSectionId.entries.toList())
    val settings = AppContainer.get().settings
    val songSortOrder by settings.songSortOrder
        .collectAsStateWithLifecycle(SortOrder.Songs.BY_TITLE_ASC)
    val albumSortOrder by settings.albumSortOrder
        .collectAsStateWithLifecycle(SortOrder.Albums.BY_TITLE_ASC)
    val artistSortOrder by settings.artistSortOrder
        .collectAsStateWithLifecycle(SortOrder.Artists.BY_TITLE_ASC)
    val sortedSongs = remember(songs, songSortOrder) {
        SortOrderResolver.sortSongs(songs, songSortOrder)
    }
    val registry = LocalLibraryRegistry.current
    val localSections by remember(registry) {
        registry.get("local")?.sections() ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())
    val smartSections by remember(registry) {
        registry.get("smart")?.sections() ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())
    val localLibrary = registry.get("local")
    val smartLibrary = registry.get("smart")
    val foldersTitle = stringResource(R.string.section_folders)
    val genresTitle = stringResource(R.string.section_genres)
    val yearsTitle = stringResource(R.string.section_years)
    val smartTitle = stringResource(R.string.section_smart_playlists)
    val visibleSections = remember(sectionOrder, hiddenSections) {
        HomeSectionOrder.visibleSections(sectionOrder, hiddenSections)
    }
    val interaction = rememberTrackInteractionState()
    val localQueueTitle = stringResource(R.string.queue_local_title)
    val videoSectionTitle = stringResource(R.string.section_videos)
    val localQueue = remember(sortedSongs, localQueueTitle) {
        PlayQueue("local/all", localQueueTitle, tracks = sortedSongs.map { it.asTrack() })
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
                    extraAction = {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { navController.navigate(AppRoute.SEARCH) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.search_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    },
                )
            }

            visibleSections.forEach { section ->
                when (section) {
                    HomeSectionId.FAVORITES -> {
                        item {
                            Spacer(modifier = Modifier.height(24.dp))
                            MagazineSectionTitle(
                                title = stringResource(R.string.section_favorites),
                                actionLabel = stringResource(R.string.action_all),
                                onAction = { navController.navigate(AppRoute.FAVORITES) },
                            )
                        }
                        item {
                            val favoriteTitle = stringResource(R.string.section_favorites)
                            val favoriteQueue = PlayQueue("favorites/all", favoriteTitle, tracks = favorites.map { it.track })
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
                                            ) { action ->
                                                interaction.handleAction(action, favorite.track, favoriteQueue, controller)
                                            }
                                        },
                                    )
                                }
                            }
                            MagazineCardRail(
                                items = favoriteCards,
                                onClick = { card ->
                                    if (card.key == "__favorites__") {
                                        navController.navigate(AppRoute.FAVORITES)
                                    } else {
                                        val index = favoriteQueue.tracks.indexOfFirst { it.id == card.track?.id }
                                        if (index >= 0) {
                                            interaction.onClick(
                                                queue = favoriteQueue,
                                                index = index,
                                                controller = controller,
                                                policy = policy,
                                                currentTrackId = playerState.currentTrack?.id,
                                                hasActiveQueue = playerState.queue.tracks.isNotEmpty(),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }

                    HomeSectionId.RECENT -> {
                        if (recent.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(24.dp))
                                MagazineSectionTitle(
                                    title = stringResource(R.string.section_recent),
                                    actionLabel = stringResource(R.string.action_all),
                                    onAction = { navController.navigate(AppRoute.HISTORY) },
                                )
                            }
                            item {
                                val recentTitle = stringResource(R.string.section_recent)
                                val recentQueue = PlayQueue("history/recent", recentTitle, tracks = recent.map { it.track })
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
                                                ) { action ->
                                                    interaction.handleAction(action, entry.track, recentQueue, controller)
                                                }
                                            },
                                        )
                                    },
                                    onClick = { card ->
                                        val index = recentQueue.tracks.indexOfFirst { it.id == card.track?.id }
                                        if (index >= 0) {
                                            interaction.onClick(
                                                queue = recentQueue,
                                                index = index,
                                                controller = controller,
                                                policy = policy,
                                                currentTrackId = playerState.currentTrack?.id,
                                                hasActiveQueue = playerState.queue.tracks.isNotEmpty(),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }

                    HomeSectionId.ALBUMS -> {
                        item {
                            Spacer(modifier = Modifier.height(24.dp))
                            MagazineSectionTitle(
                                title = stringResource(R.string.section_albums),
                                extraAction = {
                                    SortMenuButton(
                                        options = SortOrder.Albums.entries.toTypedArray(),
                                        selected = albumSortOrder,
                                        onSelect = { order ->
                                            AppContainer.appScope.launch { settings.setAlbumSortOrder(order) }
                                        },
                                    )
                                },
                            )
                        }
                        item {
                            val albums = SortOrderResolver.sortAlbums(
                                sortedSongs.groupBy { it.albumId }
                                    .map { (id, list) -> AlbumInfo.build(id, list) }
                                    .filter { it.title.isNotBlank() },
                                albumSortOrder,
                            )
                            MagazineCardRail(
                                items = albums.map { album ->
                                    val albumTracks = album.songs.map { it.asTrack() }
                                    MagazineCardItem(
                                        key = "album-${album.id}",
                                        title = album.title,
                                        subtitle = album.artist,
                                        seed = album.id.hashCode(),
                                        track = localQueue.tracks.firstOrNull { it.artworkKey == "local://album/${album.id}" },
                                        menuItems = { dismiss ->
                                            CollectionActionMenuItems(
                                                tracks = albumTracks,
                                                controller = controller,
                                                onDismiss = dismiss,
                                            )
                                        },
                                    )
                                },
                                onClick = { card ->
                                    val albumId = card.key.removePrefix("album-").toLongOrNull()
                                    if (albumId != null) navController.navigate(AppRoute.album(albumId))
                                },
                            )
                        }
                    }

                    HomeSectionId.ARTISTS -> {
                        item {
                            Spacer(modifier = Modifier.height(24.dp))
                            MagazineSectionTitle(
                                title = stringResource(R.string.section_artists),
                                extraAction = {
                                    SortMenuButton(
                                        options = SortOrder.Artists.entries.toTypedArray(),
                                        selected = artistSortOrder,
                                        onSelect = { order ->
                                            AppContainer.appScope.launch { settings.setArtistSortOrder(order) }
                                        },
                                    )
                                },
                            )
                        }
                        item {
                            val artists = SortOrderResolver.sortArtists(
                                sortedSongs.groupBy { it.artistId }
                                    .map { (id, list) -> ArtistInfo.build(id, list) }
                                    .filter { it.name.isNotBlank() },
                                artistSortOrder,
                            )
                            MagazineCardRail(
                                items = artists.map { artist ->
                                    val artistTracks = artist.songs.map { it.asTrack() }
                                    MagazineCardItem(
                                        key = "artist-${artist.id}",
                                        title = artist.name,
                                        seed = artist.id.hashCode(),
                                        track = localQueue.tracks.firstOrNull { it.artist == artist.name },
                                        menuItems = { dismiss ->
                                            CollectionActionMenuItems(
                                                tracks = artistTracks,
                                                controller = controller,
                                                onDismiss = dismiss,
                                            )
                                        },
                                    )
                                },
                                onClick = { card ->
                                    val artistId = card.key.removePrefix("artist-").toLongOrNull()
                                    if (artistId != null) navController.navigate(AppRoute.artist(artistId))
                                },
                            )
                        }
                    }

                    HomeSectionId.PLAYLISTS -> {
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
                                        menuItems = { dismiss ->
                                            CollectionActionMenuItems(
                                                tracks = playlist.tracks,
                                                controller = controller,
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
                                    if (card.key == "__add_playlist__") {
                                        newPlaylistName = ""
                                        showCreatePlaylist = true
                                    } else {
                                        navController.navigate(AppRoute.playlist(card.key))
                                    }
                                },
                            )
                        }
                    }

                    HomeSectionId.FOLDERS -> {
                        libraryGroupSection(
                            sectionId = "local_folders",
                            title = foldersTitle,
                            sections = localSections,
                            library = localLibrary,
                            navController = navController,
                        )
                    }

                    HomeSectionId.GENRES -> {
                        libraryGroupSection(
                            sectionId = "local_genres",
                            title = genresTitle,
                            sections = localSections,
                            library = localLibrary,
                            navController = navController,
                        )
                    }

                    HomeSectionId.YEARS -> {
                        libraryGroupSection(
                            sectionId = "local_years",
                            title = yearsTitle,
                            sections = localSections,
                            library = localLibrary,
                            navController = navController,
                        )
                    }

                    HomeSectionId.SMART -> {
                        libraryGroupSection(
                            sectionId = "smart_playlists",
                            title = smartTitle,
                            sections = smartSections,
                            library = smartLibrary,
                            navController = navController,
                        )
                    }

                    HomeSectionId.VIDEOS -> {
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
                                            menuItems = { dismiss ->
                                                TrackActionMenuItems(
                                                    track = track,
                                                    onDismiss = dismiss,
                                                ) { action ->
                                                    interaction.handleAction(action, track, videoQueue, controller)
                                                }
                                            },
                                        )
                                    },
                                    onClick = { card ->
                                        val index = videoQueue.tracks.indexOfFirst { it.id == card.track?.id }
                                        if (index >= 0) {
                                            interaction.onClick(
                                                queue = videoQueue,
                                                index = index,
                                                controller = controller,
                                                policy = policy,
                                                currentTrackId = playerState.currentTrack?.id,
                                                hasActiveQueue = playerState.queue.tracks.isNotEmpty(),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }

                    HomeSectionId.SONGS -> {
                        item {
                            Spacer(modifier = Modifier.height(24.dp))
                            MagazineSectionTitle(
                                title = stringResource(R.string.section_songs),
                                actionLabel = stringResource(R.string.action_all),
                                onAction = { navController.navigate(AppRoute.SONGS) },
                                extraAction = {
                                    SortMenuButton(
                                        options = SortOrder.Songs.entries.toTypedArray(),
                                        selected = songSortOrder,
                                        onSelect = { order ->
                                            AppContainer.appScope.launch { settings.setSongSortOrder(order) }
                                        },
                                    )
                                },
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

private fun LazyListScope.libraryGroupSection(
    sectionId: String,
    title: String,
    sections: List<com.lollipop.auditory.library.LibrarySection>,
    library: MusicLibrary?,
    navController: NavController,
) {
    val groups = sections.firstOrNull { it.id == sectionId }?.groups.orEmpty()
    if (groups.isEmpty() || library == null) return
    item {
        Spacer(modifier = Modifier.height(24.dp))
        MagazineSectionTitle(title = title)
    }
    item {
        MagazineCardRail(
            items = groups.map { group ->
                MagazineCardItem(
                    key = "${library.sourceId}-${group.request.collectionType}-${group.id}",
                    title = group.title,
                    subtitle = group.subtitle,
                    seed = group.id.hashCode(),
                    menuItems = { dismiss ->
                        LibraryGroupActionMenuItems(
                            group = group,
                            library = library,
                            controller = LocalPlayerController.current,
                            onDismiss = dismiss,
                        )
                    },
                )
            },
            onClick = { card ->
                val group = groups.firstOrNull {
                    "${library.sourceId}-${it.request.collectionType}-${it.id}" == card.key
                }
                if (group != null) {
                    navController.navigate(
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
}

private data class AlbumEntry(val id: Long, val title: String, val artist: String)
private data class ArtistEntry(val id: Long, val name: String)
