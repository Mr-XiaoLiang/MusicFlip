package com.lollipop.auditory.library

import kotlinx.coroutines.flow.Flow

/** 历史去重、计数累加与收藏状态切换的纯逻辑，供仓库实现与单元测试共用。 */
object PlayStatsLogic {

    fun nextCount(current: Int): Int = (current.coerceAtLeast(0) + 1)

    fun toggleFavorite(isFavorite: Boolean): Boolean = !isFavorite

    fun dedupeRecent(records: List<PlayHistoryRecord>, limit: Int): List<PlayHistoryRecord> {
        if (limit <= 0) return emptyList()
        val seen = HashSet<String>()
        return records.asSequence()
            .filter { seen.add(it.track.id) }
            .take(limit)
            .toList()
    }

}

/** 单条播放历史，track 为播放时保存的曲目快照。 */
data class PlayHistoryRecord(
    val track: Track,
    val playedAt: Long,
    val durationPlayedMs: Long = 0L,
)

/** 单曲播放计数，track 为最近一次播放时保存的曲目快照。 */
data class PlayCounterRecord(
    val track: Track,
    val playCount: Int,
    val lastPlayedAt: Long,
)

/** 单条「我喜欢」记录，track 为收藏时保存的曲目快照。 */
data class FavoriteRecord(
    val track: Track,
    val addedAt: Long,
)

/** 播放历史持久化契约；曲目快照保证媒体库重扫后历史仍可解析与播放。 */
interface PlayHistoryRepository {

    /** 按最近播放时间去重后的曲目列表，用于「最近播放」展示。 */
    fun observeRecent(limit: Int = 50): Flow<List<PlayHistoryRecord>>

    /** 原始播放流水，按播放时间倒序。 */
    fun observeRaw(limit: Int = 200): Flow<List<PlayHistoryRecord>>

    suspend fun record(
        track: Track,
        playedAt: Long = System.currentTimeMillis(),
        durationPlayedMs: Long = 0L,
    )

    suspend fun clear()

    suspend fun prune(before: Long)

}

/** 播放计数持久化契约；同时提供按次数排序与单曲计数查询。 */
interface PlayCounterRepository {

    fun observeTop(limit: Int = 50): Flow<List<PlayCounterRecord>>

    fun observe(trackId: String): Flow<PlayCounterRecord?>

    /** 累加一次播放并返回最新计数。 */
    suspend fun increment(
        track: Track,
        playedAt: Long = System.currentTimeMillis(),
    ): Int

    suspend fun reset(trackId: String)

}

/** 「我喜欢」收藏持久化契约；收藏按 Track.id 唯一。 */
interface FavoriteRepository {

    fun observeAll(): Flow<List<FavoriteRecord>>

    fun observe(trackId: String): Flow<FavoriteRecord?>

    suspend fun add(track: Track, addedAt: Long = System.currentTimeMillis())

    suspend fun remove(trackId: String)

    /** 切换收藏状态，返回切换后是否为已收藏。 */
    suspend fun toggle(track: Track, addedAt: Long = System.currentTimeMillis()): Boolean

    suspend fun clear()

}
