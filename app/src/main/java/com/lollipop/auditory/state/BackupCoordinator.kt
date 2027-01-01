package com.lollipop.auditory.state

import android.content.Context
import android.net.Uri
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.BackupData
import com.lollipop.auditory.library.BackupImportSummary
import com.lollipop.auditory.library.BackupMerge
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.PlaylistBackup
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 备份导出与导入的协调器：JSON 由本类落盘，合并规则只依赖 BackupMerge 纯逻辑。 */
class BackupCoordinator(private val context: Context) {

    companion object {
        private const val KEY_VERSION = "version"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_HISTORY = "history"
        private const val KEY_COUNTERS = "counters"
        private const val KEY_FAVORITES = "favorites"
        private const val CURRENT_VERSION = 1
    }

    suspend fun exportTo(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val container = AppContainer.get()
            val playlists = container.playlistRepository.observeAll().first()
            val history = container.playHistoryRepository.observeRaw(limit = 2000).first()
            val counters = container.playCounterRepository.observeTop(limit = 5000).first()
            val favorites = container.favoriteRepository.observeAll().first()
            val payload = JSONObject().apply {
                put(KEY_VERSION, CURRENT_VERSION)
                put(KEY_PLAYLISTS, encodePlaylists(playlists))
                put(KEY_HISTORY, encodeHistory(history))
                put(KEY_COUNTERS, encodeCounters(counters))
                put(KEY_FAVORITES, encodeFavorites(favorites))
            }
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.toString().toByteArray(Charsets.UTF_8))
            } ?: error("OutputStream unavailable")
        }
    }

    suspend fun importFrom(uri: Uri): Result<BackupImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("InputStream unavailable")
            val payload = JSONObject(text)
            val data = decodePayload(payload)
            applyImport(data)
        }
    }

    private suspend fun applyImport(data: BackupData): BackupImportSummary {
        val container = AppContainer.get()
        val now = System.currentTimeMillis()
        val (creates, appends) = BackupMerge.mergePlaylists(
            existing = container.playlistRepository.observeAll().first(),
            incoming = data.playlists,
        )
        creates.forEach { create ->
            container.playlistRepository.create(create.name, create.tracks, now)
        }
        appends.forEach { append ->
            container.playlistRepository.addTracks(append.playlistId, append.tracks, now)
        }
        val existingFavoriteIds = container.favoriteRepository.observeAll().first()
            .mapTo(HashSet()) { it.track.id }
        val favoriteRecords = BackupMerge.mergeFavorites(existingFavoriteIds, data.favorites)
        favoriteRecords.forEach { record ->
            container.favoriteRepository.add(record.track, record.addedAt)
        }
        var historyImported = 0
        data.history.forEach { record ->
            container.playHistoryRepository.record(record.track, record.playedAt, record.durationPlayedMs)
            historyImported++
        }
        val counterMerges = BackupMerge.mergeCounters(
            existing = container.playCounterRepository.observeTop(limit = 5000).first(),
            incoming = data.counters,
        )
        counterMerges.forEach { merge ->
            repeat((merge.targetCount - merge.currentCount).coerceAtLeast(0)) {
                container.playCounterRepository.increment(merge.track, merge.track.id.hashCode().toLong())
            }
        }
        return BackupImportSummary(
            playlistsCreated = creates.size,
            playlistTracksAdded = appends.sumOf { it.tracks.size },
            favoritesAdded = favoriteRecords.size,
            historyImported = historyImported,
            countersMerged = counterMerges.size,
        )
    }

    private fun encodePlaylists(playlists: List<com.lollipop.auditory.library.Playlist>): JSONArray {
        return JSONArray().apply {
            playlists.forEach { playlist ->
                put(
                    JSONObject().apply {
                        put("id", playlist.id)
                        put("name", playlist.name)
                        put("createdAt", playlist.createdAt)
                        put("updatedAt", playlist.updatedAt)
                        put("tracks", encodeTracks(playlist.tracks))
                    },
                )
            }
        }
    }

    private fun encodeHistory(records: List<com.lollipop.auditory.library.PlayHistoryRecord>): JSONArray {
        return JSONArray().apply {
            records.forEach { record ->
                put(
                    JSONObject().apply {
                        put("playedAt", record.playedAt)
                        put("durationPlayedMs", record.durationPlayedMs)
                        put("track", encodeTrack(record.track))
                    },
                )
            }
        }
    }

    private fun encodeCounters(records: List<com.lollipop.auditory.library.PlayCounterRecord>): JSONArray {
        return JSONArray().apply {
            records.forEach { record ->
                put(
                    JSONObject().apply {
                        put("playCount", record.playCount)
                        put("lastPlayedAt", record.lastPlayedAt)
                        put("track", encodeTrack(record.track))
                    },
                )
            }
        }
    }

    private fun encodeFavorites(records: List<com.lollipop.auditory.library.FavoriteRecord>): JSONArray {
        return JSONArray().apply {
            records.forEach { record ->
                put(
                    JSONObject().apply {
                        put("addedAt", record.addedAt)
                        put("track", encodeTrack(record.track))
                    },
                )
            }
        }
    }

    private fun encodeTracks(tracks: List<Track>): JSONArray {
        return JSONArray().apply { tracks.forEach { put(encodeTrack(it)) } }
    }

    private fun encodeTrack(track: Track): JSONObject {
        val (kind, target) = when (val playback = track.playback) {
            is PlaybackDescriptor.Local -> "L" to playback.uri.toString()
            is PlaybackDescriptor.Remote -> "R" to playback.url
        }
        return JSONObject().apply {
            put("id", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("duration", track.duration)
            put("sampleRate", track.sampleRate)
            put("bitDepth", track.bitDepth)
            put("bitrate", track.bitrate)
            put("mimeType", track.mimeType)
            put("artworkKey", track.artworkKey ?: "")
            put("playbackKind", kind)
            put("playbackTarget", target)
        }
    }

    private fun decodePayload(payload: JSONObject): BackupData {
        val playlists = decodeArray(payload.optJSONArray(KEY_PLAYLISTS)) { item ->
            PlaylistBackup(
                id = item.optString("id"),
                name = item.optString("name"),
                createdAt = item.optLong("createdAt"),
                updatedAt = item.optLong("updatedAt"),
                tracks = decodeTracks(item.optJSONArray("tracks")),
            )
        }.filter { it.name.isNotBlank() }
        val history = decodeArray(payload.optJSONArray(KEY_HISTORY)) { item ->
            val track = decodeTrack(item.optJSONObject("track")) ?: return@decodeArray null
            com.lollipop.auditory.library.PlayHistoryRecord(
                track = track,
                playedAt = item.optLong("playedAt"),
                durationPlayedMs = item.optLong("durationPlayedMs"),
            )
        }
        val counters = decodeArray(payload.optJSONArray(KEY_COUNTERS)) { item ->
            val track = decodeTrack(item.optJSONObject("track")) ?: return@decodeArray null
            com.lollipop.auditory.library.PlayCounterRecord(
                track = track,
                playCount = item.optInt("playCount"),
                lastPlayedAt = item.optLong("lastPlayedAt"),
            )
        }
        val favorites = decodeArray(payload.optJSONArray(KEY_FAVORITES)) { item ->
            val track = decodeTrack(item.optJSONObject("track")) ?: return@decodeArray null
            com.lollipop.auditory.library.FavoriteRecord(
                track = track,
                addedAt = item.optLong("addedAt"),
            )
        }
        return BackupData(
            playlists = playlists,
            history = history,
            counters = counters,
            favorites = favorites,
        )
    }

    private fun decodeTracks(array: JSONArray?): List<Track> {
        return decodeArray(array) { decodeTrack(it) }
    }

    private inline fun <reified T> decodeArray(array: JSONArray?, transform: (JSONObject) -> T?): List<T> {
        if (array == null) return emptyList()
        val result = mutableListOf<T>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            transform(item)?.let { result.add(it) }
        }
        return result
    }

    private fun decodeTrack(item: JSONObject?): Track? {
        if (item == null) return null
        val id = item.optString("id")
        if (id.isBlank()) return null
        val target = item.optString("playbackTarget")
        val playback = when (item.optString("playbackKind")) {
            "R" -> PlaybackDescriptor.Remote(target)
            else -> runCatching {
                PlaybackDescriptor.Local(android.net.Uri.parse(target))
            }.getOrNull() ?: return null
        }
        return Track(
            id = id,
            title = item.optString("title"),
            artist = item.optString("artist"),
            album = item.optString("album"),
            duration = item.optLong("duration"),
            sampleRate = item.optInt("sampleRate"),
            bitDepth = item.optInt("bitDepth"),
            bitrate = item.optInt("bitrate"),
            mimeType = item.optString("mimeType"),
            artworkKey = item.optString("artworkKey").takeIf { it.isNotBlank() },
            playback = playback,
        )
    }

}
