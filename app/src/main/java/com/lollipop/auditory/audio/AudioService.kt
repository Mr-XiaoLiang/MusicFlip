package com.lollipop.auditory.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.SettingsStore
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.PlaylistEditing
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.TrackCodec
import com.lollipop.auditory.output.AudioOutput
import com.lollipop.auditory.output.AudioOutputListener
import com.lollipop.auditory.output.AudioOutputState
import com.lollipop.auditory.output.OutputRouteKind
import com.lollipop.auditory.output.OutputRouter
import com.lollipop.auditory.player.state.EnqueuePosition
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.player.state.PlayerCommands
import com.lollipop.auditory.player.state.QueueEditing
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.player.state.PlayerStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.random.Random

class AudioService : MediaSessionService() {

    companion object {
        const val ACTION_PLAY_MUSIC = "ACTION_PLAY_MUSIC"
        const val MUSIC_PLAYBACK_CHANNEL = "MUSIC_PLAYBACK_CHANNEL"
        const val MUSIC_FOREGROUND_CHANNEL = "MUSIC_FOREGROUND_CHANNEL"
        const val EMPTY_NOTIFICATION_ID = 233
    }

    private var mediaSession: MediaSession? = null
    private var output: AudioOutput? = null
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var queueMeta = PlayQueue("local/all", "")
    private var originalTracks: List<Track> = emptyList()
    private var playMode: PlayMode = PlayMode.SEQUENTIAL
    private var gaplessOffloadEnabled: Boolean = true
    private var offloadEnabled: Boolean = true
    private var lastRecordedTrackId: String? = null
    private var sleepTimerJob: Job? = null
    private var sleepTimerEndAt: Long = 0L
    private var resumeRestored = false
    private var lastPositionSaveAt = 0L
    private var lastSavedQueueSignature: Int? = null

    /** 单曲循环或播放结束时重置记录锚点，使同一曲目再次播放能够重新计数。 */
    private val playbackRecordListener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                oldPosition.mediaItemIndex == newPosition.mediaItemIndex &&
                newPosition.positionMs < oldPosition.positionMs
            ) {
                lastRecordedTrackId = null
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) lastRecordedTrackId = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        createOutput()
        createNotificationChannel()
        PlayerStateRepository.onCatalogUpdated = {
            publishState()
            if (!resumeRestored && PlayerStateRepository.catalog.value.isNotEmpty()) {
                resumeRestored = true
                restorePlayback()
            }
        }
        preloadScope.launch {
            val preferences = AppContainer.get().settings.preferences.first()
            offloadEnabled = preferences[SettingsStore.Keys.OFFLOAD_ENABLED]
                ?: SettingsStore.Defaults.OFFLOAD_ENABLED
            gaplessOffloadEnabled = preferences[SettingsStore.Keys.GAPLESS_OFFLOAD_ENABLED]
                ?: SettingsStore.Defaults.GAPLESS_OFFLOAD_ENABLED
            val savedTimerEndAt = preferences[SettingsStore.Keys.SLEEP_TIMER_END_AT]
                ?: SettingsStore.Defaults.SLEEP_TIMER_END_AT
            output?.setOffloadPreferences(offloadEnabled, gaplessOffloadEnabled)
            if (savedTimerEndAt > System.currentTimeMillis()) {
                scheduleSleepTimer(savedTimerEndAt)
            } else if (savedTimerEndAt > 0L) {
                AppContainer.appScope.launch { AppContainer.get().settings.setSleepTimerEndAt(0L) }
            }
            publishState()
        }
        preloadScope.launch {
            PlayerStateRepository.state.collect { state ->
                val track = state.currentTrack
                if (track == null) {
                    lastRecordedTrackId = null
                    if (state.queue.tracks.isEmpty() && lastSavedQueueSignature != Int.MIN_VALUE) {
                        lastSavedQueueSignature = Int.MIN_VALUE
                        AppContainer.appScope.launch { AppContainer.get().settings.clearPlaybackQueue() }
                    }
                    return@collect
                }
                if (state.isPlaying && track.id != lastRecordedTrackId) {
                    lastRecordedTrackId = track.id
                    recordPlayback(track)
                }
                savePlaybackState(state)
            }
        }
    }

    /** 队列/索引/模式变化时写入完整队列快照；仅进度变化时限频更新进度字段。 */
    private fun savePlaybackState(state: PlayerState) {
        val track = state.currentTrack ?: return
        val queue = state.queue
        val signature = ((queue.id.hashCode() * 31 + queue.tracks.hashCode()) * 31 + state.currentIndex) * 31 +
            state.playMode.ordinal
        val now = System.currentTimeMillis()
        val settings = AppContainer.get().settings
        if (signature != lastSavedQueueSignature) {
            lastSavedQueueSignature = signature
            lastPositionSaveAt = now
            val encodedTracks = TrackCodec.encode(queue.tracks)
            AppContainer.appScope.launch {
                settings.savePlaybackQueue(
                    queueId = queue.id,
                    title = queue.title,
                    subtitle = queue.subtitle,
                    encodedTracks = encodedTracks,
                    index = state.currentIndex,
                    trackId = track.id,
                    positionMs = state.positionMs,
                    playMode = state.playMode.name,
                )
            }
            return
        }
        if (state.isPlaying && now - lastPositionSaveAt < 5_000L) return
        lastPositionSaveAt = now
        AppContainer.appScope.launch { settings.savePlaybackPosition(state.positionMs) }
    }

    private fun restorePlayback() {
        val settings = AppContainer.get().settings
        val out = output ?: return
        AppContainer.appScope.launch {
            val preferences = settings.preferences.first()
            val savedTrackId = preferences[SettingsStore.Keys.LAST_TRACK_ID].orEmpty()
            val savedTracks = TrackCodec.decode(preferences[SettingsStore.Keys.LAST_QUEUE_TRACKS].orEmpty())
            val catalog = PlayerStateRepository.catalog.value
            val restoredTracks = if (savedTracks.isNotEmpty()) {
                savedTracks.map { saved -> catalog[saved.id] ?: saved }
            } else {
                listOfNotNull(catalog[savedTrackId])
            }
            if (restoredTracks.isEmpty()) return@launch
            val queueId = preferences[SettingsStore.Keys.LAST_QUEUE_ID].orEmpty().ifBlank { "local/all" }
            val savedIndex = preferences[SettingsStore.Keys.LAST_INDEX] ?: SettingsStore.Defaults.LAST_INDEX
            var index = savedIndex.coerceIn(0, restoredTracks.lastIndex)
            if (savedTrackId.isNotBlank() && restoredTracks[index].id != savedTrackId) {
                val found = restoredTracks.indexOfFirst { it.id == savedTrackId }
                if (found >= 0) index = found
            }
            val track = restoredTracks[index]
            val positionMs = preferences[SettingsStore.Keys.LAST_POSITION_MS]
                ?: SettingsStore.Defaults.LAST_POSITION_MS
            val safePosition = if (track.duration > 0L) positionMs.coerceAtMost(track.duration - 1L) else positionMs
            val restoredMode = runCatching {
                PlayMode.valueOf(
                    preferences[SettingsStore.Keys.PLAY_MODE] ?: SettingsStore.Defaults.PLAY_MODE,
                )
            }.getOrDefault(PlayMode.SEQUENTIAL)
            queueMeta = PlayQueue(
                id = queueId,
                title = preferences[SettingsStore.Keys.LAST_QUEUE_TITLE].orEmpty(),
                subtitle = preferences[SettingsStore.Keys.LAST_QUEUE_SUBTITLE].orEmpty(),
                tracks = restoredTracks,
            )
            originalTracks = restoredTracks
            playMode = restoredMode
            out.sessionPlayer?.repeatMode = when (restoredMode) {
                PlayMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
                PlayMode.REPEAT_ALL -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
            lastSavedQueueSignature = ((queueMeta.id.hashCode() * 31 + restoredTracks.hashCode()) * 31 + index) * 31 +
                restoredMode.ordinal
            out.applyQueue(queueMeta, index, safePosition.coerceAtLeast(0L), playWhenReady = false)
            publishState()
        }
    }

    private fun scheduleSleepTimer(endAt: Long) {
        sleepTimerJob?.cancel()
        sleepTimerEndAt = endAt
        if (endAt <= System.currentTimeMillis()) {
            sleepTimerEndAt = 0L
            publishState()
            return
        }
        sleepTimerJob = preloadScope.launch {
            val remaining = endAt - System.currentTimeMillis()
            if (remaining > 0L) delay(remaining)
            if (output?.state?.isPlaying == true) output?.setPlayWhenReady(false)
            sleepTimerJob = null
            sleepTimerEndAt = 0L
            publishState()
            AppContainer.appScope.launch { AppContainer.get().settings.setSleepTimerEndAt(0L) }
        }
        publishState()
        AppContainer.appScope.launch { AppContainer.get().settings.setSleepTimerEndAt(endAt) }
    }

    private fun recordPlayback(track: Track) {
        val container = AppContainer.get()
        val now = System.currentTimeMillis()
        AppContainer.appScope.launch {
            container.playHistoryRepository.record(track, now)
            container.playCounterRepository.increment(track, now)
        }
    }

    @OptIn(UnstableApi::class)
    private fun createOutput() {
        val out = OutputRouter.create(applicationContext, OutputRouteKind.STANDARD)
        out.addListener(object : AudioOutputListener {
            override fun onStateChanged(state: AudioOutputState) {
                publishState()
            }

            override fun onProgressChanged(positionMs: Long) {
                publishState(positionMs)
            }
        })
        out.sessionPlayer?.addListener(playbackRecordListener)
        output = out
        mediaSession = MediaSession.Builder(this, out.sessionPlayer ?: error("Standard output must expose a local player"))
            .setCallback(SessionCallback())
            .build()
        out.setOffloadPreferences(offloadEnabled, gaplessOffloadEnabled)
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
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            handleCustomCommand(command, args)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private fun handleCustomCommand(command: SessionCommand, args: Bundle) {
        val out = output ?: return
        when (command.customAction) {
            PlayerCommands.SET_QUEUE.customAction -> {
                val tracks = TrackCodec.decode(args.getString(PlayerCommands.ARG_QUEUE_TRACKS).orEmpty())
                queueMeta = PlayQueue(
                    id = args.getString(PlayerCommands.ARG_QUEUE_ID).orEmpty(),
                    title = args.getString(PlayerCommands.ARG_QUEUE_TITLE).orEmpty(),
                    subtitle = args.getString(PlayerCommands.ARG_QUEUE_SUBTITLE).orEmpty(),
                    tracks = tracks,
                )
                originalTracks = tracks
                val startIndex = args.getInt(PlayerCommands.ARG_START_INDEX, 0)
                val startPositionMs = args.getLong(PlayerCommands.ARG_START_POSITION, 0L)
                out.applyQueue(queueMeta, startIndex, startPositionMs, playWhenReady = true)
                publishState()
            }

            PlayerCommands.PLAY_INDEX.customAction -> {
                val index = args.getInt(PlayerCommands.ARG_INDEX, -1)
                if (index in 0 until out.mediaItemCount) {
                    out.selectIndex(index, 0L)
                    out.setPlayWhenReady(true)
                }
            }

            PlayerCommands.SET_PLAY_MODE.customAction -> {
                val modeName = args.getString(PlayerCommands.ARG_MODE)
                val mode = runCatching { PlayMode.valueOf(modeName.orEmpty()) }.getOrNull() ?: return
                setPlayMode(out, mode)
            }

            PlayerCommands.MOVE_QUEUE_ITEM.customAction -> {
                val from = args.getInt(PlayerCommands.ARG_FROM, -1)
                val to = args.getInt(PlayerCommands.ARG_TO, -1)
                moveQueueItem(out, from, to)
            }

            PlayerCommands.REMOVE_QUEUE_ITEM.customAction -> {
                val index = args.getInt(PlayerCommands.ARG_INDEX, -1)
                removeQueueItem(out, index)
            }

            PlayerCommands.ENQUEUE_TRACKS.customAction -> {
                val incoming = TrackCodec.decode(args.getString(PlayerCommands.ARG_QUEUE_TRACKS).orEmpty())
                val position = runCatching {
                    EnqueuePosition.valueOf(args.getString(PlayerCommands.ARG_POSITION).orEmpty())
                }.getOrDefault(EnqueuePosition.END)
                enqueueTracks(out, incoming, position)
            }

            PlayerCommands.CLEAR_QUEUE.customAction -> {
                queueMeta = queueMeta.copy(tracks = emptyList())
                originalTracks = emptyList()
                out.applyQueue(queueMeta, 0, 0L, playWhenReady = false)
                publishState()
            }

            PlayerCommands.SET_GAPLESS_OFFLOAD.customAction -> {
                gaplessOffloadEnabled = args.getBoolean(PlayerCommands.ARG_ENABLED, true)
                out.setOffloadPreferences(offloadEnabled, gaplessOffloadEnabled)
                publishState()
            }

            PlayerCommands.SET_OFFLOAD.customAction -> {
                offloadEnabled = args.getBoolean(PlayerCommands.ARG_ENABLED, true)
                out.setOffloadPreferences(offloadEnabled, gaplessOffloadEnabled)
                publishState()
            }

            PlayerCommands.SET_SLEEP_TIMER.customAction -> {
                scheduleSleepTimer(args.getLong(PlayerCommands.ARG_END_AT, 0L))
            }
        }
    }


    private fun setPlayMode(out: AudioOutput, mode: PlayMode) {
        val currentId = currentTrackId(out)
        playMode = mode
        out.sessionPlayer?.repeatMode = when (mode) {
            PlayMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            PlayMode.REPEAT_ALL -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        val tracks = when (mode) {
            PlayMode.SHUFFLE -> {
                if (originalTracks.isEmpty()) originalTracks = queueMeta.tracks
                QueueEditing.modeTracks(originalTracks, mode, Random(System.currentTimeMillis()))
            }
            else -> originalTracks
        }
        val targetIndex = tracks.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        if (tracks.isNotEmpty()) {
            queueMeta = queueMeta.copy(tracks = tracks)
            out.applyQueue(queueMeta, minOf(targetIndex, tracks.lastIndex), out.currentPosition, out.state.isPlaying)
        }
        publishState()
    }

    private fun enqueueTracks(out: AudioOutput, incoming: List<Track>, position: EnqueuePosition) {
        if (incoming.isEmpty()) return
        val wasEmpty = queueMeta.tracks.isEmpty()
        val currentId = currentTrackId(out)
        val (active, original) = QueueEditing.enqueue(
            active = queueMeta.tracks,
            original = originalTracks,
            incoming = incoming,
            position = position,
            currentTrackId = currentId,
        )
        queueMeta = queueMeta.copy(tracks = active)
        originalTracks = original
        if (wasEmpty) {
            out.applyQueue(queueMeta, 0, 0L, playWhenReady = true)
        } else {
            when (position) {
                EnqueuePosition.NEXT -> {
                    val currentIndex = active.indexOfFirst { it.id == currentId }
                    val insertIndex = if (currentIndex >= 0) currentIndex + 1 else active.size - incoming.size
                    out.insertItems(insertIndex, incoming)
                }
                EnqueuePosition.END -> out.appendItems(incoming)
            }
        }
        publishState()
    }

    private fun moveQueueItem(out: AudioOutput, from: Int, to: Int) {
        val tracks = queueMeta.tracks
        val moved = tracks.getOrNull(from) ?: return
        if (to !in tracks.indices || from == to) return
        val edited = PlaylistEditing.move(tracks, from, to)
        originalTracks = originalTracks.toMutableList().also { list ->
            val originalPos = list.indexOfFirst { it.id == moved.id }
            if (originalPos >= 0) {
                val item = list.removeAt(originalPos)
                list.add(to.coerceAtMost(list.lastIndex), item)
            }
        }
        queueMeta = queueMeta.copy(tracks = edited)
        out.moveItem(from, to)
        publishState()
    }

    private fun removeQueueItem(out: AudioOutput, index: Int) {
        val tracks = queueMeta.tracks
        if (index !in tracks.indices) return
        val removed = tracks[index]
        originalTracks = originalTracks.filterNot { it.id == removed.id }
        queueMeta = queueMeta.copy(tracks = tracks.toMutableList().also { it.removeAt(index) })
        out.removeItem(index)
        publishState()
    }

    private fun currentTrackId(out: AudioOutput): String? {
        return queueMeta.tracks.getOrNull(out.state.currentIndex)?.id
    }

    private fun publishState(positionOverride: Long? = null) {
        val out = output ?: return
        PlayerStateRepository.publishState(
            PlayerState(
                queue = queueMeta,
                currentIndex = out.state.currentIndex,
                isPlaying = out.state.isPlaying,
                positionMs = positionOverride ?: out.currentPosition,
                durationMs = out.state.durationMs,
                playMode = playMode,
                gaplessOffloadEnabled = gaplessOffloadEnabled,
                offloadEnabled = offloadEnabled,
                sleepTimerEndAt = sleepTimerEndAt,
            )
        )
    }

    override fun onDestroy() {
        output?.sessionPlayer?.removeListener(playbackRecordListener)
        mediaSession?.run {
            release()
        }
        output?.release()
        mediaSession = null
        output = null
        PlayerStateRepository.onCatalogUpdated = null
        sleepTimerJob?.cancel()
        preloadScope.cancel()
        super.onDestroy()
    }

}
