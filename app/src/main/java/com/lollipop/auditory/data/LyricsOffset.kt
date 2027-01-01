package com.lollipop.auditory.data

/** 歌词播放偏移的取值约束与展示文本约定，供播放页调节与持久化共用。 */
object LyricsOffset {

    const val STEP_MS = 500L
    const val MAX_MS = 5_000L

    fun clamp(offsetMs: Long): Long = offsetMs.coerceIn(-MAX_MS, MAX_MS)

    fun step(offsetMs: Long, forward: Boolean): Long {
        return clamp(if (forward) offsetMs + STEP_MS else offsetMs - STEP_MS)
    }

    /** 输出带符号的秒值展示文本，0 显示为 0。 */
    fun label(offsetMs: Long): String {
        val seconds = offsetMs / 1000f
        return if (offsetMs % 1000L == 0L) {
            seconds.toInt().toString()
        } else {
            String.format("%.1f", seconds)
        }
    }

}
