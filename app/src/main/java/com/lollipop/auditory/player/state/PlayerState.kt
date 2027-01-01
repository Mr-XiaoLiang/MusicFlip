package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track

data class PlayerState(
    val queue: PlayQueue = PlayQueue("local/all", ""),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playMode: PlayMode = PlayMode.SEQUENTIAL,
    val gaplessOffloadEnabled: Boolean = true,
    val offloadEnabled: Boolean = true,
    val bitPerfectEnabled: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val silenceSkipEnabled: Boolean = false,
    val volumeNormalizationEnabled: Boolean = false,
    val sleepTimerEndAt: Long = 0L,
) {
    val currentTrack: Track?
        get() = queue.tracks.getOrNull(currentIndex)

    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}
