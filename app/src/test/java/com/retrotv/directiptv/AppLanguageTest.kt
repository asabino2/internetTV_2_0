package com.retrotv.directiptv

import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStringsProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppLanguageTest {

    @Test
    fun supportsAllThirteenRequestedLanguages() {
        assertEquals(13, AppLanguage.entries.size)
        val codes = AppLanguage.entries.map { it.code }.toSet()
        assertEquals(
            setOf("pt", "en", "es", "fr", "it", "pl", "tr", "zh", "ru", "uk", "ja", "ar", "de"),
            codes,
        )
        AppLanguage.entries.forEach { lang ->
            val strings = AppStringsProvider.forLanguage(lang)
            assertEquals(lang, strings.language)
            assertTrue(strings.reloadListBtn.isNotBlank())
            assertTrue(strings.languageDialogTitle.isNotBlank())
            assertTrue(strings.themeDialogTitle.isNotBlank())
            assertTrue(strings.skyLaSynopsisLabel.isNotBlank())
        }
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertFalse(AppLanguage.JAPANESE.isRtl)
        assertFalse(AppLanguage.GERMAN.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
    }

    @Test
    fun resolvesDeviceLocaleAndFallsBackToEnglishWhenUnsupported() {
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.resolve("", Locale("pt", "BR")))
        assertEquals(AppLanguage.POLISH, AppLanguage.resolve("", Locale("pl", "PL")))
        assertEquals(AppLanguage.UKRAINIAN, AppLanguage.resolve("", Locale("uk", "UA")))
        assertEquals(AppLanguage.CHINESE, AppLanguage.resolve("", Locale.SIMPLIFIED_CHINESE))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.resolve("", Locale.JAPANESE))
        assertEquals(AppLanguage.ARABIC, AppLanguage.resolve("", Locale("ar", "SA")))
        assertEquals(AppLanguage.GERMAN, AppLanguage.resolve("", Locale.GERMAN))

        // Unsupported locales must fall back to English
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve("", Locale.KOREAN))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve("", Locale("nl", "NL")))
    }

    @Test
    fun explicitSavedLanguageOverridesDeviceLocale() {
        assertEquals(AppLanguage.TURKISH, AppLanguage.resolve("tr", Locale("pt", "BR")))
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.resolve("ru", Locale.US))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.resolve("ja", Locale.US))
        assertEquals(AppLanguage.ARABIC, AppLanguage.resolve("ar", Locale.US))
        assertEquals(AppLanguage.GERMAN, AppLanguage.resolve("de", Locale.US))
    }
}
