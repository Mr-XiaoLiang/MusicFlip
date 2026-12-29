package com.lollipop.auditory.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 将持久化歌单接入统一曲库契约，供首页分区与队列构建复用。 */
class PlaylistLibrary(
    private val repository: PlaylistRepository,
) : MusicLibrary {

    override val sourceId: String = "playlist"

    override val label: String = "歌单"

    override fun sections(): Flow<List<LibrarySection>> {
        return repository.observeAll().map { playlists ->
            if (playlists.isEmpty()) {
                emptyList()
            } else {
                listOf(
                    LibrarySection(
                        id = "playlist_groups",
                        title = label,
                        kind = LibrarySectionKind.HORIZONTAL_GROUPS,
                        groups = playlists.map { playlist ->
                            LibraryGroup(
                                id = playlist.id,
                                title = playlist.name,
                                subtitle = "${playlist.size} 首",
                                artworkKey = playlist.tracks.firstOrNull { it.artworkKey != null }?.artworkKey,
                                request = QueueRequest(sourceId, "detail", playlist.id),
                            )
                        },
                    ),
                )
            }
        }
    }

    override suspend fun queue(request: QueueRequest): PlayQueue {
        val playlist = request.collectionId?.let { repository.get(it) } ?: return PlayQueue(
            id = "$sourceId/empty",
            title = label,
        )
        return playlist.asQueue()
    }

    override suspend fun track(id: String): Track? {
        return repository.findTrack(id)
    }

}
