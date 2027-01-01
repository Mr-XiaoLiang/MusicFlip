package com.lollipop.auditory.audio

import com.lollipop.auditory.library.Track

/** 浏览树的单个节点；browsable 为目录节点，track 为可播放叶子。 */
data class BrowseNode(
    val mediaId: String,
    val title: String,
    val browsable: Boolean,
    val track: Track? = null,
)

/** 歌单的浏览摘要，隔离持久化层与浏览树纯逻辑。 */
data class BrowsePlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track>,
)

/**
 * Android Auto 与 MediaBrowser 的目录树纯逻辑：
 * 根目录下提供歌曲、专辑、歌手、歌单与最近播放五类分区；专辑与歌手按曲目元数据聚合。
 */
object BrowseTree {

    const val ROOT_ID = "root"
    const val SONGS_ID = "songs"
    const val ALBUMS_ID = "albums"
    const val ARTISTS_ID = "artists"
    const val PLAYLISTS_ID = "playlists"
    const val RECENT_ID = "recent"
    const val ALBUM_PREFIX = "album:"
    const val ARTIST_PREFIX = "artist:"
    const val PLAYLIST_PREFIX = "playlist:"

    fun root(): List<BrowseNode> = listOf(
        BrowseNode(SONGS_ID, "songs", browsable = true),
        BrowseNode(ALBUMS_ID, "albums", browsable = true),
        BrowseNode(ARTISTS_ID, "artists", browsable = true),
        BrowseNode(PLAYLISTS_ID, "playlists", browsable = true),
        BrowseNode(RECENT_ID, "recent", browsable = true),
    )

    fun children(
        parentId: String,
        tracks: List<Track>,
        playlists: List<BrowsePlaylist>,
        page: Int,
        pageSize: Int,
    ): List<BrowseNode> {
        val all = when {
            parentId == ROOT_ID -> root()
            parentId == SONGS_ID -> tracks.map { playable(it) }
            parentId == ALBUMS_ID -> groups(tracks, ALBUM_PREFIX) { it.album.ifBlank { "—" } }
            parentId == ARTISTS_ID -> groups(tracks, ARTIST_PREFIX) { it.artist.ifBlank { "—" } }
            parentId == PLAYLISTS_ID -> playlists.map {
                BrowseNode(PLAYLIST_PREFIX + it.id, it.name, browsable = true)
            }
            parentId == RECENT_ID -> tracks.take(RECENT_LIMIT).map { playable(it) }
            parentId.startsWith(ALBUM_PREFIX) -> {
                val key = parentId.removePrefix(ALBUM_PREFIX)
                tracks.filter { it.album.ifBlank { "—" } == key }.map { playable(it) }
            }
            parentId.startsWith(ARTIST_PREFIX) -> {
                val key = parentId.removePrefix(ARTIST_PREFIX)
                tracks.filter { it.artist.ifBlank { "—" } == key }.map { playable(it) }
            }
            parentId.startsWith(PLAYLIST_PREFIX) -> {
                val playlist = playlists.firstOrNull { it.id == parentId.removePrefix(PLAYLIST_PREFIX) }
                playlist?.tracks?.map { playable(it) } ?: emptyList()
            }
            else -> emptyList()
        }
        if (page < 0 || pageSize <= 0) return all
        val from = page * pageSize
        if (from >= all.size) return emptyList()
        return all.subList(from, (from + pageSize).coerceAtMost(all.size))
    }

    /** 按媒体 ID 解析单个节点；目录与叶子统一支持，便于浏览器取单项。 */
    fun item(mediaId: String, tracks: List<Track>, playlists: List<BrowsePlaylist>): BrowseNode? {
        if (mediaId == ROOT_ID) return BrowseNode(ROOT_ID, ROOT_ID, browsable = true)
        tracks.firstOrNull { it.id == mediaId }?.let { return playable(it) }
        playlists.firstOrNull { PLAYLIST_PREFIX + it.id == mediaId }?.let {
            return BrowseNode(mediaId, it.name, browsable = true)
        }
        return null
    }

    private fun playable(track: Track) = BrowseNode(
        mediaId = track.id,
        title = track.displayName,
        browsable = false,
        track = track,
    )

    private fun groups(tracks: List<Track>, prefix: String, keyOf: (Track) -> String): List<BrowseNode> {
        val seen = LinkedHashSet<String>()
        tracks.forEach { seen.add(keyOf(it)) }
        return seen.map { key -> BrowseNode(prefix + key, key, browsable = true) }
    }

    private const val RECENT_LIMIT = 50

}
