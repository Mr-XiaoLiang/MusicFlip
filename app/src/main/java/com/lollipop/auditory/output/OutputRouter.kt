package com.lollipop.auditory.output

import android.content.Context
import com.lollipop.auditory.R

/**
 * 输出路由入口。真实播放数据通路由 StandardAudioOutput 承载；
 * 官方直通通过系统偏好混音属性在内部启用；网络输出由投送会话驱动，路由实例用于状态与本地静音承载。
 */
object OutputRouter {

    fun create(
        context: Context,
        kind: OutputRouteKind,
        resourceCoordinator: ResourceCoordinator? = null,
    ): AudioOutput {
        return when (kind) {
            OutputRouteKind.STANDARD,
            OutputRouteKind.BIT_PERFECT,
            -> StandardAudioOutput(context, resourceCoordinator = resourceCoordinator)
            OutputRouteKind.NETWORK,
            -> StandardAudioOutput(
                context = context,
                fallbackReason = context.getString(R.string.output_fallback_disabled, kind.name),
                resourceCoordinator = resourceCoordinator,
            )
        }
    }

}
