package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.PlayQueue

sealed interface PlayerCommand {
    data class Play(
        val queue: PlayQueue,
        val startIndex: Int = 0,
        val startPositionMs: Long = 0L,
    ) : PlayerCommand

    data class PlayIndex(val index: Int) : PlayerCommand
    data object TogglePlay : PlayerCommand
    data class Seek(val positionMs: Long) : PlayerCommand
    data object Next : PlayerCommand
    data object Previous : PlayerCommand
    data class SetPlayMode(val mode: PlayMode) : PlayerCommand
    data class MoveQueueItem(val from: Int, val to: Int) : PlayerCommand
    data class RemoveQueueItem(val index: Int) : PlayerCommand
    data class SetGaplessOffloadEnabled(val enabled: Boolean) : PlayerCommand
    data class SetOffloadEnabled(val enabled: Boolean) : PlayerCommand
}
