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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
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
import com.lollipop.auditory.ui.magazineColumns
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.magazineGutter

@Composable
fun HomePage(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
    val videos by VideoRepository.videos.collectAsStateWithLifecycle()
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val registry = LocalLibraryRegistry.current
    val localQueue = remember(songs) {
        PlayQueue("local/all", "Local", tracks = songs.map { it.asTrack() })
    }
    val videoQueue = remember(videos) {
        PlayQueue("video/all", "视频", tracks = videos.map { it.asVideoTrack() })
    }
    val remoteLibraries = remember(registry) {
        registry.all.filter { it.sourceId != "local" }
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
                    title = "MUSIC FLIP",
                    subtitle = "本地曲库 · ${songs.size} 首",
                    onAction = { navController.navigate(AppRoute.SETTINGS) },
                )
            }

            remoteLibraries.forEach { library ->
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    MagazineSectionTitle(title = library.label)
                }
                item {
                    val previewTracks = localQueue.tracks.take(12)
                    MagazineCardRail(
                        items = previewTracks.map { track ->
                            MagazineCardItem(
                                key = "remote-${library.sourceId}-${track.id}",
                                title = track.displayName,
                                subtitle = track.artist,
                                seed = track.colorHash,
                                track = track,
                            )
                        },
                        onClick = { card ->
                            val index = localQueue.tracks.indexOfFirst { it.id == card.track?.id }
                            if (index >= 0) {
                                controller.send(PlayerCommand.Play(localQueue, index))
                            }
                        },
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                MagazineSectionTitle(title = "专辑")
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
                MagazineSectionTitle(title = "歌手")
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

            if (videoQueue.tracks.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    MagazineSectionTitle(title = "视频")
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
                    title = "歌曲",
                    actionLabel = "全部",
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
                                    controller.send(PlayerCommand.Play(localQueue, index))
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

private data class AlbumEntry(val id: Long, val title: String, val artist: String)
private data class ArtistEntry(val id: Long, val name: String)
