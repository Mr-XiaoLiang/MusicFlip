package com.lollipop.auditory.data

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.KeyNotFoundException
import org.jaudiotagger.tag.TagOptionSingleton
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** 写入尝试结果；authorizationIntent 为系统针对该 URI 给出的可恢复授权请求。 */
data class TagUpdateResult(
    val success: Boolean,
    val authorizationIntent: PendingIntent? = null,
)

/**
 * 曲目信息编辑：Android 11+ 的 TITLE/ARTIST/ALBUM 是文件内嵌标签的索引列，
 * 只改 MediaStore 数据库可能被拒绝或被重扫覆盖，因此采用「规范 URI 授权 → 改写文件标签 → 重扫同步」。
 */
object TagEditor {

    private const val LOG_TAG = "TagEditor"
    private val AUTHORIZATION_RETRY_DELAYS_MS = longArrayOf(0L, 300L, 700L, 1500L)
    /** 超过该体积不做整文件复制改写，避免长时间占用与存储放大，由覆盖层保证界面一致。 */
    private const val MAX_EMBEDDED_EDIT_BYTES = 64L * 1024L * 1024L

    /** 返回曲目对应的 MediaStore 音频 URI；本地 MediaStore 曲目之外（视频、远程流）返回 null。 */
    fun mediaStoreUri(track: Track): Uri? {
        val playback = track.playback as? PlaybackDescriptor.Local ?: return null
        val uri = playback.uri
        // content://media/<volume>/audio/media/<id> 形式的音频路径
        val isAudioMedia = uri.authority == MediaStore.AUTHORITY &&
            uri.pathSegments.contains("audio") &&
            !uri.pathSegments.contains("video")
        return if (isAudioMedia) uri else null
    }

    /**
     * 将 content://media/external/audio/media/<id> 归一化为系统实际授予权限的卷 URI
     * （content://media/external_primary/audio/media/<id>），避免授权与写入的 URI 不一致。
     */
    fun canonicalUri(context: Context, track: Track): Uri? {
        val raw = mediaStoreUri(track) ?: return null
        val id = runCatching { ContentUris.parseId(raw) }.getOrNull() ?: return null
        val volume = when (raw.pathSegments.firstOrNull()) {
            "external", "external_primary", null -> MediaStore.VOLUME_EXTERNAL_PRIMARY
            else -> raw.pathSegments.first()
        }
        return ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(volume), id)
    }

    /** 是否需要向用户申请单条媒体的写入授权。 */
    fun needsWriteRequest(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !MediaStore.canManageMedia(context)
    }

    /** API 30+ 官方写入请求；API 29 及以下返回 null，走 RecoverableSecurityException 路径。 */
    fun createWriteRequestIntent(context: Context, track: Track): PendingIntent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uri = canonicalUri(context, track) ?: return null
        return runCatching {
            MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
        }.onFailure { error ->
            Log.w(LOG_TAG, "createWriteRequest failed for $uri", error)
        }.getOrNull()
    }

    /** 仅更新 MediaStore 索引列；系统要求可恢复授权时返回对应的 authorizationIntent。 */
    suspend fun updateWithAuthorization(
        context: Context,
        track: Track,
        title: String,
        artist: String,
        album: String,
    ): TagUpdateResult = withContext(Dispatchers.IO) {
        val uri = canonicalUri(context, track) ?: return@withContext TagUpdateResult(false)
        val values = ContentValues().apply {
            if (title.isNotBlank()) put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, album)
        }
        try {
            TagUpdateResult(context.contentResolver.update(uri, values, null, null) > 0)
        } catch (error: RecoverableSecurityException) {
            Log.w(LOG_TAG, "recoverable security exception for $uri")
            TagUpdateResult(false, error.userAction.actionIntent)
        } catch (error: SecurityException) {
            Log.w(LOG_TAG, "update failed for $uri", error)
            TagUpdateResult(false)
        }
    }

    /**
     * 用户点击允许后应用修改：MediaProvider 的 URI 授权需要一点时间生效，按退避间隔重试。
     * 优先改写文件内嵌标签并触发重扫，成功后同步数据库索引列；
     * 若文件标签库不支持该格式，则回退到仅更新 MediaStore 列。
     */
    /**
     * 用户点击允许后应用修改：先写入应用内持久化覆盖层保证界面立即生效，
     * 再尝试同步 MediaStore 索引列；对中小体积且非 WAV 文件，额外改写文件内嵌标签。
     */
    suspend fun applyAfterAuthorization(
        context: Context,
        track: Track,
        title: String,
        artist: String,
        album: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val uri = canonicalUri(context, track) ?: return@withContext false
        val mediaId = uri.lastPathSegment ?: return@withContext false
        saveOverride(context, mediaId, title, artist, album)
        val dataPath = queryDataPath(context, uri)
        val extension = extensionOf(dataPath, track.mimeType)
        val size = queryFileSize(context, uri)
        val canEditEmbedded = size in 1L..MAX_EMBEDDED_EDIT_BYTES && extension != "wav"
        var embeddedDone = false
        for (delayMs in AUTHORIZATION_RETRY_DELAYS_MS) {
            if (delayMs > 0L) delay(delayMs)
            updateWithAuthorization(context, track, title, artist, album)
            if (canEditEmbedded && !embeddedDone) {
                embeddedDone = writeEmbeddedTags(context, track, title, artist, album)
            }
            if (embeddedDone || !canEditEmbedded) break
        }
        Log.i(
            LOG_TAG,
            "edit applied for $uri, size=$size, ext=$extension, embedded=$embeddedDone",
        )
        true
    }

    private fun saveOverride(context: Context, mediaId: String, title: String, artist: String, album: String) {
        runCatching {
            com.lollipop.auditory.di.AppContainer.get().tagOverrides.put(
                mediaId,
                com.lollipop.auditory.data.store.TagOverrideStore.Override(
                    title = title,
                    artist = artist,
                    album = album,
                ),
            )
        }.onFailure { error ->
            Log.w(LOG_TAG, "saveOverride failed for $mediaId", error)
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    /** 经授权 URI 读取文件副本 → 改写内嵌标签 → 写回 URI → 触发媒体扫描。 */
    private fun writeEmbeddedTags(
        context: Context,
        track: Track,
        title: String,
        artist: String,
        album: String,
    ): Boolean {
        val uri = canonicalUri(context, track) ?: return false
        val dataPath = queryDataPath(context, uri)
        val extension = extensionOf(dataPath, track.mimeType)
        val cacheFile = File(context.cacheDir, "tag_edit_${track.id.hashCode()}.$extension")
        try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cacheFile).use { output -> input.copyTo(output) }
            } ?: return false
            if (copied <= 0L) {
                Log.w(LOG_TAG, "empty input for $uri, dataPath=$dataPath, mime=${track.mimeType}")
                return false
            }
            TagOptionSingleton.getInstance().isAndroid = true
            val audioFile = readAudioFile(cacheFile, extension)
            val tag = audioFile.tag ?: audioFile.createDefaultTag()
            setOrDelete(tag, FieldKey.TITLE, title)
            setOrDelete(tag, FieldKey.ARTIST, artist)
            setOrDelete(tag, FieldKey.ALBUM, album)
            audioFile.commit()
            if (!writeBackToUri(context, uri, cacheFile)) return false
            if (dataPath != null) {
                MediaScannerConnection.scanFile(context, arrayOf(dataPath), null, null)
            }
            Log.i(LOG_TAG, "embedded tags updated for $uri, size=$copied, ext=$extension")
            return true
        } catch (error: Throwable) {
            Log.w(LOG_TAG, "writeEmbeddedTags failed for $uri, dataPath=$dataPath, ext=$extension", error)
            return false
        } finally {
            cacheFile.delete()
        }
    }

    /** JAudioTagger 的 magic 检测不覆盖部分容器；按已知扩展名逐个尝试解析器。 */
    private fun readAudioFile(file: File, preferredExtension: String): org.jaudiotagger.audio.AudioFile {
        val candidates = buildList {
            add(preferredExtension)
            addAll(listOf("mp3", "flac", "m4a", "ogg", "wav", "aac", "wma"))
        }.distinct()
        var lastError: Throwable? = null
        for (ext in candidates) {
            runCatching { return AudioFileIO.readAs(file, ext) }
                .onFailure { lastError = it }
        }
        throw lastError ?: IllegalStateException("No audio reader available")
    }

    /** 经授权的 ParcelFileDescriptor 写回，兼容 openOutputStream 在部分 ROM 上返回只读的情况。 */
    private fun writeBackToUri(context: Context, uri: Uri, source: File): Boolean {
        for (mode in listOf("w", "rw", "rwt")) {
            val written = runCatching {
                val descriptor = context.contentResolver.openFileDescriptor(uri, mode) ?: return@runCatching false
                descriptor.use { pfd ->
                    FileOutputStream(pfd.fileDescriptor).use { output ->
                        FileInputStream(source).use { input -> input.copyTo(output) }
                        output.flush()
                        android.system.Os.ftruncate(pfd.fileDescriptor, source.length())
                    }
                }
                true
            }.onFailure { error ->
                Log.w(LOG_TAG, "openFileDescriptor($mode) failed for $uri", error)
            }.getOrDefault(false)
            if (written) return true
        }
        return false
    }

    private fun setOrDelete(tag: org.jaudiotagger.tag.Tag, key: FieldKey, value: String) {
        if (value.isBlank()) {
            runCatching { tag.deleteField(key) }
        } else {
            tag.setField(key, value)
        }
    }

    private fun extensionOf(dataPath: String?, mimeType: String): String {
        val fromPath = dataPath?.substringAfterLast('.', "")
            ?.takeIf { it.length in 2..5 && it.all { char -> char.isLetterOrDigit() } }
        if (!fromPath.isNullOrBlank()) return fromPath.lowercase()
        return when (mimeType.lowercase()) {
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            "audio/aac", "audio/aacp" -> "aac"
            "audio/x-ms-wma" -> "wma"
            "audio/opus" -> "opus"
            else -> "mp3"
        }
    }

    private fun queryDataPath(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

}
