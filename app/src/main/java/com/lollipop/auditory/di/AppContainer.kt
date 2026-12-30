package com.lollipop.auditory.di

import android.content.Context
import androidx.room.Room
import com.lollipop.auditory.data.db.MusicDatabase
import com.lollipop.auditory.data.db.RoomFavoriteRepository
import com.lollipop.auditory.data.db.RoomPlayCounterRepository
import com.lollipop.auditory.data.db.RoomPlayHistoryRepository
import com.lollipop.auditory.data.db.RoomPlaylistRepository
import com.lollipop.auditory.data.store.AppLocaleStore
import com.lollipop.auditory.data.store.SettingsStore
import com.lollipop.auditory.library.FavoriteRepository
import com.lollipop.auditory.library.PlayCounterRepository
import com.lollipop.auditory.library.PlayHistoryRepository
import com.lollipop.auditory.library.PlaylistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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
                .addMigrations(MusicDatabase.MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
            val settings = SettingsStore(appContext)
            instance = Container(
                database = database,
                settings = settings,
                locale = AppLocaleStore(settings),
                playlistRepository = RoomPlaylistRepository(database),
                playHistoryRepository = RoomPlayHistoryRepository(database),
                playCounterRepository = RoomPlayCounterRepository(database),
                favoriteRepository = RoomFavoriteRepository(database),
            )
        }
    }

    fun get(): Container = instance ?: error("AppContainer has not been initialized")

    data class Container(
        val database: MusicDatabase,
        val settings: SettingsStore,
        val locale: AppLocaleStore,
        val playlistRepository: PlaylistRepository,
        val playHistoryRepository: PlayHistoryRepository,
        val playCounterRepository: PlayCounterRepository,
        val favoriteRepository: FavoriteRepository,
    )

}
