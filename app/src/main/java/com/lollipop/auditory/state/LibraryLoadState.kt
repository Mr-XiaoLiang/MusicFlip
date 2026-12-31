package com.lollipop.auditory.state

/** 曲库扫描状态；界面据此展示加载、失败与重试入口。 */
sealed interface LibraryLoadState {
    data object Idle : LibraryLoadState
    data object Loading : LibraryLoadState
    data object Ready : LibraryLoadState
    data class Failed(val message: String) : LibraryLoadState
}
