package com.lollipop.auditory.state

import android.content.Context
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.data.LibraryFilters
import com.lollipop.auditory.library.LocalLibraryKernel
import kotlinx.coroutines.flow.StateFlow

/**
 * 本地曲库对外兼容门面；真实扫描、过滤与共享投影由 [LocalLibraryKernel] 统一持有。
 * 新增代码应直接面向 LocalLibraryKernel 或首页分区组件，不在此扩展职责。
 */
object AudioRepository {

    val audioList: StateFlow<List<AudioInfo>> get() = LocalLibraryKernel.songs

    val state: StateFlow<LibraryLoadState> get() = LocalLibraryKernel.state

    fun setFilters(next: LibraryFilters) = LocalLibraryKernel.setFilters(next)

    suspend fun refreshAudioList(context: Context) {
        LocalLibraryKernel.loadNow(context)
    }

    fun requestRefresh(context: Context) = LocalLibraryKernel.requestRefresh(context, debounced = true)

    fun clearError() = Unit

}
