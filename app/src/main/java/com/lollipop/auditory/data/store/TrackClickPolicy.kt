package com.lollipop.auditory.data.store

/** 点击曲目的默认行为策略。 */
enum class TrackClickPolicy {
    /** 以被点击所在集合为新队列并从该曲播放 */
    REPLACE,
    /** 保留当前队列，将该曲追加到队尾 */
    ENQUEUE,
    ;

    companion object {
        fun fromRaw(raw: String?): TrackClickPolicy =
            entries.firstOrNull { it.name == raw } ?: REPLACE
    }
}
