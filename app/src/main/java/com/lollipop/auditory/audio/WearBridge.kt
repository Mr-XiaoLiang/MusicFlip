package com.lollipop.auditory.audio

import android.content.Context
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.lollipop.auditory.player.state.PlayerState

/**
 * 手机端与手表端的 Data Layer 桥接：
 * 向手表推送当前曲目与播放状态快照，接收手表端发来的播放控制命令。
 */
class WearBridge(context: Context) {

    companion object {
        const val DATA_PATH = "/musicflip/now_playing"
        const val MESSAGE_PATH = "/musicflip/cmd"
        const val CMD_TOGGLE = "toggle"
        const val CMD_NEXT = "next"
        const val CMD_PREVIOUS = "previous"

        private const val KEY_TRACK_ID = "track_id"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_IS_PLAYING = "is_playing"
    }

    private val appContext = context.applicationContext
    private val messageClient = Wearable.getMessageClient(appContext)
    private val dataClient = Wearable.getDataClient(appContext)
    private var lastSignature: String? = null

    /** 手表端命令回调；在 message listener 线程回调，使用方需自行切换线程。 */
    var onCommand: ((String) -> Unit)? = null

    private val messageListener = MessageClient.OnMessageReceivedListener { event: MessageEvent ->
        if (event.path != MESSAGE_PATH) return@OnMessageReceivedListener
        val command = String(event.data, Charsets.UTF_8)
        if (command.isNotBlank()) {
            onCommand?.invoke(command)
        }
    }

    fun start() {
        messageClient.addListener(messageListener)
    }

    fun stop() {
        messageClient.removeListener(messageListener)
    }

    /** 曲目或播放状态变化时写入一次播放态快照；无曲目时不清理旧数据，手表端按内容为空判断。 */
    fun publishNowPlaying(state: PlayerState) {
        val track = state.currentTrack ?: return
        val signature = "${track.id}|${state.isPlaying}"
        if (signature == lastSignature) return
        lastSignature = signature
        val request = PutDataMapRequest.create(DATA_PATH).apply {
            dataMap.putString(KEY_TRACK_ID, track.id)
            dataMap.putString(KEY_TITLE, track.displayName)
            dataMap.putString(KEY_ARTIST, track.artist)
            dataMap.putBoolean(KEY_IS_PLAYING, state.isPlaying)
        }.asPutDataRequest()
        runCatching { dataClient.putDataItem(request) }
    }

}
