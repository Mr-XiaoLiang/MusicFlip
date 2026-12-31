package com.lollipop.auditory.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        PlayHistoryEntity::class,
        PlayCounterEntity::class,
        FavoriteEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MusicDatabase : RoomDatabase() {

    abstract fun playlistDao(): PlaylistDao

    abstract fun playlistEntryDao(): PlaylistEntryDao

    abstract fun historyDao(): HistoryDao

    abstract fun statsDao(): StatsDao

    companion object {

        /** 为历史与收藏补齐曲目快照列，保留既有歌单与统计数据。 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("play_history", "favorites").forEach { table ->
                    db.execSQL("ALTER TABLE $table ADD COLUMN album TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN duration INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE $table ADD COLUMN sampleRate INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE $table ADD COLUMN bitDepth INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE $table ADD COLUMN bitrate INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE $table ADD COLUMN mimeType TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN artworkKey TEXT")
                    db.execSQL("ALTER TABLE $table ADD COLUMN playbackKind TEXT NOT NULL DEFAULT 'L'")
                    db.execSQL("ALTER TABLE $table ADD COLUMN playbackTarget TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_history_trackId` ON `play_history` (`trackId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_history_playedAt` ON `play_history` (`playedAt`)")
            }
        }

        /** 所有迁移按版本顺序集中登记；数据库构建不再启用破坏性回退。 */
        @JvmField
        val MIGRATIONS = arrayOf<Migration>(MIGRATION_1_2)
    }

}
