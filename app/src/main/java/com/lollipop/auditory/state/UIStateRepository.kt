package com.lollipop.auditory.state

import androidx.palette.graphics.Palette
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.ui.MonetColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object UIStateRepository {

    private val playingInfoFlow = MutableStateFlow(AudioInfo.EMPTY)
    private val darkModeFlow = MutableStateFlow(false)
    private val playingThemeFlow = MutableStateFlow(MonetColor.createNeutralTheme(false))

    private var playingPalette: Palette? = null
    private var currentColorHash: Int? = null

    /**
     * 正在播放的歌曲的信息
     */
    val playingInfo = playingInfoFlow.asStateFlow()

    /**
     * 是否暗色模式
     */
    val isDarkMode = darkModeFlow.asStateFlow()

    /**
     * 正在播放的歌曲的主题色
     */
    val playingTheme = playingThemeFlow.asStateFlow()

    /**
     * 暗色模式变化时，更新 UI 状态
     */
    fun onDarkModeChanged(isDarkMode: Boolean) {
        if (darkModeFlow.value == isDarkMode) {
            return
        }
        darkModeFlow.update { isDarkMode }
        updateTheme()
    }

    fun onTrackColorChanged(colorHash: Int) {
        currentColorHash = colorHash
        playingPalette = null
        updateTheme()
    }

    fun onTrackPaletteChanged(colorHash: Int, palette: Palette?) {
        if (colorHash != currentColorHash) {
            return
        }
        playingPalette = palette
        updateTheme()
    }

    private fun updateTheme() {
        val hash = currentColorHash
        playingThemeFlow.value = if (hash == null) {
            MonetColor.createNeutralTheme(darkModeFlow.value)
        } else {
            MonetColor.createTheme(
                palette = playingPalette,
                hash = hash,
                isDarkMode = darkModeFlow.value,
            )
        }
    }

}
