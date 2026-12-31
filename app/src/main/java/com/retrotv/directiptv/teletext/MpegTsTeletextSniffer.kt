package com.retrotv.directiptv.teletext

import java.io.ByteArrayOutputStream

/**
 * Lightweight, streaming MPEG-TS (188-byte) parser that sniffs PAT, PMT, DVB Teletext
 * descriptors (0x56 / 0x46), and reassembles DVB Teletext PES packets (ETSI EN 300 472)
 * directly from ExoPlayer's DataSource byte stream without opening a second network connection.
 */
class MpegTsTeletextSniffer(
    private val sessionId: Long,
    private val engine: EbuTeletextEngine,
) {
    private val packetBuf = ByteArray(TS_PACKET_SIZE)
    private var packetFill = 0
    private var isSynced = false
    private var nonTsBytesSeen = 0
    private var disabledNonTs = false

    private val pmtPids = HashSet<Int>(4)
    private val teletextPids = HashSet<Int>(4)

    // PSI section buffers for PAT (PID 0) and PMT
    private val patBuffer = ByteArrayOutputStream(256)
    private val pmtBuffer = ByteArrayOutputStream(512)
    private var activePmtPid = -1

    // PES reassembler per Teletext PID (most streams have 1 Teletext PID)
    private var activePesPid = -1
    private val pesBuffer = ByteArrayOutputStream(2048)

    fun feed(buffer: ByteArray, offset: Int, length: Int) {
        if (length <= 0 || disabledNonTs) return
        if (sessionId != engine.currentSessionId) return

        var pos = offset
        val end = offset + length

        while (pos < end) {
            if (!isSynced) {
                // Fast check for MPEG-TS sync byte 0x47
                var foundSync = -1
                val searchLimit = end
                var i = pos
                while (i < searchLimit) {
                    if ((buffer[i].toInt() and 0xFF) == TS_SYNC_BYTE) {
                        // If we have enough bytes in this chunk, confirm stride=188
                        if (i + TS_PACKET_SIZE < end) {
                            if ((buffer[i + TS_PACKET_SIZE].toInt() and 0xFF) == TS_SYNC_BYTE) {
                                foundSync = i
                                break
                            }
                        } else if (nonTsBytesSeen == 0 && i == offset) {
                            // Start of stream starts with 0x47; tentatively accept and validate on next packet
                            foundSync = i
                            break
                        }
                    }
                    i++
                }

                if (foundSync < 0) {
                    nonTsBytesSeen += (end - pos)
                    if (nonTsBytesSeen > NON_TS_GIVEUP_BYTES) {
                        disabledNonTs = true
                    }
                    return
                }

                pos = foundSync
                isSynced = true
                packetFill = 0
            }

            val needed = TS_PACKET_SIZE - packetFill
            val available = end - pos
            val toCopy = if (available < needed) available else needed
            System.arraycopy(buffer, pos, packetBuf, packetFill, toCopy)
            packetFill += toCopy
            pos += toCopy

            if (packetFill == TS_PACKET_SIZE) {
                if ((packetBuf[0].toInt() and 0xFF) != TS_SYNC_BYTE) {
                    // Lost sync — re-sync
                    isSynced = false
                    packetFill = 0
                    nonTsBytesSeen += TS_PACKET_SIZE
                    if (nonTsBytesSeen > NON_TS_GIVEUP_BYTES) {
                        disabledNonTs = true
                        return
                    }
                    continue
                }
                nonTsBytesSeen = 0
                processTsPacket(packetBuf)
                packetFill = 0
            }
        }
    }

    fun finish() {
        if (pesBuffer.size() > 0 && activePesPid >= 0) {
            processPesPacket(pesBuffer.toByteArray())
            pesBuffer.reset()
        }
    }

    private fun processTsPacket(pkt: ByteArray) {
        val b1 = pkt[1].toInt() and 0xFF
        val b2 = pkt[2].toInt() and 0xFF
        // Skip packets with transport_error_indicator set
        if ((b1 and 0x80) != 0) return

        val pid = ((b1 and 0x1F) shl 8) or b2

        // Fast hot-path rejection for video/audio/null PIDs (~85%+ of TS packets)
        if (pid != 0 && !pmtPids.contains(pid) && !teletextPids.contains(pid)) {
            return
        }

        val pusi = (b1 and 0x40) != 0
        val b3 = pkt[3].toInt() and 0xFF
        val afc = (b3 ushr 4) and 0x03
        if (afc == 0 || afc == 2) return // no payload

        var payloadStart = 4
        if (afc == 3) {
            val adaptLen = pkt[4].toInt() and 0xFF
            payloadStart = 5 + adaptLen
        }
        if (payloadStart >= TS_PACKET_SIZE) return

        when {
            pid == 0 -> handlePatPacket(pkt, payloadStart, pusi)
            pmtPids.contains(pid) -> handlePmtPacket(pid, pkt, payloadStart, pusi)
            teletextPids.contains(pid) -> handleTeletextTsPacket(pid, pkt, payloadStart, pusi)
        }
    }

    private fun handlePatPacket(pkt: ByteArray, payloadStart: Int, pusi: Boolean) {
        var start = payloadStart
        if (pusi) {
            val pointer = pkt[start].toInt() and 0xFF
            start += 1 + pointer
            if (start >= TS_PACKET_SIZE) return
            patBuffer.reset()
        } else if (patBuffer.size() == 0) {
            return
        }
        patBuffer.write(pkt, start, TS_PACKET_SIZE - start)
        val raw = patBuffer.toByteArray()
        if (raw.size < 3) return
        if ((raw[0].toInt() and 0xFF) != 0x00) {
            patBuffer.reset()
            return
        }
        val sectionLength = (((raw[1].toInt() and 0x0F) shl 8) or (raw[2].toInt() and 0xFF))
        if (raw.size < 3 + sectionLength) return

        parsePatSection(raw, 3 + sectionLength)
        patBuffer.reset()
    }

    private fun parsePatSection(sec: ByteArray, totalLen: Int) {
        val entriesEnd = totalLen - 4 // exclude CRC32
        var i = 8
        while (i + 4 <= entriesEnd) {
            val progNum = ((sec[i].toInt() and 0xFF) shl 8) or (sec[i + 1].toInt() and 0xFF)
            val pPid = (((sec[i + 2].toInt() and 0x1F) shl 8) or (sec[i + 3].toInt() and 0xFF))
            if (progNum != 0 && pPid != 0) {
                pmtPids.add(pPid)
            }
            i += 4
        }
    }

    private fun handlePmtPacket(pid: Int, pkt: ByteArray, payloadStart: Int, pusi: Boolean) {
        var start = payloadStart
        if (pusi) {
            val pointer = pkt[start].toInt() and 0xFF
            start += 1 + pointer
            if (start >= TS_PACKET_SIZE) return
            pmtBuffer.reset()
            activePmtPid = pid
        } else if (activePmtPid != pid || pmtBuffer.size() == 0) {
            return
        }
        pmtBuffer.write(pkt, start, TS_PACKET_SIZE - start)
        val raw = pmtBuffer.toByteArray()
        if (raw.size < 3) return
        if ((raw[0].toInt() and 0xFF) != 0x02) {
            pmtBuffer.reset()
            return
        }
        val sectionLength = (((raw[1].toInt() and 0x0F) shl 8) or (raw[2].toInt() and 0xFF))
        if (raw.size < 3 + sectionLength) return

        parsePmtSection(raw, 3 + sectionLength)
        pmtBuffer.reset()
    }

    private fun parsePmtSection(sec: ByteArray, totalLen: Int) {
        if (totalLen < 16) return
        val progInfoLen = (((sec[10].toInt() and 0x0F) shl 8) or (sec[11].toInt() and 0xFF))
        var pos = 12 + progInfoLen
        val end = totalLen - 4 // exclude CRC32

        while (pos + 5 <= end) {
            val streamType = sec[pos].toInt() and 0xFF
            val esPid = (((sec[pos + 1].toInt() and 0x1F) shl 8) or (sec[pos + 2].toInt() and 0xFF))
            val esInfoLen = (((sec[pos + 3].toInt() and 0x0F) shl 8) or (sec[pos + 4].toInt() and 0xFF))
            val descEnd = (pos + 5 + esInfoLen).coerceAtMost(end)

            if (streamType == 0x06) {
                var dPos = pos + 5
                while (dPos + 2 <= descEnd) {
                    val dTag = sec[dPos].toInt() and 0xFF
                    val dLen = sec[dPos + 1].toInt() and 0xFF
                    val dPayloadEnd = (dPos + 2 + dLen).coerceAtMost(descEnd)

                    // 0x56 = DVB Teletext descriptor, 0x46 = VBI Teletext descriptor (ETSI EN 300 468)
                    if (dTag == 0x56 || dTag == 0x46) {
                        teletextPids.add(esPid)
                        var initialPage: Int? = null
                        var langCode: String? = null

                        var ePos = dPos + 2
                        while (ePos + 5 <= dPayloadEnd) {
                            val lang = String(
                                charArrayOf(
                                    (sec[ePos].toInt() and 0x7F).toChar(),
                                    (sec[ePos + 1].toInt() and 0x7F).toChar(),
                                    (sec[ePos + 2].toInt() and 0x7F).toChar(),
                                )
                            ).trim()
                            val b3 = sec[ePos + 3].toInt() and 0xFF
                            val ttType = (b3 ushr 3) and 0x1F
                            val magRaw = b3 and 0x07
                            val mag = if (magRaw == 0) 8 else magRaw
                            val pageByte = sec[ePos + 4].toInt() and 0xFF
                            val tens = (pageByte ushr 4) and 0x0F
                            val units = pageByte and 0x0F
                            if (langCode == null && lang.isNotEmpty()) {
                                langCode = lang
                            }
                            // Type 1 = Initial Teletext page (prefer it over subtitle pages)
                            if (ttType == 1 && tens in 0..9 && units in 0..9) {
                                initialPage = mag * 100 + tens * 10 + units
                                langCode = lang.ifEmpty { langCode }
                            } else if (initialPage == null && tens in 0..9 && units in 0..9) {
                                initialPage = mag * 100 + tens * 10 + units
                            }
                            ePos += 5
                        }

                        engine.onTeletextStreamDetected(
                            sessionId = sessionId,
                            detectedInitialPage = initialPage ?: 100,
                            detectedLanguage = langCode,
                        )
                    }
                    dPos = dPayloadEnd
                }
            }

            pos = descEnd
        }
    }

    private fun handleTeletextTsPacket(pid: Int, pkt: ByteArray, payloadStart: Int, pusi: Boolean) {
        if (pusi) {
            if (pesBuffer.size() > 0) {
                processPesPacket(pesBuffer.toByteArray())
                pesBuffer.reset()
            }
            activePesPid = pid
        } else if (activePesPid != pid) {
            return
        }

        pesBuffer.write(pkt, payloadStart, TS_PACKET_SIZE - payloadStart)
        // Safety cap against corrupt streams missing PUSI
        if (pesBuffer.size() > MAX_PES_BUFFER_BYTES) {
            processPesPacket(pesBuffer.toByteArray())
            pesBuffer.reset()
        }
    }

    /**
     * Parses a DVB Teletext PES packet (ETSI EN 300 472):
     *   00 00 01 BD [lenHi lenLo] [flags1 flags2] [pesHdrLen] [pesHdr...] [data_identifier] [data_units...]
     */
    private fun processPesPacket(pes: ByteArray) {
        if (pes.size < 46) return
        if ((pes[0].toInt() and 0xFF) != 0x00 ||
            (pes[1].toInt() and 0xFF) != 0x00 ||
            (pes[2].toInt() and 0xFF) != 0x01 ||
            (pes[3].toInt() and 0xFF) != 0xBD
        ) {
            return
        }

        val pesHeaderDataLen = pes[8].toInt() and 0xFF
        var pos = 9 + pesHeaderDataLen
        if (pos >= pes.size) return

        val dataIdentifier = pes[pos].toInt() and 0xFF
        // ETSI EN 300 472 Table 1: 0x10..0x1F = EBU Teletext data
        if (dataIdentifier !in 0x10..0x1F) return
        pos++

        while (pos + 2 <= pes.size) {
            val dataUnitId = pes[pos].toInt() and 0xFF
            val dataUnitLen = pes[pos + 1].toInt() and 0xFF
            val unitEnd = pos + 2 + dataUnitLen
            if (unitEnd > pes.size) break

            // 0x02 = EBU Teletext non-subtitle data, 0x03 = EBU Teletext subtitle data
            if ((dataUnitId == 0x02 || dataUnitId == 0x03) && dataUnitLen == 0x2C) {
                // Byte pos+2 = field_parity/line_offset, Byte pos+3 = framing_code (0xE4), Bytes pos+4..pos+45 = 42-byte packet
                val framingCode = pes[pos + 3].toInt() and 0xFF
                if (framingCode == 0xE4) {
                    engine.feedTeletextPacket(sessionId, pes, pos + 4)
                }
            }

            pos = unitEnd
        }
    }

    companion object {
        private const val TS_SYNC_BYTE = 0x47
        private const val TS_PACKET_SIZE = 188
        private const val NON_TS_GIVEUP_BYTES = 16_384
        private const val MAX_PES_BUFFER_BYTES = 65_536
    }
}
