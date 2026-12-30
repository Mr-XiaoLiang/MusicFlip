package com.lollipop.auditory.data.db

import androidx.room.withTransaction
import com.lollipop.auditory.library.FavoriteRecord
import com.lollipop.auditory.library.FavoriteRepository
import com.lollipop.auditory.library.PlayCounterRecord
import com.lollipop.auditory.library.PlayCounterRepository
import com.lollipop.auditory.library.PlayHistoryRecord
import com.lollipop.auditory.library.PlayHistoryRepository
import com.lollipop.auditory.library.PlayStatsLogic
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** 基于 Room 的播放历史仓库；曲目快照保证历史在媒体库重扫后仍可解析。 */
class RoomPlayHistoryRepository(
    private val database: MusicDatabase,
) : PlayHistoryRepository {

    private val historyDao get() = database.historyDao()

    override fun observeRecent(limit: Int): Flow<List<PlayHistoryRecord>> {
        return historyDao.recentDistinct(limit).map { rows ->
            rows.mapNotNull { row ->
                val track = TrackSnapshotMapper.toTrack(row) ?: return@mapNotNull null
                PlayHistoryRecord(track, row.playedAt, row.durationPlayedMs)
            }
        }
    }

    override fun observeRaw(limit: Int): Flow<List<PlayHistoryRecord>> {
        return historyDao.recent(limit).map { rows ->
            rows.mapNotNull { row ->
                val track = TrackSnapshotMapper.toTrack(row) ?: return@mapNotNull null
                PlayHistoryRecord(track, row.playedAt, row.durationPlayedMs)
            }
        }
    }

    override suspend fun record(track: Track, playedAt: Long, durationPlayedMs: Long) {
        historyDao.insert(TrackSnapshotMapper.toHistory(track, playedAt, durationPlayedMs))
        historyDao.prune(playedAt - HISTORY_RETENTION_MS)
    }

    override suspend fun clear() {
        historyDao.clear()
    }

    override suspend fun prune(before: Long) {
        historyDao.prune(before)
    }

    private companion object {
        const val HISTORY_RETENTION_MS = 180L * 24 * 60 * 60 * 1000
    }
}

/** 基于 Room 的播放计数仓库；计数与历史、歌单条目快照互为解析来源。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RoomPlayCounterRepository(
    private val database: MusicDatabase,
) : PlayCounterRepository {

    private val statsDao get() = database.statsDao()
    private val historyDao get() = database.historyDao()

    override fun observeTop(limit: Int): Flow<List<PlayCounterRecord>> {
        return statsDao.topCounter(limit).flatMapLatest { counters ->
            if (counters.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    counters.map { counter ->
                        historyDao.observeLastPlay(counter.trackId).map { history ->
                            val track = history?.let(TrackSnapshotMapper::toTrack)
                                ?: resolveTrack(counter.trackId)
                            track?.let { PlayCounterRecord(it, counter.playCount, counter.lastPlayedAt) }
                        }
                    },
                ) { items -> items.filterNotNull() }
            }
        }
    }

    override fun observe(trackId: String): Flow<PlayCounterRecord?> {
        return combine(
            statsDao.observeCounter(trackId),
            historyDao.observeLastPlay(trackId),
        ) { counter, history ->
            val track = history?.let(TrackSnapshotMapper::toTrack) ?: resolveTrack(trackId)
            if (counter == null || track == null) null
            else PlayCounterRecord(track, counter.playCount, counter.lastPlayedAt)
        }
    }

    override suspend fun increment(track: Track, playedAt: Long): Int {
        return database.withTransaction {
            val current = statsDao.counter(track.id)
            val next = PlayStatsLogic.nextCount(current?.playCount ?: 0)
            statsDao.upsertCounter(
                PlayCounterEntity(
                    trackId = track.id,
                    playCount = next,
                    lastPlayedAt = playedAt,
                ),
            )
            next
        }
    }

    override suspend fun reset(trackId: String) {
        statsDao.removeCounter(trackId)
    }

    private suspend fun resolveTrack(trackId: String): Track? {
        return historyDao.lastPlay(trackId)?.let(TrackSnapshotMapper::toTrack)
            ?: database.playlistEntryDao().findTrack(trackId)?.let(TrackSnapshotMapper::toTrack)
    }
}

/** 基于 Room 的「我喜欢」仓库；收藏按 Track.id 唯一并保存完整曲目快照。 */
class RoomFavoriteRepository(
    private val database: MusicDatabase,
) : FavoriteRepository {

    private val statsDao get() = database.statsDao()

    override fun observeAll(): Flow<List<FavoriteRecord>> {
        return statsDao.observeFavorites().map { rows ->
            rows.mapNotNull { row ->
                val track = TrackSnapshotMapper.toTrack(row) ?: return@mapNotNull null
                FavoriteRecord(track, row.addedAt)
            }
        }
    }

    override fun observe(trackId: String): Flow<FavoriteRecord?> {
        return statsDao.observeFavorite(trackId).map { row ->
            val track = row?.let(TrackSnapshotMapper::toTrack) ?: return@map null
            FavoriteRecord(track, row.addedAt)
        }
    }

    override suspend fun add(track: Track, addedAt: Long) {
        statsDao.upsertFavorite(TrackSnapshotMapper.toFavorite(track, addedAt))
    }

    override suspend fun remove(trackId: String) {
        statsDao.removeFavorite(trackId)
    }

    override suspend fun toggle(track: Track, addedAt: Long): Boolean {
        return database.withTransaction {
            val exists = statsDao.favorite(track.id) != null
            val next = PlayStatsLogic.toggleFavorite(exists)
            if (next) {
                statsDao.upsertFavorite(TrackSnapshotMapper.toFavorite(track, addedAt))
            } else {
                statsDao.removeFavorite(track.id)
            }
            next
        }
    }

    override suspend fun clear() {
        statsDao.clearFavorites()
    }
}
