package com.lollipop.auditory.data.store

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLanguageTest {

    @Test
    fun fromRawRestoresPersistedLanguage() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromRaw(AppLanguage.SYSTEM.raw))
        assertEquals(AppLanguage.ZH_CN, AppLanguage.fromRaw(AppLanguage.ZH_CN.raw))
        assertEquals(AppLanguage.EN, AppLanguage.fromRaw(AppLanguage.EN.raw))
    }

    @Test
    fun fromRawFallsBackToSystemForUnknownValue() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromRaw(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromRaw("FR"))
    }

    @Test
    fun resolveLocaleUsesExplicitTag() {
        assertEquals("zh", AppLocaleResolver.resolveLocale(AppLanguage.ZH_CN, Locale.US).language)
        assertEquals("en", AppLocaleResolver.resolveLocale(AppLanguage.EN, Locale.SIMPLIFIED_CHINESE).language)
    }

    @Test
    fun resolveLocaleFollowsSystemForSystemOption() {
        assertEquals(
            Locale.JAPAN,
            AppLocaleResolver.resolveLocale(AppLanguage.SYSTEM, Locale.JAPAN),
        )
    }

}
