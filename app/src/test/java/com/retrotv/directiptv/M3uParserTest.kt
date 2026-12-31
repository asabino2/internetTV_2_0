package com.retrotv.directiptv

import com.retrotv.directiptv.data.DemoPlaylist
import com.retrotv.directiptv.data.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    @Test
    fun parsesStandardM3uWithAttributesAndVlcOpts() {
        val sample = """
            #EXTM3U
            #EXTINF:-1 tvg-id="tnt.br" tvg-chno="509" tvg-logo="https://img.example/tnt.png" group-title="Filmes",TNT HD
            #EXTVLCOPT:http-user-agent=CustomUA/2.0
            #EXTVLCOPT:http-referrer=https://ref.example/
            http://streams.example/tnt.m3u8
            #EXTINF:-1 tvg-name="Rede Record" group-title="Esportes",RECO
            http://streams.example/reco.m3u8
        """.trimIndent()

        val channels = M3uParser.parse(sample)
        assertEquals(2, channels.size)

        val first = channels[0]
        assertEquals(509, first.number)
        assertEquals("TNT HD", first.name)
        assertEquals("TNT", first.callsign)
        assertEquals("tnt.br", first.tvgId)
        assertEquals("https://img.example/tnt.png", first.logoUrl)
        assertEquals("Filmes", first.groupTitle)
        assertEquals("CustomUA/2.0", first.userAgent)
        assertEquals("https://ref.example/", first.referrer)
        assertEquals("http://streams.example/tnt.m3u8", first.streamUrl)

        val second = channels[1]
        assertEquals(510, second.number)
        assertEquals("RECO", second.callsign)
        assertEquals("Esportes", second.groupTitle)
    }

    @Test
    fun demoPlaylistParsesCleanly() {
        val channels = M3uParser.parse(DemoPlaylist.M3U_CONTENT)
        assertTrue(channels.size >= 5)
        assertNotNull(channels.firstOrNull { it.number == 509 && it.callsign == "TNT" })
        assertNotNull(channels.firstOrNull { it.number == 229 && it.callsign == "RECO" })
    }
}
