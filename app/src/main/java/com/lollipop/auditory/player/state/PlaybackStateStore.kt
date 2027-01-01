package com.lollipop.auditory.player.state

import com.lollipop.auditory.library.Track
import com.lollipop.auditory.output.OutputStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 播放状态与曲目目录的线程安全仓库，由应用容器持有并注入播放服务与界面控制器。
 * 播放服务只向此仓库发布状态，界面只从此仓库读取状态，双方不直接依赖彼此。
 */
class PlaybackStateStore {

    private val stateFlow = MutableStateFlow(PlayerState())
    private val catalogFlow = MutableStateFlow<Map<String, Track>>(emptyMap())
    private val outputStatusFlow = MutableStateFlow(OutputStatus())

    val state: StateFlow<PlayerState> = stateFlow.asStateFlow()
    val catalog: StateFlow<Map<String, Track>> = catalogFlow.asStateFlow()
    val outputStatus: StateFlow<OutputStatus> = outputStatusFlow.asStateFlow()

    fun publishState(state: PlayerState) {
        stateFlow.value = state
    }

    fun publishCatalog(tracks: List<Track>) {
        catalogFlow.value = tracks.associateBy { it.id }
    }

    fun publishOutputStatus(status: OutputStatus) {
        outputStatusFlow.value = status
    }

}
