package com.lollipop.auditory.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.ReplayGain
import com.lollipop.auditory.library.Track
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 读取当前曲目的 Replay Gain 轨道增益标签（ID3 TXXX 与 Vorbis 注释），按曲目缓存。 */
object ReplayGainReader {

    private val cache = object : LinkedHashMap<String, Float?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float?>?): Boolean =
            size > 128
    }

    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    suspend fun readGainDb(context: Context, track: Track): Float? {
        val playback = track.playback as? PlaybackDescriptor.Local ?: return null
        synchronized(cache) { cache[track.id]?.let { return it } }
        val gain = withContext(Dispatchers.IO) {
            retrieveGain(context.applicationContext, playback.uri)
        }
        synchronized(cache) { cache[track.id] = gain }
        return gain
    }

    @OptIn(UnstableApi::class)
    private fun retrieveGain(context: Context, uri: Uri): Float? {
        return runCatching {
            val future = MetadataRetriever.retrieveMetadata(context, MediaItem.fromUri(uri))
            val trackGroups = future.get(10, TimeUnit.SECONDS) ?: return null
            for (i in 0 until trackGroups.length) {
                val group = trackGroups[i]
                for (j in 0 until group.length) {
                    val metadata = group.getFormat(j).metadata ?: continue
                    for (k in 0 until metadata.length()) {
                        val gain = when (val entry = metadata[k]) {
                            is VorbisComment -> ReplayGain.gainFromTags(listOf(entry.key to entry.value))
                            is TextInformationFrame -> {
                                if (entry.id.equals("TXXX", ignoreCase = true)) {
                                    ReplayGain.gainFromTags(listOf((entry.description ?: "") to entry.value))
                                } else {
                                    null
                                }
                            }
                            else -> null
                        }
                        if (gain != null) return gain
                    }
                }
            }
            null
        }.getOrNull()
    }

}
