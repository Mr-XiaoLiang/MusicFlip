package com.lollipop.auditory.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 本地歌词读取：优先内嵌歌词，其次同目录同名 .lrc 文件；按曲目 id 缓存。 */
object LyricsRepository {

    private val cache = object : LinkedHashMap<String, List<LyricLine>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>?): Boolean =
            size > 48
    }

    suspend fun load(context: Context, track: Track): List<LyricLine> {
        val playback = track.playback as? PlaybackDescriptor.Local ?: return emptyList()
        synchronized(cache) {
            cache[track.id]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val lines = resolve(context, playback)
            synchronized(cache) { cache[track.id] = lines }
            lines
        }
    }

    private fun resolve(context: Context, playback: PlaybackDescriptor.Local): List<LyricLine> {
        val uri = playback.uri
        var embedded: String? = null
        var dataPath: String? = null
        if (uri.authority == MediaStore.AUTHORITY && uri.pathSegments.size >= 2 &&
            uri.pathSegments[0] == "audio" && uri.pathSegments[1] == "media"
        ) {
            val id = uri.pathSegments[2].toLongOrNull() ?: return emptyList()
            try {
                context.contentResolver.query(
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                    arrayOf("lyrics", MediaStore.Audio.Media.DATA),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val lyricsIndex = cursor.getColumnIndex("lyrics")
                        val dataIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                        if (lyricsIndex >= 0) embedded = cursor.getString(lyricsIndex)
                        if (dataIndex >= 0) dataPath = cursor.getString(dataIndex)
                    }
                }
            } catch (_: SecurityException) {
                return emptyList()
            }
        }
        if (!embedded.isNullOrBlank()) {
            val parsed = LyricsParser.parse(embedded)
            if (parsed.isNotEmpty()) return parsed
        }
        val path = dataPath ?: uri.path.orEmpty()
        val audioFile = File(path)
        if (audioFile.name.isBlank() || audioFile.parentFile == null) return emptyList()
        val siblings = listOf(
            File(audioFile.parentFile, audioFile.nameWithoutExtension + ".lrc"),
            File(audioFile.parentFile, audioFile.nameWithoutExtension + ".LRC"),
        )
        siblings.firstOrNull { it.isFile && it.length() < 2 * 1024 * 1024 }?.let { file ->
            return runCatching { LyricsParser.parse(file.readText()) }.getOrDefault(emptyList())
        }
        return emptyList()
    }
}
