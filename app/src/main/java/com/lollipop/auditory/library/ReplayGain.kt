package com.lollipop.auditory.library

import kotlin.math.pow

/** 音量均衡（Replay Gain）纯逻辑：增益标签解析与线性缩放换算。 */
object ReplayGain {

    /** 解析形如 "+2.34 dB"、"−1.2 dB"、"-1.2" 的增益标签；无有效数值时返回 null。 */
    fun parseGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace('−', '-')
            .replace("dB", "", ignoreCase = true)
            .trim()
        val value = cleaned.toFloatOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        // 过大或过小的增益超出常规 RG 标签范围，视为无效数据避免误放大
        if (value > 60f || value < -60f) return null
        return value
    }

    /** 将 dB 增益换算为播放器音量线性系数。 */
    fun toLinear(gainDb: Float): Float {
        return 10f.pow(gainDb / 20f).coerceIn(0.1f, 4.0f)
    }

    /**
     * 从标签键值对中提取增益；键名兼容 Vorbis（REPLAYGAIN_TRACK_GAIN）
     * 与 ID3 TXXX 描述（replaygain_track_gain）两种大小写形式。
     */
    fun gainFromTags(entries: List<Pair<String, String>>): Float? {
        entries.forEach { (key, value) ->
            if (key.trim().equals("replaygain_track_gain", ignoreCase = true)) {
                return parseGainDb(value)
            }
        }
        return null
    }

}
