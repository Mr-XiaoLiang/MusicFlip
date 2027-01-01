package com.lollipop.auditory.output

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.lollipop.auditory.library.Track
import com.lollipop.common.tools.LLog.Companion.registerLog
import java.util.concurrent.Executor

/**
 * 系统官方支持的直通方案：Android 14+ 的偏好混音属性（preferred mixer attributes）。
 * 仅 USB 设备、设备声明 BIT_PERFECT 且格式匹配时启用；包含设备插拔重协商与系统回收监听。
 */
class SystemBitPerfectController(
    context: Context,
    private val onStateChanged: (active: Boolean, reason: OutputErrorCode?) -> Unit,
) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val log by lazy { registerLog() }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }

    private val mediaAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .build()

    private var activeDevice: AudioDeviceInfo? = null
    private var activeAttributes: AudioAttributes? = null
    private var active: Boolean = false
    private var currentTrack: Track? = null
    private var listenerRegistered = false
    private var preferredListener: AudioManager.OnPreferredMixerAttributesChangedListener? = null

    val isActive: Boolean get() = active

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            mainHandler.post { refreshCurrent() }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val removedActive = activeDevice != null && removedDevices?.any { it.id == activeDevice?.id } == true
            if (removedActive) {
                mainHandler.post {
                    fullClear()
                    onStateChanged(false, OutputErrorCode.DEVICE_UNAVAILABLE)
                    refreshCurrent()
                }
            } else {
                mainHandler.post { refreshCurrent() }
            }
        }
    }

    init {
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, mainHandler)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val listener = AudioManager.OnPreferredMixerAttributesChangedListener { _, device, mixerAttributes ->
                    mainHandler.post {
                        if (active && device.id == activeDevice?.id) {
                            val stillBitPerfect = mixerAttributes != null &&
                                mixerAttributes.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                            if (!stillBitPerfect) {
                                active = false
                                onStateChanged(false, OutputErrorCode.BIT_PERFECT_REVOKED)
                            }
                        }
                    }
                }
                audioManager?.addOnPreferredMixerAttributesChangedListener(mainExecutor, listener)
                preferredListener = listener
                listenerRegistered = true
            }
        }
    }

    /** 曲目或播放状态变化时重新协商；返回当前是否生效。 */
    fun applyForTrack(track: Track?): Boolean {
        currentTrack = track
        return refreshCurrent()
    }

    fun refreshCurrent(): Boolean {
        return refreshCurrentInternal()
    }

    private fun refreshCurrentInternal(): Boolean {
        val track = currentTrack
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            setState(false, OutputErrorCode.UNSUPPORTED_ROUTE)
            return false
        }
        if (track == null || track.sampleRate <= 0) {
            setState(false, OutputErrorCode.FORMAT_UNSUPPORTED)
            fullClear()
            return false
        }
        if (track.bitDepth > 16) {
            // 当前输出使用 ExoPlayer 默认 PCM 16-bit 通道；高位数源文件不满足直通格式匹配条件时明确回退
            setState(false, OutputErrorCode.FORMAT_UNSUPPORTED)
            fullClear()
            return false
        }
        val manager = audioManager
        if (manager == null) {
            setState(false, OutputErrorCode.UNSUPPORTED_ROUTE)
            return false
        }
        val device = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { candidate ->
                candidate.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    candidate.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
        }.getOrNull()
        if (device == null) {
            fullClear()
            setState(false, OutputErrorCode.DEVICE_UNAVAILABLE)
            return false
        }
        val supported = runCatching { manager.getSupportedMixerAttributes(device) }
            .getOrDefault(emptyList())
            .filterNotNull()
            .filter { attributes ->
                attributes.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    attributes.format.sampleRate == track.sampleRate &&
                    attributes.format.channelMask == AudioFormat.CHANNEL_OUT_STEREO
            }
        if (supported.isEmpty()) {
            fullClear()
            setState(false, OutputErrorCode.BIT_PERFECT_REJECTED)
            return false
        }
        val mixerAttributes = supported.firstOrNull { it.format.encoding == AudioFormat.ENCODING_PCM_16BIT }
            ?: return false
        val changed = activeDevice?.id != device.id || activeAttributes == null || !active
        if (!changed) return true
        fullClear()
        val applied = runCatching {
            manager.setPreferredMixerAttributes(mediaAttributes, device, mixerAttributes)
        }.getOrDefault(false)
        if (applied) {
            activeDevice = device
            activeAttributes = mediaAttributes
            active = true
            setState(true, null)
        } else {
            log.i("setPreferredMixerAttributes rejected for rate=${track.sampleRate}")
            setState(false, OutputErrorCode.BIT_PERFECT_REJECTED)
        }
        return applied
    }

    private fun setState(nextActive: Boolean, reason: OutputErrorCode?) {
        active = nextActive
        onStateChanged(nextActive, reason)
    }

    private fun fullClear() {
        active = false
        clearAttributes()
    }

    private fun clearAttributes() {
        val device = activeDevice
        val attributes = activeAttributes
        activeDevice = null
        activeAttributes = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        if (device == null || attributes == null) return
        runCatching {
            audioManager?.clearPreferredMixerAttributes(attributes, device)
        }
    }

    fun clear() {
        currentTrack = null
        fullClear()
        setState(false, null)
    }

    fun release() {
        clear()
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && listenerRegistered) {
            preferredListener?.let { listener ->
                runCatching { audioManager?.removeOnPreferredMixerAttributesChangedListener(listener) }
            }
            preferredListener = null
            listenerRegistered = false
        }
    }

    private fun encodingPriority(encoding: Int): Int = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> 0
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 1
        AudioFormat.ENCODING_PCM_FLOAT -> 2
        else -> 3
    }

}
