package com.lollipop.auditory.data.db

import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track

/** 歌单条目快照与领域曲目之间的纯逻辑映射。 */
object TrackSnapshotMapper {

    fun toEntry(playlistId: String, position: Int, track: Track): PlaylistEntryEntity {
        val (kind, target) = when (val playback = track.playback) {
            is PlaybackDescriptor.Local -> "L" to playback.uri.toString()
            is PlaybackDescriptor.Remote -> "R" to playback.url
        }
        return PlaylistEntryEntity(
            playlistId = playlistId,
            position = position,
            trackId = track.id,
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

    fun toTrack(entry: PlaylistEntryEntity): Track? {
        val playback = when (entry.playbackKind) {
            "R" -> PlaybackDescriptor.Remote(entry.playbackTarget)
            "L" -> {
                val uri = runCatching { android.net.Uri.parse(entry.playbackTarget) }.getOrNull()
                    ?: return null
                PlaybackDescriptor.Local(uri)
            }
            else -> return null
        }
        return Track(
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
            playback = playback,
        )
    }

}
