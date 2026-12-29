package com.lollipop.auditory.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun find(id: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observe(id: String): Flow<PlaylistEntity?>

    @Upsert
    suspend fun upsert(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: String)

}

@Dao
interface PlaylistEntryDao {

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observe(playlistId: String): Flow<List<PlaylistEntryEntity>>

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun list(playlistId: String): List<PlaylistEntryEntity>

    @Query("SELECT * FROM playlist_entries WHERE trackId = :trackId LIMIT 1")
    suspend fun findTrack(trackId: String): PlaylistEntryEntity?

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun clear(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<PlaylistEntryEntity>)

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrack(playlistId: String, trackId: String)

}

@Dao
interface HistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PlayHistoryEntity)

    @Query("SELECT * FROM play_history WHERE trackId = :trackId ORDER BY playedAt DESC LIMIT 1")
    suspend fun lastPlay(trackId: String): PlayHistoryEntity?

    @Query("SELECT * FROM play_history ORDER BY playedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<PlayHistoryEntity>>

    @Query("DELETE FROM play_history WHERE playedAt < :before")
    suspend fun prune(before: Long)

}

@Dao
interface StatsDao {

    @Query("SELECT * FROM play_counters ORDER BY playCount DESC LIMIT :limit")
    fun topCounter(limit: Int): Flow<List<PlayCounterEntity>>

    @Query("SELECT * FROM play_counters WHERE trackId = :trackId")
    suspend fun counter(trackId: String): PlayCounterEntity?

    @Upsert
    suspend fun upsertCounter(counter: PlayCounterEntity)

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Upsert
    suspend fun upsertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: String)

}
