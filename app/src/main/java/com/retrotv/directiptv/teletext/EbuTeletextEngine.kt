package com.retrotv.directiptv.teletext

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TreeMap

/**
 * Thread-safe ETS 300 706 Level 1.5 EBU Teletext decoder, page cache, and viewer state controller.
 *
 * Accepts 42-byte raw (LSB-first) EBU Teletext packets from [MpegTsTeletextSniffer] on ExoPlayer's
 * background loader thread and publishes immutable [TeletextUiSnapshot] updates for the UI.
 */
class EbuTeletextEngine {

    private val lock = Any()

    // Channel session guard so stale DataSource callbacks from a previous channel are ignored
    @Volatile
    var currentSessionId: Long = 0L
        private set

    private var hasTeletext: Boolean = false
    private var initialPage: Int = 100
    private var languageCode: String? = null
    private var serviceName: String? = null
    private var liveHeaderText: String = ""
    private var receivedPacketCount: Long = 0L

    // Viewer navigation & display state
    private var requestedPageNumber: Int = 100
    private var digitBuffer: String = ""
    private var selectedSubpageCode: Int? = null
    private var isReveal: Boolean = false
    private var isHold: Boolean = false
    private var isTransparentMix: Boolean = false
    private var zoomMode: TeletextZoomMode = TeletextZoomMode.NORMAL
    private var isViewerOpen: Boolean = false

    // Active page builders: index 0 used for serial mode, 1..8 for parallel magazine mode
    private val magazineBuffers = arrayOfNulls<PageBuilder>(9)
    private var lastSerialMagazine: Int = -1

    // Page cache: pageNumber (100..899) -> TreeMap(subpageCode -> TeletextPage)
    private val pageCache = TreeMap<Int, TreeMap<Int, TeletextPage>>()

    private var lastUiEmitMs: Long = 0L

    private val _snapshot = MutableStateFlow(TeletextUiSnapshot())
    val snapshot: StateFlow<TeletextUiSnapshot> = _snapshot.asStateFlow()

    /**
     * Resets all teletext state when switching channels or stopping playback.
     * Returns the new session ID to tag new sniffers.
     */
    fun resetForNewChannel(): Long {
        synchronized(lock) {
            currentSessionId++
            hasTeletext = false
            initialPage = 100
            languageCode = null
            serviceName = null
            liveHeaderText = ""
            receivedPacketCount = 0L
            requestedPageNumber = 100
            digitBuffer = ""
            selectedSubpageCode = null
            isReveal = false
            isHold = false
            isTransparentMix = false
            zoomMode = TeletextZoomMode.NORMAL
            isViewerOpen = false
            for (i in magazineBuffers.indices) magazineBuffers[i] = null
            lastSerialMagazine = -1
            pageCache.clear()
            lastUiEmitMs = 0L
            emitSnapshotLocked(force = true)
            return currentSessionId
        }
    }

    /**
     * Called when PMT DVB Teletext descriptor (0x56/0x46) or valid Teletext PES is detected.
     */
    fun onTeletextStreamDetected(
        sessionId: Long,
        detectedInitialPage: Int? = null,
        detectedLanguage: String? = null,
    ) {
        synchronized(lock) {
            if (sessionId != currentSessionId) return
            val wasDetected = hasTeletext
            hasTeletext = true
            if (detectedInitialPage != null && detectedInitialPage in 100..899) {
                initialPage = detectedInitialPage
                if (!isViewerOpen && digitBuffer.isEmpty()) {
                    requestedPageNumber = detectedInitialPage
                }
            }
            if (!detectedLanguage.isNullOrBlank()) {
                languageCode = detectedLanguage
            }
            if (!wasDetected) {
                emitSnapshotLocked(force = true)
            }
        }
    }

    /**
     * Processes one 42-byte raw (LSB-first) EBU Teletext packet starting at [offset] in [data]
     * (bytes 0..1 are MRAG, bytes 2..41 are payload).
     */
    fun feedTeletextPacket(sessionId: Long, data: ByteArray, offset: Int) {
        if (offset + 42 > data.size) return
        val h0 = TeletextCharset.decodeHamming84(data[offset].toInt())
        val h1 = TeletextCharset.decodeHamming84(data[offset + 1].toInt())
        if (h0 < 0 || h1 < 0) return

        val magRaw = h0 and 0x07
        val magazine = if (magRaw == 0) 8 else magRaw
        val packetNumber = ((h0 ushr 3) and 0x01) or (h1 shl 1)

        synchronized(lock) {
            if (sessionId != currentSessionId) return
            if (!hasTeletext) {
                hasTeletext = true
            }
            receivedPacketCount++

            when (packetNumber) {
                0 -> handleHeaderPacketLocked(magazine, data, offset)
                in 1..24 -> handleDisplayRowPacketLocked(magazine, packetNumber, data, offset)
                26 -> handleEnhancementPacket26Locked(magazine, data, offset)
                27 -> handleFastextPacket27Locked(magazine, data, offset)
                30 -> if (magazine == 8) handleServiceDataPacket30Locked(data, offset)
                else -> Unit
            }
        }
    }

    // --- Viewer Control API ---

    fun setViewerOpen(open: Boolean) {
        synchronized(lock) {
            isViewerOpen = open
            if (open) {
                digitBuffer = ""
                if (requestedPageNumber !in 100..899) {
                    requestedPageNumber = initialPage
                }
            }
            emitSnapshotLocked(force = true)
        }
    }

    fun inputDigit(digit: Int) {
        if (digit !in 0..9) return
        synchronized(lock) {
            if (digitBuffer.isEmpty()) {
                // Teletext pages are 100..899 (first digit cannot be 0 or 9)
                if (digit !in 1..8) return
                digitBuffer = digit.toString()
            } else if (digitBuffer.length == 1) {
                digitBuffer += digit.toString()
            } else {
                val target = (digitBuffer + digit.toString()).toIntOrNull()
                digitBuffer = ""
                if (target != null && target in 100..899) {
                    requestedPageNumber = target
                    selectedSubpageCode = null
                    isReveal = false
                }
            }
            emitSnapshotLocked(force = true)
        }
    }

    fun clearDigitBuffer() {
        synchronized(lock) {
            if (digitBuffer.isNotEmpty()) {
                digitBuffer = ""
                emitSnapshotLocked(force = true)
            }
        }
    }

    fun goToPage(pageNumber: Int) {
        if (pageNumber !in 100..899) return
        synchronized(lock) {
            digitBuffer = ""
            requestedPageNumber = pageNumber
            selectedSubpageCode = null
            isReveal = false
            emitSnapshotLocked(force = true)
        }
    }

    fun stepPage(delta: Int) {
        synchronized(lock) {
            digitBuffer = ""
            isReveal = false
            selectedSubpageCode = null
            val keys = pageCache.keys.toList()
            if (keys.size >= 2) {
                val target = if (delta > 0) {
                    keys.firstOrNull { it > requestedPageNumber } ?: keys.first()
                } else {
                    keys.lastOrNull { it < requestedPageNumber } ?: keys.last()
                }
                requestedPageNumber = target
            } else {
                var next = requestedPageNumber + delta
                if (next > 899) next = 100
                if (next < 100) next = 899
                requestedPageNumber = next
            }
            emitSnapshotLocked(force = true)
        }
    }

    fun stepSubpage(delta: Int) {
        synchronized(lock) {
            val subMap = pageCache[requestedPageNumber] ?: return
            val subKeys = subMap.keys.toList()
            if (subKeys.size <= 1) return
            val curIdx = selectedSubpageCode?.let { subKeys.indexOf(it) }?.takeIf { it >= 0 }
                ?: (subKeys.size - 1)
            val nextIdx = (curIdx + delta + subKeys.size) % subKeys.size
            selectedSubpageCode = subKeys[nextIdx]
            isHold = true // Lock onto chosen subpage just like a TV
            emitSnapshotLocked(force = true)
        }
    }

    fun activateFastext(colorIndex: Int) {
        synchronized(lock) {
            val page = resolveCurrentPageLocked()
            val linkTarget = page?.fastextLinks?.getOrNull(colorIndex)
            if (linkTarget != null && linkTarget in 100..899) {
                digitBuffer = ""
                requestedPageNumber = linkTarget
                selectedSubpageCode = null
                isReveal = false
                emitSnapshotLocked(force = true)
            } else {
                // Fallback if page has no FLOF link on that button: step forward/back or index
                when (colorIndex) {
                    0 -> stepPage(-1)
                    1 -> stepPage(+1)
                    2 -> goToPage(initialPage)
                    3 -> goToPage(initialPage)
                }
            }
        }
    }

    fun goToIndex() {
        synchronized(lock) {
            val page = resolveCurrentPageLocked()
            val idxTarget = page?.indexPage?.takeIf { it in 100..899 } ?: initialPage
            digitBuffer = ""
            requestedPageNumber = idxTarget
            selectedSubpageCode = null
            isReveal = false
            emitSnapshotLocked(force = true)
        }
    }

    fun toggleReveal() {
        synchronized(lock) {
            isReveal = !isReveal
            emitSnapshotLocked(force = true)
        }
    }

    fun toggleHold() {
        synchronized(lock) {
            isHold = !isHold
            if (!isHold) {
                selectedSubpageCode = null
            }
            emitSnapshotLocked(force = true)
        }
    }

    fun toggleTransparentMix() {
        synchronized(lock) {
            isTransparentMix = !isTransparentMix
            emitSnapshotLocked(force = true)
        }
    }

    fun cycleZoomMode() {
        synchronized(lock) {
            zoomMode = when (zoomMode) {
                TeletextZoomMode.NORMAL -> TeletextZoomMode.TOP_HALF
                TeletextZoomMode.TOP_HALF -> TeletextZoomMode.BOTTOM_HALF
                TeletextZoomMode.BOTTOM_HALF -> TeletextZoomMode.NORMAL
            }
            emitSnapshotLocked(force = true)
        }
    }

    // --- Packet Decoders ---

    private fun handleHeaderPacketLocked(magazine: Int, data: ByteArray, offset: Int) {
        val pageUnits = TeletextCharset.decodeHamming84(data[offset + 2].toInt())
        val pageTens = TeletextCharset.decodeHamming84(data[offset + 3].toInt())
        val s1 = TeletextCharset.decodeHamming84(data[offset + 4].toInt())
        val s2 = TeletextCharset.decodeHamming84(data[offset + 5].toInt())
        val s3 = TeletextCharset.decodeHamming84(data[offset + 6].toInt())
        val s4 = TeletextCharset.decodeHamming84(data[offset + 7].toInt())
        val c1 = TeletextCharset.decodeHamming84(data[offset + 8].toInt())
        val c2 = TeletextCharset.decodeHamming84(data[offset + 9].toInt())

        if (pageUnits < 0 || pageTens < 0 || s1 < 0 || s2 < 0 || s3 < 0 || s4 < 0 || c1 < 0 || c2 < 0) {
            return
        }

        val c4Erase = ((s2 ushr 3) and 1) != 0
        val c5Newsflash = ((s4 ushr 2) and 1) != 0
        val c6Subtitle = ((s4 ushr 3) and 1) != 0
        val c7SuppressHeader = (c1 and 1) != 0
        val c10InhibitDisplay = ((c1 ushr 3) and 1) != 0
        val c11Serial = (c2 and 1) != 0
        // ETS 300 706 Table 32: C12 is MSB, C13 middle, C14 LSB
        val c12 = (c2 ushr 1) and 1
        val c13 = (c2 ushr 2) and 1
        val c14 = (c2 ushr 3) and 1
        val nationalOption = (c12 shl 2) or (c13 shl 1) or c14

        // Always finalize any open page in serial mode (or in the same magazine in parallel mode)
        if (c11Serial && lastSerialMagazine in 1..8) {
            finalizeBufferLocked(lastSerialMagazine)
        } else {
            finalizeBufferLocked(magazine)
        }

        // Update live rolling header clock/station text (columns 8..39 of X/0)
        val headerChars = CharArray(32) { idx ->
            val chCode = TeletextCharset.decodeOddParity7Bit(data[offset + 10 + idx].toInt())
            if (chCode < 0x20) ' ' else TeletextCharset.mapG0Char(chCode, nationalOption)
        }
        val headerStr = String(headerChars)
        if (headerStr.isNotBlank()) {
            liveHeaderText = headerStr
        }

        // Non-BCD page numbers (e.g., 0xFF time-filler header or hex metadata pages) terminate the previous page only
        if (pageTens > 9 || pageUnits > 9) {
            magazineBuffers[magazine] = null
            if (c11Serial) lastSerialMagazine = -1
            if (isViewerOpen) {
                emitSnapshotLocked(force = false)
            }
            return
        }

        val pageNumber = magazine * 100 + pageTens * 10 + pageUnits
        val subpageCode = ((s4 and 0x03) shl 12) or (s3 shl 8) or ((s2 and 0x07) shl 4) or s1

        val builder = PageBuilder(
            pageNumber = pageNumber,
            subpageCode = subpageCode,
            nationalOption = nationalOption,
            isNewsflash = c5Newsflash,
            isSubtitle = c6Subtitle,
            suppressHeader = c7SuppressHeader,
            inhibitDisplay = c10InhibitDisplay,
            headerText = headerStr,
        )
        // Store raw header bytes into row 0 (cols 8..39)
        for (col in 8 until 40) {
            builder.rawRows[0][col] = TeletextCharset.decodeOddParity7Bit(data[offset + 2 + col].toInt())
        }
        // If not erased and we already have this page/subpage cached, keep nothing stale on c4Erase=true
        // (In broadcast carousels, all rows are transmitted cleanly on every cycle.)
        if (!c4Erase) {
            builder.erasePrevious = false
        }

        magazineBuffers[magazine] = builder
        if (c11Serial) {
            lastSerialMagazine = magazine
        }
    }

    private fun handleDisplayRowPacketLocked(magazine: Int, row: Int, data: ByteArray, offset: Int) {
        val builder = magazineBuffers[magazine] ?: return
        val dest = builder.rawRows[row]
        for (col in 0 until 40) {
            dest[col] = TeletextCharset.decodeOddParity7Bit(data[offset + 2 + col].toInt())
        }
        builder.rowPresent[row] = true
    }

    /**
     * Decodes ETS 300 706 Packet X/26 (Level 1.5 diacritical & G2 character enhancements).
     */
    private fun handleEnhancementPacket26Locked(magazine: Int, data: ByteArray, offset: Int) {
        val builder = magazineBuffers[magazine] ?: return
        val designationCode = TeletextCharset.decodeHamming84(data[offset + 2].toInt())
        if (designationCode < 0) return

        // 13 triplets of 3 bytes starting at offset + 3
        for (t in 0 until 13) {
            val base = offset + 3 + t * 3
            val triplet = TeletextCharset.decodeHamming2418(
                data[base].toInt(),
                data[base + 1].toInt(),
                data[base + 2].toInt(),
            )
            if (triplet < 0) continue

            val address = triplet and 0x3F
            val mode = (triplet ushr 6) and 0x1F
            val tripData = (triplet ushr 11) and 0x7F

            if (address >= 40) {
                // Row Address Group (ETS 300 706 Table 27)
                when (mode) {
                    0x04 -> {
                        // Set Active Position: address 40 -> row 24, 41..63 -> rows 1..23
                        val row = if (address == 40) 24 else address - 40
                        builder.x26Row = row.coerceIn(0, 24)
                        builder.x26Col = if (tripData < 40) tripData else 0
                    }
                    0x07 -> {
                        // Address Display Row 0
                        if (address == 63) {
                            builder.x26Row = 0
                            builder.x26Col = if (tripData < 40) tripData else 0
                        }
                    }
                    0x1F -> {
                        // Termination Marker
                        return
                    }
                }
            } else {
                // Column Address Group (address 0..39)
                val row = builder.x26Row
                val col = address
                if (row in 0..24 && col in 0..39) {
                    when (mode) {
                        0x0F -> {
                            // Character from G2 Supplementary Set
                            val ch = TeletextCharset.mapG2Char(tripData)
                            builder.charOverrides[row][col] = ch
                        }
                        0x10 -> {
                            // Character from G0 Set (at 0x2A '@' etc.)
                            val ch = if (tripData == 0x2A) '@' else TeletextCharset.mapG0Char(tripData, builder.nationalOption)
                            builder.charOverrides[row][col] = ch
                        }
                        in 0x11..0x1F -> {
                            // G0 Character with Diacritical Mark
                            val ch = TeletextCharset.composeDiacritic(mode, tripData)
                            builder.charOverrides[row][col] = ch
                        }
                    }
                }
            }
        }
    }

    /**
     * Decodes ETS 300 706 Packet X/27/0 (FLOF / Fastext navigation links: Red, Green, Yellow, Blue, Index).
     */
    private fun handleFastextPacket27Locked(magazine: Int, data: ByteArray, offset: Int) {
        val builder = magazineBuffers[magazine] ?: return
        val designationCode = TeletextCharset.decodeHamming84(data[offset + 2].toInt())
        if (designationCode != 0) return

        // 6 links of 6 bytes starting at offset + 3
        val links = IntArray(6) { -1 }
        for (i in 0 until 6) {
            val base = offset + 3 + i * 6
            val pu = TeletextCharset.decodeHamming84(data[base].toInt())
            val pt = TeletextCharset.decodeHamming84(data[base + 1].toInt())
            val s1 = TeletextCharset.decodeHamming84(data[base + 2].toInt())
            val s2 = TeletextCharset.decodeHamming84(data[base + 3].toInt())
            val s3 = TeletextCharset.decodeHamming84(data[base + 4].toInt())
            val s4 = TeletextCharset.decodeHamming84(data[base + 5].toInt())
            if (pu < 0 || pt < 0 || s1 < 0 || s2 < 0 || s3 < 0 || s4 < 0) continue
            if (pt > 9 || pu > 9) continue

            // Relative magazine bits: M1 = bit 3 of s2, M2 = bit 2 of s4, M3 = bit 3 of s4
            val relMag = ((s2 ushr 3) and 1) or (((s4 ushr 2) and 1) shl 1) or (((s4 ushr 3) and 1) shl 2)
            val absMagRaw = (magazine and 7) xor relMag
            val absMag = if (absMagRaw == 0) 8 else absMagRaw
            links[i] = absMag * 100 + pt * 10 + pu
        }

        for (i in 0 until 4) {
            builder.fastextLinks[i] = links[i].takeIf { it in 100..899 }
        }
        builder.indexPage = links[5].takeIf { it in 100..899 }
    }

    /**
     * Decodes Packet 8/30 Broadcast Service Data (optional service name / initial page).
     */
    private fun handleServiceDataPacket30Locked(data: ByteArray, offset: Int) {
        val dc = TeletextCharset.decodeHamming84(data[offset + 2].toInt())
        if (dc !in 0..3) return

        // Initial teletext page in bytes 3..8 (if not already provided by PMT)
        val pu = TeletextCharset.decodeHamming84(data[offset + 3].toInt())
        val pt = TeletextCharset.decodeHamming84(data[offset + 4].toInt())
        val s2 = TeletextCharset.decodeHamming84(data[offset + 6].toInt())
        val s4 = TeletextCharset.decodeHamming84(data[offset + 8].toInt())
        if (pu in 0..9 && pt in 0..9 && s2 >= 0 && s4 >= 0) {
            val magRaw = ((s2 ushr 3) and 1) or (((s4 ushr 2) and 1) shl 1) or (((s4 ushr 3) and 1) shl 2)
            val mag = if (magRaw == 0) 8 else magRaw
            val candidate = mag * 100 + pt * 10 + pu
            if (candidate in 100..899 && initialPage == 100) {
                initialPage = candidate
            }
        }

        // Status display (service name) in bytes 22..41 (20 chars)
        val sb = StringBuilder(20)
        for (i in 22 until 42) {
            val ch = TeletextCharset.decodeOddParity7Bit(data[offset + i].toInt())
            sb.append(if (ch in 0x20..0x7E) ch.toChar() else ' ')
        }
        val clean = sb.toString().trim()
        if (clean.isNotEmpty()) {
            serviceName = clean
        }
    }

    private fun finalizeBufferLocked(magazine: Int) {
        val builder = magazineBuffers[magazine] ?: return
        magazineBuffers[magazine] = null

        val page = builder.build()
        val subMap = pageCache.getOrPut(page.pageNumber) { TreeMap() }
        // Cap subpages per page to avoid unbounded growth on noisy streams
        if (subMap.size >= 40 && !subMap.containsKey(page.subpageCode)) {
            subMap.remove(subMap.firstKey())
        }
        subMap[page.subpageCode] = page

        val isCurrentPageUpdated = page.pageNumber == requestedPageNumber && !isHold
        if (isCurrentPageUpdated || isViewerOpen) {
            emitSnapshotLocked(force = isCurrentPageUpdated && isViewerOpen)
        }
    }

    private fun resolveCurrentPageLocked(): TeletextPage? {
        val subMap = pageCache[requestedPageNumber] ?: return null
        if (subMap.isEmpty()) return null
        val specific = selectedSubpageCode
        if (specific != null && subMap.containsKey(specific)) {
            return subMap[specific]
        }
        return subMap[subMap.lastKey()]
    }

    private fun emitSnapshotLocked(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastUiEmitMs) < 250L) return
        lastUiEmitMs = now

        val subMap = pageCache[requestedPageNumber]
        val subKeys = subMap?.keys?.toList().orEmpty()
        val resolvedPage = resolveCurrentPageLocked()
        val subIdx = if (resolvedPage != null) {
            subKeys.indexOf(resolvedPage.subpageCode).coerceAtLeast(0)
        } else {
            0
        }

        _snapshot.value = TeletextUiSnapshot(
            hasTeletext = hasTeletext,
            initialPage = initialPage,
            languageCode = languageCode,
            serviceName = serviceName,
            liveHeaderText = liveHeaderText,
            requestedPageNumber = requestedPageNumber,
            digitBuffer = digitBuffer,
            currentPage = resolvedPage,
            availablePageNumbers = pageCache.keys.toList(),
            availableSubpages = subKeys,
            activeSubpageIndex = subIdx,
            isReveal = isReveal,
            isHold = isHold,
            isTransparentMix = isTransparentMix,
            zoomMode = zoomMode,
            receivedPacketCount = receivedPacketCount,
        )
    }

    /**
     * Internal mutable accumulator for one Teletext page during broadcast reception.
     */
    private class PageBuilder(
        val pageNumber: Int,
        val subpageCode: Int,
        val nationalOption: Int,
        val isNewsflash: Boolean,
        val isSubtitle: Boolean,
        val suppressHeader: Boolean,
        val inhibitDisplay: Boolean,
        val headerText: String,
    ) {
        val rawRows: Array<IntArray> = Array(25) { IntArray(40) { 0x20 } }
        val rowPresent: BooleanArray = BooleanArray(25)
        val charOverrides: Array<CharArray> = Array(25) { CharArray(40) { '\u0000' } }
        val fastextLinks: Array<Int?> = arrayOfNulls(4)
        var indexPage: Int? = null
        var erasePrevious: Boolean = true
        var x26Row: Int = 1
        var x26Col: Int = 0

        fun build(): TeletextPage {
            val renderedRows = ArrayList<List<TeletextCell>>(25)
            var skipNextRowForDoubleHeight = false

            for (rowIdx in 0 until 25) {
                if (skipNextRowForDoubleHeight && rowIdx in 1..23) {
                    // Bottom half of a double-height row is blank (covered by upper row)
                    renderedRows.add(List(40) { TeletextCell(char = ' ', fg = TeletextPalette.WHITE, bg = TeletextPalette.BLACK) })
                    skipNextRowForDoubleHeight = false
                    continue
                }

                val raw = rawRows[rowIdx]
                val overrides = charOverrides[rowIdx]
                val cells = ArrayList<TeletextCell>(40)

                // Per-row Level 1 attribute state (ETS 300 706 Section 12.2)
                var fg = TeletextPalette.WHITE
                var bg = TeletextPalette.BLACK
                var isMosaic = false
                var isSeparated = false
                var isDoubleHeight = false
                var isFlash = false
                var isConcealed = false
                var isBoxed = false
                var holdMosaics = false
                var heldMosaicBits = 0
                var heldMosaicSeparated = false
                var rowHasDoubleHeight = false

                for (col in 0 until 40) {
                    val code = raw[col] and 0x7F
                    val overrideChar = overrides[col]

                    if (code < 0x20) {
                        // Spacing control code: check Set-At vs Set-After rules (ETS 300 706 Table 26)
                        when (code) {
                            // Set-At attributes (take effect immediately on this cell)
                            0x09 -> isFlash = false                 // Steady
                            0x0C -> {                               // Normal Size
                                if (isDoubleHeight) {
                                    isDoubleHeight = false
                                    heldMosaicBits = 0
                                }
                            }
                            0x18 -> isConcealed = true              // Conceal
                            0x19 -> isSeparated = false             // Contiguous Mosaics
                            0x1A -> isSeparated = true              // Separated Mosaics
                            0x1C -> bg = TeletextPalette.BLACK      // Black Background
                            0x1D -> bg = fg                         // New Background
                            0x1E -> holdMosaics = true              // Hold Mosaics
                        }

                        // Render the control code cell itself (either space or held mosaic, or X/26 override)
                        if (overrideChar != '\u0000') {
                            cells.add(
                                TeletextCell(
                                    char = overrideChar,
                                    fg = fg,
                                    bg = bg,
                                    isDoubleHeight = isDoubleHeight,
                                    isFlash = isFlash,
                                    isConcealed = isConcealed,
                                    isBoxed = isBoxed,
                                )
                            )
                        } else if (holdMosaics && isMosaic) {
                            cells.add(
                                TeletextCell(
                                    char = ' ',
                                    fg = fg,
                                    bg = bg,
                                    isMosaic = true,
                                    mosaicBits = heldMosaicBits,
                                    isSeparatedMosaic = heldMosaicSeparated,
                                    isDoubleHeight = isDoubleHeight,
                                    isFlash = isFlash,
                                    isConcealed = isConcealed,
                                    isBoxed = isBoxed,
                                )
                            )
                        } else {
                            cells.add(
                                TeletextCell(
                                    char = ' ',
                                    fg = fg,
                                    bg = bg,
                                    isDoubleHeight = isDoubleHeight,
                                    isFlash = isFlash,
                                    isConcealed = isConcealed,
                                    isBoxed = isBoxed,
                                )
                            )
                        }

                        // Set-After attributes (take effect on the NEXT cell)
                        when (code) {
                            in 0x00..0x07 -> {                      // Alpha Color
                                fg = code
                                isMosaic = false
                                isConcealed = false
                                heldMosaicBits = 0
                            }
                            0x08 -> isFlash = true                  // Flash
                            0x0A -> isBoxed = false                 // End Box
                            0x0B -> isBoxed = true                  // Start Box
                            0x0D -> {                               // Double Height (allowed on rows 1..22)
                                if (rowIdx in 1..22) {
                                    if (!isDoubleHeight) heldMosaicBits = 0
                                    isDoubleHeight = true
                                    rowHasDoubleHeight = true
                                }
                            }
                            in 0x10..0x17 -> {                      // Mosaic Color
                                fg = code - 0x10
                                isMosaic = true
                                isConcealed = false
                            }
                            0x1F -> holdMosaics = false             // Release Mosaics
                        }
                    } else {
                        // Printable character or mosaic glyph (0x20..0x7F)
                        val isMosaicGlyph = isMosaic && (code in 0x20..0x3F || code in 0x60..0x7F)
                        if (overrideChar != '\u0000') {
                            cells.add(
                                TeletextCell(
                                    char = overrideChar,
                                    fg = fg,
                                    bg = bg,
                                    isMosaic = false,
                                    isDoubleHeight = isDoubleHeight,
                                    isFlash = isFlash,
                                    isConcealed = isConcealed,
                                    isBoxed = isBoxed,
                                )
                            )
                        } else if (isMosaicGlyph) {
                            val bits = TeletextCharset.mosaicCodeToBits(code)
                            heldMosaicBits = bits
                            heldMosaicSeparated = isSeparated
                            cells.add(
                                TeletextCell(
                                    char = ' ',
                                    fg = fg,
                                    bg = bg,
                                    isMosaic = true,
                                    mosaicBits = bits,
                                    isSeparatedMosaic = isSeparated,
                                    isDoubleHeight = isDoubleHeight,
                                    isFlash = isFlash,
                                    isConcealed = isConcealed,
                                    isBoxed = isBoxed,
                                )
                            )
                        } else {
                            val ch = TeletextCharset.mapG0Char(code, nationalOption)
                            cells.add(
                                TeletextCell(
                                    char = ch,
                                    fg = fg,
                                    bg = bg,
                                    isMosaic = false,
                                    isDoubleHeight = isDoubleHeight,
                                    isFlash = isFlash,
                                    isConcealed = isConcealed,
                                    isBoxed = isBoxed,
                                )
                            )
                        }
                    }
                }

                renderedRows.add(cells)
                if (rowHasDoubleHeight && rowIdx in 1..22) {
                    skipNextRowForDoubleHeight = true
                }
            }

            return TeletextPage(
                pageNumber = pageNumber,
                subpageCode = subpageCode,
                headerText = headerText,
                rows = renderedRows,
                fastextLinks = fastextLinks.toList(),
                indexPage = indexPage,
                isNewsflash = isNewsflash,
                isSubtitle = isSubtitle,
                suppressHeader = suppressHeader,
                inhibitDisplay = inhibitDisplay,
                nationalOption = nationalOption,
            )
        }
    }
}
