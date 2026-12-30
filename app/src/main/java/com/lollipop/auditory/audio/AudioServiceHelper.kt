package com.lollipop.auditory.audio

import android.app.Activity
import android.content.Intent
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track

object AudioServiceHelper {

    fun startForegroundService(activity: Activity, intent: Intent) {
        // Android 12+ 在后台或锁屏瞬态禁止启动前台服务；MediaController 仍可经绑定会话工作，不因此崩溃
        runCatching { activity.startForegroundService(intent) }
    }

    fun toMediaItem(track: Track): MediaItem {
        val uri = when (val playback = track.playback) {
            is PlaybackDescriptor.Local -> playback.uri
            is PlaybackDescriptor.Remote -> playback.url.toUri()
        }
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.displayName)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .build()
            )
            .build()
    }

}
