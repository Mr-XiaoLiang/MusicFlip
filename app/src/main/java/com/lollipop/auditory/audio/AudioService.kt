package com.lollipop.auditory.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.TrackCodec
import com.lollipop.auditory.output.AudioOutput
import com.lollipop.auditory.output.AudioOutputListener
import com.lollipop.auditory.output.AudioOutputState
import com.lollipop.auditory.output.NetworkProtocol
import com.lollipop.auditory.output.OutputConnectionState
import com.lollipop.auditory.output.OutputDevice
import com.lollipop.auditory.output.OutputDeviceKind
import com.lollipop.auditory.output.OutputErrorCode
import com.lollipop.auditory.output.OutputRouteKind
import com.lollipop.auditory.output.OutputStatus
import com.lollipop.auditory.output.network.CastState
import com.lollipop.auditory.output.network.DlnaCastSession
import com.lollipop.auditory.output.network.DlnaRenderer
import com.lollipop.auditory.output.network.DlnaTrackSource
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.output.ResourceCoordinator
import com.lollipop.auditory.output.OutputRouter
import com.lollipop.auditory.player.state.EnqueuePosition
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.player.state.PlayerCommands
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.player.state.QueueEditing
import com.lollipop.auditory.player.state.QueueOrder
import com.lollipop.auditory.state.LibraryBootstrap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

class AudioService : MediaSessionService() {

    companion object {
        const val ACTION_PLAY_MUSIC = "ACTION_PLAY_MUSIC"
        const val MUSIC_PLAYBACK_CHANNEL = "MUSIC_PLAYBACK_CHANNEL"
        const val MUSIC_FOREGROUND_CHANNEL = "MUSIC_FOREGROUND_CHANNEL"
        const val EMPTY_NOTIFICATION_ID = 233
        private const val VOLUME_COMMAND_DEBOUNCE_MS = 220L
        private const val REMOTE_STOP_CONFIRM_MS = 1200L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val container get() = AppContainer.get()
    private val stateStore get() = container.playbackState

    private var mediaSession: MediaSession? = null
    private var output: AudioOutput? = null
    private var resourceCoordinator: ResourceCoordinator? = null
    private var castSession: DlnaCastSession? = null
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var queueMeta = PlayQueue("local/all", "")
    private var queueOrder: QueueOrder = QueueOrder.of(emptyList())
    private var playMode: PlayMode = PlayMode.SEQUENTIAL
    private var gaplessOffloadEnabled: Boolean = true
    private var offloadEnabled: Boolean = true
    private var bitPerfectEnabled: Boolean = true
    private var lastRecordedTrackId: String? = null
    private var sleepTimerJob: Job? = null
    private var sleepTimerEndAt: Long = 0L
    private var resumeRestored = false
    private var playbackInitialized = false
    private var lastPositionSaveAt = 0L
    private var lastSavedQueueSignature: Int? = null

    private val castSyncListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            mainHandler.post { syncCastTrack() }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mainHandler.post { castSession?.setPlaying(isPlaying) }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                mainHandler.post { castSession?.seek(output?.currentPosition ?: 0L) }
            }
        }
    }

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
                mainHandler.post { lastRecordedTrackId = null }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                mainHandler.post { lastRecordedTrackId = null }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createOutput()
        createNotificationChannel()
        preloadScope.launch {
            val boot = container.settings.readBootPreferences()
            offloadEnabled = boot.offloadEnabled
            gaplessOffloadEnabled = boot.gaplessOffloadEnabled
            bitPerfectEnabled = boot.bitPerfectEnabled
            output?.setOffloadPreferences(offloadEnabled, gaplessOffloadEnabled)
            output?.setBitPerfectEnabled(bitPerfectEnabled)
            val savedTimerEndAt = boot.sleepTimerEndAt
            if (savedTimerEndAt > System.currentTimeMillis()) {
                scheduleSleepTimer(savedTimerEndAt)
            } else if (savedTimerEndAt > 0L) {
                AppContainer.appScope.launch { container.settings.setSleepTimerEndAt(0L) }
            }
            publishState()
        }
        preloadScope.launch {
            // 断点续播不依赖界面：服务启动时按已授权限刷新曲库并发布目录
            LibraryBootstrap.loadIfPermitted(applicationContext)
            container.catalog.publishNow()
            if (!resumeRestored) {
                resumeRestored = true
                try {
                    restorePlayback()
                } finally {
                    playbackInitialized = true
                }
            }
        }
        preloadScope.launch {
            container.castStore.selectedRenderer.collect { renderer ->
                stopCastInternal()
                if (renderer != null) startCast(renderer)
            }
        }
        preloadScope.launch {
            container.castStore.volumeRequests
                .debounce(VOLUME_COMMAND_DEBOUNCE_MS)
                .collect { percent -> castSession?.setVolume(percent) }
        }
        preloadScope.launch {
            stateStore.state.collect { state ->
                val track = state.currentTrack
                if (track == null) {
                    lastRecordedTrackId = null
                    if (playbackInitialized &&
                        state.queue.tracks.isEmpty() &&
                        lastSavedQueueSignature != Int.MIN_VALUE
                    ) {
                        lastSavedQueueSignature = Int.MIN_VALUE
                        AppContainer.appScope.launch { container.settings.clearPlaybackQueue() }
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
        val settings = container.settings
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

    private suspend fun restorePlayback() {
        val out = output ?: return
        val snapshot = container.settings.readBootPreferences().playback ?: return
        // 读取偏好期间若用户已发起播放，则以用户操作为准，不覆盖当前队列
        if (queueOrder.original.isNotEmpty()) return
        val savedTracks = TrackCodec.decode(snapshot.encodedTracks)
        val catalog = stateStore.catalog.value
        val restoredTracks = if (savedTracks.isNotEmpty()) {
            savedTracks.map { saved -> catalog[saved.id] ?: saved }
        } else {
            listOfNotNull(catalog[snapshot.trackId])
        }
        if (restoredTracks.isEmpty()) return
        var index = snapshot.index.coerceIn(0, restoredTracks.lastIndex)
        if (snapshot.trackId.isNotBlank() && restoredTracks[index].id != snapshot.trackId) {
            val found = restoredTracks.indexOfFirst { it.id == snapshot.trackId }
            if (found >= 0) index = found
        }
        val track = restoredTracks[index]
        val safePosition = if (track.duration > 0L) {
            snapshot.positionMs.coerceAtMost(track.duration - 1L)
        } else {
            snapshot.positionMs
        }
        val restoredMode = runCatching { PlayMode.valueOf(snapshot.playMode) }
            .getOrDefault(PlayMode.SEQUENTIAL)
        queueOrder = QueueOrder.of(restoredTracks)
        queueMeta = PlayQueue(
            id = snapshot.queueId,
            title = snapshot.title,
            subtitle = snapshot.subtitle,
            tracks = restoredTracks,
        )
        playMode = restoredMode
        out.sessionPlayer?.repeatMode = restoredMode.toRepeatMode()
        lastSavedQueueSignature = ((queueMeta.id.hashCode() * 31 + restoredTracks.hashCode()) * 31 + index) * 31 +
            restoredMode.ordinal
        out.applyQueue(queueMeta, index, safePosition.coerceAtLeast(0L), playWhenReady = false)
        publishState()
    }

    private fun PlayMode.toRepeatMode(): Int = when (this) {
        PlayMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
        PlayMode.REPEAT_ALL -> Player.REPEAT_MODE_ALL
        else -> Player.REPEAT_MODE_OFF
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
            AppContainer.appScope.launch { container.settings.setSleepTimerEndAt(0L) }
        }
        publishState()
        AppContainer.appScope.launch { container.settings.setSleepTimerEndAt(endAt) }
    }

    private fun recordPlayback(track: Track) {
        val now = System.currentTimeMillis()
        AppContainer.appScope.launch {
            container.playHistoryRepository.record(track, now)
            container.playCounterRepository.increment(track, now)
        }
    }

    @OptIn(UnstableApi::class)
    private fun createOutput() {
        val coordinator = ResourceCoordinator(applicationContext).also { it.start() }
        resourceCoordinator = coordinator
        val out = OutputRouter.create(applicationContext, OutputRouteKind.STANDARD, coordinator)
        out.addListener(object : AudioOutputListener {
            override fun onStateChanged(state: AudioOutputState) {
                postToMain { publishState() }
            }

            override fun onProgressChanged(positionMs: Long) {
                postToMain { publishState(positionMs) }
            }
        })
        out.sessionPlayer?.addListener(playbackRecordListener)
        out.sessionPlayer?.addListener(castSyncListener)
        output = out
        mediaSession = MediaSession.Builder(this, out.sessionPlayer ?: error("Standard output must expose a local player"))
            .setCallback(SessionCallback())
            .build()
        out.setOffloadPreferences(offloadEnabled, gaplessOffloadEnabled)
    }

    private fun postToMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    @OptIn(UnstableApi::class)
    private fun createNotificationChannel() {
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MUSIC_PLAYBACK_CHANNEL)
            .setChannelName(R.string.notification_channel_playback)
            .build()
        setMediaNotificationProvider(notificationProvider)
    }

    private fun updateForegroundNotification(): Boolean {
        val session = mediaSession
        if (session?.player?.isPlaying == true) {
            getSystemService(NotificationManager::class.java).cancel(EMPTY_NOTIFICATION_ID)
            return true
        }
        return try {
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
            true
        } catch (error: Throwable) {
            Log.w("AudioService", "startForeground not allowed: ${error.javaClass.simpleName}")
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val foregroundStarted = updateForegroundNotification()
        if (!foregroundStarted && mediaSession?.player?.isPlaying != true) {
            stopSelf()
            return START_NOT_STICKY
        }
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
                queueOrder = QueueOrder.of(tracks)
                queueMeta = PlayQueue(
                    id = args.getString(PlayerCommands.ARG_QUEUE_ID).orEmpty(),
                    title = args.getString(PlayerCommands.ARG_QUEUE_TITLE).orEmpty(),
                    subtitle = args.getString(PlayerCommands.ARG_QUEUE_SUBTITLE).orEmpty(),
                    tracks = tracks,
                )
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
                queueOrder = QueueOrder.of(emptyList())
                queueMeta = queueMeta.copy(tracks = emptyList())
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

            PlayerCommands.SET_BIT_PERFECT.customAction -> {
                bitPerfectEnabled = args.getBoolean(PlayerCommands.ARG_ENABLED, true)
                out.setBitPerfectEnabled(bitPerfectEnabled)
                publishState()
            }

            PlayerCommands.SET_SLEEP_TIMER.customAction -> {
                scheduleSleepTimer(args.getLong(PlayerCommands.ARG_END_AT, 0L))
            }
        }
    }

    private fun setPlayMode(out: AudioOutput, mode: PlayMode) {
        val currentIndex = out.state.currentIndex
        val currentOrigin = queueOrder.origins.getOrNull(currentIndex)
        playMode = mode
        out.sessionPlayer?.repeatMode = mode.toRepeatMode()
        if (queueOrder.original.isNotEmpty()) {
            val nextOrder = QueueEditing.modeOrder(queueOrder, mode, Random(System.currentTimeMillis()))
            val targetIndex = currentOrigin
                ?.let { origin -> nextOrder.origins.indexOf(origin) }
                ?.takeIf { it >= 0 }
                ?: currentIndex.coerceIn(0, nextOrder.origins.lastIndex)
            if (nextOrder != queueOrder || targetIndex != currentIndex) {
                queueOrder = nextOrder
                queueMeta = queueMeta.copy(tracks = nextOrder.active)
                out.applyQueue(queueMeta, targetIndex, out.currentPosition, out.state.isPlaying)
            }
        }
        publishState()
    }

    private fun enqueueTracks(out: AudioOutput, incoming: List<Track>, position: EnqueuePosition) {
        if (incoming.isEmpty()) return
        val wasEmpty = queueOrder.active.isEmpty()
        val oldCount = queueOrder.active.size
        val currentIndex = if (wasEmpty) -1 else out.state.currentIndex.coerceIn(0, oldCount - 1)
        val nextOrder = QueueEditing.enqueue(queueOrder, incoming, position, currentIndex)
        queueOrder = nextOrder
        queueMeta = queueMeta.copy(tracks = nextOrder.active)
        if (wasEmpty) {
            out.applyQueue(queueMeta, 0, 0L, playWhenReady = true)
        } else {
            when (position) {
                EnqueuePosition.NEXT -> out.insertItems((currentIndex + 1).coerceIn(0, out.mediaItemCount), incoming)
                EnqueuePosition.END -> out.appendItems(incoming)
            }
        }
        publishState()
    }

    private fun moveQueueItem(out: AudioOutput, from: Int, to: Int) {
        val nextOrder = QueueEditing.move(queueOrder, from, to)
        if (nextOrder == queueOrder) return
        queueOrder = nextOrder
        queueMeta = queueMeta.copy(tracks = nextOrder.active)
        out.moveItem(from, to)
        publishState()
    }

    private fun removeQueueItem(out: AudioOutput, index: Int) {
        if (index !in queueOrder.active.indices) return
        val nextOrder = QueueEditing.remove(queueOrder, index)
        queueOrder = nextOrder
        queueMeta = queueMeta.copy(tracks = nextOrder.active)
        out.removeItem(index)
        publishState()
    }

    private fun publishState(positionOverride: Long? = null) {
        val out = output ?: return
        stateStore.publishOutputStatus(out.status.value)
        stateStore.publishState(
            PlayerState(
                queue = queueMeta,
                currentIndex = out.state.currentIndex,
                isPlaying = out.state.isPlaying,
                positionMs = positionOverride ?: out.currentPosition,
                durationMs = out.state.durationMs,
                playMode = playMode,
                gaplessOffloadEnabled = gaplessOffloadEnabled,
                offloadEnabled = offloadEnabled,
                bitPerfectEnabled = bitPerfectEnabled,
                sleepTimerEndAt = sleepTimerEndAt,
            )
        )
    }

    private fun startCast(renderer: DlnaRenderer) {
        val out = output ?: return
        val store = container.castStore
        var session: DlnaCastSession? = null
        session = DlnaCastSession(
            context = applicationContext,
            renderer = renderer,
            resolver = { trackId -> resolveCastSource(trackId) },
            onState = { state ->
                mainHandler.post {
                    if (castSession === session) {
                        store.updateState(state)
                        out.updateNetworkStatus(
                            OutputStatus(
                                route = OutputRouteKind.NETWORK,
                                protocol = NetworkProtocol.DLNA_UPNP,
                                device = OutputDevice(renderer.udn, renderer.displayName, OutputDeviceKind.NETWORK),
                                negotiatedFormat = null,
                                connectionState = state.connectionState,
                                errorCode = state.errorCode,
                                fallbackReason = state.message,
                            )
                        )
                        publishState()
                    }
                }
            },
            onRemoteStopped = {
                mainHandler.post {
                    if (castSession !== session) return@post
                    val expectedIndex = out.state.currentIndex.coerceAtLeast(0)
                    val expectedTrackId = queueOrder.active.getOrNull(expectedIndex)?.id
                    mainHandler.postDelayed({
                        if (castSession !== session) return@postDelayed
                        val currentOutput = output ?: return@postDelayed
                        val currentIndex = currentOutput.state.currentIndex.coerceAtLeast(0)
                        val currentTrackId = queueOrder.active.getOrNull(currentIndex)?.id
                        if (currentOutput.state.isPlaying &&
                            currentIndex == expectedIndex &&
                            currentTrackId == expectedTrackId
                        ) {
                            currentOutput.setPlayWhenReady(false)
                        }
                    }, REMOTE_STOP_CONFIRM_MS)
                }
            },
        )
        castSession = session
        out.setLocalSilent(true)
        val index = out.state.currentIndex.coerceAtLeast(0)
        val tracks = queueOrder.active
        val track = tracks.getOrNull(index)
        if (track == null) {
            store.updateState(
                CastState(
                    active = true,
                    rendererName = renderer.displayName,
                    connectionState = OutputConnectionState.ERROR,
                    errorCode = OutputErrorCode.FORMAT_UNSUPPORTED,
                    message = null,
                )
            )
            return
        }
        val next = tracks.getOrNull(index + 1)
        session?.start(track, next, out.currentPosition, out.state.isPlaying)
        publishState()
    }

    private fun resolveCastSource(trackId: String): DlnaTrackSource? {
        val track = stateStore.catalog.value[trackId]
            ?: queueOrder.active.firstOrNull { it.id == trackId }
            ?: return null
        val playback = track.playback as? PlaybackDescriptor.Local ?: return null
        return DlnaTrackSource(
            track = track,
            uri = playback.uri,
            mimeType = track.mimeType,
        )
    }

    private fun syncCastTrack() {
        val session = castSession ?: return
        val out = output ?: return
        val index = out.state.currentIndex.coerceAtLeast(0)
        val tracks = queueOrder.active
        val track = tracks.getOrNull(index)
        if (track == null) {
            session.stop()
            return
        }
        val next = tracks.getOrNull(index + 1)
        session.onTrackChanged(track, next, out.currentPosition, out.state.isPlaying)
    }

    private fun stopCastInternal() {
        val session = castSession ?: return
        castSession = null
        session.stop()
        val out = output
        out?.setLocalSilent(false)
        out?.updateNetworkStatus(null)
        if (!container.castStore.selectedRenderer.value.let { it != null }) {
            container.castStore.updateState(CastState())
        }
        publishState()
    }

    override fun onDestroy() {
        castSession?.stop()
        castSession = null
        output?.sessionPlayer?.removeListener(castSyncListener)
        output?.sessionPlayer?.removeListener(playbackRecordListener)
        mediaSession?.run {
            release()
        }
        output?.release()
        resourceCoordinator?.stop()
        resourceCoordinator = null
        mediaSession = null
        output = null
        sleepTimerJob?.cancel()
        preloadScope.cancel()
        super.onDestroy()
    }

}
