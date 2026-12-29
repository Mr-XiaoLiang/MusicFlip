package com.lollipop.auditory.data.db

import androidx.room.withTransaction
import com.lollipop.auditory.library.Playlist
import com.lollipop.auditory.library.PlaylistEditing
import com.lollipop.auditory.library.PlaylistRepository
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

/** 基于 Room 的歌单仓库实现；对外只暴露 [PlaylistRepository] 契约。 */
class RoomPlaylistRepository(
    private val database: MusicDatabase,
) : PlaylistRepository {

    override fun observeAll(): Flow<List<Playlist>> {
        return database.playlistDao().observeAll().flatMapLatest { entities ->
            if (entities.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    entities.map { entity ->
                        database.playlistEntryDao().observe(entity.id).map { entries ->
                            entity.withTracks(entries.mapNotNull(TrackSnapshotMapper::toTrack))
                        }
                    },
                ) { playlists -> playlists.toList() }
            }
        }
    }

    override fun observe(playlistId: String): Flow<Playlist?> {
        return combine(
            database.playlistDao().observe(playlistId),
            database.playlistEntryDao().observe(playlistId),
        ) { entity, entries ->
            entity?.withTracks(entries.mapNotNull(TrackSnapshotMapper::toTrack))
        }
    }

    override suspend fun get(playlistId: String): Playlist? {
        val entity = database.playlistDao().find(playlistId) ?: return null
        val entries = database.playlistEntryDao().list(playlistId)
        return entity.withTracks(entries.mapNotNull(TrackSnapshotMapper::toTrack))
    }

    override suspend fun findTrack(trackId: String): Track? {
        return database.playlistEntryDao().findTrack(trackId)?.let(TrackSnapshotMapper::toTrack)
    }

    override suspend fun create(
        name: String,
        tracks: List<Track>,
        now: Long,
    ): Playlist {
        val id = "playlist_${UUID.randomUUID()}"
        val entity = PlaylistEntity(id = id, name = name.trim(), createdAt = now, updatedAt = now)
        writeTracks(id, tracks, now, createIfMissing = entity)
        return entity.withTracks(tracks)
    }

    override suspend fun rename(playlistId: String, name: String, now: Long) {
        val entity = database.playlistDao().find(playlistId) ?: return
        database.playlistDao().upsert(entity.copy(name = name.trim(), updatedAt = now))
    }

    override suspend fun delete(playlistId: String) {
        database.playlistDao().delete(playlistId)
    }

    override suspend fun replaceTracks(playlistId: String, tracks: List<Track>, now: Long) {
        writeTracks(playlistId, tracks, now, createIfMissing = null)
    }

    override suspend fun addTracks(playlistId: String, tracks: List<Track>, now: Long) {
        if (tracks.isEmpty()) return
        val current = get(playlistId) ?: return
        writeTracks(playlistId, PlaylistEditing.add(current.tracks, tracks), now, createIfMissing = null)
    }

    override suspend fun removeTrack(playlistId: String, trackId: String, now: Long) {
        val current = get(playlistId) ?: return
        val next = PlaylistEditing.remove(current.tracks, trackId)
        if (next.size == current.tracks.size) return
        writeTracks(playlistId, next, now, createIfMissing = null)
    }

    override suspend fun moveTrack(playlistId: String, from: Int, to: Int, now: Long) {
        val current = get(playlistId) ?: return
        val next = PlaylistEditing.move(current.tracks, from, to)
        if (next == current.tracks) return
        writeTracks(playlistId, next, now, createIfMissing = null)
    }

    private suspend fun writeTracks(
        playlistId: String,
        tracks: List<Track>,
        now: Long,
        createIfMissing: PlaylistEntity?,
    ) {
        database.withTransaction {
            val dao = database.playlistDao()
            val entryDao = database.playlistEntryDao()
            val existing = dao.find(playlistId)
            when {
                existing != null -> dao.upsert(existing.copy(updatedAt = now))
                createIfMissing != null -> dao.upsert(createIfMissing)
                else -> return@withTransaction
            }
            entryDao.clear(playlistId)
            if (tracks.isNotEmpty()) {
                entryDao.insertAll(
                    tracks.mapIndexed { index, track -> TrackSnapshotMapper.toEntry(playlistId, index, track) },
                )
            }
        }
    }

    private fun PlaylistEntity.withTracks(tracks: List<Track>): Playlist {
        return Playlist(
            id = id,
            name = name,
            createdAt = createdAt,
            updatedAt = updatedAt,
            tracks = tracks,
        )
    }

}
