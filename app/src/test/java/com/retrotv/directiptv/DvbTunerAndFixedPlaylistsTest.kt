package com.retrotv.directiptv

import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStringsProvider
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.PlaylistProfile
import com.retrotv.directiptv.model.TunerChannelParams
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerSourceKind
import com.retrotv.directiptv.tuner.DvbTunerRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DvbTunerAndFixedPlaylistsTest {

    @Test
    fun fixedDemoAndInternalTunerProfilesAreNotStoredAsUserProfiles() {
        val userList = PlaylistProfile(
            id = "user-1",
            name = "My IPTV",
            m3uMode = M3uSourceMode.URL,
            m3uUrl = "https://example.com/list.m3u",
        )
        val demo = PlaylistProfile.fixedDemoProfile("Demo Channels")
        val tuner = PlaylistProfile.fixedInternalTunerProfile("Internal Tuner")

        assertTrue(demo.isFixedDemo)
        assertTrue(demo.isFixed)
        assertTrue(tuner.isFixedInternalTuner)
        assertTrue(tuner.isFixed)
        assertFalse(userList.isFixed)

        val base = AppConfig().withActiveProfile(userList)
        assertEquals(1, base.profiles.size)

        val withDemo = base.withActiveProfile(demo)
        assertEquals(PlaylistProfile.FIXED_DEMO_PROFILE_ID, withDemo.activeProfileId)
        assertEquals(M3uSourceMode.DEMO, withDemo.m3uMode)
        assertEquals(1, withDemo.profiles.size)

        val withTuner = withDemo.withActiveProfile(tuner)
        assertEquals(PlaylistProfile.FIXED_TUNER_PROFILE_ID, withTuner.activeProfileId)
        assertEquals(M3uSourceMode.INTERNAL_TUNER, withTuner.m3uMode)
        assertEquals(1, withTuner.profiles.size)
    }

    @Test
    fun matchesKnownUsbDvbAndIsdbTunersAndIgnoresNonDvbRealtekDevices() {
        val rtlDvb = DvbTunerRepository.matchUsbDvbDeviceRaw(0x0BDA, 0x2838, "Realtek", "RTL2838UHIDIR")
        assertNotNull(rtlDvb)
        assertTrue(rtlDvb!!.standard.contains("DVB"))

        val rtlWifi = DvbTunerRepository.matchUsbDvbDeviceRaw(0x0BDA, 0x8179, "Realtek", "802.11n WLAN Adapter")
        assertNull(rtlWifi)

        val siano = DvbTunerRepository.matchUsbDvbDeviceRaw(0x187F, 0x0202, "Siano", "ISDB-T USB Receiver")
        assertNotNull(siano)
        assertEquals("ISDB-T", siano!!.standard)

        val genericAtsc = DvbTunerRepository.matchUsbDvbDeviceRaw(0x1234, 0x5678, "Acme", "ATSC USB TV Tuner")
        assertNotNull(genericAtsc)
        assertEquals("ATSC", genericAtsc!!.standard)
    }

    @Test
    fun parsesTunerRfMetadataAndBuildsLocalTvServerStatsWithoutIpOrIsp() {
        val rawProviderJson = """{"frequency":533143000,"symbol_rate":6900,"fec":"3/4","physical_channel":"UHF 24"}"""
            .toByteArray(Charsets.UTF_8)
        val rf = DvbTunerRepository.parseTunerRfMetadata(
            providerBytes = rawProviderJson,
            displayNumber = "4.1",
            standard = "ISDB-T",
            tsid = 102,
            serviceId = 401,
        )
        assertEquals("533.143 MHz", rf.frequencyLabel)
        assertEquals("6900 kS/s", rf.symbolRate)
        assertEquals("3/4", rf.fec)
        assertEquals("4.1", rf.virtualChannel)
        assertEquals("UHF 24", rf.realChannel)

        val device = TunerDeviceInfo(
            id = "usb:0bda:2838:1",
            name = "MyGica T230C",
            model = "USB 0572:C689",
            standard = "DVB-T2",
            sourceKind = TunerSourceKind.USB_DVB,
        )
        val ch = Channel(
            id = "tuner_1",
            number = 4,
            name = "TV Cultura HD",
            callsign = "TVCUL",
            streamUrl = "content://android.media.tv/channel/1",
            tunerParams = TunerChannelParams(
                tunerDeviceId = device.id,
                tunerDeviceName = device.name,
                tunerDeviceModel = device.model,
                standard = "ISDB-T",
                frequencyLabel = rf.frequencyLabel,
                symbolRate = rf.symbolRate,
                fec = rf.fec,
                virtualChannel = rf.virtualChannel,
                realChannel = rf.realChannel,
            ),
        )
        val strings = AppStringsProvider.forLanguage(AppLanguage.PORTUGUESE)
        val serverStats = DvbTunerRepository.buildLocalTvServerStats(device, ch, strings)

        assertEquals("", serverStats.ipAddress)
        assertEquals("", serverStats.isp)
        assertTrue(serverStats.deviceName.contains("MyGica T230C"))
        assertTrue(serverStats.deviceName.contains("USB 0572:C689"))
        assertTrue(serverStats.contentType.contains("ISDB-T"))
    }

    @Test
    fun allThirteenLanguagesProvideV160Strings() {
        assertEquals(13, AppLanguage.entries.size)
        AppLanguage.entries.forEach { lang ->
            val s = AppStringsProvider.forLanguage(lang)
            assertTrue(s.fixedPlaylistBadge.isNotBlank())
            assertTrue(s.deletePlaylistConfirmTitle.isNotBlank())
            assertTrue(s.formatDeletePlaylistConfirm("Test").contains("Test"))
            assertTrue(s.internalTunerName.isNotBlank())
            assertTrue(s.internalTunerEditorTitle.isNotBlank())
            assertTrue(s.statsTunerFrequencyLabel.isNotBlank())
            assertTrue(s.statsTunerSymbolRateLabel.isNotBlank())
            assertTrue(s.statsTunerFecLabel.isNotBlank())
            assertTrue(s.statsTunerVirtualChannelLabel.isNotBlank())
            assertTrue(s.statsTunerRealChannelLabel.isNotBlank())
            assertEquals("DEVICE", s.statsServerDeviceLabel)
        }
    }
}
