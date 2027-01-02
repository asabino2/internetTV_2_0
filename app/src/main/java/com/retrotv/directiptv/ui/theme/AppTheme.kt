package com.retrotv.directiptv.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Selectable retro TV receiver interface themes.
 * Adding future themes only requires appending an entry here and supplying its UI rendering.
 */
enum class AppTheme(
    val id: String,
    val displayName: String,
) {
    DIRECTV_90S("directv_90s", "DIRECTV 90s"),
    SKY_UK_2000S("sky_uk_2000s", "SKY UK 2000s"),
    SKY_LA_2003("sky_la_2003", "SKY Latin America 2003 (OpenTV)");

    companion object {
        fun fromId(id: String?): AppTheme {
            val normalized = id?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == normalized } ?: DIRECTV_90S
        }
    }
}

val LocalAppTheme = staticCompositionLocalOf { AppTheme.DIRECTV_90S }
