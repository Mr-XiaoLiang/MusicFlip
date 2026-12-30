package com.lollipop.auditory.output

import android.content.Context
import com.lollipop.auditory.R
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.player.state.PlayerStateRepository

/**
 * 输出路由入口。第二阶段及内容组织层只调用此工厂获得 [AudioOutput]，
 * 后续输出通路的接入与切换全部收敛在 [create] 中，不改动播放服务与界面调用方。
 */
object OutputRouter {

    fun create(context: Context, kind: OutputRouteKind): AudioOutput {
        return when (kind) {
            OutputRouteKind.STANDARD -> StandardAudioOutput(context)
            OutputRouteKind.BIT_PERFECT,
            OutputRouteKind.EXCLUSIVE_USB,
            OutputRouteKind.NETWORK,
            -> StandardAudioOutput(
                context = context,
                fallbackReason = context.getString(R.string.output_fallback_disabled, kind.name),
            )
        }
    }

    /** 从当前已发布曲目目录构建默认队列，供输出初始化使用。 */
    fun defaultQueue(): PlayQueue {
        return PlayQueue("local/all", "", tracks = PlayerStateRepository.catalog.value.values.toList())
    }

}
