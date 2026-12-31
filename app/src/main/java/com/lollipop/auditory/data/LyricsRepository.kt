package com.lollipop.auditory.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.extractor.metadata.id3.CommentFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 本地歌词读取，按「内嵌标签 → 同目录 .lrc（直接路径 / MediaStore / SAF 授权目录）」顺序解析。
 * 分区存储下同目录 .lrc 无法通过文件路径直接读取，因此优先使用用户在设置中选择的 SAF 目录树。
 */
object LyricsRepository {

    private val cache = object : LinkedHashMap<String, List<LyricLine>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>?): Boolean =
            size > 48
    }

    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    suspend fun load(context: Context, track: Track, treeUri: String = ""): List<LyricLine> {
        val playback = track.playback as? PlaybackDescriptor.Local ?: return emptyList()
        val cacheKey = "${track.id}|$treeUri"
        synchronized(cache) {
            cache[cacheKey]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val lines = resolve(context.applicationContext, playback, treeUri)
            synchronized(cache) { cache[cacheKey] = lines }
            lines
        }
    }

    private fun resolve(
        context: Context,
        playback: PlaybackDescriptor.Local,
        treeUri: String,
    ): List<LyricLine> {
        val embedded = readEmbeddedLyrics(context, playback.uri)
        if (embedded != null) {
            val parsed = LyricsParser.parse(embedded)
            if (parsed.isNotEmpty()) return parsed
        }
        val dataPath = queryAudioPath(context, playback.uri)
        val fileName = resolveAudioFileName(dataPath, playback.uri)
        if (fileName.isBlank()) return emptyList()
        val baseName = fileName.substringBeforeLast('.', fileName)

        // 旧版本或已拥有文件访问权限时，直接读取同目录文件
        sidecarFromFile(dataPath, baseName)?.let { return it }
        // MediaStore 允许访问的歌词文件
        sidecarFromMediaStore(context, baseName)?.let { return it }
        // 分区存储下市场通用做法：用户通过 SAF 授权目录，按文件名查找 .lrc
        if (treeUri.isNotBlank()) {
            sidecarFromTree(context, treeUri, baseName)?.let { return it }
        }
        return emptyList()
    }

    @OptIn(UnstableApi::class)
    private fun readEmbeddedLyrics(context: Context, uri: Uri): String? {
        return runCatching {
            val future = MetadataRetriever.retrieveMetadata(context, MediaItem.fromUri(uri))
            val trackGroups = future.get(10, TimeUnit.SECONDS) ?: return null
            for (i in 0 until trackGroups.length) {
                val group = trackGroups[i]
                for (j in 0 until group.length) {
                    val metadata = group.getFormat(j).metadata ?: continue
                    for (k in 0 until metadata.length()) {
                        val text = when (val entry = metadata[k]) {
                            is CommentFrame -> if (entry.id == "USLT") entry.text else null
                            is VorbisComment -> if (entry.key.lowercase() in LYRICS_KEYS) entry.value else null
                            is TextInformationFrame -> if (entry.id.equals("USLT", true) || entry.id.equals("LYRICS", true)) {
                                entry.value
                            } else {
                                null
                            }
                            else -> null
                        }
                        if (!text.isNullOrBlank()) return text
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun queryAudioPath(context: Context, uri: Uri): String? {
        if (uri.authority != MediaStore.AUTHORITY || uri.pathSegments.size < 3 ||
            uri.pathSegments[0] != "audio" || uri.pathSegments[1] != "media"
        ) {
            return null
        }
        val id = uri.pathSegments[2].toLongOrNull() ?: return null
        return runCatching {
            context.contentResolver.query(
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun resolveAudioFileName(dataPath: String?, uri: Uri): String {
        if (!dataPath.isNullOrBlank()) {
            val name = File(dataPath).name
            if (name.isNotBlank()) return name
        }
        return uri.lastPathSegment.orEmpty()
    }

    private fun sidecarFromFile(dataPath: String?, baseName: String): List<LyricLine>? {
        if (dataPath.isNullOrBlank()) return null
        val audioFile = File(dataPath)
        val parent = audioFile.parentFile ?: return null
        val candidates = listOf(".lrc", ".LRC", ".Lrc").map { File(parent, baseName + it) }
        val file = candidates.firstOrNull { it.isFile && it.length() < MAX_LYRICS_BYTES } ?: return null
        return runCatching { LyricsParser.parse(file.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun sidecarFromMediaStore(context: Context, baseName: String): List<LyricLine>? {
        return runCatching {
            val names = listOf("$baseName.lrc", "$baseName.LRC")
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} IN (?, ?)"
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
                selection,
                names.toTypedArray(),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val fileUri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id)
                    val text = context.contentResolver.openInputStream(fileUri)?.bufferedReader()?.use { it.readText() }
                    val parsed = text?.let { LyricsParser.parse(it) }.orEmpty()
                    if (parsed.isNotEmpty()) return parsed
                }
            }
            null
        }.getOrNull()
    }

    private fun sidecarFromTree(context: Context, treeUriString: String, baseName: String): List<LyricLine>? {
        return runCatching {
            val treeUri = Uri.parse(treeUriString)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            )
            val expected = setOf("$baseName.lrc".lowercase(), "$baseName.LRC".lowercase())
            val matches = mutableListOf<Uri>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    if (name.lowercase() in expected) {
                        matches.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
            for (uri in matches) {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                val parsed = text?.let { LyricsParser.parse(it) }.orEmpty()
                if (parsed.isNotEmpty()) return parsed
            }
            null
        }.getOrNull()
    }

    private val LYRICS_KEYS = setOf("lyrics", "unsyncedlyrics", "unsynced lyrics", "syncedlyrics")

    private const val MAX_LYRICS_BYTES = 2L * 1024 * 1024

}
