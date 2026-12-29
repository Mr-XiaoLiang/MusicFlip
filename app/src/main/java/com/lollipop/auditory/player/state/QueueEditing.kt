package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.Track
import kotlin.random.Random

/** 队列入队与播放模式重排的纯逻辑，供播放服务调用并单独进行 JVM 测试。 */
object QueueEditing {

    fun enqueue(
        active: List<Track>,
        original: List<Track>,
        incoming: List<Track>,
        position: EnqueuePosition,
        currentTrackId: String?,
    ): Pair<List<Track>, List<Track>> {
        if (incoming.isEmpty()) return active to original
        if (active.isEmpty()) return incoming to incoming

        val activeInsertAt = when (position) {
            EnqueuePosition.NEXT -> {
                val index = active.indexOfFirst { it.id == currentTrackId }
                if (index >= 0) index + 1 else active.size
            }
            EnqueuePosition.END -> active.size
        }
        val originalInsertAt = when (position) {
            EnqueuePosition.NEXT -> {
                val index = original.indexOfFirst { it.id == currentTrackId }
                if (index >= 0) index + 1 else original.size
            }
            EnqueuePosition.END -> original.size
        }
        val nextActive = active.toMutableList().also { it.addAll(activeInsertAt, incoming) }
        val nextOriginal = original.toMutableList().also { it.addAll(originalInsertAt, incoming) }
        return nextActive to nextOriginal
    }

    fun modeTracks(
        original: List<Track>,
        mode: PlayMode,
        random: Random,
    ): List<Track> {
        if (mode != PlayMode.SHUFFLE || original.size <= 1) return original
        val result = original.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }
        if (result.first().id == original.first().id) {
            val tmp = result[0]
            result[0] = result[1]
            result[1] = tmp
        }
        return result
    }

}
