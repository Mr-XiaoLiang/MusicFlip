package com.lollipop.auditory.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import com.lollipop.common.tools.LLog.Companion.registerLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object CoverRepository {

    private const val THUMBNAIL_SIZE = 512
    private val log by lazy { registerLog() }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val cache = LruCache<String, Bitmap>(24)
    private val bytesCache = LruCache<String, ByteArray>(60)
    private val tasks = ConcurrentHashMap<String, Deferred<Bitmap?>>()
    private val activeFlows = ConcurrentHashMap<String, Flow<Bitmap?>>()

    fun cover(context: Context, track: Track): Flow<Bitmap?> {
        val key = track.artworkKey ?: return flowOf(null)
        cache.get(key)?.let { return flowOf(it) }
        return activeFlows.computeIfAbsent(key) { id ->
            flow {
                emit(executeLoad(context, id, track))
            }.shareIn(
                scope = scope,
                started = kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
                replay = 1,
            ).onCompletion { activeFlows.remove(id) }
        }
    }

    private suspend fun executeLoad(context: Context, key: String, track: Track): Bitmap? {
        val deferred = tasks.computeIfAbsent(key) {
            scope.async {
                val bitmap = loadThumbnail(context, track)
                if (bitmap != null) {
                    cache.put(key, bitmap)
                }
                bitmap
            }
        }
        // 清理必须发生在 computeIfAbsent 之外，否则任务同步完成时会在 map 计算中递归删除导致崩溃
        if (deferred.isCompleted) {
            tasks.remove(key, deferred)
        } else {
            deferred.invokeOnCompletion { tasks.remove(key, deferred) }
        }
        return withContext(NonCancellable) { deferred.await() }
    }

    suspend fun loadArtworkBytes(context: Context, track: Track, sizePx: Int = 256): ByteArray? {
        val artworkKey = track.artworkKey ?: return null
        val key = "$artworkKey@$sizePx"
        bytesCache.get(key)?.let { return it }
        val bitmap = executeLoad(context, artworkKey, track) ?: return null
        val bytes = withContext(Dispatchers.IO) {
            val scaled = if (bitmap.width > sizePx || bitmap.height > sizePx) {
                val scale = sizePx.toFloat() / maxOf(bitmap.width, bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            java.io.ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                out.toByteArray()
            }
        }
        if (bytes.isEmpty()) return null
        bytesCache.put(key, bytes)
        return bytes
    }

    private fun loadThumbnail(context: Context, track: Track): Bitmap? {
        val albumId = track.artworkKey?.removePrefix("local://album/")?.toLongOrNull()
        val uri = when (track.playback) {
            is PlaybackDescriptor.Local -> {
                if (albumId != null && albumId > 0L) {
                    ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)
                } else {
                    track.playback.uri
                }
            }

            is PlaybackDescriptor.Remote -> return null
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(THUMBNAIL_SIZE, THUMBNAIL_SIZE), null)
            } else {
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
        } catch (e: Throwable) {
            log.i("loadThumbnail: no artwork for ${track.id} (${e.javaClass.simpleName})")
            null
        }
    }

}
