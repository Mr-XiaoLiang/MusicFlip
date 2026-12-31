package com.lollipop.auditory.state

import android.content.Context
import com.lollipop.auditory.data.VideoInfo
import com.lollipop.auditory.data.VideoManager
import com.lollipop.auditory.di.AppContainer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

object VideoRepository {

    private val loadMutex = Mutex()

    @Volatile
    private var appContext: Context? = null

    private val videoListFlow = MutableStateFlow<List<VideoInfo>>(emptyList())
    private val stateFlow = MutableStateFlow<LibraryLoadState>(LibraryLoadState.Idle)

    val videos: StateFlow<List<VideoInfo>> = videoListFlow.asStateFlow()

    val state: StateFlow<LibraryLoadState> = stateFlow.asStateFlow()

    private val coordinator: SharedTaskCoordinator by lazy {
        SharedTaskCoordinator(
            scope = AppContainer.appScope,
            debounceMs = 300L,
            task = { appContext?.let { refresh(it) } },
        )
    }

    fun requestRefresh(context: Context, debounced: Boolean = true) {
        appContext = context.applicationContext
        coordinator.request(debounced)
    }

    fun retry(context: Context) {
        requestRefresh(context, debounced = false)
    }

    suspend fun refresh(context: Context) {
        appContext = context.applicationContext
        loadMutex.withLock {
            val ctx = appContext ?: return@withLock
            stateFlow.value = LibraryLoadState.Loading
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val all = ArrayList<VideoInfo>()
                    var index = 0
                    while (true) {
                        val pageSize = 200
                        val page = VideoManager.loadSync(ctx, pageSize, pageSize * index)
                        if (page.isEmpty()) break
                        all.addAll(page)
                        index++
                        kotlinx.coroutines.yield()
                    }
                    all
                }
                videoListFlow.value = loaded
                stateFlow.value = LibraryLoadState.Ready
            } catch (cancel: CancellationException) {
                stateFlow.value = LibraryLoadState.Idle
                throw cancel
            } catch (error: Throwable) {
                stateFlow.value = LibraryLoadState.Failed(error.message ?: error.javaClass.simpleName)
            }
        }
    }

    fun clearError() {
        if (stateFlow.value is LibraryLoadState.Failed) {
            stateFlow.value = LibraryLoadState.Idle
        }
    }

}
