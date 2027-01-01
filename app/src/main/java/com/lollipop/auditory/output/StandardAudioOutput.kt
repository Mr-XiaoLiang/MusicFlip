package com.lollipop.auditory.output

import android.content.Context
import android.media.AudioFormat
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
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.common.tools.LLog.Companion.registerLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 基于 Media3 ExoPlayer 的标准系统输出实现，同时承载系统偏好混音属性直通与网络投送静默。 */
@OptIn(UnstableApi::class)
class StandardAudioOutput(
    context: Context,
    fallbackReason: String? = null,
    private val resourceCoordinator: ResourceCoordinator? = null,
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

    private var offloadPreferenceEnabled = true
    private var gaplessPreferenceRequired = true
    @Volatile
    private var bitPerfectEnabled = false
    @Volatile
    private var localSilent = false
    @Volatile
    private var currentTrack: Track? = null
    @Volatile
    private var bitPerfectReason: OutputErrorCode? = null
    @Volatile
    private var networkOverride: OutputStatus? = null
    private val initialFallbackReason = fallbackReason

    private val bitPerfectController = SystemBitPerfectController(appContext) { active, reason ->
        bitPerfectReason = if (active) null else reason
        reapplyOffloadPreferences()
        updateVolume()
        publishStatus()
    }

    private val resourceChangeListener: () -> Unit = {
        if (!exoPlayer.isReleased) {
            bitPerfectController.refreshCurrent()
            publishStatus()
        }
    }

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
                applyBitPerfectForCurrentTrack()
                notifyState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                notifyState()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                notifyState()
            }
        })
        resourceCoordinator?.addChangeListener(resourceChangeListener)
        applyOffloadPreferences(true, true)
        publishStatus()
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
        refreshArtwork(exoPlayer.currentMediaItemIndex)
        applyBitPerfectForCurrentTrack()
        notifyState()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        exoPlayer.playWhenReady = playWhenReady
        applyBitPerfectForCurrentTrack()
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
        offloadPreferenceEnabled = enabled
        gaplessPreferenceRequired = gaplessRequired
        reapplyOffloadPreferences()
        publishStatus()
    }

    override fun setBitPerfectEnabled(enabled: Boolean) {
        bitPerfectEnabled = enabled
        bitPerfectReason = null
        applyBitPerfectForCurrentTrack()
        publishStatus()
    }

    override fun setLocalSilent(silent: Boolean) {
        localSilent = silent
        updateVolume()
    }

    override fun updateNetworkStatus(networkStatus: OutputStatus?) {
        networkOverride = networkStatus
        publishStatus()
    }

    private fun updateVolume() {
        if (exoPlayer.isReleased) return
        val volume = if (localSilent) 0f else if (bitPerfectController.isActive) 1f else 1f
        if (exoPlayer.volume != volume) exoPlayer.volume = volume
    }

    private fun applyBitPerfectForCurrentTrack() {
        if (exoPlayer.isReleased) return
        val track = exoPlayer.currentMediaItem?.let { audioServiceLevelTrack(it) }
        currentTrack = track
        val shouldApply = bitPerfectEnabled && exoPlayer.playWhenReady && !localSilent
        if (shouldApply) {
            bitPerfectController.applyForTrack(track)
        } else {
            bitPerfectController.clear()
        }
        reapplyOffloadPreferences()
        updateVolume()
        publishStatus()
    }

    private fun reapplyOffloadPreferences() {
        if (exoPlayer.isReleased) return
        val effectiveEnabled = offloadPreferenceEnabled && !bitPerfectController.isActive
        applyOffloadPreferences(effectiveEnabled, gaplessPreferenceRequired)
    }

    private fun publishStatus() {
        if (exoPlayer.isReleased) return
        val override = networkOverride
        if (override != null) {
            if (statusFlow.value != override) statusFlow.value = override
            return
        }
        val coordinatorDevice = resourceCoordinator?.currentDevice?.value
        val active = bitPerfectController.isActive
        val track = currentTrack
        val format = if (active && track != null) {
            OutputFormat(
                encoding = "PCM_16BIT",
                sampleRate = track.sampleRate,
                bitDepth = 16,
                channels = 2,
            )
        } else {
            null
        }
        val next = OutputStatus(
            route = if (active) OutputRouteKind.BIT_PERFECT else OutputRouteKind.STANDARD,
            protocol = null,
            device = coordinatorDevice,
            capabilities = statusFlow.value.capabilities,
            negotiatedFormat = format,
            actualSampleRate = if (active) track?.sampleRate ?: 0 else 0,
            actualBitDepth = if (active) track?.bitDepth ?: 0 else 0,
            bitPerfectActive = active,
            offloadActive = false,
            connectionState = OutputConnectionState.READY,
            fallbackReason = when {
                active -> null
                bitPerfectEnabled && bitPerfectReason != null -> bitPerfectReason?.name
                else -> initialFallbackReason
            },
            errorCode = if (!active && bitPerfectEnabled) bitPerfectReason else null,
        )
        if (statusFlow.value != next) statusFlow.value = next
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
        resourceCoordinator?.removeChangeListener(resourceChangeListener)
        bitPerfectController.release()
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
        AppContainer.get().playbackState.catalog.value[item.mediaId]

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
