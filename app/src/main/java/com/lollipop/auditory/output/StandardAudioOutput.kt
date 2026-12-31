package com.lollipop.auditory.output

import android.content.Context
import android.os.HandlerThread
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.lollipop.auditory.audio.AudioEventObserver
import com.lollipop.auditory.audio.AudioListener
import com.lollipop.auditory.audio.AudioServiceHelper
import com.lollipop.auditory.data.CoverRepository
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.common.tools.LLog.Companion.registerLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 基于 Media3 ExoPlayer 的标准系统输出实现，同时作为其他输出通路的兜底。 */
@OptIn(UnstableApi::class)
class StandardAudioOutput(
    context: Context,
    fallbackReason: String? = null,
) : AudioOutput {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val log = registerLog()

    private val playbackThread = HandlerThread("MusicFlipPlayback").apply { start() }
    private val exoPlayer = ExoPlayer.Builder(appContext)
        .setPlaybackLooper(playbackThread.looper)
        .build()
        .apply {
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }

    private val statusFlow = MutableStateFlow(
        OutputStatus(route = OutputRouteKind.STANDARD, fallbackReason = fallbackReason),
    )
    private val stateFlow = MutableStateFlow(AudioOutputState())
    private val listeners = mutableListOf<AudioOutputListener>()

    private val bitPerfectController = SystemBitPerfectController(appContext)
    @Volatile
    private var bitPerfectEnabled = false

    private val eventObserver = AudioEventObserver(::requestPosition).apply {
        updateInterval = 500L
        add(object : AudioListener {
            override fun onAudioProgress(position: Long) {
                notifyProgress(position)
            }
        })
    }

    init {
        exoPlayer.addListener(eventObserver.playerListener)
        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshArtwork(exoPlayer.currentMediaItemIndex)
                applyBitPerfectForCurrentTrack()
                notifyState()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                notifyState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                notifyState()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                notifyState()
            }
        })
        applyOffloadPreferences(enabled = true, gaplessRequired = true)
    }

    override val status: StateFlow<OutputStatus> = statusFlow.asStateFlow()

    override val state: AudioOutputState get() = stateFlow.value

    override val currentPosition: Long get() = requestPosition()

    override val sessionPlayer: Player get() = exoPlayer

    override val mediaItemCount: Int get() = exoPlayer.mediaItemCount

    override fun applyQueue(
        queue: PlayQueue,
        startIndex: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
    ) {
        val items = queue.tracks.map(AudioServiceHelper::toMediaItem)
        val targetIndex = startIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0))
        exoPlayer.setMediaItems(items, targetIndex, startPositionMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = playWhenReady
        notifyState()
        refreshArtwork(exoPlayer.currentMediaItemIndex)
        applyBitPerfectForCurrentTrack()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        exoPlayer.playWhenReady = playWhenReady
        notifyState()
    }

    override fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        notifyState()
    }

    override fun selectIndex(index: Int, positionMs: Long) {
        if (index in 0 until exoPlayer.mediaItemCount) {
            exoPlayer.seekTo(index, positionMs)
            applyBitPerfectForCurrentTrack()
            notifyState()
        }
    }

    override fun seekToNext() {
        exoPlayer.seekToNext()
    }

    override fun seekToPrevious() {
        exoPlayer.seekToPrevious()
    }

    override fun moveItem(from: Int, to: Int) {
        if (from !in 0 until exoPlayer.mediaItemCount || to !in 0 until exoPlayer.mediaItemCount || from == to) return
        exoPlayer.moveMediaItem(from, to)
        notifyState()
    }

    override fun removeItem(index: Int) {
        if (index !in 0 until exoPlayer.mediaItemCount) return
        exoPlayer.removeMediaItem(index)
        notifyState()
    }

    override fun insertItems(index: Int, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val items = tracks.map(AudioServiceHelper::toMediaItem)
        val target = index.coerceIn(0, exoPlayer.mediaItemCount)
        exoPlayer.addMediaItems(target, items)
        notifyState()
    }

    override fun appendItems(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val items = tracks.map(AudioServiceHelper::toMediaItem)
        exoPlayer.addMediaItems(items)
        notifyState()
    }

    override fun setOffloadPreferences(enabled: Boolean, gaplessRequired: Boolean) {
        if (exoPlayer.isReleased) return
        applyOffloadPreferences(enabled, gaplessRequired)
    }

    override fun setBitPerfectEnabled(enabled: Boolean) {
        bitPerfectEnabled = enabled
        applyBitPerfectForCurrentTrack()
    }

    private fun applyBitPerfectForCurrentTrack() {
        if (exoPlayer.isReleased) return
        val track = exoPlayer.currentMediaItem?.let { audioServiceLevelTrack(it) }
        val applied = if (bitPerfectEnabled) {
            bitPerfectController.applyForTrack(track?.sampleRate ?: 0)
        } else {
            bitPerfectController.clear()
            false
        }
        val current = statusFlow.value
        val next = current.copy(
            bitPerfectActive = applied,
            actualSampleRate = if (applied) track?.sampleRate ?: 0 else 0,
        )
        if (next != current) statusFlow.value = next
    }

    override fun refreshArtwork(index: Int) {
        if (index !in 0 until exoPlayer.mediaItemCount) return
        val item = exoPlayer.getMediaItemAt(index)
        if (item.mediaMetadata.artworkData != null) return
        val track = audioServiceLevelTrack(item) ?: return
        scope.launch {
            val bytes = CoverRepository.loadArtworkBytes(appContext, track) ?: return@launch
            withContext(Dispatchers.Main) {
                if (exoPlayer.isReleased) return@withContext
                if (index !in 0 until exoPlayer.mediaItemCount) return@withContext
                val current = exoPlayer.getMediaItemAt(index)
                if (current.mediaId != item.mediaId || current.mediaMetadata.artworkData != null) {
                    return@withContext
                }
                val metadata = current.mediaMetadata.buildUpon()
                    .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    .build()
                exoPlayer.replaceMediaItem(index, current.buildUpon().setMediaMetadata(metadata).build())
                log.i("refreshArtwork: ${item.mediaId} bytes=${bytes.size}")
            }
        }
    }

    override fun addListener(listener: AudioOutputListener) {
        listeners.add(listener)
    }

    override fun removeListener(listener: AudioOutputListener) {
        listeners.remove(listener)
    }

    override fun release() {
        listeners.clear()
        bitPerfectController.clear()
        scope.cancel()
        exoPlayer.release()
        playbackThread.quitSafely()
    }

    fun requestPosition(): Long {
        return try {
            if (exoPlayer.isReleased) return 0L
            if (exoPlayer.availableCommands.contains(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)) {
                exoPlayer.currentPosition
            } else {
                0L
            }
        } catch (e: Throwable) {
            log.e("requestPosition", e)
            0L
        }
    }

    private fun applyOffloadPreferences(enabled: Boolean, gaplessRequired: Boolean) {
        val mode = if (enabled) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val preferences = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(mode)
            .setIsGaplessSupportRequired(gaplessRequired)
            .build()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(preferences)
            .build()
    }

    private fun audioServiceLevelTrack(item: MediaItem) =
        com.lollipop.auditory.di.AppContainer.get().playbackState.catalog.value[item.mediaId]

    private fun notifyState() {
        val next = AudioOutputState(
            currentIndex = exoPlayer.currentMediaItemIndex.coerceAtLeast(0),
            isPlaying = exoPlayer.isPlaying,
            durationMs = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            playbackState = exoPlayer.playbackState,
        )
        stateFlow.value = next
        listeners.toList().forEach { it.onStateChanged(next) }
    }

    private fun notifyProgress(positionMs: Long) {
        listeners.toList().forEach { it.onProgressChanged(positionMs) }
    }

}
