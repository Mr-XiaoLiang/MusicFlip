package com.lollipop.auditory.output

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 输出资源协调层：统一监听输出设备变化，避免本机输出、直通协商与网络状态各自注册重复监听。
 */
class ResourceCoordinator(context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val deviceListeners = CopyOnWriteArrayList<(List<AudioDeviceInfo>) -> Unit>()

    private val deviceFlow = MutableStateFlow<OutputDevice?>(null)
    val currentDevice: StateFlow<OutputDevice?> = deviceFlow.asStateFlow()

    private var started = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
            deviceListeners.toList().forEach { it(addedDevices?.toList().orEmpty()) }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
            deviceListeners.toList().forEach { it(removedDevices?.toList().orEmpty()) }
        }
    }

    fun start() {
        if (started) return
        started = true
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, null)
        }
        refresh()
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
        listeners.clear()
        deviceListeners.clear()
    }

    fun addChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun addDeviceChangeListener(listener: (List<AudioDeviceInfo>) -> Unit) {
        deviceListeners.add(listener)
    }

    fun removeDeviceChangeListener(listener: (List<AudioDeviceInfo>) -> Unit) {
        deviceListeners.remove(listener)
    }

    fun refresh() {
        val devices = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
        }.getOrDefault(emptyList())
        val device = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        deviceFlow.value = device?.let { info ->
            OutputDevice(
                id = "audio:${info.id}",
                name = info.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: typeLabel(info.type),
                kind = kindOf(info.type),
            )
        }
        listeners.toList().forEach { it() }
    }

    private fun kindOf(type: Int): OutputDeviceKind = when (type) {
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> OutputDeviceKind.USB
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> OutputDeviceKind.BLUETOOTH
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL -> OutputDeviceKind.WIRED
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputDeviceKind.BUILTIN
        else -> OutputDeviceKind.UNKNOWN
    }

    private fun typeLabel(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Audio"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Audio"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in Speaker"
        else -> "Audio Output"
    }

}
