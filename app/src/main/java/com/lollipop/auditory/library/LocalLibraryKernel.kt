package com.lollipop.auditory.library

import android.content.Context
import com.lollipop.auditory.data.AlbumInfo
import com.lollipop.auditory.data.ArtistInfo
import com.lollipop.auditory.data.AudioFiltering
import com.lollipop.auditory.data.AudioInfo
import com.lollipop.auditory.data.AudioManager
import com.lollipop.auditory.data.LibraryFilters
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.state.LibraryLoadState
import com.lollipop.auditory.state.SharedTaskCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 本地曲库共享内核；文件夹、风格、年份、歌曲、专辑与歌手分区共用同一份快照与任务调度。
 * 内核只维护数据、缓存与任务，不持有任何界面状态；刷新动作统一经协调器防抖与单飞。
 */
object LocalLibraryKernel {

    data class Snapshot(
        val version: Long,
        val songs: List<AudioInfo>,
    )

    data class FolderProjection(
        val path: String,
        val folderName: String,
        val songs: List<AudioInfo>,
    )

    data class GenreProjection(
        val genre: String,
        val songs: List<AudioInfo>,
    )

    data class YearProjection(
        val year: Int,
        val songs: List<AudioInfo>,
    )

    private val stateLock = Any()
    private val loadMutex = Mutex()
    private val projectionLock = Any()
    private val projectionCache = LinkedHashMap<Pair<Long, String>, Any>()

    @Volatile
    private var appContext: Context? = null

    private var rawSongs: List<AudioInfo> = emptyList()
    private var filters = LibraryFilters()
    private var versionCounter = 0L
    @Volatile
    private var lastCompletedAt = 0L

    private val snapshotFlow = MutableStateFlow(Snapshot(0L, emptyList()))
    private val songsFlow = MutableStateFlow<List<AudioInfo>>(emptyList())
    private val stateFlow = MutableStateFlow<LibraryLoadState>(LibraryLoadState.Idle)

    val snapshot: StateFlow<Snapshot> = snapshotFlow.asStateFlow()
    val songs: StateFlow<List<AudioInfo>> = songsFlow.asStateFlow()
    val state: StateFlow<LibraryLoadState> = stateFlow.asStateFlow()

    private val coordinator: SharedTaskCoordinator by lazy {
        SharedTaskCoordinator(
            scope = AppContainer.appScope,
            debounceMs = DEBOUNCE_MS,
            task = { appContext?.let { loadNow(it, skipIfFresh = true) } },
        )
    }

    /** 请求范围刷新；后台触发经过防抖，显式重试立即触发但同样单飞合并。 */
    fun requestRefresh(context: Context, debounced: Boolean = true) {
        appContext = context.applicationContext
        coordinator.request(debounced)
    }

    fun retry(context: Context) {
        requestRefresh(context, debounced = false)
    }

    fun setFilters(next: LibraryFilters) {
        synchronized(stateLock) {
            if (filters == next) return
            filters = next
            versionCounter++
            val visible = AudioFiltering.apply(rawSongs, next)
            snapshotFlow.value = Snapshot(versionCounter, visible)
            songsFlow.value = visible
        }
    }

    /** 直接执行一次加载并等待结果；供服务启动等需要确定完成的场景使用。 */
    suspend fun loadNow(context: Context, skipIfFresh: Boolean = false): Boolean {
        appContext = context.applicationContext
        return loadMutex.withLock {
            val ctx = appContext ?: return@withLock false
            val now = System.currentTimeMillis()
            if (skipIfFresh && stateFlow.value == LibraryLoadState.Ready && now - lastCompletedAt < FRESH_WINDOW_MS) {
                return@withLock true
            }
            stateFlow.value = LibraryLoadState.Loading
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val all = ArrayList<AudioInfo>()
                    var index = 0
                    while (true) {
                        val pageSize = 200
                        val page = AudioManager.loadSync(
                            context = ctx,
                            limit = pageSize,
                            offset = pageSize * index,
                        )
                        if (page.isEmpty()) break
                        all.addAll(page)
                        index++
                        kotlinx.coroutines.yield()
                    }
                    all
                }
                synchronized(stateLock) {
                    rawSongs = loaded
                    versionCounter++
                    val visible = AudioFiltering.apply(loaded, filters)
                    snapshotFlow.value = Snapshot(versionCounter, visible)
                    songsFlow.value = visible
                }
                lastCompletedAt = System.currentTimeMillis()
                stateFlow.value = LibraryLoadState.Ready
                true
            } catch (cancel: CancellationException) {
                stateFlow.value = LibraryLoadState.Idle
                throw cancel
            } catch (error: Throwable) {
                stateFlow.value = LibraryLoadState.Failed(error.message ?: error.javaClass.simpleName)
                false
            }
        }
    }

    // ---------- 共享投影缓存：按快照版本计算一次，供各分区组件独立读取 ----------

    fun albumProjection(snapshot: Snapshot): List<AlbumInfo> = cachedProjection(snapshot, "albums") {
        snapshot.songs.groupBy { it.albumId }
            .map { (id, list) -> AlbumInfo.build(id, list) }
            .filter { it.title.isNotBlank() }
    }

    fun artistProjection(snapshot: Snapshot): List<ArtistInfo> = cachedProjection(snapshot, "artists") {
        snapshot.songs.groupBy { it.artistId }
            .map { (id, list) -> ArtistInfo.build(id, list) }
            .filter { it.name.isNotBlank() }
    }

    fun folderProjection(snapshot: Snapshot): List<FolderProjection> = cachedProjection(snapshot, "folders") {
        snapshot.songs.groupBy { it.path.substringBeforeLast('/') }
            .filter { it.key.isNotBlank() }
            .map { (path, list) ->
                FolderProjection(
                    path = path,
                    folderName = list.firstOrNull()?.folderName?.ifBlank { path.substringAfterLast('/') }
                        ?: path.substringAfterLast('/'),
                    songs = list,
                )
            }
    }

    fun genreProjection(snapshot: Snapshot): List<GenreProjection> = cachedProjection(snapshot, "genres") {
        snapshot.songs.groupBy { it.genre.ifBlank { "" } }
            .map { (genre, list) -> GenreProjection(genre = genre, songs = list) }
    }

    fun yearProjection(snapshot: Snapshot): List<YearProjection> = cachedProjection(snapshot, "years") {
        snapshot.songs.groupBy { it.year.takeIf { year -> year > 0 } ?: 0 }
            .map { (year, list) -> YearProjection(year = year, songs = list) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> cachedProjection(snapshot: Snapshot, key: String, compute: () -> T): T {
        val cacheKey = snapshot.version to key
        synchronized(projectionLock) {
            projectionCache[cacheKey]?.let { return it as T }
        }
        val value = compute()
        synchronized(projectionLock) {
            if (projectionCache.size > CACHE_LIMIT) projectionCache.clear()
            projectionCache[cacheKey] = value
        }
        return value
    }

    private const val DEBOUNCE_MS = 300L
    private const val FRESH_WINDOW_MS = 1000L
    private const val CACHE_LIMIT = 64
}
