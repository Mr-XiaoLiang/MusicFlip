package com.lollipop.auditory.di

import android.content.Context
import androidx.room.Room
import com.lollipop.auditory.data.LibraryFilters
import com.lollipop.auditory.data.db.MusicDatabase
import com.lollipop.auditory.data.db.RoomFavoriteRepository
import com.lollipop.auditory.data.db.RoomPlayCounterRepository
import com.lollipop.auditory.data.db.RoomPlayHistoryRepository
import com.lollipop.auditory.data.db.RoomPlaylistRepository
import com.lollipop.auditory.data.store.AppLocaleStore
import com.lollipop.auditory.data.store.SettingsStore
import com.lollipop.auditory.data.store.TagOverrideStore
import com.lollipop.auditory.library.FavoriteRepository
import com.lollipop.auditory.library.PlayCounterRepository
import com.lollipop.auditory.library.PlayHistoryRepository
import com.lollipop.auditory.library.PlaybackCatalog
import com.lollipop.auditory.library.PlaylistRepository
import com.lollipop.auditory.output.network.CastStore
import com.lollipop.auditory.player.state.PlaybackStateStore
import com.lollipop.auditory.state.AudioRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** 全局依赖入口；在 LApplication 中初始化，避免各页面自行持有数据库实例。 */
object AppContainer {

    /** 应用级协程作用域，用于不随页面或对话框销毁而取消的持久化写入。 */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var instance: Container? = null

    fun init(context: Context) {
        if (instance != null) return
        synchronized(this) {
            if (instance != null) return
            val appContext = context.applicationContext
            val database = Room.databaseBuilder(appContext, MusicDatabase::class.java, "musicflip.db")
                .addMigrations(*MusicDatabase.MIGRATIONS)
                .build()
            val settings = SettingsStore(appContext)
            val tagOverrides = TagOverrideStore(appContext)
            val playbackState = PlaybackStateStore()
            val catalog = PlaybackCatalog(appContext, playbackState)
            val castStore = CastStore()
            val container = Container(
                appContext = appContext,
                database = database,
                settings = settings,
                tagOverrides = tagOverrides,
                locale = AppLocaleStore(settings),
                playlistRepository = RoomPlaylistRepository(database),
                playHistoryRepository = RoomPlayHistoryRepository(database),
                playCounterRepository = RoomPlayCounterRepository(database),
                favoriteRepository = RoomFavoriteRepository(database),
                playbackState = playbackState,
                catalog = catalog,
                castStore = castStore,
            )
            instance = container
            catalog.start(appScope)
            appScope.launch {
                combine(settings.filterRecordings, settings.filterShortAudio) { recordings, short ->
                    LibraryFilters(filterRecordings = recordings, filterShortAudio = short)
                }.collect { AudioRepository.setFilters(it) }
            }
        }
    }

    fun get(): Container = instance ?: error("AppContainer has not been initialized")

    data class Container(
        val appContext: Context,
        val database: MusicDatabase,
        val settings: SettingsStore,
        val tagOverrides: TagOverrideStore,
        val locale: AppLocaleStore,
        val playlistRepository: PlaylistRepository,
        val playHistoryRepository: PlayHistoryRepository,
        val playCounterRepository: PlayCounterRepository,
        val favoriteRepository: FavoriteRepository,
        val playbackState: PlaybackStateStore,
        val catalog: PlaybackCatalog,
        val castStore: CastStore,
    )

}
