package com.lollipop.auditory.output

import androidx.media3.common.Player
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.flow.StateFlow

/** 输出通路类型；后续通过 OutputRouter 按此类型切换具体实现。 */
enum class OutputRouteKind {
    STANDARD,
    BIT_PERFECT,
    NETWORK,
}

enum class OutputDeviceKind {
    USB,
    BLUETOOTH,
    WIRED,
    BUILTIN,
    NETWORK,
    UNKNOWN,
}

enum class NetworkProtocol {
    DLNA_UPNP,
    SNAPCAST,
    MPD,
    OPENHOME,
    AIRPLAY,
    GOOGLE_CAST,
}

enum class OutputConnectionState {
    READY,
    DISCONNECTED,
    DISCOVERING,
    CONNECTING,
    CONNECTED,
    STREAMING,
    PAUSED,
    ERROR,
}

enum class OutputErrorCode {
    UNSUPPORTED_ROUTE,
    DEVICE_UNAVAILABLE,
    FORMAT_UNSUPPORTED,
    BIT_PERFECT_REJECTED,
    BIT_PERFECT_REVOKED,
    OFFLOAD_UNAVAILABLE,
    NETWORK_PERMISSION_DENIED,
    DISCOVERY_TIMEOUT,
    RENDERER_REJECTED,
    RENDERER_LOST,
    STREAM_SERVER_FAILED,
    TRANSCODE_FAILED,
    FOCUS_LOST,
    UNKNOWN,
}

data class OutputDevice(
    val id: String,
    val name: String,
    val kind: OutputDeviceKind,
)

/** 实际协商或输出的音频格式。 */
data class OutputFormat(
    val encoding: String,
    val sampleRate: Int,
    val bitDepth: Int,
    val channels: Int,
)

data class OutputCapabilities(
    val encodings: List<String> = emptyList(),
    val sampleRates: List<Int> = emptyList(),
    val bitDepths: List<Int> = emptyList(),
    val channelCounts: List<Int> = emptyList(),
    val bitPerfectSupported: Boolean = false,
    val gaplessSupported: Boolean = false,
    val seekSupported: Boolean = false,
    val volumeControlSupported: Boolean = false,
    val transcodingRequired: Boolean = false,
    val protocols: List<NetworkProtocol> = emptyList(),
)

data class OutputStatus(
    val route: OutputRouteKind = OutputRouteKind.STANDARD,
    val protocol: NetworkProtocol? = null,
    val device: OutputDevice? = null,
    val capabilities: OutputCapabilities = OutputCapabilities(),
    val negotiatedFormat: OutputFormat? = null,
    val actualSampleRate: Int = 0,
    val actualBitDepth: Int = 0,
    val bitPerfectActive: Boolean = false,
    val offloadActive: Boolean = false,
    val connectionState: OutputConnectionState = OutputConnectionState.READY,
    val fallbackReason: String? = null,
    val errorCode: OutputErrorCode? = null,
)

data class AudioOutputState(
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val playbackState: Int = Player.STATE_IDLE,
)

interface AudioOutputListener {
    fun onStateChanged(state: AudioOutputState) = Unit
    fun onProgressChanged(positionMs: Long) = Unit
}

/**
 * 统一的音频输出契约。播放服务只依赖此接口提交队列、控制播放与订阅输出状态；
 * 具体输出通路（标准系统输出、系统官方直通与网络输出）各自实现该接口。
 */
interface AudioOutput {

    val status: StateFlow<OutputStatus>

    val state: AudioOutputState

    val currentPosition: Long

    /** 供 MediaSession 绑定的本地播放器；远端输出实现返回 null。 */
    val sessionPlayer: Player?

    /** 本地播放器占用的音频会话 ID；0 表示尚未创建或远端输出。 */
    val audioSessionId: Int get() = 0

    val mediaItemCount: Int

    fun applyQueue(
        queue: PlayQueue,
        startIndex: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
    )

    fun setPlayWhenReady(playWhenReady: Boolean)

    fun seekTo(positionMs: Long)

    fun selectIndex(index: Int, positionMs: Long)

    fun seekToNext()

    fun seekToPrevious()

    fun setOffloadPreferences(enabled: Boolean, gaplessRequired: Boolean)

    /** 是否启用系统偏好混音属性；不支持的系统版本或设备上保持标准输出。 */
    fun setBitPerfectEnabled(enabled: Boolean) = Unit

    /** 播放倍速缩放，取值 0.5f–3.0f；仅本地输出生效，网络投送由远端自行控制。 */
    fun setPlaybackSpeed(speed: Float) = Unit

    /** 跳过音频中部的静音区段，适用于听书与播客内容。 */
    fun setSilenceSkippingEnabled(enabled: Boolean) = Unit

    /** 按曲目的 Replay Gain 标签缩放播放音量；Bit-perfect 直通激活时不做处理。 */
    fun setVolumeNormalizationEnabled(enabled: Boolean) = Unit

    /** 网络投送时静默本机输出，避免本机与远端同时出声。 */
    fun setLocalSilent(silent: Boolean) = Unit

    /** 网络投送时覆盖输出状态；传 null 表示恢复本机输出状态。 */
    fun updateNetworkStatus(networkStatus: OutputStatus?) = Unit

    /** 增量调整队列顺序，不重建播放器队列、不打断当前播放。 */
    fun moveItem(from: Int, to: Int)

    fun removeItem(index: Int)

    fun insertItems(index: Int, tracks: List<Track>)

    fun appendItems(tracks: List<Track>)

    fun refreshArtwork(index: Int)

    fun addListener(listener: AudioOutputListener)

    fun removeListener(listener: AudioOutputListener)

    fun release()

}
