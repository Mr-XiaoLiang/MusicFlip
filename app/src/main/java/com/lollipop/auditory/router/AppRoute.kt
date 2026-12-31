package com.lollipop.auditory.router

import android.net.Uri

object AppRoute {
    const val HOME = "home"
    const val SONGS = "songs"
    const val ALBUM = "album/{albumId}"
    const val ARTIST = "artist/{artistId}"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val PERMISSIONS = "permissions"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST = "playlist/{playlistId}"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val HOME_MANAGE = "home_manage"
    const val SEARCH = "search"
    const val COLLECTION = "collection/{sourceId}/{collectionType}?collectionId={collectionId}"
    const val ARG_SOURCE_ID = "sourceId"
    const val ARG_COLLECTION_TYPE = "collectionType"
    const val ARG_COLLECTION_ID = "collectionId"

    /** collectionId 可能包含文件夹路径斜杠与中文，统一作为查询参数编码传递。 */
    fun collection(sourceId: String, collectionType: String, collectionId: String): String =
        "collection/${Uri.encode(sourceId)}/${Uri.encode(collectionType)}?collectionId=${Uri.encode(collectionId)}"

    const val ARG_ALBUM_ID = "albumId"
    const val ARG_ARTIST_ID = "artistId"
    const val ARG_PLAYLIST_ID = "playlistId"

    fun album(albumId: Long): String = "album/$albumId"
    fun artist(artistId: Long): String = "artist/$artistId"
    fun playlist(playlistId: String): String = "playlist/$playlistId"
}
