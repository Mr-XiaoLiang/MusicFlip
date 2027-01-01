package com.lollipop.auditory.data.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lollipop.auditory.data.LyricsOffset
import com.lollipop.auditory.data.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.musicFlipSettings: DataStore<Preferences> by preferencesDataStore(name = "musicflip_settings")

/** 持久化的播放队列与进度快照，供服务启动时恢复完整队列。 */
data class PlaybackSnapshot(
    val queueId: String,
    val title: String,
    val subtitle: String,
    val encodedTracks: String,
    val index: Int,
    val trackId: String,
    val positionMs: Long,
    val playMode: String,
)

/** 今日发现当日缓存条目，理由以枚举名称保存。 */
data class TodayDiscoveryCacheEntry(
    val trackId: String,
    val reason: String,
)

/** 今日发现的当日缓存：日期、曲库快照版本与曲目理由列表。 */
data class TodayDiscoveryCache(
    val date: String,
    val snapshotVersion: Long,
    val entries: List<TodayDiscoveryCacheEntry>,
)

/** 播放服务启动所需的偏好快照，避免服务直接读取底层键值。 */
data class BootPreferences(
    val offloadEnabled: Boolean,
    val gaplessOffloadEnabled: Boolean,
    val bitPerfectEnabled: Boolean,
    val playbackSpeed: Float,
    val silenceSkipEnabled: Boolean,
    val volumeNormalizationEnabled: Boolean,
    val sleepTimerEndAt: Long,
    val playback: PlaybackSnapshot?,
)

/** 应用偏好持久化；与曲库/歌单数据库解耦，承担开关、策略与会话恢复位置。 */
class SettingsStore(context: Context) {

    private val dataStore = context.applicationContext.musicFlipSettings

    private val preferences: Flow<Preferences> = dataStore.data.catch { emit(emptyPreferences()) }

    private fun <T> flow(key: Preferences.Key<T>, default: T): Flow<T> {
        return preferences.map { it[key] ?: default }.distinctUntilChanged()
    }

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        dataStore.edit { it[key] = value }
    }

    val trackClickPolicy: Flow<TrackClickPolicy> = flow(Keys.TRACK_CLICK_POLICY, Defaults.TRACK_CLICK_POLICY)
        .map { TrackClickPolicy.fromRaw(it) }

    val offloadEnabled: Flow<Boolean> = flow(Keys.OFFLOAD_ENABLED, Defaults.OFFLOAD_ENABLED)

    val gaplessOffloadEnabled: Flow<Boolean> = flow(Keys.GAPLESS_OFFLOAD_ENABLED, Defaults.GAPLESS_OFFLOAD_ENABLED)

    val bitPerfectEnabled: Flow<Boolean> = flow(Keys.BIT_PERFECT_ENABLED, Defaults.BIT_PERFECT_ENABLED)

    val maskEnabled: Flow<Boolean> = flow(Keys.MASK_ENABLED, Defaults.MASK_ENABLED)

    /** 是否从曲库隐藏录音目录中的音频。 */
    val filterRecordings: Flow<Boolean> = flow(Keys.FILTER_RECORDINGS, Defaults.FILTER_RECORDINGS)

    /** 是否从曲库隐藏时长不足 30 秒的音频。 */
    val filterShortAudio: Flow<Boolean> = flow(Keys.FILTER_SHORT_AUDIO, Defaults.FILTER_SHORT_AUDIO)

    val sleepTimerEndAt: Flow<Long> = flow(Keys.SLEEP_TIMER_END_AT, Defaults.SLEEP_TIMER_END_AT)

    /** 播放倍速，0.5f–3.0f。 */
    val playbackSpeed: Flow<Float> = flow(Keys.PLAYBACK_SPEED, Defaults.PLAYBACK_SPEED)

    /** 是否跳过音频中部的静音区段。 */
    val silenceSkipEnabled: Flow<Boolean> = flow(Keys.SILENCE_SKIP_ENABLED, Defaults.SILENCE_SKIP_ENABLED)

    /** 是否按 Replay Gain 标签缩放播放音量。 */
    val volumeNormalizationEnabled: Flow<Boolean> = flow(
        Keys.VOLUME_NORMALIZATION_ENABLED,
        Defaults.VOLUME_NORMALIZATION_ENABLED,
    )

    val homeHiddenSections: Flow<Set<HomeSectionId>> = flow(
        Keys.HOME_HIDDEN_SECTIONS,
        Defaults.HOME_HIDDEN_SECTIONS,
    ).map { HomeSectionVisibility.decode(it) }

    /** 首页分区顺序；歌曲固定末位，隐藏分区也保留位置。 */
    val homeSectionOrder: Flow<List<HomeSectionId>> = flow(
        Keys.HOME_SECTION_ORDER,
        Defaults.HOME_SECTION_ORDER,
    ).map { HomeSectionOrder.decode(it) }

    val language: Flow<AppLanguage> = flow(Keys.APP_LANGUAGE, Defaults.APP_LANGUAGE)
        .map { AppLanguage.fromRaw(it) }

    /** 通过系统文件选择器授权的歌词目录树 URI。 */
    val lyricsTreeUri: Flow<String> = flow(Keys.LYRICS_TREE_URI, Defaults.LYRICS_TREE_URI)

    val songSortOrder: Flow<SortOrder.Songs> = flow(Keys.SONG_SORT_ORDER, Defaults.SONG_SORT_ORDER)
        .map { runCatching { SortOrder.Songs.valueOf(it) }.getOrDefault(SortOrder.Songs.BY_TITLE_ASC) }

    val albumSortOrder: Flow<SortOrder.Albums> = flow(Keys.ALBUM_SORT_ORDER, Defaults.ALBUM_SORT_ORDER)
        .map { runCatching { SortOrder.Albums.valueOf(it) }.getOrDefault(SortOrder.Albums.BY_TITLE_ASC) }

    val artistSortOrder: Flow<SortOrder.Artists> = flow(Keys.ARTIST_SORT_ORDER, Defaults.ARTIST_SORT_ORDER)
        .map { runCatching { SortOrder.Artists.valueOf(it) }.getOrDefault(SortOrder.Artists.BY_TITLE_ASC) }

    suspend fun setTrackClickPolicy(policy: TrackClickPolicy) {
        put(Keys.TRACK_CLICK_POLICY, policy.name)
    }

    suspend fun setOffloadEnabled(enabled: Boolean) {
        put(Keys.OFFLOAD_ENABLED, enabled)
    }

    suspend fun setGaplessOffloadEnabled(enabled: Boolean) {
        put(Keys.GAPLESS_OFFLOAD_ENABLED, enabled)
    }

    suspend fun setBitPerfectEnabled(enabled: Boolean) {
        put(Keys.BIT_PERFECT_ENABLED, enabled)
    }

    suspend fun setMaskEnabled(enabled: Boolean) {
        put(Keys.MASK_ENABLED, enabled)
    }

    suspend fun setFilterRecordings(enabled: Boolean) {
        put(Keys.FILTER_RECORDINGS, enabled)
    }

    suspend fun setFilterShortAudio(enabled: Boolean) {
        put(Keys.FILTER_SHORT_AUDIO, enabled)
    }

    suspend fun setSleepTimerEndAt(endAt: Long) {
        put(Keys.SLEEP_TIMER_END_AT, endAt)
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        put(Keys.PLAYBACK_SPEED, speed)
    }

    suspend fun setSilenceSkipEnabled(enabled: Boolean) {
        put(Keys.SILENCE_SKIP_ENABLED, enabled)
    }

    suspend fun setVolumeNormalizationEnabled(enabled: Boolean) {
        put(Keys.VOLUME_NORMALIZATION_ENABLED, enabled)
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

    suspend fun saveHomeSectionOrder(order: List<HomeSectionId>) {
        dataStore.edit { preferences ->
            val normalized = HomeSectionOrder.encode(order)
            if (preferences[Keys.HOME_SECTION_ORDER] != normalized) {
                preferences[Keys.HOME_SECTION_ORDER] = normalized
            }
        }
    }

    suspend fun setSongSortOrder(order: SortOrder.Songs) {
        put(Keys.SONG_SORT_ORDER, order.name)
    }

    suspend fun setAlbumSortOrder(order: SortOrder.Albums) {
        put(Keys.ALBUM_SORT_ORDER, order.name)
    }

    suspend fun setArtistSortOrder(order: SortOrder.Artists) {
        put(Keys.ARTIST_SORT_ORDER, order.name)
    }

    suspend fun setLanguage(language: AppLanguage) {
        put(Keys.APP_LANGUAGE, language.raw)
    }

    suspend fun setLyricsTreeUri(uri: String) {
        put(Keys.LYRICS_TREE_URI, uri)
    }

    /** 读取曲目的歌词偏移（毫秒），正值表示歌词延后显示。 */
    suspend fun lyricsOffset(trackId: String): Long {
        if (trackId.isBlank()) return 0L
        val prefs = preferences.first()
        return prefs[longPreferencesKey("lyrics_offset_$trackId")] ?: 0L
    }

    /** 写入曲目的歌词偏移（毫秒），越界值收敛至 ±5 秒。 */
    suspend fun setLyricsOffset(trackId: String, offsetMs: Long) {
        if (trackId.isBlank()) return
        put(longPreferencesKey("lyrics_offset_$trackId"), LyricsOffset.clamp(offsetMs))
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

    suspend fun readTodayDiscovery(): TodayDiscoveryCache? {
        val prefs = preferences.first()
        val date = prefs[Keys.TODAY_DISCOVERY_DATE].orEmpty()
        if (date.isBlank()) return null
        val version = prefs[Keys.TODAY_DISCOVERY_SNAPSHOT] ?: 0L
        val raw = prefs[Keys.TODAY_DISCOVERY_ENTRIES].orEmpty()
        val entries = raw.split('\n').mapNotNull { line ->
            val separator = line.indexOf('|')
            if (separator <= 0 || separator >= line.lastIndex) return@mapNotNull null
            TodayDiscoveryCacheEntry(
                trackId = line.substring(0, separator),
                reason = line.substring(separator + 1),
            )
        }
        return TodayDiscoveryCache(date = date, snapshotVersion = version, entries = entries)
    }

    suspend fun saveTodayDiscovery(cache: TodayDiscoveryCache) {
        val encoded = cache.entries.joinToString("\n") { "${it.trackId}|${it.reason}" }
        dataStore.edit { preferences ->
            preferences[Keys.TODAY_DISCOVERY_DATE] = cache.date
            preferences[Keys.TODAY_DISCOVERY_SNAPSHOT] = cache.snapshotVersion
            preferences[Keys.TODAY_DISCOVERY_ENTRIES] = encoded
        }
    }

    suspend fun readBootPreferences(): BootPreferences {
        val prefs = preferences.first()
        val savedTracks = prefs[Keys.LAST_QUEUE_TRACKS].orEmpty()
        val savedTrackId = prefs[Keys.LAST_TRACK_ID].orEmpty()
        val playback = if (savedTracks.isNotBlank() || savedTrackId.isNotBlank()) {
            PlaybackSnapshot(
                queueId = prefs[Keys.LAST_QUEUE_ID].orEmpty().ifBlank { "local/all" },
                title = prefs[Keys.LAST_QUEUE_TITLE].orEmpty(),
                subtitle = prefs[Keys.LAST_QUEUE_SUBTITLE].orEmpty(),
                encodedTracks = savedTracks,
                index = prefs[Keys.LAST_INDEX] ?: Defaults.LAST_INDEX,
                trackId = savedTrackId,
                positionMs = prefs[Keys.LAST_POSITION_MS] ?: Defaults.LAST_POSITION_MS,
                playMode = prefs[Keys.PLAY_MODE] ?: Defaults.PLAY_MODE,
            )
        } else {
            null
        }
        return BootPreferences(
            offloadEnabled = prefs[Keys.OFFLOAD_ENABLED] ?: Defaults.OFFLOAD_ENABLED,
            gaplessOffloadEnabled = prefs[Keys.GAPLESS_OFFLOAD_ENABLED] ?: Defaults.GAPLESS_OFFLOAD_ENABLED,
            bitPerfectEnabled = prefs[Keys.BIT_PERFECT_ENABLED] ?: Defaults.BIT_PERFECT_ENABLED,
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: Defaults.PLAYBACK_SPEED)
                .coerceIn(0.5f, 3.0f),
            silenceSkipEnabled = prefs[Keys.SILENCE_SKIP_ENABLED] ?: Defaults.SILENCE_SKIP_ENABLED,
            volumeNormalizationEnabled = prefs[Keys.VOLUME_NORMALIZATION_ENABLED]
                ?: Defaults.VOLUME_NORMALIZATION_ENABLED,
            sleepTimerEndAt = prefs[Keys.SLEEP_TIMER_END_AT] ?: Defaults.SLEEP_TIMER_END_AT,
            playback = playback,
        )
    }

    private object Keys {
        val TRACK_CLICK_POLICY = stringPreferencesKey("track_click_policy")
        val OFFLOAD_ENABLED = booleanPreferencesKey("offload_enabled")
        val GAPLESS_OFFLOAD_ENABLED = booleanPreferencesKey("gapless_offload_enabled")
        val BIT_PERFECT_ENABLED = booleanPreferencesKey("bit_perfect_enabled")
        val MASK_ENABLED = booleanPreferencesKey("mask_enabled")
        val FILTER_RECORDINGS = booleanPreferencesKey("filter_recordings")
        val FILTER_SHORT_AUDIO = booleanPreferencesKey("filter_short_audio")
        val PLAY_MODE = stringPreferencesKey("play_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val LYRICS_TREE_URI = stringPreferencesKey("lyrics_tree_uri")
        val TODAY_DISCOVERY_DATE = stringPreferencesKey("today_discovery_date")
        val TODAY_DISCOVERY_SNAPSHOT = longPreferencesKey("today_discovery_snapshot")
        val TODAY_DISCOVERY_ENTRIES = stringPreferencesKey("today_discovery_entries")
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
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val SILENCE_SKIP_ENABLED = booleanPreferencesKey("silence_skip_enabled")
        val VOLUME_NORMALIZATION_ENABLED = booleanPreferencesKey("volume_normalization_enabled")
        val HOME_HIDDEN_SECTIONS = stringPreferencesKey("home_hidden_sections")
        val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
    }

    object Defaults {
        const val TRACK_CLICK_POLICY = "REPLACE"
        const val OFFLOAD_ENABLED = true
        const val GAPLESS_OFFLOAD_ENABLED = true
        const val BIT_PERFECT_ENABLED = true
        const val MASK_ENABLED = true
        const val FILTER_RECORDINGS = false
        const val FILTER_SHORT_AUDIO = false
        const val PLAY_MODE = "SEQUENTIAL"
        const val APP_LANGUAGE = "SYSTEM"
        const val LYRICS_TREE_URI = ""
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
        const val PLAYBACK_SPEED = 1.0f
        const val SILENCE_SKIP_ENABLED = false
        const val VOLUME_NORMALIZATION_ENABLED = false
        const val HOME_HIDDEN_SECTIONS = ""
        const val HOME_SECTION_ORDER = ""
    }

}
