package com.lollipop.auditory.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.state.UIStateRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class ThemeViewModel : ViewModel() {

    val playingInfo: StateFlow<AudioInfo?> = UIStateRepository.playingInfo
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null,
        )

}
