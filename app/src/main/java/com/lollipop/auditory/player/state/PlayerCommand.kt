package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track

enum class EnqueuePosition {
    /** 插入到当前曲目之后 */
    NEXT,
    /** 追加到队列末尾 */
    END,
}

sealed interface PlayerCommand {
    data class Play(
        val queue: PlayQueue,
        val startIndex: Int = 0,
        val startPositionMs: Long = 0L,
    ) : PlayerCommand

    data class PlayIndex(val index: Int) : PlayerCommand
    data class Enqueue(val track: Track, val position: EnqueuePosition) : PlayerCommand
    data class EnqueueTracks(val tracks: List<Track>, val position: EnqueuePosition) : PlayerCommand
    data object TogglePlay : PlayerCommand
    data class Seek(val positionMs: Long) : PlayerCommand
    data object Next : PlayerCommand
    data object Previous : PlayerCommand
    data class SetPlayMode(val mode: PlayMode) : PlayerCommand
    data class MoveQueueItem(val from: Int, val to: Int) : PlayerCommand
    data class RemoveQueueItem(val index: Int) : PlayerCommand
    data object ClearQueue : PlayerCommand
    data class SetGaplessOffloadEnabled(val enabled: Boolean) : PlayerCommand
    data class SetOffloadEnabled(val enabled: Boolean) : PlayerCommand
    data class SetBitPerfectEnabled(val enabled: Boolean) : PlayerCommand
    /** endAtMs 为 0 表示取消睡眠定时。 */
    data class SetSleepTimer(val endAtMs: Long) : PlayerCommand
    /** 播放倍速，取值 0.5f–3.0f。 */
    data class SetPlaybackSpeed(val speed: Float) : PlayerCommand
    data class SetSilenceSkipEnabled(val enabled: Boolean) : PlayerCommand
    data class SetVolumeNormalizationEnabled(val enabled: Boolean) : PlayerCommand
    /** 曲目信息编辑后，从最新目录刷新当前队列中的标题、歌手与专辑。 */
    data object RefreshQueueMetadata : PlayerCommand
}
