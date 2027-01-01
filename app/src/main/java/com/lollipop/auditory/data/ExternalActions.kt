package com.lollipop.auditory.data

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track

/** 设为铃声的结果分类：成功、需要系统设置授权、失败。 */
enum class RingtoneResult { OK, NEEDS_WRITE_SETTINGS, FAILED }

/** 曲目文件级系统动作：设为铃声、分享、用其他应用打开。仅对本地 MediaStore 音频可用。 */
object ExternalActions {

    fun supportsFileActions(track: Track): Boolean {
        return TagEditor.mediaStoreUri(track) != null
    }

    /** 设为来电铃声；系统未授权修改设置时返回 NEEDS_WRITE_SETTINGS。 */
    fun setRingtone(context: Context, track: Track): RingtoneResult {
        val uri = TagEditor.mediaStoreUri(track) ?: return RingtoneResult.FAILED
        if (!Settings.System.canWrite(context)) return RingtoneResult.NEEDS_WRITE_SETTINGS
        return runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(
                context,
                RingtoneManager.TYPE_RINGTONE,
                uri,
            )
            RingtoneResult.OK
        }.getOrDefault(RingtoneResult.FAILED)
    }

    /** 打开系统设置中的「修改系统设置」授权页。 */
    fun requestWriteSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .setData(Uri.parse("package:" + context.packageName)),
            )
        }
    }

    fun share(context: Context, track: Track): Boolean {
        val uri = playableLocalUri(track) ?: return false
        return runCatching {
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = track.mimeType.ifBlank { "audio/*" }
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    null,
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }

    fun openWith(context: Context, track: Track): Boolean {
        val uri = playableLocalUri(track) ?: return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, track.mimeType.ifBlank { "audio/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.isSuccess
    }

    private fun playableLocalUri(track: Track): Uri? {
        return (track.playback as? PlaybackDescriptor.Local)?.uri
    }

}
