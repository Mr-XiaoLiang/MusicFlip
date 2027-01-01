package com.lollipop.auditory.player.state

import kotlin.math.abs

/** 播放倍速的档位集合与展示文本约定，供设置页与播放页共用。 */
object PlaybackSpeed {

    const val MIN = 0.5f
    const val MAX = 3.0f

    val options: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

    fun clamp(speed: Float): Float = speed.coerceIn(MIN, MAX)

    /** 将任意倍速归位到最近档位后，输出无尾随零的展示文本（如 1、1.5）。 */
    fun label(speed: Float): String {
        val nearest = nearest(speed)
        return if (nearest % 1.0f == 0f) nearest.toInt().toString() else nearest.toString()
    }

    fun nearest(speed: Float): Float {
        return options.minByOrNull { abs(it - speed) } ?: 1.0f
    }

}
