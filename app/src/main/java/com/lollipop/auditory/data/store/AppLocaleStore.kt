package com.lollipop.auditory.data.store

import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

/** 界面语言选项；SYSTEM 表示跟随系统语言，其余为显式指定语言。 */
enum class AppLanguage(val raw: String, val languageTag: String?) {
    SYSTEM("SYSTEM", null),
    ZH_CN("ZH_CN", "zh-CN"),
    EN("EN", "en");

    companion object {
        fun fromRaw(raw: String): AppLanguage = entries.firstOrNull { it.raw == raw } ?: SYSTEM
    }
}

/** 界面语言偏好；持久化到 DataStore，显式选择时覆盖资源配置，跟随系统时保留系统配置。 */
class AppLocaleStore(private val settings: SettingsStore) {

    val language: Flow<AppLanguage> = settings
        .flow(SettingsStore.Keys.APP_LANGUAGE, SettingsStore.Defaults.APP_LANGUAGE)
        .map { AppLanguage.fromRaw(it) }

    suspend fun setLanguage(language: AppLanguage) {
        settings.put(SettingsStore.Keys.APP_LANGUAGE, language.raw)
    }

}

/** 语言与资源配置的换算逻辑，不依赖 Android 运行时，便于单元测试。 */
object AppLocaleResolver {

    fun resolveLocale(language: AppLanguage, systemLocale: Locale = Locale.getDefault()): Locale {
        val tag = language.languageTag ?: return systemLocale
        return Locale.forLanguageTag(tag)
    }

    fun wrap(context: Context, language: AppLanguage): Context {
        if (language == AppLanguage.SYSTEM) return context
        val locale = resolveLocale(language)
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return context.createConfigurationContext(configuration)
    }

}
