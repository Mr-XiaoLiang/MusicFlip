package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.Track
import kotlin.random.Random

/**
 * 队列的稳定表示：original 保存原始顺序，origins 保存当前激活顺序对应的原始下标。
 * 通过下标而非 track.id 识别条目，同一曲目重复入队时仍可准确移动、移除与恢复原序。
 */
data class QueueOrder(
    val original: List<Track>,
    val origins: List<Int>,
) {
    val active: List<Track> get() = origins.map { original[it] }

    val isOriginalOrder: Boolean get() = origins == original.indices.toList()

    companion object {
        fun of(tracks: List<Track>): QueueOrder = QueueOrder(tracks, tracks.indices.toList())
    }
}

/** 队列入队、移除、移动与播放模式重排的纯逻辑，供播放服务调用并单独进行 JVM 测试。 */
object QueueEditing {

    fun enqueue(
        order: QueueOrder,
        incoming: List<Track>,
        position: EnqueuePosition,
        currentActiveIndex: Int,
    ): QueueOrder {
        if (incoming.isEmpty()) return order
        val currentActive = order.active
        if (currentActive.isEmpty()) {
            return QueueOrder.of(incoming)
        }
        val validCurrent = currentActiveIndex in currentActive.indices
        val activeInsertAt = when (position) {
            EnqueuePosition.NEXT -> if (validCurrent) currentActiveIndex + 1 else currentActive.size
            EnqueuePosition.END -> currentActive.size
        }
        val originalInsertAt = when (position) {
            EnqueuePosition.NEXT -> if (validCurrent) order.origins[currentActiveIndex] + 1 else order.original.size
            EnqueuePosition.END -> order.original.size
        }
        val incomingCount = incoming.size
        val nextOriginal = order.original.toMutableList().also { list ->
            list.addAll(originalInsertAt, incoming)
        }
        val remappedOrigins = order.origins.map { index ->
            if (index >= originalInsertAt) index + incomingCount else index
        }.toMutableList()
        val newOriginIndices = (originalInsertAt until originalInsertAt + incomingCount).toList()
        remappedOrigins.addAll(activeInsertAt, newOriginIndices)
        return QueueOrder(original = nextOriginal, origins = remappedOrigins)
    }

    fun move(order: QueueOrder, from: Int, to: Int): QueueOrder {
        if (from !in order.origins.indices || to !in order.origins.indices || from == to) return order
        if (order.isOriginalOrder) {
            val movedOriginal = order.original.toMutableList().also { list ->
                val item = list.removeAt(from)
                list.add(to, item)
            }
            return QueueOrder.of(movedOriginal)
        }
        val movedOrigins = order.origins.toMutableList().also { list ->
            val item = list.removeAt(from)
            list.add(to, item)
        }
        return order.copy(origins = movedOrigins)
    }

    fun remove(order: QueueOrder, index: Int): QueueOrder {
        if (index !in order.origins.indices) return order
        val removedOrigin = order.origins[index]
        val nextOrigins = order.origins
            .filterIndexed { i, _ -> i != index }
            .map { origin -> if (origin > removedOrigin) origin - 1 else origin }
        val nextOriginal = order.original.toMutableList().also { it.removeAt(removedOrigin) }
        return QueueOrder(original = nextOriginal, origins = nextOrigins)
    }

    fun shuffle(order: QueueOrder, random: Random): QueueOrder {
        val size = order.original.size
        if (size <= 1) return order
        val permutation = MutableList(size) { it }
        for (i in size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = permutation[i]
            permutation[i] = permutation[j]
            permutation[j] = tmp
        }
        if (order.original[permutation[0]].id == order.original[0].id) {
            val swapIndex = permutation.indexOfFirst { order.original[it].id != order.original[0].id }
            if (swapIndex > 0) {
                val tmp = permutation[0]
                permutation[0] = permutation[swapIndex]
                permutation[swapIndex] = tmp
            }
        }
        return QueueOrder(original = order.original, origins = permutation)
    }

    fun modeOrder(order: QueueOrder, mode: PlayMode, random: Random): QueueOrder {
        return when (mode) {
            PlayMode.SHUFFLE -> shuffle(order, random)
            else -> QueueOrder.of(order.original)
        }
    }

    /** 兼容既有调用：仅返回播放模式对应的激活曲目列表。 */
    fun modeTracks(
        original: List<Track>,
        mode: PlayMode,
        random: Random,
    ): List<Track> = modeOrder(QueueOrder.of(original), mode, random).active

}
