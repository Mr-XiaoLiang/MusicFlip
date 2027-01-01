package com.lollipop.auditory.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.lollipop.auditory.R
import com.lollipop.auditory.audio.AudioService

/**
 * 桌面「正在播放」小组件：RemoteViews 展示当前曲目，按钮经 MediaController 控制播放。
 * 播放态变化由 AudioService 经 [pushState] 刷新。
 */
class NowPlayingWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildViews(context, emptyTitle = true, isPlaying = false)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> withController(context) { controller ->
                if (controller.isPlaying) controller.pause() else controller.play()
            }
            ACTION_NEXT -> withController(context) { it.seekToNext() }
            ACTION_PREVIOUS -> withController(context) { it.seekToPrevious() }
        }
    }

    private fun withController(context: Context, block: (MediaController) -> Unit) {
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, AudioService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull()
            if (controller != null) {
                mainHandler.post {
                    runCatching { block(controller) }
                    MediaController.releaseFuture(future)
                }
            } else {
                MediaController.releaseFuture(future)
            }
        }, MoreExecutors.directExecutor())
    }

    companion object {

        const val ACTION_TOGGLE = "com.lollipop.auditory.widget.TOGGLE"
        const val ACTION_NEXT = "com.lollipop.auditory.widget.NEXT"
        const val ACTION_PREVIOUS = "com.lollipop.auditory.widget.PREVIOUS"

        private val mainHandler = Handler(Looper.getMainLooper())

        fun buildViews(context: Context, title: String, artist: String, isPlaying: Boolean): RemoteViews {
            val hasTrack = title.isNotBlank()
            val views = buildViews(context, emptyTitle = !hasTrack, isPlaying = isPlaying)
            views.setTextViewText(R.id.widget_title, if (hasTrack) title else context.getString(R.string.widget_empty_title))
            views.setTextViewText(R.id.widget_artist, artist)
            views.setImageViewResource(
                R.id.widget_toggle,
                if (isPlaying) R.drawable.pause_24 else R.drawable.play_arrow_24,
            )
            return views
        }

        private fun buildViews(context: Context, emptyTitle: Boolean, isPlaying: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.now_playing_widget)
            views.setOnClickPendingIntent(R.id.widget_toggle, action(context, ACTION_TOGGLE))
            views.setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT))
            views.setOnClickPendingIntent(R.id.widget_previous, action(context, ACTION_PREVIOUS))
            return views
        }

        private fun action(context: Context, action: String): PendingIntent {
            val intent = Intent(context, NowPlayingWidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context,
                action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /** 播放态变化时刷新全部小组件实例。 */
        fun pushState(context: Context, title: String, artist: String, isPlaying: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NowPlayingWidgetProvider::class.java),
            )
            if (ids.isEmpty()) return
            val views = buildViews(context, title, artist, isPlaying)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }

    }

}
