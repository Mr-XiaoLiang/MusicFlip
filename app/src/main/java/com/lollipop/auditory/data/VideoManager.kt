package com.lollipop.auditory.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.os.Bundle
import android.provider.MediaStore
import com.lollipop.common.tools.LLog.Companion.registerLog

data class VideoInfo(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val size: Long,
    val path: String,
    val folderName: String,
    val fileName: String,
    val dateAdded: Long,
    val width: Int,
    val height: Int,
) {
    val displayName: String
        get() = title.ifBlank { fileName }
}

object VideoManager {

    private val log by lazy { registerLog() }

    fun loadSync(context: Context, limit: Int = 200, offset: Int = 0): List<VideoInfo> {
        val result = mutableListOf<VideoInfo>()
        val resolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.ARTIST,
            MediaStore.Video.Media.ALBUM,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
        )
        val queryArgs = Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.Video.Media._ID),
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_ASCENDING,
            )
        }
        try {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                queryArgs,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Video.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Video.Media.ALBUM)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val displayCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                while (cursor.moveToNext()) {
                    result.add(
                        VideoInfo(
                            id = cursor.getLongCol(idCol),
                            title = cursor.getStringCol(titleCol),
                            artist = cursor.getStringCol(artistCol).cleanUnknown(),
                            album = cursor.getStringCol(albumCol).cleanUnknown(),
                            duration = cursor.getLongCol(durationCol),
                            size = cursor.getLongCol(sizeCol),
                            path = cursor.getStringCol(dataCol),
                            folderName = cursor.getStringCol(bucketCol),
                            fileName = cursor.getStringCol(displayCol),
                            dateAdded = cursor.getLongCol(dateCol) * 1000L,
                            width = cursor.getIntCol(widthCol),
                            height = cursor.getIntCol(heightCol),
                        )
                    )
                }
            }
        } catch (e: Throwable) {
            log.e("loadSync video failed", e)
        }
        log.i("loadSync video: limit=$limit offset=$offset size=${result.size}")
        return result
    }

    private fun String.cleanUnknown(): String {
        return if (this == MediaStore.UNKNOWN_STRING) "" else this
    }

    private fun Cursor.getStringCol(index: Int): String {
        if (index < 0) return ""
        return getString(index) ?: ""
    }

    private fun Cursor.getLongCol(index: Int): Long {
        if (index < 0) return 0L
        return getLong(index)
    }

    private fun Cursor.getIntCol(index: Int): Int {
        if (index < 0) return 0
        return getInt(index)
    }

}
