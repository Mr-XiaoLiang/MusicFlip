package com.lollipop.auditory.data.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lollipop.auditory.data.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

import kotlinx.coroutines.flow.map

private val Context.musicFlipSettings: DataStore<Preferences> by preferencesDataStore(name = "musicflip_settings")

/** 应用偏好持久化；与曲库/歌单数据库解耦，承担开关、策略与会话恢复位置。 */
class SettingsStore(context: Context) {

    private val dataStore = context.applicationContext.musicFlipSettings

    val preferences: Flow<Preferences> = dataStore.data.catch { emit(emptyPreferences()) }

    fun <T> flow(key: Preferences.Key<T>, default: T): Flow<T> {
        return preferences.map { it[key] ?: default }.distinctUntilChanged()
    }

    suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        dataStore.edit { it[key] = value }
    }

    val trackClickPolicy: Flow<TrackClickPolicy> = flow(Keys.TRACK_CLICK_POLICY, Defaults.TRACK_CLICK_POLICY)
        .map { TrackClickPolicy.fromRaw(it) }

    val offloadEnabled: Flow<Boolean> = flow(Keys.OFFLOAD_ENABLED, Defaults.OFFLOAD_ENABLED)

    val gaplessOffloadEnabled: Flow<Boolean> = flow(Keys.GAPLESS_OFFLOAD_ENABLED, Defaults.GAPLESS_OFFLOAD_ENABLED)

    val maskEnabled: Flow<Boolean> = flow(Keys.MASK_ENABLED, Defaults.MASK_ENABLED)

    /** 首页隐藏分区；首页渲染与首页管理页共享同一偏好。 */
    val sleepTimerEndAt: Flow<Long> = flow(Keys.SLEEP_TIMER_END_AT, Defaults.SLEEP_TIMER_END_AT)

    suspend fun setSleepTimerEndAt(endAt: Long) {
        put(Keys.SLEEP_TIMER_END_AT, endAt)
    }

    /** 清空队列后同步清除恢复快照，避免重启后恢复已被清空的队列。 */
    suspend fun clearPlaybackQueue() {
        dataStore.edit { preferences ->
            preferences.remove(Keys.LAST_QUEUE_ID)
            preferences.remove(Keys.LAST_QUEUE_TITLE)
            preferences.remove(Keys.LAST_QUEUE_SUBTITLE)
            preferences.remove(Keys.LAST_QUEUE_TRACKS)
            preferences.remove(Keys.LAST_INDEX)
            preferences.remove(Keys.LAST_TRACK_ID)
            preferences.remove(Keys.LAST_POSITION_MS)
        }
    }

    /** 仅更新播放进度，避免高频重写完整队列快照。 */
    suspend fun savePlaybackPosition(positionMs: Long) {
        dataStore.edit { preferences ->
            preferences[Keys.LAST_POSITION_MS] = positionMs
        }
    }

    /** 队列、当前索引或播放模式变化时写入完整队列快照，供重启后恢复整个播放列表。 */
    suspend fun savePlaybackQueue(
        queueId: String,
        title: String,
        subtitle: String,
        encodedTracks: String,
        index: Int,
        trackId: String,
        positionMs: Long,
        playMode: String,
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.LAST_QUEUE_ID] = queueId
            preferences[Keys.LAST_QUEUE_TITLE] = title
            preferences[Keys.LAST_QUEUE_SUBTITLE] = subtitle
            preferences[Keys.LAST_QUEUE_TRACKS] = encodedTracks
            preferences[Keys.LAST_INDEX] = index
            preferences[Keys.LAST_TRACK_ID] = trackId
            preferences[Keys.LAST_POSITION_MS] = positionMs
            preferences[Keys.PLAY_MODE] = playMode
        }
    }

    val homeHiddenSections: Flow<Set<HomeSectionId>> = flow(
        Keys.HOME_HIDDEN_SECTIONS,
        Defaults.HOME_HIDDEN_SECTIONS,
    ).map { HomeSectionVisibility.decode(it) }

    /** 首页分区顺序；歌曲固定末位，隐藏分区也保留位置。 */
    val homeSectionOrder: Flow<List<HomeSectionId>> = flow(
        Keys.HOME_SECTION_ORDER,
        Defaults.HOME_SECTION_ORDER,
    ).map { HomeSectionOrder.decode(it) }

    suspend fun saveHomeSectionOrder(order: List<HomeSectionId>) {
        dataStore.edit { preferences ->
            val normalized = HomeSectionOrder.encode(order)
            if (preferences[Keys.HOME_SECTION_ORDER] != normalized) {
                preferences[Keys.HOME_SECTION_ORDER] = normalized
            }
        }
    }

    suspend fun setHomeSectionVisible(section: HomeSectionId, visible: Boolean) {
        dataStore.edit { preferences ->
            val current = HomeSectionVisibility.decode(
                preferences[Keys.HOME_HIDDEN_SECTIONS] ?: Defaults.HOME_HIDDEN_SECTIONS,
            )
            val next = HomeSectionVisibility.setVisible(current, section, visible)
            preferences[Keys.HOME_HIDDEN_SECTIONS] = HomeSectionVisibility.encode(next)
        }
    }

    val songSortOrder: Flow<SortOrder.Songs> = flow(Keys.SONG_SORT_ORDER, Defaults.SONG_SORT_ORDER)
        .map { runCatching { SortOrder.Songs.valueOf(it) }.getOrDefault(SortOrder.Songs.BY_TITLE_ASC) }

    val albumSortOrder: Flow<SortOrder.Albums> = flow(Keys.ALBUM_SORT_ORDER, Defaults.ALBUM_SORT_ORDER)
        .map { runCatching { SortOrder.Albums.valueOf(it) }.getOrDefault(SortOrder.Albums.BY_TITLE_ASC) }

    val artistSortOrder: Flow<SortOrder.Artists> = flow(Keys.ARTIST_SORT_ORDER, Defaults.ARTIST_SORT_ORDER)
        .map { runCatching { SortOrder.Artists.valueOf(it) }.getOrDefault(SortOrder.Artists.BY_TITLE_ASC) }

    suspend fun setSongSortOrder(order: SortOrder.Songs) {
        put(Keys.SONG_SORT_ORDER, order.name)
    }

    suspend fun setAlbumSortOrder(order: SortOrder.Albums) {
        put(Keys.ALBUM_SORT_ORDER, order.name)
    }

    suspend fun setArtistSortOrder(order: SortOrder.Artists) {
        put(Keys.ARTIST_SORT_ORDER, order.name)
    }

    suspend fun setTrackClickPolicy(policy: TrackClickPolicy) {
        put(Keys.TRACK_CLICK_POLICY, policy.name)
    }

    object Keys {
        val TRACK_CLICK_POLICY = stringPreferencesKey("track_click_policy")
        val OFFLOAD_ENABLED = booleanPreferencesKey("offload_enabled")
        val GAPLESS_OFFLOAD_ENABLED = booleanPreferencesKey("gapless_offload_enabled")
        val MASK_ENABLED = booleanPreferencesKey("mask_enabled")
        val PLAY_MODE = stringPreferencesKey("play_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val SONG_SORT_ORDER = stringPreferencesKey("song_sort_order")
        val ALBUM_SORT_ORDER = stringPreferencesKey("album_sort_order")
        val ARTIST_SORT_ORDER = stringPreferencesKey("artist_sort_order")
        val LAST_QUEUE_ID = stringPreferencesKey("last_queue_id")
        val LAST_QUEUE_TITLE = stringPreferencesKey("last_queue_title")
        val LAST_QUEUE_SUBTITLE = stringPreferencesKey("last_queue_subtitle")
        val LAST_QUEUE_TRACKS = stringPreferencesKey("last_queue_tracks")
        val LAST_INDEX = intPreferencesKey("last_index")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val SLEEP_TIMER_END_AT = longPreferencesKey("sleep_timer_end_at")
        val HOME_HIDDEN_SECTIONS = stringPreferencesKey("home_hidden_sections")
        val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
    }

    object Defaults {
        const val TRACK_CLICK_POLICY = "REPLACE"
        const val OFFLOAD_ENABLED = true
        const val GAPLESS_OFFLOAD_ENABLED = true
        const val MASK_ENABLED = true
        const val PLAY_MODE = "SEQUENTIAL"
        const val APP_LANGUAGE = "SYSTEM"
        const val SONG_SORT_ORDER = "BY_TITLE_ASC"
        const val ALBUM_SORT_ORDER = "BY_TITLE_ASC"
        const val ARTIST_SORT_ORDER = "BY_TITLE_ASC"
        const val LAST_QUEUE_ID = ""
        const val LAST_QUEUE_TITLE = ""
        const val LAST_QUEUE_SUBTITLE = ""
        const val LAST_QUEUE_TRACKS = ""
        const val LAST_INDEX = 0
        const val LAST_TRACK_ID = ""
        const val LAST_POSITION_MS = 0L
        const val SLEEP_TIMER_END_AT = 0L
        const val HOME_HIDDEN_SECTIONS = ""
        const val HOME_SECTION_ORDER = ""
    }

}
