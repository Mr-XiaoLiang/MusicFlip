package com.lollipop.auditory.player.state

import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.library.PlayQueue

/** 将用户点击曲目解析为播放命令；长按菜单提供显式操作覆盖默认策略。 */
object TrackClickResolver {

    fun resolveClick(
        policy: TrackClickPolicy,
        queue: PlayQueue,
        index: Int,
        currentTrackId: String?,
        hasActiveQueue: Boolean,
    ): PlayerCommand {
        val track = queue.tracks.getOrNull(index) ?: return PlayerCommand.TogglePlay
        if (hasActiveQueue && track.id == currentTrackId) {
            return PlayerCommand.TogglePlay
        }
        return when (policy) {
            TrackClickPolicy.REPLACE -> PlayerCommand.Play(queue, index)
            TrackClickPolicy.ENQUEUE -> {
                if (hasActiveQueue) {
                    PlayerCommand.Enqueue(track, EnqueuePosition.END)
                } else {
                    PlayerCommand.Play(queue, index)
                }
            }
        }
    }

}
