package com.lollipop.auditory.router

object AppRoute {
    const val HOME = "home"
    const val SONGS = "songs"
    const val ALBUM = "album/{albumId}"
    const val ARTIST = "artist/{artistId}"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST = "playlist/{playlistId}"

    const val ARG_ALBUM_ID = "albumId"
    const val ARG_ARTIST_ID = "artistId"
    const val ARG_PLAYLIST_ID = "playlistId"

    fun album(albumId: Long): String = "album/$albumId"
    fun artist(artistId: Long): String = "artist/$artistId"
    fun playlist(playlistId: String): String = "playlist/$playlistId"
}
