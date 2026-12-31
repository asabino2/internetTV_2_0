package com.retrotv.directiptv

import com.retrotv.directiptv.data.DemoPlaylist
import com.retrotv.directiptv.data.DummyXmltvGenerator
import com.retrotv.directiptv.data.M3uParser
import com.retrotv.directiptv.data.XmltvParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class XmltvAndDummyEpgTest {

    @Test
    fun parsesPlainAndGzippedXmltv() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="tnt.br">
                <display-name>TNT</display-name>
                <icon src="https://img.example/tnt.png" />
              </channel>
              <programme start="20261231113000 -0300" stop="20261231133000 -0300" channel="tnt.br">
                <title>Rebeldes da Academia</title>
                <desc>Descrição completa do programa para a imagem 2.</desc>
                <category>Família</category>
                <rating><value>Não censurado</value></rating>
              </programme>
            </tv>
        """.trimIndent()

        // Plain XML
        val epgPlain = XmltvParser.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        assertFalse(epgPlain.isDummy)
        val programs = epgPlain.programsByChannelKey["tnt.br"]
        assertNotNull(programs)
        assertEquals(1, programs!!.size)
        assertEquals("Rebeldes da Academia", programs[0].title)
        assertEquals("Família", programs[0].category)
        assertEquals("Não censurado", programs[0].rating)
        assertEquals("https://img.example/tnt.png", epgPlain.channelLogos["tnt.br"])

        // GZIP XML
        val gzBytes = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { it.write(xml.toByteArray(Charsets.UTF_8)) }
            baos.toByteArray()
        }
        val epgGz = XmltvParser.parse(ByteArrayInputStream(gzBytes))
        assertEquals(1, epgGz.programsByChannelKey["tnt.br"]?.size)
    }

    @Test
    fun dummyXmltvGeneratorCoversAllChannelsAtCurrentTime() {
        val channels = M3uParser.parse(DemoPlaylist.M3U_CONTENT)
        val nowMs = System.currentTimeMillis()
        val epg = DummyXmltvGenerator.generateEpgData(channels, nowMs)

        assertTrue(epg.isDummy)
        for (channel in channels) {
            val current = epg.getCurrentProgram(channel, nowMs)
            assertNotNull("Channel ${channel.name} should have a current dummy program", current)
            assertTrue(current!!.isAiringAt(nowMs))
            assertTrue(current.description.isNotBlank())
        }
    }
}
