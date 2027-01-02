package com.retrotv.directiptv

import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStringsProvider
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.Program
import com.retrotv.directiptv.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeTest {

    @Test
    fun resolvesKnownThemesAndDefaultsToDirectv90s() {
        assertEquals(3, AppTheme.entries.size)
        assertEquals(AppTheme.DIRECTV_90S, AppTheme.fromId(null))
        assertEquals(AppTheme.DIRECTV_90S, AppTheme.fromId(""))
        assertEquals(AppTheme.DIRECTV_90S, AppTheme.fromId("unknown_theme"))
        assertEquals(AppTheme.DIRECTV_90S, AppTheme.fromId("directv_90s"))
        assertEquals(AppTheme.SKY_UK_2000S, AppTheme.fromId("sky_uk_2000s"))
        assertEquals(AppTheme.SKY_UK_2000S, AppTheme.fromId("SKY_UK_2000S"))
        assertEquals(AppTheme.SKY_LA_2003, AppTheme.fromId("sky_la_2003"))
        assertEquals(AppTheme.SKY_LA_2003, AppTheme.fromId("SKY_LA_2003"))
        assertEquals("DIRECTV 90s", AppTheme.DIRECTV_90S.displayName)
        assertEquals("SKY UK 2000s", AppTheme.SKY_UK_2000S.displayName)
        assertEquals("SKY Latin America 2003 (OpenTV)", AppTheme.SKY_LA_2003.displayName)
    }

    @Test
    fun allThirteenLanguagesProvideThemeAndSkyStrings() {
        assertEquals(13, AppLanguage.entries.size)
        AppLanguage.entries.forEach { lang ->
            val s = AppStringsProvider.forLanguage(lang)
            assertTrue("themeBtnPrefix blank for ${lang.code}", s.themeBtnPrefix.isNotBlank())
            assertTrue("themeDialogTitle blank for ${lang.code}", s.themeDialogTitle.isNotBlank())
            assertTrue("skyBannerNowLabel blank for ${lang.code}", s.skyBannerNowLabel.isNotBlank())
            assertTrue("skyEpgTodayLabel blank for ${lang.code}", s.skyEpgTodayLabel.isNotBlank())
            assertTrue("skyEpgChoosePrompt blank for ${lang.code}", s.skyEpgChoosePrompt.isNotBlank())
            assertTrue("skyLaSynopsisLabel blank for ${lang.code}", s.skyLaSynopsisLabel.isNotBlank())
            assertTrue("skyLaHelpLabel blank for ${lang.code}", s.skyLaHelpLabel.isNotBlank())
        }
    }

    @Test
    fun epgDataReturnsNextProgramAfterCurrent() {
        val ch = Channel(
            id = "ch115",
            number = 115,
            name = "Disney",
            callsign = "DISN",
            tvgId = "disney.uk",
            tvgName = "Disney",
            groupTitle = "Kids",
            logoUrl = null,
            streamUrl = "http://example.com/disney.m3u8",
        )
        val p1 = Program(
            channelId = "disney.uk",
            title = "Cat from Outer Space",
            startTimeMs = 1_000_000L,
            endTimeMs = 2_000_000L,
        )
        val p2 = Program(
            channelId = "disney.uk",
            title = "The Little Mermaid",
            startTimeMs = 2_000_000L,
            endTimeMs = 3_000_000L,
        )
        val epg = EpgData(
            programsByChannelKey = mapOf("disney.uk" to listOf(p1, p2)),
            isDummy = false,
        )

        assertEquals(p1, epg.getCurrentProgram(ch, 1_500_000L))
        assertEquals(p2, epg.getNextProgram(ch, 1_500_000L))
        assertNull(epg.getNextProgram(ch, 2_500_000L))
    }
}
