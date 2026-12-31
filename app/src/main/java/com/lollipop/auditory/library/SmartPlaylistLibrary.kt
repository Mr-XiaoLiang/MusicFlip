package com.lollipop.auditory.library

import android.content.Context
import com.lollipop.auditory.R
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.state.AudioRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

/** 智能歌单库：最近添加、播放最多、遗忘的角落、我喜欢、最近播放，复用 MusicLibrary 契约。 */
class SmartPlaylistLibrary(
    private val context: Context,
    private val historyRepository: PlayHistoryRepository,
    private val counterRepository: PlayCounterRepository,
    private val favoriteRepository: FavoriteRepository,
) : MusicLibrary {

    override val sourceId: String = "smart"

    override val label: String get() = context.getString(R.string.section_smart_playlists)

    private val songsFlow: Flow<List<AudioInfo>> get() = AudioRepository.audioList
    private val historyFlow get() = historyRepository.observeRecent(200)
    private val countersFlow get() = counterRepository.observeTop(100)
    private val favoritesFlow get() = favoriteRepository.observeAll()

    override fun sections(): Flow<List<LibrarySection>> {
        return combine(songsFlow, historyFlow, countersFlow, favoritesFlow) { songs, history, counters, favorites ->
            val definitions = listOf(
                SmartPlaylists.RECENTLY_ADDED to R.string.smart_recently_added to SmartPlaylists.recentlyAdded(songs),
                SmartPlaylists.MOST_PLAYED to R.string.smart_most_played to SmartPlaylists.mostPlayed(songs, counters),
                SmartPlaylists.FORGOTTEN to R.string.smart_forgotten to SmartPlaylists.forgotten(
                    songs,
                    history,
                    System.currentTimeMillis(),
                ),
                SmartPlaylists.FAVORITES to R.string.section_favorites to favorites.mapNotNull {
                    localSong(songs, it.track.id)
                },
                SmartPlaylists.RECENT_PLAYED to R.string.section_recent to history.mapNotNull {
                    localSong(songs, it.track.id)
                },
            )
            val groups = definitions.mapNotNull { (idAndLabel, tracks) ->
                val (id, labelRes) = idAndLabel
                if (tracks.isEmpty()) return@mapNotNull null
                LibraryGroup(
                    id = id,
                    title = context.getString(labelRes),
                    subtitle = context.resources.getQuantityString(R.plurals.track_count, tracks.size, tracks.size),
                    request = QueueRequest(sourceId, "smart", id),
                )
            }
            listOf(
                LibrarySection(
                    id = "smart_playlists",
                    title = label,
                    kind = LibrarySectionKind.HORIZONTAL_GROUPS,
                    groups = groups,
                ),
            )
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun queue(request: QueueRequest): PlayQueue {
        val songs = songsFlow.first()
        val history = historyFlow.first()
        val counters = countersFlow.first()
        val favorites = favoritesFlow.first()
        val (titleRes, tracks) = when (request.collectionId) {
            SmartPlaylists.RECENTLY_ADDED -> R.string.smart_recently_added to SmartPlaylists.recentlyAdded(songs)
            SmartPlaylists.MOST_PLAYED -> R.string.smart_most_played to SmartPlaylists.mostPlayed(songs, counters)
            SmartPlaylists.FORGOTTEN -> R.string.smart_forgotten to SmartPlaylists.forgotten(
                songs,
                history,
                System.currentTimeMillis(),
            )
            SmartPlaylists.FAVORITES -> R.string.section_favorites to favorites.mapNotNull {
                localSong(songs, it.track.id)
            }
            SmartPlaylists.RECENT_PLAYED -> R.string.section_recent to history.mapNotNull {
                localSong(songs, it.track.id)
            }
            else -> R.string.section_smart_playlists to emptyList()
        }
        return PlayQueue(
            id = "${sourceId}/${request.collectionId.orEmpty()}",
            title = context.getString(titleRes),
            subtitle = context.resources.getQuantityString(R.plurals.track_count, tracks.size, tracks.size),
            tracks = tracks.map(AudioInfo::asTrack),
        )
    }

    override suspend fun track(id: String): Track? {
        val mediaId = id.removePrefix("local://").toLongOrNull() ?: return null
        return AudioRepository.audioList.value.firstOrNull { it.id == mediaId }?.asTrack()
    }

    private fun localSong(songs: List<AudioInfo>, trackId: String): AudioInfo? {
        val id = trackId.removePrefix("local://").toLongOrNull() ?: return null
        return songs.firstOrNull { it.id == id }
    }
}
