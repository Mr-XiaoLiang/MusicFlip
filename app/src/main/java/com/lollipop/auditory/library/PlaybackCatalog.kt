package com.lollipop.auditory.library

import android.content.Context
import com.lollipop.auditory.R
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.player.state.PlaybackStateStore
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.state.VideoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 曲目目录的构建与发布；不依赖任何界面，应用容器与播放服务均可使用。
 */
class PlaybackCatalog(
    private val context: Context,
    private val store: PlaybackStateStore,
) {

    private val videoFallbackArtist: String
        get() = context.getString(R.string.section_videos)

    fun currentTracks(): List<Track> {
        return AudioRepository.audioList.value.map(AudioInfo::asTrack) +
            VideoRepository.videos.value.map { it.asVideoTrack(videoFallbackArtist) }
    }

    fun publishNow() {
        store.publishCatalog(currentTracks())
    }

    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(AudioRepository.audioList, VideoRepository.videos) { songs, videos ->
                songs.map(AudioInfo::asTrack) + videos.map { it.asVideoTrack(videoFallbackArtist) }
            }.collect { tracks ->
                store.publishCatalog(tracks)
            }
        }
    }

}
