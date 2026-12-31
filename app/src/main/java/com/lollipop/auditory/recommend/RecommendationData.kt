package com.lollipop.auditory.recommend

import com.lollipop.auditory.library.FavoriteRecord
import com.lollipop.auditory.library.PlayCounterRecord
import com.lollipop.auditory.library.PlayHistoryRecord
import com.lollipop.auditory.library.Playlist

/** 本地推荐共用的只读统计快照，由组件激活时从现有仓库收集。 */
data class RecommendationStats(
    val favoriteTrackIds: Set<String> = emptySet(),
    val counters: List<DiscoveryCounter> = emptyList(),
    val history: List<DiscoveryHistory> = emptyList(),
    val historyTrackIds: List<String> = emptyList(),
    val playlists: List<List<String>> = emptyList(),
    val playCountMap: Map<String, Int> = emptyMap(),
)

fun buildRecommendationStats(
    favorites: List<FavoriteRecord>,
    counters: List<PlayCounterRecord>,
    history: List<PlayHistoryRecord>,
    playlists: List<Playlist>,
): RecommendationStats {
    val discoveryCounters = counters.map { record ->
        DiscoveryCounter(
            trackId = record.track.id,
            playCount = record.playCount,
            lastPlayedAt = record.lastPlayedAt,
        )
    }
    val discoveryHistory = history.map { record ->
        DiscoveryHistory(
            trackId = record.track.id,
            playedAt = record.playedAt,
        )
    }
    return RecommendationStats(
        favoriteTrackIds = favorites.mapTo(hashSetOf()) { it.track.id },
        counters = discoveryCounters,
        history = discoveryHistory,
        historyTrackIds = history.map { it.track.id },
        playlists = playlists.map { playlist -> playlist.tracks.map { it.id } },
        playCountMap = counters.associate { it.track.id to it.playCount },
    )
}
