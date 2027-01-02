package com.retrotv.directiptv.i18n

import java.util.Locale

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val locale: Locale,
) {
    PORTUGUESE("pt", "Português", Locale("pt", "BR")),
    ENGLISH("en", "English", Locale.US),
    SPANISH("es", "Español", Locale("es", "ES")),
    FRENCH("fr", "Français", Locale.FRANCE),
    ITALIAN("it", "Italiano", Locale.ITALY),
    GERMAN("de", "Deutsch", Locale.GERMANY),
    POLISH("pl", "Polski", Locale("pl", "PL")),
    TURKISH("tr", "Türkçe", Locale("tr", "TR")),
    CHINESE("zh", "中文", Locale.SIMPLIFIED_CHINESE),
    RUSSIAN("ru", "Русский", Locale("ru", "RU")),
    UKRAINIAN("uk", "Українська", Locale("uk", "UA")),
    JAPANESE("ja", "日本語", Locale.JAPAN),
    ARABIC("ar", "العربية", Locale("ar", "SA"));

    val isRtl: Boolean
        get() = this == ARABIC

    companion object {
        /**
         * Resolves the active language from an explicit saved code (if non-blank),
         * otherwise checks the device locale and falls back to English if unsupported.
         */
        fun resolve(
            savedCode: String?,
            deviceLocale: Locale = Locale.getDefault(),
        ): AppLanguage {
            val normalizedSaved = savedCode?.trim()?.lowercase(Locale.US).orEmpty()
            if (normalizedSaved.isNotEmpty()) {
                fromCode(normalizedSaved)?.let { return it }
            }
            return fromDeviceLocale(deviceLocale)
        }

        fun fromDeviceLocale(deviceLocale: Locale = Locale.getDefault()): AppLanguage {
            val lang = deviceLocale.language.lowercase(Locale.US)
            return fromCode(lang) ?: ENGLISH
        }

        fun fromCode(code: String): AppLanguage? {
            val base = code.trim().lowercase(Locale.US).substringBefore("-").substringBefore("_")
            return entries.firstOrNull { it.code == base }
        }
    }
}
