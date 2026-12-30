package com.lollipop.auditory.library

/** 持久化歌单领域模型；tracks 为按位置排序的曲目快照列表。 */
data class Playlist(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val tracks: List<Track> = emptyList(),
) {
    val size: Int get() = tracks.size

    fun asQueue(subtitle: String): PlayQueue = PlayQueue(
        id = id,
        title = name,
        subtitle = subtitle,
        tracks = tracks,
    )
}
