package com.retrotv.directiptv

import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStringsProvider
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.PlaylistProfile
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.TunerChannelParams
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerFrequencyEntry
import com.retrotv.directiptv.model.TunerSourceKind
import com.retrotv.directiptv.tuner.AndroidDvbDriverClient
import com.retrotv.directiptv.tuner.DvbDriverDeliverySystem
import com.retrotv.directiptv.tuner.DvbDriverRequest
import com.retrotv.directiptv.tuner.DvbFrequencyCatalog
import com.retrotv.directiptv.tuner.DvbPsiParser
import com.retrotv.directiptv.tuner.DvbTunerRepository
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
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
            assertTrue(s.tunerTuneBtn.isNotBlank())
            assertTrue(s.tunerFrequencyListBtn.isNotBlank())
            assertTrue(s.tunerCountryPickerTitle.isNotBlank())
            assertTrue(s.tunerAddManualFreqBtn.isNotBlank())
            assertTrue(s.tunerVirtualChannelListSubtitle.isNotBlank())
            assertTrue(s.deleteFreqConfirmTitle.isNotBlank())
            assertTrue(s.formatDeleteFreqConfirm("533.143 MHz").contains("533.143 MHz"))
            assertTrue(s.tunerFreqChannelsBtn.isNotBlank())
            assertTrue(s.tunerFreqChannelsDialogTitle.isNotBlank())
            assertTrue(s.tunerOpenTvSetupBtn.isNotBlank())
            assertTrue(s.tunerDriverConnectingStatus.isNotBlank())
            assertTrue(s.formatTunerDriverError("NO_DVB_DEVICES_FOUND").contains("NO_DVB_DEVICES_FOUND"))
        }
    }

    @Test
    fun parsesDvbPatAndSdtSectionsAndBinaryProviderFrequencies() {
        val parser = DvbPsiParser()

        // Synthetic PAT section (table_id = 0x00, tsid = 0x0064, program 0x0191 -> PMT 0x0100)
        val pat = byteArrayOf(
            0x00, 0xB0.toByte(), 0x0D, // table_id + section_length=13
            0x00, 0x64,                // tsid=100
            0xC1.toByte(), 0x00, 0x00, // ver/sec/last
            0x01, 0x91.toByte(), 0xE1.toByte(), 0x00, // program 401 -> PID 0x100
            0x00, 0x00, 0x00, 0x00,    // CRC32 placeholder
        )
        parser.feedSection(pat)

        // Synthetic SDT section (table_id = 0x42, service 401 = "TV Cultura HD")
        val prov = "FPA".toByteArray(Charsets.ISO_8859_1)
        val svc = "TV Cultura HD".toByteArray(Charsets.ISO_8859_1)
        val descBodyLen = 1 + 1 + prov.size + 1 + svc.size
        val descTotalLen = 2 + descBodyLen
        val secLen = 8 + 5 + descTotalLen + 4
        val sdt = ByteArray(3 + secLen)
        sdt[0] = 0x42
        sdt[1] = (0xF0 or ((secLen shr 8) and 0x0F)).toByte()
        sdt[2] = (secLen and 0xFF).toByte()
        sdt[3] = 0x00; sdt[4] = 0x64 // tsid
        sdt[5] = 0xC1.toByte()
        sdt[8] = 0x07; sdt[9] = 0x3A // onid
        sdt[10] = 0xFF.toByte()
        // service entry
        sdt[11] = 0x01; sdt[12] = 0x91.toByte() // service_id = 401
        sdt[13] = 0xFC.toByte()
        sdt[14] = (0x80 or ((descTotalLen shr 8) and 0x0F)).toByte()
        sdt[15] = (descTotalLen and 0xFF).toByte()
        // Service descriptor 0x48
        sdt[16] = 0x48
        sdt[17] = descBodyLen.toByte()
        sdt[18] = 0x01 // Digital TV
        sdt[19] = prov.size.toByte()
        System.arraycopy(prov, 0, sdt, 20, prov.size)
        val nameLenIdx = 20 + prov.size
        sdt[nameLenIdx] = svc.size.toByte()
        System.arraycopy(svc, 0, sdt, nameLenIdx + 1, svc.size)

        parser.feedSection(sdt)

        val services = parser.getDiscoveredServices()
        assertEquals(1, services.size)
        assertEquals(401, services[0].serviceId)
        assertEquals("TV Cultura HD", services[0].name)
        assertEquals("FPA", services[0].providerName)

        // Binary int32 LE frequency extraction (533,143,000 Hz = 0x1FC70DD8)
        val freq = 533_143_000
        val binaryBlob = byteArrayOf(
            0x01, 0x02,
            (freq and 0xFF).toByte(),
            ((freq ushr 8) and 0xFF).toByte(),
            ((freq ushr 16) and 0xFF).toByte(),
            ((freq ushr 24) and 0xFF).toByte(),
            0x00,
        )
        assertEquals(533_143_000L, DvbTunerRepository.extractBinaryFrequencyHz(binaryBlob))

        // Provider flags frequency fallback
        val rfFromFlags = DvbTunerRepository.parseTunerRfMetadata(
            providerBytes = null,
            displayNumber = "4.1",
            standard = "ISDB-T",
            tsid = 100,
            serviceId = 401,
            providerFlags = listOf(533_143L),
        )
        assertEquals("533.143 MHz", rfFromFlags.frequencyLabel)
    }

    @Test
    fun distinguishesVirtualLiveTvInputsFromPhysicalHardwareTuners() {
        assertTrue(DvbTunerRepository.isVirtualTvInput("com.google.android.tv/.LiveTvService", "Live TV", "com.google.android.tv"))
        assertTrue(DvbTunerRepository.isVirtualTvInput("tv.pluto.android/.TvInput", "Pluto TV", "tv.pluto.android"))
        assertFalse(DvbTunerRepository.isVirtualTvInput("com.sony.dtv.tvinput/.DvbTuner", "Sony ISDB-T Tuner", "com.sony.dtv.tvinput"))
        assertFalse(DvbTunerRepository.isVirtualTvInput("com.amlogic.dvb/.TunerService", "DVB-T2/C Tuner", "com.amlogic.dvb"))
    }

    @Test
    fun parsesDvbv5AndLegacyFrequencyScanTablesAndManualInputs() {
        val dvbv5Sample = """
            # Brazil ISDB-T sample
            [CHANNEL]
                DELIVERY_SYSTEM = ISDBT
                FREQUENCY = 533143000
                INNER_FEC = 3/4
            [CHANNEL]
                DELIVERY_SYSTEM = DVBC/ANNEX_A
                FREQUENCY = 546000000
                SYMBOL_RATE = 6900000
                INNER_FEC = 5/6
        """.trimIndent()

        val parsed = DvbFrequencyCatalog.parseScanTable(dvbv5Sample, "dev1", "ISDB-T")
        assertEquals(2, parsed.size)
        assertEquals(533_143_000L, parsed[0].frequencyHz)
        assertEquals("3/4", parsed[0].fec)
        assertEquals("ISDB-T", parsed[0].standard)
        assertEquals(546_000_000L, parsed[1].frequencyHz)
        assertEquals("6900 kS/s", parsed[1].symbolRate)
        assertEquals("5/6", parsed[1].fec)

        // Manual input normalization (MHz, comma decimal, kHz, Hz)
        assertEquals(533_143_000L, DvbFrequencyCatalog.parseFrequencyInputToHz("533.143"))
        assertEquals(533_143_000L, DvbFrequencyCatalog.parseFrequencyInputToHz("533,143 MHz"))
        assertEquals(533_143_000L, DvbFrequencyCatalog.parseFrequencyInputToHz("533143 kHz"))
        assertEquals(533_143_000L, DvbFrequencyCatalog.parseFrequencyInputToHz("533143000"))
        assertNull(DvbFrequencyCatalog.parseFrequencyInputToHz("invalid"))

        // Round-trip persistence serialization
        val freqJson = TunerFrequencyEntry.serializeList(parsed)
        val restoredFreqs = TunerFrequencyEntry.deserializeList(freqJson)
        assertEquals(2, restoredFreqs.size)
        assertEquals(parsed[0].frequencyHz, restoredFreqs[0].frequencyHz)
        assertEquals(parsed[1].symbolRate, restoredFreqs[1].symbolRate)

        val chRecs = listOf(
            ScannedTunerChannelRecord(
                id = "scan_1",
                deviceId = "dev1",
                frequencyHz = 533_143_000L,
                number = 4,
                name = "TV Cultura",
                virtualChannel = "4.1",
                realChannel = "UHF 24",
                standard = "ISDB-T",
            )
        )
        val chJson = ScannedTunerChannelRecord.serializeList(chRecs)
        val restoredCh = ScannedTunerChannelRecord.deserializeList(chJson)
        assertEquals(1, restoredCh.size)
        assertEquals("TV Cultura", restoredCh[0].name)
        assertEquals("4.1", restoredCh[0].virtualChannel)
    }

    @Test
    fun encodesAndDecodesAndroidDvbDriverBinaryProtocolAndSingleProgramPat() {
        // 1. REQ_TUNE frame encoding (ordinal=2, count=3: freq=546MHz, bw=8MHz, DVBT2=1)
        val tuneFrame = AndroidDvbDriverClient.encodeRequestFrame(
            DvbDriverRequest.REQ_TUNE,
            546_000_000L,
            8_000_000L,
            DvbDriverDeliverySystem.DVBT2.ordinal.toLong(),
        )
        assertEquals(2 + 3 * 8, tuneFrame.size)
        assertEquals(DvbDriverRequest.REQ_TUNE.ordinal, tuneFrame[0].toInt() and 0xFF)
        assertEquals(3, tuneFrame[1].toInt() and 0xFF)

        // 2. Response frame decoding (REQ_PROTOCOL_VERSION=0, count=3 -> success=1, version=0, cmdCount=7)
        val rawResp = ByteArray(2 + 3 * 8)
        rawResp[0] = DvbDriverRequest.REQ_PROTOCOL_VERSION.ordinal.toByte()
        rawResp[1] = 3
        rawResp[9] = 1   // success = 1L
        rawResp[17] = 0  // version = 0L
        rawResp[25] = 7  // cmdCount = 7L
        val decoded = AndroidDvbDriverClient.readResponseFrame(ByteArrayInputStream(rawResp))
        assertEquals(0, decoded.requestOrdinal)
        assertTrue(decoded.success)
        assertEquals(2, decoded.payload.size)
        assertEquals(0L, decoded.payload[0])
        assertEquals(7L, decoded.payload[1])

        // 3. Delivery system candidate resolution & bandwidth / symbol rate inference
        val cableEntry = TunerFrequencyEntry(
            deviceId = DvbTunerRepository.ANDROID_DVB_DRIVER_DEVICE_ID,
            frequencyHz = 418_000_000L,
            symbolRate = "6900 kS/s",
            standard = "DVB-C",
        )
        assertEquals(
            listOf(DvbDriverDeliverySystem.DVBC),
            AndroidDvbDriverClient.resolveCandidateDeliverySystems(
                cableEntry,
                setOf(DvbDriverDeliverySystem.DVBT, DvbDriverDeliverySystem.DVBC),
            ),
        )
        assertEquals(6_900_000L, AndroidDvbDriverClient.parseSymbolRateSps("6900 kS/s"))
        assertEquals(8_000_000L, AndroidDvbDriverClient.inferBandwidthHz(cableEntry))

        val vhfDvbt = TunerFrequencyEntry(
            deviceId = DvbTunerRepository.ANDROID_DVB_DRIVER_DEVICE_ID,
            frequencyHz = 198_500_000L,
            standard = "DVB-T",
        )
        assertEquals(7_000_000L, AndroidDvbDriverClient.inferBandwidthHz(vhfDvbt))

        // 4. Single-program PAT TS packet generation & round-trip parsing via DvbPsiParser
        val patPacket = AndroidDvbDriverClient.buildSingleProgramPatPacket(
            serviceId = 1042,
            pmtPid = 0x0250,
            continuityCounter = 3,
        )
        assertEquals(188, patPacket.size)
        assertEquals(0x47.toByte(), patPacket[0])
        val parser = DvbPsiParser()
        parser.feedTsStream(patPacket)
        val services = parser.getDiscoveredServices()
        assertEquals(1, services.size)
        assertEquals(1042, services[0].serviceId)
        assertEquals(0x0250, services[0].pmtPid)

        // 5. ScannedTunerChannelRecord persistence preserves serviceId, pmtPid, bandwidthHz
        val drvRec = ScannedTunerChannelRecord(
            id = "dvbdrv_1",
            deviceId = DvbTunerRepository.ANDROID_DVB_DRIVER_DEVICE_ID,
            frequencyHz = 546_000_000L,
            number = 10,
            name = "BBC ONE HD",
            virtualChannel = "101",
            realChannel = "UHF 30",
            standard = "DVB-T2",
            serviceId = 1042,
            pmtPid = 0x0250,
            bandwidthHz = 8_000_000L,
        )
        val roundTripped = ScannedTunerChannelRecord.deserializeList(
            ScannedTunerChannelRecord.serializeList(listOf(drvRec))
        )
        assertEquals(1, roundTripped.size)
        assertEquals(1042, roundTripped[0].serviceId)
        assertEquals(0x0250, roundTripped[0].pmtPid)
        assertEquals(8_000_000L, roundTripped[0].bandwidthHz)

        // 6. PMT elementary PID extraction (PCR + video + audio + subtitle PIDs)
        val pmtSection = byteArrayOf(
            0x02, 0xB0.toByte(), 0x1D, // table_id=2, section_len=29
            0x04, 0x12,                // program_number=1042
            0xC1.toByte(), 0x00, 0x00, // ver/sec/last
            0xE1.toByte(), 0x01,       // PCR PID = 0x0101
            0xF0.toByte(), 0x00,       // program_info_length = 0
            0x1B, 0xE1.toByte(), 0x01, 0xF0.toByte(), 0x00, // H.264 video PID = 0x0101
            0x04, 0xE1.toByte(), 0x02, 0xF0.toByte(), 0x00, // MPEG audio PID = 0x0102
            0x06, 0xE1.toByte(), 0x03, 0xF0.toByte(), 0x00, // DVB sub/teletext PID = 0x0103
            0x00, 0x00, 0x00, 0x00,    // CRC32 placeholder
        )
        assertEquals(listOf(0x0101, 0x0102, 0x0103), DvbPsiParser.parsePmtElementaryPids(pmtSection))
    }

    @Test
    fun connectsToIpv4LoopbackDriverServerAndSendsCleanReqExit() = runBlocking {
        val ipv4 = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val ctrlSrv = ServerSocket(0, 2, ipv4)
        val xferSrv = ServerSocket(0, 2, ipv4)
        var receivedExit = false

        val serverThread = Thread {
            try {
                val ctrl = ctrlSrv.accept()
                val xferThread = Thread {
                    runCatching {
                        val xfer = xferSrv.accept()
                        Thread.sleep(300L)
                        xfer.close()
                    }
                }
                xferThread.start()
                val inp = ctrl.getInputStream()
                val out = ctrl.getOutputStream()
                while (true) {
                    val b0 = inp.read()
                    if (b0 < 0) break
                    val b1 = inp.read()
                    if (b1 < 0) break
                    val payload = ByteArray(b1 * 8)
                    var off = 0
                    while (off < payload.size) {
                        val r = inp.read(payload, off, payload.size - off)
                        if (r < 0) break
                        off += r
                    }
                    when (b0) {
                        DvbDriverRequest.REQ_PROTOCOL_VERSION.ordinal -> {
                            out.write(buildDriverResp(b0, true, 0L, 7L))
                            out.flush()
                        }
                        DvbDriverRequest.REQ_GET_CAPABILITIES.ordinal -> {
                            out.write(buildDriverResp(b0, true, 0x07L, 42_000_000L, 862_000_000L, 1_000L, 0x15F4L, 0x0131L))
                            out.flush()
                        }
                        DvbDriverRequest.REQ_EXIT.ordinal -> {
                            receivedExit = true
                            out.write(buildDriverResp(b0, true))
                            out.flush()
                            break
                        }
                    }
                }
                ctrl.close()
                xferThread.join(1000L)
            } catch (_: Exception) {
            } finally {
                runCatching { ctrlSrv.close() }
                runCatching { xferSrv.close() }
            }
        }
        serverThread.start()

        val client = AndroidDvbDriverClient()
        try {
            val outcome = client.connectToPorts(ctrlSrv.localPort, xferSrv.localPort, "Astrometa DVB-T2")
            assertTrue(outcome is com.retrotv.directiptv.tuner.DvbDriverConnectOutcome.Connected)
            assertTrue(client.isConnected())
            assertEquals("Astrometa DVB-T2", client.connectedHardwareName)
            assertEquals(
                setOf(DvbDriverDeliverySystem.DVBT, DvbDriverDeliverySystem.DVBT2, DvbDriverDeliverySystem.DVBC),
                client.capabilities?.supportedSystems,
            )
            client.disconnectAsync()
            serverThread.join(2000L)
            assertTrue("Expected REQ_EXIT to be sent on disconnect", receivedExit)
        } finally {
            client.close()
        }
    }

    private fun buildDriverResp(reqOrdinal: Int, success: Boolean, vararg vals: Long): ByteArray {
        val out = ByteArray(2 + (1 + vals.size) * 8)
        out[0] = reqOrdinal.toByte()
        out[1] = (1 + vals.size).toByte()
        fun putLong(idx: Int, v: Long) {
            val o = 2 + idx * 8
            out[o] = (v ushr 56).toByte()
            out[o + 1] = (v ushr 48).toByte()
            out[o + 2] = (v ushr 40).toByte()
            out[o + 3] = (v ushr 32).toByte()
            out[o + 4] = (v ushr 24).toByte()
            out[o + 5] = (v ushr 16).toByte()
            out[o + 6] = (v ushr 8).toByte()
            out[o + 7] = v.toByte()
        }
        putLong(0, if (success) 1L else 0L)
        vals.forEachIndexed { idx, v -> putLong(idx + 1, v) }
        return out
    }
}
