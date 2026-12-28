package com.lollipop.auditory.library

data class PlayQueue(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val tracks: List<Track> = emptyList(),
) {
    val isEmpty: Boolean get() = tracks.isEmpty()
}
