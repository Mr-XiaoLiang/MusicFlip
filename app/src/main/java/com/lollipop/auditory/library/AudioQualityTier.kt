package com.lollipop.auditory.library

/**
 * 无封面曲目所用几何图案对应的音质等级。
 * 依据容器格式、文件扩展名、采样率、位深与码率综合判定；元数据不足时不推断为无损。
 */
enum class AudioQualityTier {
    MASTER,
    HI_RES,
    CD,
    HIGH_LOSSY,
    STANDARD;

    companion object {

        private val LOSSLESS_EXTENSIONS = listOf(
            "flac", "wav", "ape", "alac", "aiff", "aif", "pcm", "dsf", "dff",
        )
        private val DSD_EXTENSIONS = listOf("dsf", "dff")

        fun of(track: Track): AudioQualityTier {
            val mime = track.mimeType.lowercase()
            val nameHint = buildString {
                append(track.title.lowercase())
                append(' ')
                append((track.playback as? PlaybackDescriptor.Local)?.uri?.path.orEmpty().lowercase())
            }
            fun hasExtension(extensions: List<String>): Boolean {
                return extensions.any { nameHint.contains(".$it") }
            }

            val dsd = mime.contains("dsd") || mime.contains("dsf") || mime.contains("dff") ||
                hasExtension(DSD_EXTENSIONS) ||
                track.title.endsWith(".dsf", ignoreCase = true) ||
                track.title.endsWith(".dff", ignoreCase = true)
            val lossless = mime.contains("flac") || mime.contains("wav") || mime.contains("ape") ||
                mime.contains("alac") || mime.contains("aiff") || mime.contains("pcm") ||
                mime.contains("dsd") || mime.contains("dsf") || mime.contains("dff") ||
                hasExtension(LOSSLESS_EXTENSIONS)
            val rate = track.sampleRate
            val depth = track.bitDepth
            val bitrate = track.bitrate

            return when {
                dsd || rate >= 192_000 -> MASTER
                lossless && (depth >= 24 || rate > 48_000) -> HI_RES
                lossless -> CD
                bitrate >= 256_000 -> HIGH_LOSSY
                else -> STANDARD
            }
        }
    }
}
