package com.retrotv.directiptv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerInspectorTest {

    @Test
    fun `infers operating system from common HTTP server banners`() {
        assertEquals(
            "Linux (TVHeadend)",
            ServerInspector.inferOperatingSystem("HTS/tvheadend", emptyMap()),
        )
        assertEquals(
            "Linux (Ubuntu)",
            ServerInspector.inferOperatingSystem("Apache/2.4.58 (Ubuntu)", emptyMap()),
        )
        assertEquals(
            "Linux (Debian)",
            ServerInspector.inferOperatingSystem("nginx/1.24.0 (Debian)", emptyMap()),
        )
        assertEquals(
            "Windows Server",
            ServerInspector.inferOperatingSystem("Microsoft-IIS/10.0", emptyMap()),
        )
        assertEquals(
            "Linux / Edge CDN",
            ServerInspector.inferOperatingSystem("cloudflare", emptyMap()),
        )
        assertEquals(
            "",
            ServerInspector.inferOperatingSystem("CustomStreamer/1.0", emptyMap()),
        )
    }

    @Test
    fun `classifies private LAN vs public IP addresses`() {
        assertTrue(ServerInspector.isPrivateOrLocalIp("192.168.1.141"))
        assertTrue(ServerInspector.isPrivateOrLocalIp("10.0.0.5"))
        assertTrue(ServerInspector.isPrivateOrLocalIp("172.16.4.10"))
        assertTrue(ServerInspector.isPrivateOrLocalIp("127.0.0.1"))
        assertTrue(ServerInspector.isPrivateOrLocalIp("::1"))
        assertFalse(ServerInspector.isPrivateOrLocalIp("8.8.8.8"))
        assertFalse(ServerInspector.isPrivateOrLocalIp("1.1.1.1"))
    }
}
