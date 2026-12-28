package com.lollipop.auditory.player.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OutputDeviceType {
    USB,
    BLUETOOTH,
    WIRED,
    BUILTIN,
    UNKNOWN,
}

data class AudioOutputInfo(
    val deviceName: String = "系统默认",
    val deviceType: OutputDeviceType = OutputDeviceType.UNKNOWN,
    val supportedSampleRates: List<Int> = emptyList(),
    val bitPerfectSupported: Boolean = false,
    val preferredMixerRates: List<Int> = emptyList(),
) {
    val summary: String
        get() = buildString {
            append(deviceName)
            if (supportedSampleRates.isNotEmpty()) {
                append(" · 支持 ")
                append(supportedSampleRates.sorted().joinToString("/") { "${it / 1000}k" })
            }
            if (bitPerfectSupported) {
                append(" · 原生直通")
            }
        }
}

val LocalAudioOutputMonitor = staticCompositionLocalOf<AudioOutputMonitor> {
    error("No AudioOutputMonitor provided")
}

class AudioOutputMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val infoFlow = MutableStateFlow(AudioOutputInfo())
    val info: StateFlow<AudioOutputInfo> = infoFlow.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    fun start() {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        refresh()
    }

    fun stop() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
    }

    fun refresh() {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val device = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

        if (device == null) {
            infoFlow.value = AudioOutputInfo()
            return
        }
        val type = when (device.type) {
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> OutputDeviceType.USB
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> OutputDeviceType.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> OutputDeviceType.WIRED
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputDeviceType.BUILTIN
            else -> OutputDeviceType.UNKNOWN
        }
        val rates = device.audioProfiles.flatMap { it.sampleRates.toList() }.distinct().sorted()
        val mixerRates = preferredMixerRates(device)
        val bitPerfect = mixerRates.isNotEmpty() && hasBitPerfectMixer(device)
        infoFlow.value = AudioOutputInfo(
            deviceName = device.productName?.toString().orIfBlank { type.name },
            deviceType = type,
            supportedSampleRates = rates,
            bitPerfectSupported = bitPerfect,
            preferredMixerRates = mixerRates,
        )
    }

    private fun preferredMixerRates(device: AudioDeviceInfo): List<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return emptyList()
        return runCatching {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .build()
            audioManager.getSupportedMixerAttributes(device)
                .mapNotNull { it?.format?.sampleRate }
                .distinct()
                .sorted()
        }.getOrDefault(emptyList())
    }

    private fun hasBitPerfectMixer(device: AudioDeviceInfo): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return runCatching {
            audioManager.getSupportedMixerAttributes(device).any { attributes ->
                attributes?.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            }
        }.getOrDefault(false)
    }

}

private fun String?.orIfBlank(default: () -> String): String =
    if (this.isNullOrBlank()) default() else this
