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
    suspend fun insert(entry: PlayHistoryEntity): Long

    @Query("SELECT * FROM play_history WHERE trackId = :trackId ORDER BY playedAt DESC LIMIT 1")
    suspend fun lastPlay(trackId: String): PlayHistoryEntity?

    @Query("SELECT * FROM play_history WHERE trackId = :trackId ORDER BY playedAt DESC LIMIT 1")
    fun observeLastPlay(trackId: String): Flow<PlayHistoryEntity?>

    @Query("SELECT * FROM play_history ORDER BY playedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<PlayHistoryEntity>>

    @Query("SELECT * FROM play_history WHERE id IN (SELECT MAX(id) FROM play_history GROUP BY trackId) ORDER BY playedAt DESC LIMIT :limit")
    fun recentDistinct(limit: Int): Flow<List<PlayHistoryEntity>>

    @Query("SELECT COUNT(*) FROM play_history")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM play_history WHERE playedAt < :before")
    suspend fun prune(before: Long)

    @Query("DELETE FROM play_history")
    suspend fun clear()

}

@Dao
interface StatsDao {

    @Query("SELECT * FROM play_counters ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    fun topCounter(limit: Int): Flow<List<PlayCounterEntity>>

    @Query("SELECT * FROM play_counters WHERE trackId = :trackId")
    fun observeCounter(trackId: String): Flow<PlayCounterEntity?>

    @Query("SELECT * FROM play_counters WHERE trackId = :trackId")
    suspend fun counter(trackId: String): PlayCounterEntity?

    @Upsert
    suspend fun upsertCounter(counter: PlayCounterEntity)

    @Query("DELETE FROM play_counters WHERE trackId = :trackId")
    suspend fun removeCounter(trackId: String)

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE trackId = :trackId")
    fun observeFavorite(trackId: String): Flow<FavoriteEntity?>

    @Query("SELECT * FROM favorites WHERE trackId = :trackId")
    suspend fun favorite(trackId: String): FavoriteEntity?

    @Upsert
    suspend fun upsertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: String)

    @Query("DELETE FROM favorites")
    suspend fun clearFavorites()

}
