package com.lollipop.auditory.output.network

import com.lollipop.auditory.output.OutputConnectionState
import com.lollipop.auditory.output.OutputErrorCode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastState(
    val active: Boolean = false,
    val rendererName: String? = null,
    val connectionState: OutputConnectionState = OutputConnectionState.READY,
    val negotiatedFormat: String? = null,
    val remoteState: String? = null,
    val volume: Int = 50,
    val errorCode: OutputErrorCode? = null,
    val message: String? = null,
)

/** 网络投送状态仓库：界面只负责发现与选择渲染器，播放会话由服务统一驱动。 */
class CastStore {

    private val _selectedRenderer = MutableStateFlow<DlnaRenderer?>(null)
    val selectedRenderer: StateFlow<DlnaRenderer?> = _selectedRenderer.asStateFlow()

    private val _state = MutableStateFlow(CastState())
    val state: StateFlow<CastState> = _state.asStateFlow()

    val volumeRequests = MutableSharedFlow<Int>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    fun select(renderer: DlnaRenderer) {
        _selectedRenderer.value = renderer
        _state.value = CastState(
            active = true,
            rendererName = renderer.displayName,
            connectionState = OutputConnectionState.CONNECTING,
        )
    }

    fun stop() {
        _selectedRenderer.value = null
        _state.value = CastState()
    }

    fun updateState(state: CastState) {
        _state.value = state
    }

    fun requestVolume(percent: Int) {
        val value = percent.coerceIn(0, 100)
        _state.value = _state.value.copy(volume = value)
        volumeRequests.tryEmit(value)
    }

}
