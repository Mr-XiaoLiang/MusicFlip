package com.lollipop.auditory.data.db

import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track

/** 曲目快照与领域曲目之间的纯逻辑映射，供歌单、历史与收藏共用。 */
object TrackSnapshotMapper {

    fun toEntry(playlistId: String, position: Int, track: Track): PlaylistEntryEntity {
        val fields = snapshotOf(track)
        return PlaylistEntryEntity(
            playlistId = playlistId,
            position = position,
            trackId = track.id,
            title = fields.title,
            artist = fields.artist,
            album = fields.album,
            duration = fields.duration,
            sampleRate = fields.sampleRate,
            bitDepth = fields.bitDepth,
            bitrate = fields.bitrate,
            mimeType = fields.mimeType,
            artworkKey = fields.artworkKey,
            playbackKind = fields.playbackKind,
            playbackTarget = fields.playbackTarget,
        )
    }

    fun toTrack(entry: PlaylistEntryEntity): Track? {
        return toTrack(
            id = entry.trackId,
            title = entry.title,
            artist = entry.artist,
            album = entry.album,
            duration = entry.duration,
            sampleRate = entry.sampleRate,
            bitDepth = entry.bitDepth,
            bitrate = entry.bitrate,
            mimeType = entry.mimeType,
            artworkKey = entry.artworkKey,
            playbackKind = entry.playbackKind,
            playbackTarget = entry.playbackTarget,
        )
    }

    fun toHistory(track: Track, playedAt: Long, durationPlayedMs: Long): PlayHistoryEntity {
        val fields = snapshotOf(track)
        return PlayHistoryEntity(
            trackId = track.id,
            title = fields.title,
            artist = fields.artist,
            album = fields.album,
            duration = fields.duration,
            sampleRate = fields.sampleRate,
            bitDepth = fields.bitDepth,
            bitrate = fields.bitrate,
            mimeType = fields.mimeType,
            artworkKey = fields.artworkKey,
            playbackKind = fields.playbackKind,
            playbackTarget = fields.playbackTarget,
            playedAt = playedAt,
            durationPlayedMs = durationPlayedMs,
        )
    }

    fun toTrack(entity: PlayHistoryEntity): Track? {
        return toTrack(
            id = entity.trackId,
            title = entity.title,
            artist = entity.artist,
            album = entity.album,
            duration = entity.duration,
            sampleRate = entity.sampleRate,
            bitDepth = entity.bitDepth,
            bitrate = entity.bitrate,
            mimeType = entity.mimeType,
            artworkKey = entity.artworkKey,
            playbackKind = entity.playbackKind,
            playbackTarget = entity.playbackTarget,
        )
    }

    fun toFavorite(track: Track, addedAt: Long): FavoriteEntity {
        val fields = snapshotOf(track)
        return FavoriteEntity(
            trackId = track.id,
            title = fields.title,
            artist = fields.artist,
            album = fields.album,
            duration = fields.duration,
            sampleRate = fields.sampleRate,
            bitDepth = fields.bitDepth,
            bitrate = fields.bitrate,
            mimeType = fields.mimeType,
            artworkKey = fields.artworkKey,
            playbackKind = fields.playbackKind,
            playbackTarget = fields.playbackTarget,
            addedAt = addedAt,
        )
    }

    fun toTrack(entity: FavoriteEntity): Track? {
        return toTrack(
            id = entity.trackId,
            title = entity.title,
            artist = entity.artist,
            album = entity.album,
            duration = entity.duration,
            sampleRate = entity.sampleRate,
            bitDepth = entity.bitDepth,
            bitrate = entity.bitrate,
            mimeType = entity.mimeType,
            artworkKey = entity.artworkKey,
            playbackKind = entity.playbackKind,
            playbackTarget = entity.playbackTarget,
        )
    }

    private fun snapshotOf(track: Track): SnapshotFields {
        val (kind, target) = when (val playback = track.playback) {
            is PlaybackDescriptor.Local -> "L" to playback.uri.toString()
            is PlaybackDescriptor.Remote -> "R" to playback.url
        }
        return SnapshotFields(
            title = track.title,
            artist = track.artist,
            album = track.album,
            duration = track.duration,
            sampleRate = track.sampleRate,
            bitDepth = track.bitDepth,
            bitrate = track.bitrate,
            mimeType = track.mimeType,
            artworkKey = track.artworkKey,
            playbackKind = kind,
            playbackTarget = target,
        )
    }

    private fun toTrack(
        id: String,
        title: String,
        artist: String,
        album: String,
        duration: Long,
        sampleRate: Int,
        bitDepth: Int,
        bitrate: Int,
        mimeType: String,
        artworkKey: String?,
        playbackKind: String,
        playbackTarget: String,
    ): Track? {
        val playback = when (playbackKind) {
            "R" -> PlaybackDescriptor.Remote(playbackTarget)
            "L" -> {
                val uri = runCatching { android.net.Uri.parse(playbackTarget) }.getOrNull()
                    ?: return null
                PlaybackDescriptor.Local(uri)
            }
            else -> return null
        }
        val track = Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            duration = duration,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            bitrate = bitrate,
            mimeType = mimeType,
            artworkKey = artworkKey,
            playback = playback,
        )
        return runCatching {
            com.lollipop.auditory.di.AppContainer.get().tagOverrides.apply(track)
        }.getOrDefault(track)
    }

    private data class SnapshotFields(
        val title: String,
        val artist: String,
        val album: String,
        val duration: Long,
        val sampleRate: Int,
        val bitDepth: Int,
        val bitrate: Int,
        val mimeType: String,
        val artworkKey: String?,
        val playbackKind: String,
        val playbackTarget: String,
    )

}
