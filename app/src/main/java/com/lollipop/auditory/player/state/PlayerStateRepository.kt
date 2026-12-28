package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PlayerStateRepository {

    private val stateFlow = MutableStateFlow(PlayerState())
    private val catalogFlow = MutableStateFlow<Map<String, Track>>(emptyMap())

    val state: StateFlow<PlayerState> = stateFlow.asStateFlow()
    val catalog: StateFlow<Map<String, Track>> = catalogFlow.asStateFlow()

    var onCatalogUpdated: (() -> Unit)? = null

    fun publishState(state: PlayerState) {
        stateFlow.value = state
    }

    fun publishCatalog(tracks: List<Track>) {
        catalogFlow.value = tracks.associateBy { it.id }
        onCatalogUpdated?.invoke()
    }

}
