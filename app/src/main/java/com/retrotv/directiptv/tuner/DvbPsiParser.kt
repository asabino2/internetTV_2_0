package com.retrotv.directiptv.tuner

import java.nio.charset.Charset

data class PsiDiscoveredService(
    val serviceId: Int,
    val name: String,
    val providerName: String = "",
    val virtualChannel: String = "",
    val serviceType: Int = 0x01,
    val transportStreamId: Int = 0,
    val originalNetworkId: Int = 0,
    val pmtPid: Int = 0,
)

/**
 * Pure-Kotlin MPEG-TS PSI/SI table parser (ISO 13818-1, ETSI EN 300 468, ABNT NBR 15603, ATSC A/65).
 * Extracts discovered TV/Radio services (channel names, service IDs, virtual channels/LCNs)
 * from raw PSI sections (PAT, SDT, NIT, TVCT/CVCT) or raw 188-byte MPEG-TS streams.
 */
class DvbPsiParser {
    private val patServiceIds = LinkedHashSet<Int>()
    private val patPmtPids = LinkedHashMap<Int, Int>() // serviceId -> pmtPid
    private val sdtNames = LinkedHashMap<Int, Pair<String, String>>() // serviceId -> (name, provider)
    private val sdtServiceTypes = LinkedHashMap<Int, Int>()
    private val lcnMap = LinkedHashMap<Int, String>() // serviceId -> virtual/LCN
    private var transportStreamId: Int = 0
    private var originalNetworkId: Int = 0

    // Section reassembly buffers per PID for raw 188-byte TS streams
    private val pidSectionBuf = HashMap<Int, ByteArray>()
    private val pidSectionPos = HashMap<Int, Int>()
    private val pidSectionExpected = HashMap<Int, Int>()

    fun feedTsStream(data: ByteArray, length: Int = data.size) {
        var offset = 0
        while (offset + 188 <= length) {
            if (data[offset] != 0x47.toByte()) {
                offset++
                continue
            }
            val b1 = data[offset + 1].toInt() and 0xFF
            val b2 = data[offset + 2].toInt() and 0xFF
            val b3 = data[offset + 3].toInt() and 0xFF
            val pusi = (b1 and 0x40) != 0
            val pid = ((b1 and 0x1F) shl 8) or b2
            val hasAdaptation = (b3 and 0x20) != 0
            val hasPayload = (b3 and 0x10) != 0

            if (hasPayload && (pid == 0x0000 || pid == 0x0010 || pid == 0x0011 || pid == 0x1FFB)) {
                var pos = offset + 4
                if (hasAdaptation) {
                    val adaptLen = data[pos].toInt() and 0xFF
                    pos += 1 + adaptLen
                }
                if (pos < offset + 188) {
                    if (pusi) {
                        val pointer = data[pos].toInt() and 0xFF
                        pos += 1 + pointer
                        if (pos + 3 <= offset + 188) {
                            val secLen = (((data[pos + 1].toInt() and 0x0F) shl 8) or (data[pos + 2].toInt() and 0xFF)) + 3
                            if (secLen in 8..4096) {
                                val buf = ByteArray(secLen)
                                val copyLen = minOf(secLen, offset + 188 - pos)
                                System.arraycopy(data, pos, buf, 0, copyLen)
                                if (copyLen >= secLen) {
                                    feedSection(buf, secLen)
                                    pidSectionBuf.remove(pid)
                                } else {
                                    pidSectionBuf[pid] = buf
                                    pidSectionPos[pid] = copyLen
                                    pidSectionExpected[pid] = secLen
                                }
                            }
                        }
                    } else {
                        val buf = pidSectionBuf[pid]
                        val curPos = pidSectionPos[pid] ?: 0
                        val expected = pidSectionExpected[pid] ?: 0
                        if (buf != null && expected > curPos) {
                            val copyLen = minOf(expected - curPos, offset + 188 - pos)
                            System.arraycopy(data, pos, buf, curPos, copyLen)
                            val newPos = curPos + copyLen
                            if (newPos >= expected) {
                                feedSection(buf, expected)
                                pidSectionBuf.remove(pid)
                            } else {
                                pidSectionPos[pid] = newPos
                            }
                        }
                    }
                }
            }
            offset += 188
        }
    }

    fun feedSection(section: ByteArray, length: Int = section.size) {
        if (length < 8) return
        val tableId = section[0].toInt() and 0xFF
        val sectionLen = (((section[1].toInt() and 0x0F) shl 8) or (section[2].toInt() and 0xFF))
        val endOffset = minOf(length, sectionLen + 3)
        if (endOffset < 12) return

        when (tableId) {
            0x00 -> parsePat(section, endOffset)
            0x42 -> parseSdt(section, endOffset)
            0x40 -> parseNit(section, endOffset)
            0xC8, 0xC9 -> parseAtscVct(section, endOffset)
        }
    }

    private fun parsePat(sec: ByteArray, end: Int) {
        transportStreamId = ((sec[3].toInt() and 0xFF) shl 8) or (sec[4].toInt() and 0xFF)
        var pos = 8
        val limit = end - 4 // exclude CRC32
        while (pos + 4 <= limit) {
            val programNum = ((sec[pos].toInt() and 0xFF) shl 8) or (sec[pos + 1].toInt() and 0xFF)
            val pmtPid = (((sec[pos + 2].toInt() and 0x1F) shl 8) or (sec[pos + 3].toInt() and 0xFF))
            if (programNum != 0) {
                patServiceIds.add(programNum)
                if (pmtPid in 1..0x1FFE) {
                    patPmtPids[programNum] = pmtPid
                }
            }
            pos += 4
        }
    }

    private fun parseSdt(sec: ByteArray, end: Int) {
        transportStreamId = ((sec[3].toInt() and 0xFF) shl 8) or (sec[4].toInt() and 0xFF)
        originalNetworkId = ((sec[8].toInt() and 0xFF) shl 8) or (sec[9].toInt() and 0xFF)
        var pos = 11
        val limit = end - 4 // exclude CRC32
        while (pos + 5 <= limit) {
            val serviceId = ((sec[pos].toInt() and 0xFF) shl 8) or (sec[pos + 1].toInt() and 0xFF)
            val descLoopLen = (((sec[pos + 3].toInt() and 0x0F) shl 8) or (sec[pos + 4].toInt() and 0xFF))
            pos += 5
            val descEnd = minOf(pos + descLoopLen, limit)
            var dPos = pos
            while (dPos + 2 <= descEnd) {
                val tag = sec[dPos].toInt() and 0xFF
                val dLen = sec[dPos + 1].toInt() and 0xFF
                dPos += 2
                if (dPos + dLen > descEnd) break
                if (tag == 0x48 && dLen >= 3) {
                    // DVB / ISDB-T Service Descriptor
                    val svcType = sec[dPos].toInt() and 0xFF
                    val provLen = sec[dPos + 1].toInt() and 0xFF
                    val provStart = dPos + 2
                    val nameLenIdx = provStart + provLen
                    if (nameLenIdx < dPos + dLen) {
                        val provName = decodeDvbString(sec, provStart, provLen)
                        val nameLen = sec[nameLenIdx].toInt() and 0xFF
                        val nameStart = nameLenIdx + 1
                        if (nameStart + nameLen <= dPos + dLen) {
                            val svcName = decodeDvbString(sec, nameStart, nameLen)
                            if (svcName.isNotBlank()) {
                                sdtNames[serviceId] = svcName to provName
                                sdtServiceTypes[serviceId] = svcType
                            }
                        }
                    }
                }
                dPos += dLen
            }
            pos = descEnd
        }
    }

    private fun parseNit(sec: ByteArray, end: Int) {
        val limit = end - 4
        if (limit < 12) return
        val netDescLen = (((sec[8].toInt() and 0x0F) shl 8) or (sec[9].toInt() and 0xFF))
        var pos = 10 + netDescLen
        if (pos + 2 > limit) return
        val tsLoopLen = (((sec[pos].toInt() and 0x0F) shl 8) or (sec[pos + 1].toInt() and 0xFF))
        pos += 2
        val tsLoopEnd = minOf(pos + tsLoopLen, limit)
        while (pos + 6 <= tsLoopEnd) {
            val tsDescLen = (((sec[pos + 4].toInt() and 0x0F) shl 8) or (sec[pos + 5].toInt() and 0xFF))
            pos += 6
            val descEnd = minOf(pos + tsDescLen, tsLoopEnd)
            var dPos = pos
            while (dPos + 2 <= descEnd) {
                val tag = sec[dPos].toInt() and 0xFF
                val dLen = sec[dPos + 1].toInt() and 0xFF
                dPos += 2
                if (dPos + dLen > descEnd) break
                // Logical Channel Descriptor (0x83 Europe/DVB-T, 0x87/0xCD ISDB-T)
                if (tag == 0x83) {
                    var i = dPos
                    while (i + 4 <= dPos + dLen) {
                        val sid = ((sec[i].toInt() and 0xFF) shl 8) or (sec[i + 1].toInt() and 0xFF)
                        val lcn = (((sec[i + 2].toInt() and 0x03) shl 8) or (sec[i + 3].toInt() and 0xFF))
                        if (lcn > 0) lcnMap[sid] = lcn.toString()
                        i += 4
                    }
                } else if (tag == 0xCD && dLen >= 2) {
                    // ABNT NBR 15603 ISDB-Tb TS Information Descriptor (remote_control_key_id)
                    val remoteKey = sec[dPos].toInt() and 0xFF
                    if (remoteKey in 1..99) {
                        patServiceIds.forEachIndexed { idx, sid ->
                            lcnMap.putIfAbsent(sid, "$remoteKey.${idx + 1}")
                        }
                    }
                }
                dPos += dLen
            }
            pos = descEnd
        }
    }

    private fun parseAtscVct(sec: ByteArray, end: Int) {
        val limit = end - 4
        if (limit < 10) return
        val numChannels = sec[9].toInt() and 0xFF
        var pos = 10
        for (c in 0 until numChannels) {
            if (pos + 32 > limit) break
            // 7 UTF-16BE chars (14 bytes)
            val shortName = runCatching {
                String(sec, pos, 14, Charsets.UTF_16BE).trim('\u0000', ' ')
            }.getOrDefault("")
            val b14 = sec[pos + 14].toInt() and 0xFF
            val b15 = sec[pos + 15].toInt() and 0xFF
            val b16 = sec[pos + 16].toInt() and 0xFF
            val major = ((b14 and 0x0F) shl 6) or ((b15 and 0xFC) ushr 2)
            val minor = ((b15 and 0x03) shl 8) or b16
            val programNum = ((sec[pos + 24].toInt() and 0xFF) shl 8) or (sec[pos + 25].toInt() and 0xFF)
            val descLen = (((sec[pos + 30].toInt() and 0x03) shl 8) or (sec[pos + 31].toInt() and 0xFF))
            if (programNum > 0) {
                patServiceIds.add(programNum)
                if (shortName.isNotBlank()) sdtNames[programNum] = shortName to ""
                if (major > 0) lcnMap[programNum] = if (minor > 0) "$major.$minor" else major.toString()
            }
            pos += 32 + descLen
        }
    }

    fun hasCompletePatAndSdt(): Boolean =
        patServiceIds.isNotEmpty() && sdtNames.isNotEmpty()

    fun getDiscoveredServices(): List<PsiDiscoveredService> {
        val allIds = LinkedHashSet<Int>().apply {
            addAll(sdtNames.keys)
            addAll(patServiceIds)
        }
        return allIds.map { sid ->
            val (name, provider) = sdtNames[sid] ?: ("Service $sid" to "")
            PsiDiscoveredService(
                serviceId = sid,
                name = name,
                providerName = provider,
                virtualChannel = lcnMap[sid].orEmpty(),
                serviceType = sdtServiceTypes[sid] ?: 0x01,
                transportStreamId = transportStreamId,
                originalNetworkId = originalNetworkId,
                pmtPid = patPmtPids[sid] ?: 0,
            )
        }
    }

    companion object {
        /**
         * Parses an ISO 13818-1 PMT section (`table_id == 0x02`) and returns the PCR PID
         * plus all elementary stream PIDs (video, audio, subtitles, teletext, etc.).
         */
        fun parsePmtElementaryPids(section: ByteArray, length: Int = section.size): List<Int> {
            if (length < 16) return emptyList()
            val tableId = section[0].toInt() and 0xFF
            if (tableId != 0x02) return emptyList()
            val sectionLen = (((section[1].toInt() and 0x0F) shl 8) or (section[2].toInt() and 0xFF))
            val end = minOf(length, sectionLen + 3) - 4 // exclude CRC32
            if (end < 12) return emptyList()

            val pids = LinkedHashSet<Int>()
            val pcrPid = (((section[8].toInt() and 0x1F) shl 8) or (section[9].toInt() and 0xFF))
            if (pcrPid in 1..0x1FFE) pids.add(pcrPid)

            val progInfoLen = (((section[10].toInt() and 0x0F) shl 8) or (section[11].toInt() and 0xFF))
            var pos = 12 + progInfoLen
            while (pos + 5 <= end) {
                val esPid = (((section[pos + 1].toInt() and 0x1F) shl 8) or (section[pos + 2].toInt() and 0xFF))
                val esInfoLen = (((section[pos + 3].toInt() and 0x0F) shl 8) or (section[pos + 4].toInt() and 0xFF))
                if (esPid in 1..0x1FFE) pids.add(esPid)
                pos += 5 + esInfoLen
            }
            return pids.toList()
        }

        /**
         * Scans raw 188-byte MPEG-TS packets for a PMT section on [targetPmtPid] and returns its PIDs.
         */
        fun extractPmtPidsFromTsPackets(data: ByteArray, length: Int, targetPmtPid: Int): List<Int> {
            if (targetPmtPid !in 1..0x1FFE) return emptyList()
            var offset = 0
            while (offset + 188 <= length) {
                if (data[offset] != 0x47.toByte()) {
                    offset++
                    continue
                }
                val b1 = data[offset + 1].toInt() and 0xFF
                val b2 = data[offset + 2].toInt() and 0xFF
                val b3 = data[offset + 3].toInt() and 0xFF
                val pusi = (b1 and 0x40) != 0
                val pid = ((b1 and 0x1F) shl 8) or b2
                val hasAdaptation = (b3 and 0x20) != 0
                val hasPayload = (b3 and 0x10) != 0
                if (pid == targetPmtPid && pusi && hasPayload) {
                    var pos = offset + 4
                    if (hasAdaptation && pos < offset + 188) {
                        pos += 1 + (data[pos].toInt() and 0xFF)
                    }
                    if (pos < offset + 188) {
                        val pointer = data[pos].toInt() and 0xFF
                        pos += 1 + pointer
                        if (pos + 12 <= offset + 188) {
                            val secLen = (((data[pos + 1].toInt() and 0x0F) shl 8) or (data[pos + 2].toInt() and 0xFF)) + 3
                            val avail = minOf(secLen, offset + 188 - pos)
                            if (avail >= 16) {
                                val slice = data.copyOfRange(pos, pos + avail)
                                val parsed = parsePmtElementaryPids(slice, slice.size)
                                if (parsed.isNotEmpty()) return parsed
                            }
                        }
                    }
                }
                offset += 188
            }
            return emptyList()
        }

        fun decodeDvbString(buf: ByteArray, offset: Int, length: Int): String {
            if (length <= 0 || offset < 0 || offset + length > buf.size) return ""
            val first = buf[offset].toInt() and 0xFF
            val (start, charset) = when {
                first >= 0x20 -> offset to Charsets.ISO_8859_1
                first == 0x15 -> (offset + 1) to Charsets.UTF_8
                first == 0x11 -> (offset + 1) to Charsets.UTF_16BE
                first == 0x05 -> (offset + 1) to Charset.forName("ISO-8859-9")
                first == 0x01 -> (offset + 1) to Charset.forName("ISO-8859-5")
                first == 0x02 -> (offset + 1) to Charset.forName("ISO-8859-6")
                first == 0x0B -> (offset + 1) to Charset.forName("ISO-8859-15")
                first == 0x10 && length >= 3 -> (offset + 3) to Charsets.ISO_8859_1
                else -> (offset + 1) to Charsets.ISO_8859_1
            }
            val len = (offset + length - start).coerceAtLeast(0)
            if (len == 0) return ""
            return runCatching {
                String(buf, start, len, charset)
                    .filter { it >= ' ' }
                    .trim()
            }.getOrDefault("")
        }
    }
}
