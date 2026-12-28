package com.lollipop.auditory.library

import androidx.compose.runtime.staticCompositionLocalOf

val LocalLibraryRegistry = staticCompositionLocalOf<LibraryRegistry> {
    error("No LibraryRegistry provided")
}

class LibraryRegistry(
    libraries: List<MusicLibrary> = listOf(LocalMediaLibrary()),
) {
    private val librariesById = libraries.associateBy { it.sourceId }

    val all: List<MusicLibrary> get() = librariesById.values.toList()

    fun get(sourceId: String): MusicLibrary? = librariesById[sourceId]
}
