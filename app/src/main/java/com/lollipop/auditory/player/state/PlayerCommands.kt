package com.lollipop.auditory.player.state

import android.os.Bundle
import androidx.media3.session.SessionCommand

object PlayerCommands {

    val SET_QUEUE = SessionCommand("musicflip_set_queue", Bundle.EMPTY)
    val PLAY_INDEX = SessionCommand("musicflip_play_index", Bundle.EMPTY)
    val SET_PLAY_MODE = SessionCommand("musicflip_set_play_mode", Bundle.EMPTY)
    val MOVE_QUEUE_ITEM = SessionCommand("musicflip_move_queue_item", Bundle.EMPTY)
    val REMOVE_QUEUE_ITEM = SessionCommand("musicflip_remove_queue_item", Bundle.EMPTY)
    val SET_GAPLESS_OFFLOAD = SessionCommand("musicflip_set_gapless_offload", Bundle.EMPTY)
    val SET_OFFLOAD = SessionCommand("musicflip_set_offload", Bundle.EMPTY)

    const val ARG_QUEUE_ID = "queue_id"
    const val ARG_QUEUE_TITLE = "queue_title"
    const val ARG_QUEUE_SUBTITLE = "queue_subtitle"
    const val ARG_INDEX = "index"
    const val ARG_FROM = "from"
    const val ARG_TO = "to"
    const val ARG_MODE = "mode"
    const val ARG_ENABLED = "enabled"

    fun all(): List<SessionCommand> = listOf(
        SET_QUEUE,
        PLAY_INDEX,
        SET_PLAY_MODE,
        MOVE_QUEUE_ITEM,
        REMOVE_QUEUE_ITEM,
        SET_GAPLESS_OFFLOAD,
        SET_OFFLOAD,
    )

}
