package com.lollipop.auditory.model

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lollipop.auditory.data.AlbumInfo
import com.lollipop.auditory.data.ArtistInfo
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.data.SortOrder
import com.lollipop.auditory.data.SortOrderResolver
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.state.AudioRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val LocalAudioViewModel = staticCompositionLocalOf<AudioViewModel> {
    error("No ViewModel provided")
}

class AudioViewModel : ViewModel() {

    private val settings get() = AppContainer.get().settings

    val songsSortOrder: StateFlow<SortOrder.Songs> = settings.songSortOrder
        .stateIn(viewModelScope, SharingStarted.Eagerly, SortOrder.Songs.BY_TITLE_ASC)

    val albumsSortOrder: StateFlow<SortOrder.Albums> = settings.albumSortOrder
        .stateIn(viewModelScope, SharingStarted.Eagerly, SortOrder.Albums.BY_TITLE_ASC)

    val artistsSortOrder: StateFlow<SortOrder.Artists> = settings.artistSortOrder
        .stateIn(viewModelScope, SharingStarted.Eagerly, SortOrder.Artists.BY_TITLE_ASC)

    val songs: StateFlow<List<AudioInfo>> by lazy {
        AudioRepository.audioList
            .combine(songsSortOrder) { songs, order ->
                withContext(Dispatchers.Default) { SortOrderResolver.sortSongs(songs, order) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    val albums: StateFlow<List<AlbumInfo>> by lazy {
        AudioRepository.audioList
            .combine(albumsSortOrder) { songs, order ->
                withContext(Dispatchers.Default) {
                    val albumList = songs.groupBy { it.albumId }
                        .map { (id, list) -> AlbumInfo.build(id, list) }
                    SortOrderResolver.sortAlbums(albumList, order)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    val artists: StateFlow<List<ArtistInfo>> by lazy {
        AudioRepository.audioList
            .combine(artistsSortOrder) { songs, order ->
                withContext(Dispatchers.Default) {
                    val artistList = songs.groupBy { it.artistId }
                        .map { (id, list) -> ArtistInfo.build(id, list) }
                    SortOrderResolver.sortArtists(artistList, order)
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    fun changeSongsSortOrder(order: SortOrder.Songs) {
        viewModelScope.launch { settings.setSongSortOrder(order) }
    }

    fun changeAlbumsSortOrder(order: SortOrder.Albums) {
        viewModelScope.launch { settings.setAlbumSortOrder(order) }
    }

    fun changeArtistsSortOrder(order: SortOrder.Artists) {
        viewModelScope.launch { settings.setArtistSortOrder(order) }
    }

    fun refresh(context: Context) {
        viewModelScope.launch {
            AudioRepository.refreshAudioList(context)
        }
    }

}
