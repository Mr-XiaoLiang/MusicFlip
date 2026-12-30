package com.lollipop.auditory.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("playlistId"), Index("trackId")],
)
data class PlaylistEntryEntity(
    val playlistId: String,
    val position: Int,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val sampleRate: Int,
    val bitDepth: Int,
    val bitrate: Int,
    val mimeType: String,
    val artworkKey: String?,
    val playbackKind: String,
    val playbackTarget: String,
)

@Entity(
    tableName = "play_history",
    indices = [Index("trackId"), Index("playedAt")],
)
data class PlayHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val duration: Long = 0L,
    val sampleRate: Int = 0,
    val bitDepth: Int = 0,
    val bitrate: Int = 0,
    val mimeType: String = "",
    val artworkKey: String? = null,
    val playbackKind: String = "L",
    val playbackTarget: String = "",
    val playedAt: Long,
    val durationPlayedMs: Long = 0L,
)

@Entity(tableName = "play_counters")
data class PlayCounterEntity(
    @PrimaryKey val trackId: String,
    val playCount: Int,
    val lastPlayedAt: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val duration: Long = 0L,
    val sampleRate: Int = 0,
    val bitDepth: Int = 0,
    val bitrate: Int = 0,
    val mimeType: String = "",
    val artworkKey: String? = null,
    val playbackKind: String = "L",
    val playbackTarget: String = "",
    val addedAt: Long,
)
