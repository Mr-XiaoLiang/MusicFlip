package com.lollipop.auditory.data

import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Playlist
import com.lollipop.auditory.library.Track

/** 全局搜索的纯逻辑匹配，按大小写无关方式检索多个字段。 */
object SearchMatcher {

    fun matches(query: String, vararg fields: String?): Boolean {
        val keyword = query.trim()
        if (keyword.isEmpty()) return false
        return fields.any { field -> field?.contains(keyword, ignoreCase = true) == true }
    }

    fun filterTracks(tracks: List<Track>, query: String): List<Track> {
        if (query.trim().isEmpty()) return emptyList()
        return tracks.filter { track ->
            matches(query, track.displayName, track.title, track.artist, track.album)
        }
    }

    fun filterPlaylists(playlists: List<Playlist>, query: String): List<Playlist> {
        if (query.trim().isEmpty()) return emptyList()
        return playlists.filter { playlist ->
            matches(query, playlist.name) || filterTracks(playlist.tracks, query).isNotEmpty()
        }
    }

    fun searchTrackQueue(tracks: List<Track>, query: String, queueId: String, title: String): PlayQueue {
        return PlayQueue(
            id = queueId,
            title = title,
            tracks = filterTracks(tracks, query),
        )
    }
}
