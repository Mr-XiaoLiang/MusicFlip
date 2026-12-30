package com.lollipop.auditory.data

/** 二分求解自适应字号的纯逻辑，供播放页排版与 JVM 单测共用。 */
object AutoFitFontSize {

    fun solve(
        minSp: Float = 12f,
        maxSp: Float = 120f,
        iterations: Int = 7,
        fits: (Float) -> Boolean,
    ): Float {
        require(maxSp >= minSp)
        if (fits(maxSp)) return maxSp
        if (!fits(minSp)) return minSp
        var low = minSp
        var high = maxSp
        var best = minSp
        repeat(iterations) {
            if (high - low < 1f) return@repeat
            val mid = (low + high) / 2f
            if (fits(mid)) {
                best = mid
                low = mid
            } else {
                high = mid
            }
        }
        return best
    }
}
