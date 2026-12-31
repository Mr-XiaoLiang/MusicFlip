package com.lollipop.auditory.home

import com.lollipop.auditory.recommend.SimilaritySeedType
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.data.store.TodayDiscoveryCache
import com.lollipop.auditory.data.store.TodayDiscoveryCacheEntry
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.LocalLibraryKernel
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.library.asTrack
import com.lollipop.auditory.recommend.DailyDiscoveryEngine
import com.lollipop.auditory.recommend.DiscoveryConfig
import com.lollipop.auditory.recommend.DiscoveryInputs
import com.lollipop.auditory.recommend.DiscoveryReason
import com.lollipop.auditory.recommend.buildRecommendationStats
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.LibraryLoadState
import com.lollipop.auditory.ui.MagazineCardItem
import com.lollipop.auditory.ui.MagazineCardRail
import com.lollipop.auditory.ui.TrackActionMenuItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate

data class TodayDiscoveryEntry(
    val track: Track,
    val reason: DiscoveryReason,
)

/**
 * 今日发现分区组件：仅在可见且前台激活时读取数据并计算；
 * 关闭或隐藏后由首页停止激活，不产生订阅、计算、缓存读写或后台任务。
 */
class TodayDiscoveryHomeComponent(
    appContext: Context,
) : BaseHomeSectionComponent<List<TodayDiscoveryEntry>>(HomeSectionId.TODAY_DISCOVERY, appContext) {

    private val config = DiscoveryConfig()

    override fun buildFlow(): Flow<HomeSectionState<List<TodayDiscoveryEntry>>> = channelFlow {
        trySend(HomeSectionState.Loading)
        val container = AppContainer.get()
        val settings = container.settings
        val statsFlow = combine(
            container.favoriteRepository.observeAll(),
            container.playCounterRepository.observeTop(1000),
            container.playHistoryRepository.observeRaw(2000),
            container.playlistRepository.observeAll(),
        ) { favorites, counters, history, playlists ->
            buildRecommendationStats(favorites, counters, history, playlists)
        }
        combine(
            LocalLibraryKernel.snapshot,
            LocalLibraryKernel.state,
            statsFlow,
        ) { snapshot, loadState, stats -> Triple(snapshot, loadState, stats) }
            .collectLatest { (snapshot, loadState, stats) ->
                try {
                    if (snapshot.songs.isEmpty()) {
                        val emptyState: HomeSectionState<List<TodayDiscoveryEntry>> = when (loadState) {
                            is LibraryLoadState.Failed -> HomeSectionState.Error(
                                kind = classifySectionError(loadState.message),
                                message = loadState.message,
                            )
                            LibraryLoadState.Loading, LibraryLoadState.Idle -> HomeSectionState.Loading
                            LibraryLoadState.Ready -> HomeSectionState.Empty
                        }
                        trySend(emptyState)
                        return@collectLatest
                    }
                    val today = LocalDate.now().toString()
                    val songsById = snapshot.songs.associateBy { "local://${it.id}" }
                    val cache = settings.readTodayDiscovery()
                    if (cache != null && cache.date == today) {
                        // 当日已有结果时严格复用缓存，不因曲库版本、统计或设置变化重新计算；
                        // 仅剔除已从曲库移除或过滤的曲目，并保持其余曲目顺序不变。
                        val validCachedEntries = cache.entries.filter { songsById.containsKey(it.trackId) }
                        if (validCachedEntries.size != cache.entries.size) {
                            settings.saveTodayDiscovery(
                                cache.copy(
                                    snapshotVersion = snapshot.version,
                                    entries = validCachedEntries,
                                )
                            )
                        }
                        val entries = validCachedEntries.mapNotNull { entry ->
                            songsById[entry.trackId]?.let { song -> entry.toEntry(song.asTrack()) }
                        }
                        trySend(
                            if (entries.isEmpty()) HomeSectionState.Empty
                            else HomeSectionState.Content(entries)
                        )
                        return@collectLatest
                    }
                    if (snapshot.songs.size < config.minLibrarySize) {
                        trySend(HomeSectionState.Empty)
                        return@collectLatest
                    }

                    val generated = DailyDiscoveryEngine.recommend(
                        inputs = DiscoveryInputs(
                            songs = snapshot.songs,
                            favoriteTrackIds = stats.favoriteTrackIds,
                            counters = stats.counters,
                            history = stats.history,
                            playlistTrackIds = stats.playlists,
                            localDate = today,
                            snapshotVersion = snapshot.version,
                            nowMillis = System.currentTimeMillis(),
                        ),
                        config = config,
                    )
                    val resultEntries = generated
                        .take(config.targetSize)
                        .map { TodayDiscoveryCacheEntry(it.trackId, it.reason.name) }
                    if (resultEntries.isEmpty()) {
                        trySend(HomeSectionState.Empty)
                        return@collectLatest
                    }
                    settings.saveTodayDiscovery(
                        TodayDiscoveryCache(
                            date = today,
                            snapshotVersion = snapshot.version,
                            entries = resultEntries,
                        )
                    )
                    val entries = resultEntries.mapNotNull { entry ->
                        songsById[entry.trackId]?.let { song -> entry.toEntry(song.asTrack()) }
                    }
                    trySend(
                        if (entries.isEmpty()) HomeSectionState.Empty
                        else HomeSectionState.Content(entries)
                    )
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Throwable) {
                    trySend(
                        HomeSectionState.Error(
                            kind = classifySectionError(error.message),
                            message = error.message,
                        )
                    )
                }
            }
    }.flowOn(Dispatchers.Default)

    private fun TodayDiscoveryCacheEntry.toEntry(track: Track): TodayDiscoveryEntry {
        val parsedReason = DiscoveryReason.entries.firstOrNull { it.name == reason }
            ?: DiscoveryReason.EXPLORATION
        return TodayDiscoveryEntry(track = track, reason = parsedReason)
    }

    override fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>) {
        item(key = sectionItemKey(id, "content")) {
            val title = stringResource(R.string.section_today_discovery)
            HomeSectionShell(
                title = title,
                state = state,
                onRetry = { retry() },
            ) { content ->
                val entries = (content.data as? List<*>)
                    ?.filterIsInstance<TodayDiscoveryEntry>()
                    .orEmpty()
                androidx.compose.material3.Text(
                    text = stringResource(R.string.today_discovery_summary),
                    fontSize = 13.sp,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                val queue = PlayQueue(
                    id = "today_discovery/${LocalDate.now()}",
                    title = title,
                    tracks = entries.map { it.track },
                )
                MagazineCardRail(
                    items = entries.map { entry ->
                        MagazineCardItem(
                            key = "discovery-${entry.track.id}",
                            title = entry.track.displayName,
                            subtitle = stringResource(discoveryReasonRes(entry.reason)),
                            seed = entry.track.colorHash,
                            track = entry.track,
                            menuItems = { dismiss ->
                                TrackActionMenuItems(
                                    track = entry.track,
                                    onDismiss = dismiss,
                                    onFindSimilar = {
                                        host.navController.navigate(
                                            AppRoute.similar(SimilaritySeedType.TRACK.routeValue, entry.track.id)
                                        )
                                    },
                                ) { action ->
                                    host.interaction.handleAction(action, entry.track, queue, host.controller)
                                }
                            },
                        )
                    },
                    onClick = { card ->
                        val index = queue.tracks.indexOfFirst { it.id == card.track?.id }
                        if (index >= 0) {
                            host.interaction.onClick(
                                queue = queue,
                                index = index,
                                controller = host.controller,
                                policy = host.policy,
                                currentTrackId = host.currentTrackId,
                                hasActiveQueue = host.hasActiveQueue,
                            )
                        }
                    },
                )
            }
        }
    }

    private fun discoveryReasonRes(reason: DiscoveryReason): Int = when (reason) {
        DiscoveryReason.FAVORITE_ARTIST -> R.string.discovery_reason_favorite_artist
        DiscoveryReason.FAVORITE_GENRE -> R.string.discovery_reason_favorite_genre
        DiscoveryReason.ADJACENT -> R.string.discovery_reason_adjacent
        DiscoveryReason.REDISCOVER -> R.string.discovery_reason_rediscover
        DiscoveryReason.RECENT_ADDED -> R.string.discovery_reason_recent_added
        DiscoveryReason.EXPLORATION -> R.string.discovery_reason_exploration
        DiscoveryReason.CO_OCCURRENCE -> R.string.discovery_reason_cooccurrence
    }

}
