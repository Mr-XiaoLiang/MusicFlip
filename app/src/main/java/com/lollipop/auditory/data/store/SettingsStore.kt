package com.lollipop.auditory.data.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
        val LAST_QUEUE_ID = stringPreferencesKey("last_queue_id")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val SLEEP_TIMER_END_AT = longPreferencesKey("sleep_timer_end_at")
    }

    object Defaults {
        const val TRACK_CLICK_POLICY = "REPLACE"
        const val OFFLOAD_ENABLED = true
        const val GAPLESS_OFFLOAD_ENABLED = true
        const val MASK_ENABLED = true
        const val PLAY_MODE = "SEQUENTIAL"
        const val APP_LANGUAGE = "SYSTEM"
        const val SONG_SORT_ORDER = "BY_TITLE_ASC"
        const val LAST_QUEUE_ID = ""
        const val LAST_TRACK_ID = ""
        const val LAST_POSITION_MS = 0L
        const val SLEEP_TIMER_END_AT = 0L
    }

}
