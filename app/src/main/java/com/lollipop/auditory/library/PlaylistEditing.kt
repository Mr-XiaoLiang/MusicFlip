package com.lollipop.auditory.library

/** 歌单曲目的纯逻辑编辑函数，与存储实现解耦，便于单元测试。 */
object PlaylistEditing {

    fun add(current: List<Track>, incoming: List<Track>): List<Track> {
        if (incoming.isEmpty()) return current
        val existingIds = current.mapTo(HashSet()) { it.id }
        val result = current.toMutableList()
        for (track in incoming) {
            if (existingIds.add(track.id)) {
                result.add(track)
            }
        }
        return result
    }

    fun remove(current: List<Track>, trackId: String): List<Track> {
        return current.filterNot { it.id == trackId }
    }

    fun move(current: List<Track>, from: Int, to: Int): List<Track> {
        if (from !in current.indices || to !in current.indices || from == to) return current
        return current.toMutableList().also { list ->
            val track = list.removeAt(from)
            list.add(to, track)
        }
    }

    fun insertNext(current: List<Track>, track: Track, currentTrackId: String?): List<Track> {
        val insertAt = current.indexOfFirst { it.id == currentTrackId }
        if (insertAt < 0) return current + track
        return current.toMutableList().also { it.add(insertAt + 1, track) }
    }

    fun replace(current: List<Track>, trackId: String, replacement: Track): List<Track> {
        return current.map { if (it.id == trackId) replacement else it }
    }

}
