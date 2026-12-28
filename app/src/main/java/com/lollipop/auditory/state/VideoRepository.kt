package com.lollipop.auditory.state

import android.content.Context
import com.lollipop.auditory.data.VideoInfo
import com.lollipop.auditory.data.VideoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

object VideoRepository {

    private val videoListFlow = MutableStateFlow<List<VideoInfo>>(emptyList())
    private val stateFlow = MutableStateFlow(State.IDLE)

    val videos = videoListFlow.asStateFlow()
    val state = stateFlow.asStateFlow()

    suspend fun refresh(context: Context) {
        if (stateFlow.value == State.LOADING) return
        stateFlow.update { State.LOADING }
        withContext(Dispatchers.IO) {
            var index = 0
            while (true) {
                val pageSize = 200
                val page = VideoManager.loadSync(context, pageSize, pageSize * index)
                if (page.isEmpty()) break
                videoListFlow.update { if (index == 0) page else it + page }
                index++
                kotlinx.coroutines.yield()
            }
            stateFlow.update { State.IDLE }
        }
    }

    enum class State {
        LOADING,
        IDLE,
    }

}
