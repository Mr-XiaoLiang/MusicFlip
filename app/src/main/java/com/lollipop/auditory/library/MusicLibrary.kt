package com.lollipop.auditory.library

import kotlinx.coroutines.flow.Flow

enum class LibrarySectionKind {
    HORIZONTAL_TRACKS,
    HORIZONTAL_GROUPS,
    VERTICAL_TRACKS,
}

data class LibraryGroup(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkKey: String? = null,
    val request: QueueRequest,
)

data class LibrarySection(
    val id: String,
    val title: String,
    val kind: LibrarySectionKind,
    val tracks: List<Track> = emptyList(),
    val groups: List<LibraryGroup> = emptyList(),
)

interface MusicLibrary {

    val sourceId: String

    val label: String

    fun sections(): Flow<List<LibrarySection>>

    suspend fun queue(request: QueueRequest): PlayQueue

    suspend fun track(id: String): Track?

}
