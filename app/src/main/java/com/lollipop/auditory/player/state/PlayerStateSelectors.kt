package com.lollipop.auditory.player.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 页面按需订阅播放状态的字段级辅助函数：
 * 仅在页面处于活动生命周期时收集，且进度等高频字段变化不会触发无关页面重组。
 */
@Composable
fun PlayerController.currentTrackIdState(): State<String?> {
    return remember(this) {
        state.map { it.currentTrack?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.currentTrack?.id)
}

@Composable
fun PlayerController.hasActiveQueueState(): State<Boolean> {
    return remember(this) {
        state.map { it.queue.tracks.isNotEmpty() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.queue.tracks.isNotEmpty())
}

@Composable
fun PlayerController.offloadEnabledState(): State<Boolean> {
    return remember(this) {
        state.map { it.offloadEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.offloadEnabled)
}

@Composable
fun PlayerController.gaplessEnabledState(): State<Boolean> {
    return remember(this) {
        state.map { it.gaplessOffloadEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.gaplessOffloadEnabled)
}

@Composable
fun PlayerController.playbackSpeedState(): State<Float> {
    return remember(this) {
        state.map { it.playbackSpeed }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.playbackSpeed)
}

@Composable
fun PlayerController.silenceSkipEnabledState(): State<Boolean> {
    return remember(this) {
        state.map { it.silenceSkipEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.silenceSkipEnabled)
}

@Composable
fun PlayerController.volumeNormalizationEnabledState(): State<Boolean> {
    return remember(this) {
        state.map { it.volumeNormalizationEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.volumeNormalizationEnabled)
}

@Composable
fun PlayerController.currentTrackSampleRateState(): State<Int> {
    return remember(this) {
        state.map { it.currentTrack?.sampleRate ?: 0 }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.currentTrack?.sampleRate ?: 0)
}

/** 播放进度高亮区域专用订阅；仅用于需要逐帧/逐秒刷新进度的局部 Composable。 */
@Composable
fun PlayerController.progressState(): State<Pair<Long, Long>> {
    return remember(this) {
        state.map { it.positionMs to it.durationMs }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = state.value.positionMs to state.value.durationMs)
}
