package com.lollipop.auditory.state

import android.content.Context
import com.lollipop.auditory.library.LocalLibraryKernel
import com.lollipop.auditory.tool.PermissionLauncher

/** 不依赖界面的曲库刷新入口，供播放服务与应用内页面共用。 */
object LibraryBootstrap {

    /** 服务启动等需要确定完成的场景：直接加载并等待结果。 */
    suspend fun loadIfPermitted(context: Context) {
        if (PermissionLauncher.Permission.ReadMedia.check(context)) {
            LocalLibraryKernel.loadNow(context)
        }
        if (PermissionLauncher.Permission.ReadVideo.check(context)) {
            VideoRepository.refresh(context)
        }
    }

    /** 页面权限回调、媒体库变更等后台触发：经共享内核协调器防抖与单飞合并。 */
    fun requestRefreshIfPermitted(context: Context) {
        if (PermissionLauncher.Permission.ReadMedia.check(context)) {
            LocalLibraryKernel.requestRefresh(context, debounced = true)
        }
        if (PermissionLauncher.Permission.ReadVideo.check(context)) {
            VideoRepository.requestRefresh(context, debounced = true)
        }
    }

    /** 启动或权限恢复时使用：仅在尚未加载或上次失败时触发，避免与已就绪状态重复扫描。 */
    fun ensureLoadedIfPermitted(context: Context) {
        if (PermissionLauncher.Permission.ReadMedia.check(context)) {
            val audioState = LocalLibraryKernel.state.value
            if (audioState is LibraryLoadState.Idle || audioState is LibraryLoadState.Failed) {
                LocalLibraryKernel.requestRefresh(context, debounced = true)
            }
        }
        if (PermissionLauncher.Permission.ReadVideo.check(context)) {
            val videoState = VideoRepository.state.value
            if (videoState is LibraryLoadState.Idle || videoState is LibraryLoadState.Failed) {
                VideoRepository.requestRefresh(context, debounced = true)
            }
        }
    }

}
