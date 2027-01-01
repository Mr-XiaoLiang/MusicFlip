package com.lollipop.auditory.library

/**
 * 备份数据的合并纯逻辑：按 Track.id 与歌单 id 去重，只导入本地缺失的内容。
 * 序列化与反序列化由 Android 侧协调器承担，本文件可在 JVM 单元测试中直接验证。
 */

/** 单个歌单的备份快照。 */
data class PlaylistBackup(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val tracks: List<Track>,
)

/** 全量备份数据。 */
data class BackupData(
    val playlists: List<PlaylistBackup> = emptyList(),
    val history: List<PlayHistoryRecord> = emptyList(),
    val counters: List<PlayCounterRecord> = emptyList(),
    val favorites: List<FavoriteRecord> = emptyList(),
)

/** 导入结果统计，用于界面反馈。 */
data class BackupImportSummary(
    val playlistsCreated: Int,
    val playlistTracksAdded: Int,
    val favoritesAdded: Int,
    val historyImported: Int,
    val countersMerged: Int,
)

/** 需要新建的歌单。 */
data class BackupPlaylistCreate(
    val name: String,
    val tracks: List<Track>,
)

/** 需要向既有歌单追加的曲目。 */
data class BackupPlaylistAppend(
    val playlistId: String,
    val tracks: List<Track>,
)

/** 需要补足差额的播放计数；差额通过既有的 increment 契约累加。 */
data class BackupCounterMerge(
    val track: Track,
    val targetCount: Int,
    val currentCount: Int,
)

object BackupMerge {

    fun mergePlaylists(
        existing: List<Playlist>,
        incoming: List<PlaylistBackup>,
    ): Pair<List<BackupPlaylistCreate>, List<BackupPlaylistAppend>> {
        val creates = mutableListOf<BackupPlaylistCreate>()
        val appends = mutableListOf<BackupPlaylistAppend>()
        incoming.forEach { backup ->
            val found = existing.firstOrNull { it.id == backup.id }
            if (found == null) {
                creates.add(BackupPlaylistCreate(backup.name, backup.tracks))
            } else {
                val existingIds = found.tracks.mapTo(HashSet()) { it.id }
                val missing = backup.tracks.filter { it.id !in existingIds }
                if (missing.isNotEmpty()) {
                    appends.add(BackupPlaylistAppend(found.id, missing))
                }
            }
        }
        return creates to appends
    }

    fun mergeFavorites(
        existingTrackIds: Set<String>,
        incoming: List<FavoriteRecord>,
    ): List<FavoriteRecord> {
        return incoming.filter { it.track.id !in existingTrackIds }
    }

    fun mergeCounters(
        existing: List<PlayCounterRecord>,
        incoming: List<PlayCounterRecord>,
    ): List<BackupCounterMerge> {
        val currentById = existing.associateBy { it.track.id }
        return incoming.mapNotNull { record ->
            if (record.playCount <= 0) return@mapNotNull null
            val current = currentById[record.track.id]
            if (current == null || current.playCount < record.playCount) {
                BackupCounterMerge(
                    track = record.track,
                    targetCount = record.playCount,
                    currentCount = current?.playCount ?: 0,
                )
            } else {
                null
            }
        }
    }

}
