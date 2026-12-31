package com.lollipop.auditory.recommend

import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.LocalLibraryKernel
import com.lollipop.auditory.state.LibraryLoadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

sealed interface SimilarPageState {
    data object Loading : SimilarPageState
    data class Content(val content: SimilarContent) : SimilarPageState
    data object Empty : SimilarPageState
    data class InvalidSeed(val seedType: SimilaritySeedType) : SimilarPageState
    data class Error(val message: String?) : SimilarPageState
}

sealed interface SimilarContent {
    val seedTitle: String

    data class Tracks(
        override val seedTitle: String,
        val items: List<SimilarTrackResult>,
    ) : SimilarContent

    data class Artists(
        override val seedTitle: String,
        val items: List<SimilarArtistResult>,
    ) : SimilarContent

    data class Albums(
        override val seedTitle: String,
        val items: List<SimilarAlbumResult>,
    ) : SimilarContent
}

/** 找相似结果读取与内存缓存；仅在结果页处于收集状态时计算，退出页面即停止。 */
object SimilarityRepository {

    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, SimilarContent>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SimilarContent>?): Boolean =
            size > 24
    }

    fun state(seedType: SimilaritySeedType, seedId: String): Flow<SimilarPageState> {
        val container = AppContainer.get()
        val statsFlow = combine(
            container.favoriteRepository.observeAll(),
            container.playCounterRepository.observeTop(1000),
            container.playHistoryRepository.observeRaw(2000),
            container.playlistRepository.observeAll(),
        ) { favorites, counters, history, playlists ->
            buildRecommendationStats(favorites, counters, history, playlists)
        }
        return combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
            statsFlow,
        ) { snapshot, loadState, stats -> Triple(snapshot, loadState, stats) }
            .map { (snapshot, loadState, stats) ->
                compute(seedType, seedId, snapshot, loadState, stats)
            }
            .flowOn(Dispatchers.Default)
            .catch { error -> emit(SimilarPageState.Error(error.message)) }
    }

    private fun compute(
        seedType: SimilaritySeedType,
        seedId: String,
        snapshot: LocalLibraryKernel.Snapshot,
        loadState: LibraryLoadState,
        stats: RecommendationStats,
    ): SimilarPageState {
        if (snapshot.songs.isEmpty()) {
            return when (loadState) {
                is LibraryLoadState.Failed -> SimilarPageState.Error(loadState.message)
                LibraryLoadState.Loading, LibraryLoadState.Idle -> SimilarPageState.Loading
                LibraryLoadState.Ready -> SimilarPageState.Empty
            }
        }
        val cacheKey = listOf(
            snapshot.version.toString(),
            seedType.routeValue,
            seedId,
            stats.favoriteTrackIds.hashCode().toString(),
            stats.counters.hashCode().toString(),
            stats.history.hashCode().toString(),
            stats.playlists.hashCode().toString(),
        ).joinToString("|")
        synchronized(cacheLock) { cache[cacheKey] }?.let { cached ->
            return SimilarPageState.Content(cached)
        }
        val context = SimilarityContext(
            songs = snapshot.songs,
            favoriteTrackIds = stats.favoriteTrackIds,
            historyTrackIds = stats.historyTrackIds,
            playlistTrackIds = stats.playlists,
            playCounts = stats.playCountMap,
        )
        val content: SimilarContent? = when (seedType) {
            SimilaritySeedType.TRACK -> {
                val seed = snapshot.songs.firstOrNull {
                    "local://${it.id}" == seedId || it.id.toString() == seedId
                } ?: return invalidOrLoading(loadState, seedType)
                val items = SimilarityEngine.similarTracks(seed, context)
                if (items.isEmpty()) null else SimilarContent.Tracks(
                    seedTitle = seed.displayName,
                    items = items,
                )
            }
            SimilaritySeedType.ARTIST -> {
                val artistId = seedId.toLongOrNull() ?: return SimilarPageState.InvalidSeed(seedType)
                val seedSongs = snapshot.songs.filter { it.artistId == artistId }
                if (seedSongs.isEmpty()) return invalidOrLoading(loadState, seedType)
                val items = SimilarityEngine.similarArtists(artistId, context)
                if (items.isEmpty()) null else SimilarContent.Artists(
                    seedTitle = seedSongs.first().artist.ifBlank { "Artist $artistId" },
                    items = items,
                )
            }
            SimilaritySeedType.ALBUM -> {
                val albumId = seedId.toLongOrNull() ?: return SimilarPageState.InvalidSeed(seedType)
                val seedSongs = snapshot.songs.filter { it.albumId == albumId }
                if (seedSongs.isEmpty()) return invalidOrLoading(loadState, seedType)
                val items = SimilarityEngine.similarAlbums(albumId, context)
                if (items.isEmpty()) null else SimilarContent.Albums(
                    seedTitle = seedSongs.first().album.ifBlank { "Album $albumId" },
                    items = items,
                )
            }
        }
        if (content == null) return SimilarPageState.Empty
        synchronized(cacheLock) { cache[cacheKey] = content }
        return SimilarPageState.Content(content)
    }

    private fun invalidOrLoading(
        loadState: LibraryLoadState,
        seedType: SimilaritySeedType,
    ): SimilarPageState {
        return when (loadState) {
            LibraryLoadState.Loading, LibraryLoadState.Idle -> SimilarPageState.Loading
            is LibraryLoadState.Failed -> SimilarPageState.Error(loadState.message)
            LibraryLoadState.Ready -> SimilarPageState.InvalidSeed(seedType)
        }
    }
}
