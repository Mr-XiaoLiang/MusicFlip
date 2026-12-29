package com.lollipop.auditory.library

import kotlinx.coroutines.flow.Flow

/** 歌单持久化契约；上层页面与播放命令只依赖此接口，不感知 Room 实现。 */
interface PlaylistRepository {

    fun observeAll(): Flow<List<Playlist>>

    fun observe(playlistId: String): Flow<Playlist?>

    suspend fun get(playlistId: String): Playlist?

    suspend fun findTrack(trackId: String): Track?

    suspend fun create(
        name: String,
        tracks: List<Track> = emptyList(),
        now: Long = System.currentTimeMillis(),
    ): Playlist

    suspend fun rename(playlistId: String, name: String, now: Long = System.currentTimeMillis())

    suspend fun delete(playlistId: String)

    suspend fun replaceTracks(
        playlistId: String,
        tracks: List<Track>,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun addTracks(
        playlistId: String,
        tracks: List<Track>,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun removeTrack(playlistId: String, trackId: String, now: Long = System.currentTimeMillis())

    suspend fun moveTrack(
        playlistId: String,
        from: Int,
        to: Int,
        now: Long = System.currentTimeMillis(),
    )

}
