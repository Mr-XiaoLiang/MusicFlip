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
    val SET_BIT_PERFECT = SessionCommand("musicflip_set_bit_perfect", Bundle.EMPTY)
    val ENQUEUE_TRACKS = SessionCommand("musicflip_enqueue_tracks", Bundle.EMPTY)
    val CLEAR_QUEUE = SessionCommand("musicflip_clear_queue", Bundle.EMPTY)
    val SET_SLEEP_TIMER = SessionCommand("musicflip_set_sleep_timer", Bundle.EMPTY)
    val SET_PLAYBACK_SPEED = SessionCommand("musicflip_set_playback_speed", Bundle.EMPTY)
    val SET_SILENCE_SKIP = SessionCommand("musicflip_set_silence_skip", Bundle.EMPTY)
    val SET_VOLUME_NORMALIZATION = SessionCommand("musicflip_set_volume_normalization", Bundle.EMPTY)
    val REFRESH_QUEUE_METADATA = SessionCommand("musicflip_refresh_queue_metadata", Bundle.EMPTY)

    const val ARG_QUEUE_ID = "queue_id"
    const val ARG_QUEUE_TITLE = "queue_title"
    const val ARG_QUEUE_SUBTITLE = "queue_subtitle"
    const val ARG_INDEX = "index"
    const val ARG_FROM = "from"
    const val ARG_TO = "to"
    const val ARG_MODE = "mode"
    const val ARG_ENABLED = "enabled"
    const val ARG_QUEUE_TRACKS = "queue_tracks"
    const val ARG_START_INDEX = "start_index"
    const val ARG_START_POSITION = "start_position"
    const val ARG_POSITION = "position"
    const val ARG_END_AT = "end_at"
    const val ARG_SPEED = "speed"

    fun all(): List<SessionCommand> = listOf(
        SET_QUEUE,
        PLAY_INDEX,
        SET_PLAY_MODE,
        MOVE_QUEUE_ITEM,
        REMOVE_QUEUE_ITEM,
        SET_GAPLESS_OFFLOAD,
        SET_OFFLOAD,
        SET_BIT_PERFECT,
        ENQUEUE_TRACKS,
        CLEAR_QUEUE,
        SET_SLEEP_TIMER,
        SET_PLAYBACK_SPEED,
        SET_SILENCE_SKIP,
        SET_VOLUME_NORMALIZATION,
        REFRESH_QUEUE_METADATA,
    )

}
