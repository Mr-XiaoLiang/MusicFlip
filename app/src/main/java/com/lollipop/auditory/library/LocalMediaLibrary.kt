package com.lollipop.auditory.library

import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.state.AudioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocalMediaLibrary : MusicLibrary {

    override val sourceId: String = "local"

    override val label: String = "Local"

    override fun sections(): Flow<List<LibrarySection>> {
        return AudioRepository.audioList.map { songs ->
            listOf(
                LibrarySection(
                    id = "local_songs",
                    title = "歌曲",
                    kind = LibrarySectionKind.VERTICAL_TRACKS,
                    tracks = songs.map(AudioInfo::asTrack),
                )
            )
        }
    }

    override suspend fun queue(request: QueueRequest): PlayQueue {
        val songs = AudioRepository.audioList.value
        val filtered = when (request.collectionType) {
            "album" -> {
                val albumId = request.collectionId?.toLongOrNull()
                songs.filter { albumId != null && it.albumId == albumId }
            }

            "artist" -> {
                val artistId = request.collectionId?.toLongOrNull()
                songs.filter { artistId != null && it.artistId == artistId }
            }

            else -> songs
        }
        val tracks = filtered.map(AudioInfo::asTrack)
        return PlayQueue(
            id = "${request.sourceId}/${request.collectionType}/${request.collectionId ?: "all"}",
            title = when (request.collectionType) {
                "album" -> filtered.firstOrNull()?.album.orEmpty()
                "artist" -> filtered.firstOrNull()?.artist.orEmpty()
                else -> label
            },
            subtitle = "${tracks.size} 首",
            tracks = tracks,
        )
    }

    override suspend fun track(id: String): Track? {
        val mediaId = id.removePrefix("local://").toLongOrNull() ?: return null
        return AudioRepository.audioList.value.firstOrNull { it.id == mediaId }?.asTrack()
    }

}

internal fun AudioInfo.asTrack(): Track {
    return Track(
        id = "local://$id",
        title = displayName,
        artist = artist,
        album = album,
        duration = duration,
        sampleRate = sampleRate,
        bitDepth = bitDepth,
        artworkKey = if (albumId != 0L) "local://album/$albumId" else null,
        playback = PlaybackDescriptor.Local(uri),
    )
}
