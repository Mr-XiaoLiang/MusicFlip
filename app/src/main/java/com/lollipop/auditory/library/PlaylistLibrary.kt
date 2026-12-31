package com.lollipop.auditory.library

import android.content.Context
import com.lollipop.auditory.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** 将持久化歌单接入统一曲库契约，供首页分区与队列构建复用。 */
class PlaylistLibrary(
    private val repository: PlaylistRepository,
    private val context: Context,
) : MusicLibrary {

    override val sourceId: String = "playlist"

    override val label: String
        get() = context.getString(R.string.section_playlists)

    private fun trackCountText(size: Int): String {
        return context.resources.getQuantityString(R.plurals.track_count, size, size)
    }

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
                                subtitle = trackCountText(playlist.size),
                                artworkKey = playlist.tracks.firstOrNull { it.artworkKey != null }?.artworkKey,
                                request = QueueRequest(sourceId, "detail", playlist.id),
                            )
                        },
                    ),
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun queue(request: QueueRequest): PlayQueue {
        val playlist = request.collectionId?.let { repository.get(it) } ?: return PlayQueue(
            id = "$sourceId/empty",
            title = label,
        )
        return playlist.asQueue(trackCountText(playlist.size))
    }

    override suspend fun track(id: String): Track? {
        return repository.findTrack(id)
    }

}
