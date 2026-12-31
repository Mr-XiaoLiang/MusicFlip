package com.lollipop.auditory.output

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import com.lollipop.common.tools.LLog.Companion.registerLog

/**
 * 系统官方支持的标准直通方案：Android 14+ 的偏好混音属性（preferred mixer attributes）。
 * 仅在 USB 输出设备明确支持 BIT_PERFECT 混音行为且提供与当前曲目采样率匹配的格式时启用；
 * 其他设备或版本保持系统默认混音，不修改播放链路。
 */
class SystemBitPerfectController(context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val log by lazy { registerLog() }

    private val mediaAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .build()

    private var activeDevice: AudioDeviceInfo? = null
    private var activeAttributes: AudioAttributes? = null
    private var active: Boolean = false

    val isActive: Boolean get() = active

    /** 按曲目采样率设置系统偏好混音属性；返回是否启用成功。 */
    fun applyForTrack(sampleRate: Int): Boolean {
        clear()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (sampleRate <= 0) return false
        val manager = audioManager ?: return false
        val device = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { device ->
                device.type == AudioDeviceInfo.TYPE_USB_DEVICE || device.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
        }.getOrNull() ?: return false
        val supported = runCatching { manager.getSupportedMixerAttributes(device) }
            .getOrDefault(emptyList())
            .filterNotNull()
            .filter { attributes ->
                attributes.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    attributes.format.sampleRate == sampleRate &&
                    attributes.format.channelMask == AudioFormat.CHANNEL_OUT_STEREO
            }
        val mixerAttributes = supported.minByOrNull { encodingPriority(it.format.encoding) } ?: return false
        val applied = runCatching {
            manager.setPreferredMixerAttributes(mediaAttributes, device, mixerAttributes)
        }.getOrDefault(false)
        if (applied) {
            activeDevice = device
            activeAttributes = mediaAttributes
            active = true
        } else {
            log.i("setPreferredMixerAttributes rejected for rate=$sampleRate")
        }
        return applied
    }

    fun clear() {
        val device = activeDevice
        val attributes = activeAttributes
        activeDevice = null
        activeAttributes = null
        active = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        if (device == null || attributes == null) return
        runCatching {
            audioManager?.clearPreferredMixerAttributes(attributes, device)
        }
    }

    private fun encodingPriority(encoding: Int): Int = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> 0
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 1
        AudioFormat.ENCODING_PCM_FLOAT -> 2
        else -> 3
    }

}
