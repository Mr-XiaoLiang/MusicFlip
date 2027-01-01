package com.lollipop.auditory.audio

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.TrackCodec
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerCommands
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.tool.PermissionLauncher
import com.lollipop.common.tools.LLog.Companion.registerLog
import kotlinx.coroutines.flow.StateFlow

val LocalAudioController = staticCompositionLocalOf<AudioController> {
    error("No AudioController provided")
}

class AudioController(private val delegate: AudioControllerDelegate) : PlayerController {

    private val log = registerLog()

    override val state: StateFlow<PlayerState> get() = AppContainer.get().playbackState.state

    override fun send(command: PlayerCommand) {
        delegate.send(command)
    }

    fun option(callback: (Player) -> Unit) {
        val controller = delegate.mediaController
        if (controller == null) {
            log.w("option: controller is null")
        } else {
            callback(controller)
        }
    }

}

class AudioControllerDelegate(
    private val activity: ComponentActivity,
) {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    var mediaController: MediaController? = null
        private set

    private val audioEventObserver = AudioEventObserver(::requestCurrentPosition).apply {
        updateInterval = 500L
    }

    private val pendingCommands = mutableListOf<PlayerCommand>()
    private val log = registerLog()

    val controller = AudioController(this)

    private fun startService() {
        // 前台媒体服务的启动不以通知权限为前置条件：未授权时仍可播放，通知由系统按权限决定是否展示
        if (PermissionLauncher.Permission.ReadMedia.check(activity)) {
            val intent = Intent(activity, AudioService::class.java).apply {
                action = AudioService.ACTION_PLAY_MUSIC
            }
            AudioServiceHelper.startForegroundService(activity, intent)
        }
    }

    fun onStart() {
        startService()
        val sessionToken = SessionToken(activity, ComponentName(activity, AudioService::class.java))
        controllerFuture = MediaController.Builder(activity, sessionToken).buildAsync()
        controllerFuture?.addListener({
            mediaController = controllerFuture?.get()
            onControllerChanged(mediaController)
            mediaController?.addListener(audioEventObserver.playerListener)
            pendingCommands.toList().forEach { send(it) }
            pendingCommands.clear()
        }, MoreExecutors.directExecutor())
    }

    private fun requestCurrentPosition(): Long {
        return try {
            mediaController?.currentPosition ?: 0L
        } catch (e: Throwable) {
            log.e("fetchCurrentProgress", e)
            0L
        }
    }

    private fun onControllerChanged(player: Player?) {
        if (player == null) return
        audioEventObserver.notifyProgressUpdate()
    }

    fun send(command: PlayerCommand) {
        val mc = mediaController
        if (mc == null) {
            pendingCommands.add(command)
            return
        }
        when (command) {
            is PlayerCommand.Play -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_QUEUE,
                    Bundle().apply {
                        putString(PlayerCommands.ARG_QUEUE_ID, command.queue.id)
                        putString(PlayerCommands.ARG_QUEUE_TITLE, command.queue.title)
                        putString(PlayerCommands.ARG_QUEUE_SUBTITLE, command.queue.subtitle)
                        putString(PlayerCommands.ARG_QUEUE_TRACKS, TrackCodec.encode(command.queue.tracks))
                        putInt(PlayerCommands.ARG_START_INDEX, command.startIndex)
                        putLong(PlayerCommands.ARG_START_POSITION, command.startPositionMs)
                    },
                )
            }

            is PlayerCommand.Enqueue -> {
                send(PlayerCommand.EnqueueTracks(listOf(command.track), command.position))
            }

            is PlayerCommand.EnqueueTracks -> {
                mc.sendCustomCommand(
                    PlayerCommands.ENQUEUE_TRACKS,
                    Bundle().apply {
                        putString(PlayerCommands.ARG_QUEUE_TRACKS, TrackCodec.encode(command.tracks))
                        putString(PlayerCommands.ARG_POSITION, command.position.name)
                    },
                )
            }

            is PlayerCommand.PlayIndex -> {
                mc.sendCustomCommand(
                    PlayerCommands.PLAY_INDEX,
                    Bundle().apply { putInt(PlayerCommands.ARG_INDEX, command.index) },
                )
            }

            PlayerCommand.TogglePlay -> {
                when {
                    mc.playbackState == Player.STATE_ENDED -> {
                        mc.seekTo(mc.currentMediaItemIndex.coerceAtLeast(0), 0L)
                        mc.play()
                    }

                    mc.playWhenReady -> mc.pause()
                    else -> mc.play()
                }
            }

            is PlayerCommand.Seek -> {
                mc.seekTo(command.positionMs)
            }

            PlayerCommand.Next -> {
                mc.seekToNext()
            }

            PlayerCommand.Previous -> {
                mc.seekToPrevious()
            }

            is PlayerCommand.SetPlayMode -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_PLAY_MODE,
                    Bundle().apply { putString(PlayerCommands.ARG_MODE, command.mode.name) },
                )
            }

            is PlayerCommand.MoveQueueItem -> {
                mc.sendCustomCommand(
                    PlayerCommands.MOVE_QUEUE_ITEM,
                    Bundle().apply {
                        putInt(PlayerCommands.ARG_FROM, command.from)
                        putInt(PlayerCommands.ARG_TO, command.to)
                    },
                )
            }

            is PlayerCommand.RemoveQueueItem -> {
                mc.sendCustomCommand(
                    PlayerCommands.REMOVE_QUEUE_ITEM,
                    Bundle().apply { putInt(PlayerCommands.ARG_INDEX, command.index) },
                )
            }

            PlayerCommand.ClearQueue -> {
                mc.sendCustomCommand(PlayerCommands.CLEAR_QUEUE, Bundle.EMPTY)
            }

            is PlayerCommand.SetBitPerfectEnabled -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_BIT_PERFECT,
                    Bundle().apply { putBoolean(PlayerCommands.ARG_ENABLED, command.enabled) },
                )
            }

            is PlayerCommand.SetGaplessOffloadEnabled -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_GAPLESS_OFFLOAD,
                    Bundle().apply { putBoolean(PlayerCommands.ARG_ENABLED, command.enabled) },
                )
            }

            is PlayerCommand.SetOffloadEnabled -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_OFFLOAD,
                    Bundle().apply { putBoolean(PlayerCommands.ARG_ENABLED, command.enabled) },
                )
            }

            is PlayerCommand.SetSleepTimer -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_SLEEP_TIMER,
                    Bundle().apply { putLong(PlayerCommands.ARG_END_AT, command.endAtMs) },
                )
            }

            is PlayerCommand.SetPlaybackSpeed -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_PLAYBACK_SPEED,
                    Bundle().apply { putFloat(PlayerCommands.ARG_SPEED, command.speed) },
                )
            }

            is PlayerCommand.SetSilenceSkipEnabled -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_SILENCE_SKIP,
                    Bundle().apply { putBoolean(PlayerCommands.ARG_ENABLED, command.enabled) },
                )
            }

            is PlayerCommand.SetVolumeNormalizationEnabled -> {
                mc.sendCustomCommand(
                    PlayerCommands.SET_VOLUME_NORMALIZATION,
                    Bundle().apply { putBoolean(PlayerCommands.ARG_ENABLED, command.enabled) },
                )
            }

            PlayerCommand.RefreshQueueMetadata -> {
                mc.sendCustomCommand(PlayerCommands.REFRESH_QUEUE_METADATA, Bundle.EMPTY)
            }
        }
    }

    fun onStop() {
        mediaController?.removeListener(audioEventObserver.playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
    }

}
