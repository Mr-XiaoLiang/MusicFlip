package com.lollipop.auditory.player.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

@Stable
interface PlayerController {
    val state: StateFlow<PlayerState>
    fun send(command: PlayerCommand)
}

val LocalPlayerController = staticCompositionLocalOf<PlayerController> {
    error("No PlayerController provided")
}
