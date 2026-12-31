package com.lollipop.auditory.data.store

import kotlin.math.roundToInt

/**
 * 首页分区标识；首页渲染与「首页管理」共用此枚举，新增分区只需在此登记并补充文案。
 */
enum class HomeSectionId(val key: String) {
    FAVORITES("favorites"),
    RECENT("recent"),
    ALBUMS("albums"),
    ARTISTS("artists"),
    PLAYLISTS("playlists"),
    FOLDERS("folders"),
    GENRES("genres"),
    YEARS("years"),
    SMART("smart"),
    VIDEOS("videos"),
    TODAY_DISCOVERY("today_discovery"),
    SONGS("songs");

    companion object {
        fun fromKey(key: String): HomeSectionId? = entries.firstOrNull { it.key == key }
    }
}

/** 首页分区显示状态的编解码与切换纯逻辑，供设置存储与 JVM 单测共用。 */
object HomeSectionVisibility {

    fun decode(raw: String): Set<HomeSectionId> {
        if (raw.isBlank()) return emptySet()
        return raw.split(',')
            .mapNotNull { HomeSectionId.fromKey(it.trim()) }
            .toSet()
    }

    fun encode(hidden: Set<HomeSectionId>): String {
        return hidden.map { it.key }.sorted().joinToString(",")
    }

    fun isVisible(hidden: Set<HomeSectionId>, section: HomeSectionId): Boolean {
        return section !in hidden
    }

    fun setVisible(
        hidden: Set<HomeSectionId>,
        section: HomeSectionId,
        visible: Boolean,
    ): Set<HomeSectionId> {
        return if (visible) hidden - section else hidden + section
    }
}

/** 首页分区排序纯逻辑；歌曲固定位于末位，其他分区不得排到歌曲之后。 */
object HomeSectionOrder {

    val LAST_SECTION: HomeSectionId = HomeSectionId.SONGS

    /** 解码并规范化顺序：去重、补齐新增分区、强制歌曲在末位。 */
    fun decode(raw: String): List<HomeSectionId> {
        val parsed = if (raw.isBlank()) {
            emptyList()
        } else {
            raw.split(',').mapNotNull { HomeSectionId.fromKey(it.trim()) }
        }
        val ordered = parsed.toMutableList()
        HomeSectionId.entries.forEach { section ->
            if (section !in ordered) ordered.add(section)
        }
        return normalize(ordered)
    }

    fun encode(order: List<HomeSectionId>): String = normalize(order).joinToString(",") { it.key }

    fun visibleSections(
        order: List<HomeSectionId>,
        hidden: Set<HomeSectionId>,
    ): List<HomeSectionId> = normalize(order).filter { it !in hidden }

    /**
     * 将 from 位置移动到目标位置；歌曲不可拖动，其他分区的目标位置被限制在歌曲之前。
     * 返回规范化后的完整顺序（元素未变时返回原列表）。
     */
    fun move(order: List<HomeSectionId>, from: Int, to: Int): List<HomeSectionId> {
        val normalized = normalize(order)
        if (from !in normalized.indices || normalized[from] == LAST_SECTION) return normalized
        val maxTarget = normalized.lastIndex - 1
        if (maxTarget < 0) return normalized
        val target = to.coerceIn(0, maxTarget)
        if (from == target) return normalized
        val mutable = normalized.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(target, moved)
        return normalize(mutable)
    }

    /** 拖拽某个位置时可到达的最大目标索引；歌曲行返回 -1 表示禁止拖拽。 */
    fun maxTargetIndex(order: List<HomeSectionId>, from: Int): Int {
        val normalized = normalize(order)
        if (from !in normalized.indices || normalized[from] == LAST_SECTION) return -1
        return normalized.lastIndex - 1
    }

    /** 根据纵向拖拽位移计算落点索引；结果永不超过歌曲之前的位置。 */
    fun dragTargetIndex(
        order: List<HomeSectionId>,
        from: Int,
        dragDeltaPx: Float,
        rowHeightPx: Float,
    ): Int {
        val normalized = normalize(order)
        val maxTarget = maxTargetIndex(normalized, from)
        if (maxTarget < 0 || rowHeightPx <= 0f) return from.coerceIn(0, normalized.lastIndex)
        return dragTargetIndex(from, dragDeltaPx, rowHeightPx, maxTarget)
    }

    /** 与播放队列面板一致的落点求解：按行高取整并限制在 0..maxTarget。 */
    fun dragTargetIndex(
        from: Int,
        dragDeltaPx: Float,
        rowHeightPx: Float,
        maxTarget: Int,
    ): Int {
        if (maxTarget < 0 || rowHeightPx <= 0f) return from
        val step = (dragDeltaPx / rowHeightPx).roundToInt()
        return (from + step).coerceIn(0, maxTarget)
    }

    private fun normalize(order: List<HomeSectionId>): List<HomeSectionId> {
        val seen = HashSet<HomeSectionId>()
        val result = mutableListOf<HomeSectionId>()
        order.forEach { section ->
            if (section != LAST_SECTION && seen.add(section)) result.add(section)
        }
        result.add(LAST_SECTION)
        return result
    }
}
