package com.lollipop.auditory.library

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.lollipop.auditory.di.AppContainer

val LocalLibraryRegistry = staticCompositionLocalOf<LibraryRegistry> {
    error("No LibraryRegistry provided")
}

class LibraryRegistry(
    context: Context,
    libraries: List<MusicLibrary> = listOf(
        LocalMediaLibrary(context),
        PlaylistLibrary(AppContainer.get().playlistRepository, context),
        SmartPlaylistLibrary(
            context,
            AppContainer.get().playHistoryRepository,
            AppContainer.get().playCounterRepository,
            AppContainer.get().favoriteRepository,
        ),
    ),
) {
    private val librariesById = libraries.associateBy { it.sourceId }

    val all: List<MusicLibrary> get() = librariesById.values.toList()

    fun get(sourceId: String): MusicLibrary? = librariesById[sourceId]
}
