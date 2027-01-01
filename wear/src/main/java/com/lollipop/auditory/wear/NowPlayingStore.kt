package com.lollipop.auditory.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** 手表端共享的播放态快照解析与 DataClient 读取封装。 */
object NowPlayingStore {

    data class NowPlaying(
        val trackId: String = "",
        val title: String = "",
        val artist: String = "",
        val isPlaying: Boolean = false,
    ) {
        val hasContent: Boolean get() = title.isNotBlank()
    }

    const val DATA_PATH = "/musicflip/now_playing"
    private const val KEY_TRACK_ID = "track_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_IS_PLAYING = "is_playing"

    fun parse(dataMap: DataMap): NowPlaying {
        return NowPlaying(
            trackId = dataMap.getString(KEY_TRACK_ID).orEmpty(),
            title = dataMap.getString(KEY_TITLE).orEmpty(),
            artist = dataMap.getString(KEY_ARTIST).orEmpty(),
            isPlaying = dataMap.getBoolean(KEY_IS_PLAYING, false),
        )
    }

    /** 读取手机端最近一次写入的播放态快照；无数据或未连接时返回空快照。 */
    suspend fun current(context: Context): NowPlaying = withContext(Dispatchers.IO) {
        runCatching {
            val client = Wearable.getDataClient(context)
            val buffer = client.getDataItems(Uri.parse("wear://*$DATA_PATH")).await()
            try {
                val item = buffer.firstOrNull() ?: return@runCatching NowPlaying()
                parse(DataMapItem.fromDataItem(item).dataMap)
            } finally {
                buffer.release()
            }
        }.getOrDefault(NowPlaying())
    }

}

/** 手表端向手机端发送播放控制命令；返回是否至少送达一个节点。 */
object WearCommands {

    const val MESSAGE_PATH = "/musicflip/cmd"
    const val CMD_TOGGLE = "toggle"
    const val CMD_NEXT = "next"
    const val CMD_PREVIOUS = "previous"

    suspend fun send(context: Context, command: String): Boolean {
        return withContext(Dispatchers.IO) {
            runCatching {
                val client = Wearable.getMessageClient(context)
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                var delivered = false
                for (node in nodes) {
                    client.sendMessage(node.id, MESSAGE_PATH, command.toByteArray(Charsets.UTF_8))
                    delivered = true
                }
                delivered
            }.getOrDefault(false)
        }
    }

}
