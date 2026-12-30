package com.lollipop.auditory.data

import com.lollipop.auditory.library.Track

/** 排序顺序的纯逻辑解析，供视图模型、页面与 JVM 单测共用。 */
object SortOrderResolver {

    fun sortSongs(songs: List<AudioInfo>, order: SortOrder.Songs): List<AudioInfo> = when (order) {
        SortOrder.Songs.BY_TITLE_ASC -> songs.sortedBy { it.displayName }
        SortOrder.Songs.BY_TITLE_DESC -> songs.sortedByDescending { it.displayName }
        SortOrder.Songs.BY_DATE_ADDED_ASC -> songs.sortedBy { it.dateAdded }
        SortOrder.Songs.BY_DATE_ADDED_DESC -> songs.sortedByDescending { it.dateAdded }
        SortOrder.Songs.BY_ARTIST_ASC -> songs.sortedBy { it.artist }
        SortOrder.Songs.BY_ARTIST_DESC -> songs.sortedByDescending { it.artist }
        SortOrder.Songs.BY_YEAR_ASC -> songs.sortedBy { it.year }
        SortOrder.Songs.BY_YEAR_DESC -> songs.sortedByDescending { it.year }
        SortOrder.Songs.BY_RANDOM -> songs.shuffled()
    }

    fun sortAlbums(albums: List<AlbumInfo>, order: SortOrder.Albums): List<AlbumInfo> = when (order) {
        SortOrder.Albums.BY_TITLE_ASC -> albums.sortedBy { it.title }
        SortOrder.Albums.BY_TITLE_DESC -> albums.sortedByDescending { it.title }
        SortOrder.Albums.BY_DATE_ADDED_ASC -> albums.sortedBy { it.dateAdded }
        SortOrder.Albums.BY_DATE_ADDED_DESC -> albums.sortedByDescending { it.dateAdded }
        SortOrder.Albums.BY_ALBUMS_ARTIST_ASC -> albums.sortedBy { it.artist }
        SortOrder.Albums.BY_ALBUMS_ARTIST_DESC -> albums.sortedByDescending { it.artist }
        SortOrder.Albums.BY_YEAR_ASC -> albums.sortedBy { it.year }
        SortOrder.Albums.BY_YEAR_DESC -> albums.sortedByDescending { it.year }
        SortOrder.Albums.BY_RANDOM -> albums.shuffled()
    }

    fun sortArtists(artists: List<ArtistInfo>, order: SortOrder.Artists): List<ArtistInfo> = when (order) {
        SortOrder.Artists.BY_TITLE_ASC -> artists.sortedBy { it.name }
        SortOrder.Artists.BY_TITLE_DESC -> artists.sortedByDescending { it.name }
        SortOrder.Artists.BY_RANDOM -> artists.shuffled()
    }

    fun sortTracks(tracks: List<Track>, order: SortOrder.Songs): List<Track> = when (order) {
        SortOrder.Songs.BY_TITLE_ASC -> tracks.sortedBy { it.displayName }
        SortOrder.Songs.BY_TITLE_DESC -> tracks.sortedByDescending { it.displayName }
        SortOrder.Songs.BY_ARTIST_ASC -> tracks.sortedBy { it.artist }
        SortOrder.Songs.BY_ARTIST_DESC -> tracks.sortedByDescending { it.artist }
        else -> tracks
    }
}
