package com.lollipop.auditory.library

import com.lollipop.auditory.data.AudioInfo

/** 智能歌单的纯逻辑生成，供智能歌单库与 JVM 单测共用。 */
object SmartPlaylists {

    const val RECENTLY_ADDED = "recently_added"
    const val MOST_PLAYED = "most_played"
    const val FORGOTTEN = "forgotten"
    const val FAVORITES = "favorites"
    const val RECENT_PLAYED = "recent_played"

    fun recentlyAdded(songs: List<AudioInfo>, limit: Int = 30): List<AudioInfo> =
        songs.sortedByDescending { it.dateAdded }.take(limit)

    fun mostPlayed(
        songs: List<AudioInfo>,
        counters: List<PlayCounterRecord>,
        limit: Int = 30,
    ): List<AudioInfo> {
        val byId = songs.associateBy { it.id }
        return counters
            .sortedWith(compareByDescending<PlayCounterRecord> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .mapNotNull { byId[localId(it.track.id)] }
            .take(limit)
    }

    fun forgotten(
        songs: List<AudioInfo>,
        history: List<PlayHistoryRecord>,
        now: Long,
        inactiveDays: Long = 90,
        limit: Int = 30,
    ): List<AudioInfo> {
        val threshold = now - inactiveDays * 24 * 60 * 60 * 1000L
        val recentlyPlayed = history.filter { it.playedAt >= threshold }
            .mapNotNull { localId(it.track.id) }
            .toSet()
        return songs.filter { it.id !in recentlyPlayed }
            .sortedBy { it.dateAdded }
            .take(limit)
    }

    private fun localId(trackId: String): Long? = trackId.removePrefix("local://").toLongOrNull()
}
