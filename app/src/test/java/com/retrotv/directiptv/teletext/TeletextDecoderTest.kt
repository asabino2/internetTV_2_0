package com.retrotv.directiptv.teletext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TeletextDecoderTest {

    @Test
    fun `hamming 8 4 decodes valid nibbles and corrects single bit errors`() {
        val codewordsMsb = intArrayOf(
            0x15, 0x02, 0x49, 0x5E, 0x64, 0x73, 0x38, 0x2F,
            0xD0, 0xC7, 0x8C, 0x9B, 0xA1, 0xB6, 0xFD, 0xEA,
        )
        for (nibble in 0 until 16) {
            val raw = TeletextCharset.BIT_REVERSE[codewordsMsb[nibble]]
            assertEquals(nibble, TeletextCharset.decodeHamming84(raw))
            // Flip any single bit -> should still correct back to `nibble`
            for (bit in 0 until 8) {
                assertEquals(nibble, TeletextCharset.decodeHamming84(raw xor (1 shl bit)))
            }
        }
    }

    @Test
    fun `national charset Portuguese Spanish maps accented chars properly`() {
        val natPt = 5 // 101 = Portuguese/Spanish
        assertEquals('ç', TeletextCharset.mapG0Char('#'.code, natPt))
        assertEquals('á', TeletextCharset.mapG0Char('['.code, natPt))
        assertEquals('é', TeletextCharset.mapG0Char('\\'.code, natPt))
        assertEquals('í', TeletextCharset.mapG0Char(']'.code, natPt))
        assertEquals('ó', TeletextCharset.mapG0Char('^'.code, natPt))
        assertEquals('ú', TeletextCharset.mapG0Char('_'.code, natPt))
        assertEquals('à', TeletextCharset.mapG0Char('~'.code, natPt))
    }

    @Test
    fun `diacritic composition supports Portuguese and European accents`() {
        assertEquals('ã', TeletextCharset.composeDiacritic(0x14, 'a'.code))
        assertEquals('õ', TeletextCharset.composeDiacritic(0x14, 'o'.code))
        assertEquals('Í', TeletextCharset.composeDiacritic(0x12, 'I'.code))
        assertEquals('ê', TeletextCharset.composeDiacritic(0x13, 'e'.code))
        assertEquals('Ç', TeletextCharset.composeDiacritic(0x1B, 'C'.code))
    }

    @Test
    fun `non ts data does not enable teletext`() {
        val engine = EbuTeletextEngine()
        val session = engine.resetForNewChannel()
        val sniffer = MpegTsTeletextSniffer(session, engine)
        val fakeHls = "#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:6.0,\nseg0.ts\n".toByteArray()
        sniffer.feed(fakeHls, 0, fakeHls.size)
        sniffer.finish()
        assertFalse(engine.snapshot.value.hasTeletext)
    }

    @Test
    fun `ts stream without teletext descriptor keeps teletext disabled`() {
        val engine = EbuTeletextEngine()
        val session = engine.resetForNewChannel()
        val sniffer = MpegTsTeletextSniffer(session, engine)

        // PAT pointing prog 1 -> PMT PID 0x0100
        val pat = buildTsPacket(pid = 0, pusi = true, payload = byteArrayOf(
            0x00, // pointer
            0x00, 0xB0.toByte(), 0x0D, // table_id=0, section_len=13
            0x00, 0x01, 0xC1.toByte(), 0x00, 0x00,
            0x00, 0x01, 0xE1.toByte(), 0x00, // prog 1 -> PID 0x100
            0x00, 0x00, 0x00, 0x00, // dummy crc
        ))
        // PMT with only H.264 (0x1B) and AAC (0x0F), no 0x56 teletext descriptor
        val pmt = buildTsPacket(pid = 0x0100, pusi = true, payload = byteArrayOf(
            0x00, // pointer
            0x02, 0xB0.toByte(), 0x17, // table_id=2, section_len=23
            0x00, 0x01, 0xC1.toByte(), 0x00, 0x00,
            0xE1.toByte(), 0x01, // PCR PID
            0xF0.toByte(), 0x00, // prog_info_len=0
            0x1B, 0xE1.toByte(), 0x01, 0xF0.toByte(), 0x00, // H.264
            0x0F, 0xE1.toByte(), 0x02, 0xF0.toByte(), 0x00, // AAC
            0x00, 0x00, 0x00, 0x00, // crc
        ))
        val stream = pat + pmt + pat // 3 TS packets for sync confirmation
        sniffer.feed(stream, 0, stream.size)
        sniffer.finish()

        assertFalse(engine.snapshot.value.hasTeletext)
    }

    @Test
    fun `live captured DVB Teletext stream decodes SIC Portugal pages, Portuguese accents, and Fastext links`() {
        val sampleFile = File("C:\\Users\\asabi\\.gemini\\antigravity\\brain\\ecd9d2c9-8733-4bd0-9a9a-269ba825a7e0\\scratch\\teletext_sample.ts")
        if (!sampleFile.exists()) return

        val engine = EbuTeletextEngine()
        val session = engine.resetForNewChannel()
        val sniffer = MpegTsTeletextSniffer(session, engine)

        val bytes = sampleFile.readBytes()
        // Feed in realistic uneven network chunk sizes (e.g. 4096 bytes)
        var offset = 0
        while (offset < bytes.size) {
            val len = minOf(4096, bytes.size - offset)
            sniffer.feed(bytes, offset, len)
            offset += len
        }
        sniffer.finish()

        engine.setViewerOpen(true)
        val snap = engine.snapshot.value
        assertTrue("Expected DVB Teletext to be detected", snap.hasTeletext)
        assertEquals(100, snap.initialPage)
        assertEquals("por", snap.languageCode)
        assertTrue("Expected >100 cached pages, got ${snap.availablePageNumbers.size}", snap.availablePageNumbers.size > 100)
        assertTrue("Expected page 100 to be cached", snap.availablePageNumbers.contains(100))

        val page100 = snap.currentPage
        assertNotNull("Page 100 should be decoded", page100)
        assertEquals(100, page100!!.pageNumber)
        assertEquals(25, page100.rows.size)

        // Verify X/26 diacritics and X/27/0 Fastext links decoded cleanly on a news page (e.g. 352 or 353)
        val checkPageNum = listOf(352, 353, 350, 330).first { snap.availablePageNumbers.contains(it) }
        engine.goToPage(checkPageNum)
        val decodedPage = engine.snapshot.value.currentPage!!
        assertTrue(
            "Expected Fastext links on page $checkPageNum, got ${decodedPage.fastextLinks}",
            decodedPage.fastextLinks.any { it != null },
        )
        val fullText = decodedPage.rows.joinToString("\n") { row ->
            row.map { it.char }.joinToString("")
        }
        println("=== Decoded Page $checkPageNum (Fastext=${decodedPage.fastextLinks}) ===")
        println(fullText)
        assertTrue("Expected accented Portuguese text in decoded page", fullText.any { it in "áéíóúãõçÁÉÍÓÚÃÕÇàêô" })
    }

    private fun buildTsPacket(pid: Int, pusi: Boolean, payload: ByteArray): ByteArray {
        val pkt = ByteArray(188) { 0xFF.toByte() }
        pkt[0] = 0x47
        pkt[1] = (((if (pusi) 0x40 else 0x00) or ((pid ushr 8) and 0x1F))).toByte()
        pkt[2] = (pid and 0xFF).toByte()
        pkt[3] = 0x10 // payload only
        System.arraycopy(payload, 0, pkt, 4, minOf(payload.size, 184))
        return pkt
    }
}
