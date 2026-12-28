package com.lollipop.auditory.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.HandlerThread
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.lollipop.auditory.R
import com.lollipop.auditory.data.CoverRepository
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.player.state.PlayerCommands
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.player.state.PlayerStateRepository
import com.lollipop.common.tools.LLog.Companion.registerLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

class AudioService : MediaSessionService() {

    companion object {
        const val ACTION_PLAY_MUSIC = "ACTION_PLAY_MUSIC"
        const val MUSIC_PLAYBACK_CHANNEL = "MUSIC_PLAYBACK_CHANNEL"
        const val MUSIC_FOREGROUND_CHANNEL = "MUSIC_FOREGROUND_CHANNEL"
        const val EMPTY_NOTIFICATION_ID = 233
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private var playbackThread: HandlerThread? = null

    private var queueMeta = PlayQueue("local/all", "Local")
    private var originalItems: List<MediaItem> = emptyList()
    private var playMode: PlayMode = PlayMode.SEQUENTIAL
    private var gaplessOffloadEnabled: Boolean = true
    private var offloadEnabled: Boolean = true

    private val audioEventObserver = AudioEventObserver(::requestCurrentPosition).apply {
        updateInterval = 500L
        add(object : AudioListener {
            override fun onAudioProgress(position: Long) {
                publishState(position)
            }

            override fun onPlay() {
                updateForegroundNotification()
                publishState()
            }

            override fun onPause() {
                publishState()
            }
        })
    }

    private val log = registerLog()

    override fun onCreate() {
        super.onCreate()
        createPlayer()
        createNotificationChannel()
        PlayerStateRepository.onCatalogUpdated = { publishState() }
    }

    @OptIn(UnstableApi::class)
    private fun requestCurrentPosition(): Long {
        return try {
            val p = player ?: return 0L
            if (p.isReleased) return 0L
            if (p.availableCommands.contains(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)) {
                p.currentPosition
            } else {
                0L
            }
        } catch (e: Throwable) {
            log.e("fetchCurrentProgress", e)
            0L
        }
    }

    @OptIn(UnstableApi::class)
    private fun createPlayer() {
        val thread = HandlerThread("MusicFlipPlayback").apply { start() }
        playbackThread = thread
        val exoPlayer = ExoPlayer.Builder(this)
            .setPlaybackLooper(thread.looper)
            .build()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, true)
            .build()
        exoPlayer.addListener(audioEventObserver.playerListener)
        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                attachArtwork(exoPlayer, exoPlayer.currentMediaItemIndex)
                publishState()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                publishState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                publishState()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                publishState()
            }
        })
        applyOffloadPreferences(exoPlayer)
        player = exoPlayer
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setCallback(SessionCallback())
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun applyOffloadPreferences(exoPlayer: ExoPlayer) {
        val mode = if (offloadEnabled) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val preferences = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(mode)
            .setIsGaplessSupportRequired(gaplessOffloadEnabled)
            .build()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(preferences)
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun createNotificationChannel() {
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MUSIC_PLAYBACK_CHANNEL)
            .setChannelName(R.string.notification_channel_playback)
            .build()
        setMediaNotificationProvider(notificationProvider)
    }

    private fun updateForegroundNotification() {
        val session = mediaSession
        if (session?.player?.isPlaying == true) {
            getSystemService(NotificationManager::class.java).cancel(EMPTY_NOTIFICATION_ID)
            return
        }
        NotificationChannel(
            MUSIC_FOREGROUND_CHANNEL,
            getString(R.string.notification_channel_foreground),
            NotificationManager.IMPORTANCE_LOW,
        ).also {
            getSystemService(NotificationManager::class.java).createNotificationChannel(it)
        }
        val placeholderNotification = NotificationCompat.Builder(this, MUSIC_FOREGROUND_CHANNEL)
            .setSmallIcon(R.drawable.play_arrow_24)
            .setContentTitle(getString(R.string.app_name))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                EMPTY_NOTIFICATION_ID,
                placeholderNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(EMPTY_NOTIFICATION_ID, placeholderNotification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        updateForegroundNotification()
        return START_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommandsBuilder = SessionCommands.Builder()
            PlayerCommands.all().forEach { sessionCommandsBuilder.add(it) }
            val sessionCommands = sessionCommandsBuilder.build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            command: SessionCommand,
            args: android.os.Bundle,
        ): ListenableFuture<SessionResult> {
            handleCustomCommand(command, args)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    @OptIn(UnstableApi::class)
    private fun handleCustomCommand(command: SessionCommand, args: android.os.Bundle) {
        val p = player ?: return
        when (command.customAction) {
            PlayerCommands.SET_QUEUE.customAction -> {
                queueMeta = PlayQueue(
                    id = args.getString(PlayerCommands.ARG_QUEUE_ID).orEmpty(),
                    title = args.getString(PlayerCommands.ARG_QUEUE_TITLE).orEmpty(),
                    subtitle = args.getString(PlayerCommands.ARG_QUEUE_SUBTITLE).orEmpty(),
                    tracks = buildList {
                        repeat(p.mediaItemCount) { addAll(listOfNotNull(resolveTrack(p.getMediaItemAt(it).mediaId))) }
                    },
                )
                originalItems = buildList { repeat(p.mediaItemCount) { add(p.getMediaItemAt(it)) } }
                attachArtwork(p, p.currentMediaItemIndex)
                publishState()
            }

            PlayerCommands.PLAY_INDEX.customAction -> {
                val index = args.getInt(PlayerCommands.ARG_INDEX, -1)
                if (index in 0 until p.mediaItemCount) {
                    p.seekTo(index, 0L)
                    p.play()
                }
            }

            PlayerCommands.SET_PLAY_MODE.customAction -> {
                val modeName = args.getString(PlayerCommands.ARG_MODE)
                val mode = runCatching { PlayMode.valueOf(modeName.orEmpty()) }.getOrNull() ?: return
                setPlayMode(p, mode)
            }

            PlayerCommands.MOVE_QUEUE_ITEM.customAction -> {
                val from = args.getInt(PlayerCommands.ARG_FROM, -1)
                val to = args.getInt(PlayerCommands.ARG_TO, -1)
                moveQueueItem(p, from, to)
            }

            PlayerCommands.REMOVE_QUEUE_ITEM.customAction -> {
                val index = args.getInt(PlayerCommands.ARG_INDEX, -1)
                removeQueueItem(p, index)
            }

            PlayerCommands.SET_GAPLESS_OFFLOAD.customAction -> {
                gaplessOffloadEnabled = args.getBoolean(PlayerCommands.ARG_ENABLED, true)
                applyOffloadPreferences(p)
                publishState()
            }

            PlayerCommands.SET_OFFLOAD.customAction -> {
                offloadEnabled = args.getBoolean(PlayerCommands.ARG_ENABLED, true)
                applyOffloadPreferences(p)
                publishState()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun setPlayMode(p: ExoPlayer, mode: PlayMode) {
        val currentId = p.currentMediaItem?.mediaId
        playMode = mode
        p.repeatMode = when (mode) {
            PlayMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            PlayMode.REPEAT_ALL -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        val items = if (mode == PlayMode.SHUFFLE) {
            if (originalItems.isEmpty()) {
                originalItems = buildList { repeat(p.mediaItemCount) { add(p.getMediaItemAt(it)) } }
            }
            shuffled(originalItems)
        } else {
            originalItems
        }
        val targetIndex = items.indexOfFirst { it.mediaId == currentId }.coerceAtLeast(0)
        if (items.isNotEmpty()) {
            p.setMediaItems(items, minOf(targetIndex, items.lastIndex), p.currentPosition)
        }
        publishState()
    }

    private fun shuffled(items: List<MediaItem>): List<MediaItem> {
        if (items.size <= 1) return items
        val result = items.toMutableList()
        val random = Random(System.currentTimeMillis())
        for (i in result.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }
        // 避免随机后首曲恰好与原顺序相同
        if (result.first().mediaId == items.first().mediaId && result.size > 1) {
            val tmp = result[0]
            result[0] = result[1]
            result[1] = tmp
        }
        return result
    }

    @OptIn(UnstableApi::class)
    private fun moveQueueItem(p: ExoPlayer, from: Int, to: Int) {
        if (from !in 0 until p.mediaItemCount || to !in 0 until p.mediaItemCount || from == to) return
        val currentId = p.currentMediaItem?.mediaId
        val items = buildList { repeat(p.mediaItemCount) { add(p.getMediaItemAt(it)) } }.toMutableList()
        val item = items.removeAt(from)
        items.add(to, item)
        originalItems = originalItems.toMutableList().also { list ->
            val originalPos = list.indexOfFirst { it.mediaId == item.mediaId }
            if (originalPos >= 0) {
                list.removeAt(originalPos)
                list.add(to.coerceAtMost(list.lastIndex), item)
            }
        }
        val newCurrentIndex = items.indexOfFirst { it.mediaId == currentId }.coerceAtLeast(0)
        p.setMediaItems(items, newCurrentIndex, p.currentPosition)
        publishState()
    }

    @OptIn(UnstableApi::class)
    private fun removeQueueItem(p: ExoPlayer, index: Int) {
        if (index !in 0 until p.mediaItemCount) return
        val currentId = p.currentMediaItem?.mediaId
        val items = buildList { repeat(p.mediaItemCount) { add(p.getMediaItemAt(it)) } }.toMutableList()
        val removed = items.removeAt(index)
        originalItems = originalItems.toMutableList().also { list ->
            list.removeAll { it.mediaId == removed.mediaId }
        }
        val newCurrentIndex = items.indexOfFirst { it.mediaId == currentId }
        if (newCurrentIndex >= 0) {
            p.setMediaItems(items, newCurrentIndex, p.currentPosition)
        } else if (items.isNotEmpty()) {
            p.setMediaItems(items, index.coerceAtMost(items.lastIndex), 0L)
            p.play()
        } else {
            p.clearMediaItems()
        }
        publishState()
    }

    private fun attachArtwork(p: ExoPlayer, index: Int) {
        if (index !in 0 until p.mediaItemCount) return
        val item = p.getMediaItemAt(index)
        if (item.mediaMetadata.artworkData != null) return
        val track = resolveTrack(item.mediaId) ?: return
        serviceScope.launch {
            val bytes = CoverRepository.loadArtworkBytes(applicationContext, track) ?: return@launch
            withContext(Dispatchers.Main) {
                if (player !== p) return@withContext
                if (index !in 0 until p.mediaItemCount) return@withContext
                val current = p.getMediaItemAt(index)
                if (current.mediaId != item.mediaId || current.mediaMetadata.artworkData != null) {
                    return@withContext
                }
                val updatedMetadata = current.mediaMetadata.buildUpon()
                    .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    .build()
                p.replaceMediaItem(index, current.buildUpon().setMediaMetadata(updatedMetadata).build())
                log.i("attachArtwork: ${item.mediaId} bytes=${bytes.size}")
            }
        }
    }

    private fun resolveTrack(mediaId: String): Track? {
        return PlayerStateRepository.catalog.value[mediaId]
    }

    @OptIn(UnstableApi::class)
    private fun publishState(positionOverride: Long? = null) {
        val p = player ?: return
        val tracks = buildList {
            repeat(p.mediaItemCount) { addAll(listOfNotNull(resolveTrack(p.getMediaItemAt(it).mediaId))) }
        }
        val queue = queueMeta.copy(tracks = tracks)
        PlayerStateRepository.publishState(
            PlayerState(
                queue = queue,
                currentIndex = p.currentMediaItemIndex.coerceAtLeast(0),
                isPlaying = p.isPlaying,
                positionMs = positionOverride ?: p.currentPosition,
                durationMs = p.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET } ?: 0L,
                playMode = playMode,
                gaplessOffloadEnabled = gaplessOffloadEnabled,
                offloadEnabled = offloadEnabled,
            )
        )
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        playbackThread?.quitSafely()
        playbackThread = null
        PlayerStateRepository.onCatalogUpdated = null
        serviceScope.cancel()
        super.onDestroy()
    }

}
