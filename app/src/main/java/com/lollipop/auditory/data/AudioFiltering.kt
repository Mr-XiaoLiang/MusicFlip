package com.lollipop.auditory.data

/** 曲库过滤条件；变化后立即对已扫描结果重新生效，无需重新查询 MediaStore。 */
data class LibraryFilters(
    val filterRecordings: Boolean = false,
    val filterShortAudio: Boolean = false,
)

/** 录音识别与曲库过滤纯逻辑，供扫描与 JVM 单元测试共用。 */
object AudioFiltering {

    const val SHORT_AUDIO_THRESHOLD_MS = 30_000L

    private val recordingKeywords = listOf(
        "recording",
        "recordings",
        "recorder",
        "voice recorder",
        "call record",
        "callrecord",
        "录音",
        "通话录音",
    )

    /** 依据目录名与文件路径判断是否位于录音目录。 */
    fun isRecordingFolder(folderName: String, path: String): Boolean {
        val parentFolder = path.substringBeforeLast('/', missingDelimiterValue = "").substringAfterLast('/')
        val candidates = listOf(folderName, parentFolder)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        return candidates.any { candidate ->
            recordingKeywords.any { keyword -> candidate == keyword || candidate.contains(keyword) }
        }
    }

    fun apply(songs: List<AudioInfo>, filters: LibraryFilters): List<AudioInfo> {
        if (!filters.filterRecordings && !filters.filterShortAudio) return songs
        return songs.filter { song ->
            val recordingAllowed = !filters.filterRecordings || !song.isRecording
            val durationAllowed = !filters.filterShortAudio ||
                song.duration <= 0L ||
                song.duration >= SHORT_AUDIO_THRESHOLD_MS
            recordingAllowed && durationAllowed
        }
    }

}
