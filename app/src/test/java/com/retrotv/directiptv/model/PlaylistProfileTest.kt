package com.retrotv.directiptv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistProfileTest {

    @Test
    fun `serializes and deserializes multiple playlist profiles with URL credentials`() {
        val p1 = PlaylistProfile(
            id = "p1",
            name = "TVHeadend Home",
            m3uMode = M3uSourceMode.URL,
            m3uUrl = "http://192.168.1.141:9981/playlist/channels.m3u",
            m3uUsername = "admin",
            m3uPassword = "secret",
            xmltvMode = XmltvSourceMode.URL,
            xmltvUrl = "http://192.168.1.141:9981/xmltv/channels",
            xmltvUsername = "epguser",
            xmltvPassword = "epgpass",
            lastChannelIndex = 4,
        )
        val p2 = PlaylistProfile(
            id = "p2",
            name = "Demo Channels",
            m3uMode = M3uSourceMode.DEMO,
            xmltvMode = XmltvSourceMode.DUMMY,
        )

        val json = PlaylistProfile.serializeList(listOf(p1, p2))
        val restored = PlaylistProfile.deserializeList(json)

        assertEquals(2, restored.size)
        assertEquals(p1, restored[0])
        assertEquals(p2, restored[1])
        assertTrue(restored[0].hasM3uCredentials())
        assertTrue(restored[0].hasXmltvCredentials())
        assertFalse(restored[1].hasM3uCredentials())
        assertFalse(restored[1].hasXmltvCredentials())
    }

    @Test
    fun `withActiveProfile switches active M3U and XMLTV pair cleanly`() {
        val p1 = PlaylistProfile(
            id = "p1",
            name = "List 1",
            m3uMode = M3uSourceMode.URL,
            m3uUrl = "https://example.com/a.m3u",
            m3uUsername = "u1",
            m3uPassword = "pw1",
            xmltvMode = XmltvSourceMode.DUMMY,
        )
        val p2 = PlaylistProfile(
            id = "p2",
            name = "List 2",
            m3uMode = M3uSourceMode.FILE,
            m3uFileUri = "/sdcard/b.m3u",
            m3uFileName = "b.m3u",
            xmltvMode = XmltvSourceMode.URL,
            xmltvUrl = "https://example.com/epg.xml",
        )

        val cfg = AppConfig()
            .withActiveProfile(p1)
            .withActiveProfile(p2)

        assertEquals(2, cfg.profiles.size)
        assertEquals("p2", cfg.activeProfileId)
        assertEquals(M3uSourceMode.FILE, cfg.m3uMode)
        assertEquals("/sdcard/b.m3u", cfg.m3uFileUri)
        assertEquals("", cfg.m3uUsername)
        assertEquals(XmltvSourceMode.URL, cfg.xmltvMode)
        assertEquals("https://example.com/epg.xml", cfg.xmltvUrl)
    }
}
