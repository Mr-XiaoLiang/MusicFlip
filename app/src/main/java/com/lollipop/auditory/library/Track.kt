package com.lollipop.auditory.library

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
sealed interface PlaybackDescriptor {
    data class Local(val uri: Uri) : PlaybackDescriptor
    data class Remote(val url: String) : PlaybackDescriptor
}

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val sampleRate: Int = 0,
    val bitDepth: Int = 0,
    val bitrate: Int = 0,
    val mimeType: String = "",
    val artworkKey: String? = null,
    val playback: PlaybackDescriptor,
) {
    val displayName: String
        get() = title.ifBlank { id.substringAfterLast('/') }

    val colorHash: Int
        get() = "$title|$artist|$album".hashCode()
}
