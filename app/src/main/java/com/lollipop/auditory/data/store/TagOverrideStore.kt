package com.lollipop.auditory.data.store

import android.content.Context
import android.util.Base64
import com.lollipop.auditory.data.AudioInfo
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 曲目信息编辑的应用内持久化覆盖层。
 * Android 10+ 的 MediaStore 音频标签列由文件内嵌标签索引，部分容器（如 WAV）与 ROM
 * 不接受数据库列修改或不识别写入的标签块；覆盖层按 MediaStore 音频 ID 保存用户编辑结果，
 * 保证本应用界面与重启后一致，并随曲库快照自动传播到目录、歌单与播放队列。
 */
class TagOverrideStore(context: Context) {

    data class Override(
        val title: String,
        val artist: String,
        val album: String,
    )

    private val preferences = context.applicationContext
        .getSharedPreferences("musicflip_tag_overrides", Context.MODE_PRIVATE)
    private val cache = ConcurrentHashMap<String, Override>()
    private var loaded = false
    private val _revision = MutableStateFlow(0)
    /** 元数据编辑版本号；递增即表示当前页面所有曲目快照需要作废重组。 */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Synchronized
    fun get(mediaId: String): Override? {
        ensureLoaded()
        return cache[mediaId]
    }

    @Synchronized
    fun put(mediaId: String, override: Override) {
        ensureLoaded()
        cache[mediaId] = override
        preferences.edit().putString(mediaId, encode(override)).apply()
        _revision.value++
    }

    /** 曲库刷新完成后再次递增，触发 Room 快照驱动的页面重新订阅。 */
    fun invalidate() {
        _revision.value++
    }

    /** 将用户编辑结果应用到曲库查询出的 AudioInfo，返回全新实例。 */
    fun apply(info: AudioInfo): AudioInfo {
        val override = get(info.id.toString()) ?: return info
        return info.copy(
            audioTitle = override.title,
            artist = override.artist,
            album = override.album,
        )
    }

    /** 将用户编辑结果应用到按 Track.id 表示的本地音频快照。 */
    fun apply(track: com.lollipop.auditory.library.Track): com.lollipop.auditory.library.Track {
        if (!track.id.startsWith("local://")) return track
        val mediaId = track.id.removePrefix("local://")
        val override = get(mediaId) ?: return track
        return track.copy(
            title = override.title,
            artist = override.artist,
            album = override.album,
        )
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        preferences.all.forEach { (key, value) ->
            if (value is String) decode(value)?.let { cache[key] = it }
        }
    }

    private fun encode(override: Override): String {
        val raw = listOf(override.title, override.artist, override.album)
            .joinToString("\u001F") { it.replace("\u001F", "") }
        return Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun decode(encoded: String): Override? {
        return runCatching {
            val raw = String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)
            val parts = raw.split("\u001F")
            if (parts.size != 3) return null
            Override(parts[0], parts[1], parts[2])
        }.getOrNull()
    }

}
