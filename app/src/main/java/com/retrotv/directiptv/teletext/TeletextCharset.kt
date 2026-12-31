package com.retrotv.directiptv.teletext

/**
 * ETS 300 706 bit reversal, Hamming 8/4 & 24/18 error-correcting decoders,
 * Latin G0 national character subsets (Table 36), G2 supplementary characters (Table 37),
 * and Level 1.5 X/26 diacritical composition.
 */
object TeletextCharset {

    /**
     * LSB-first to MSB-first bit reversal lookup table (DVB Teletext transmits LSB-first).
     */
    val BIT_REVERSE: IntArray = IntArray(256) { b ->
        var r = 0
        var v = b
        for (i in 0 until 8) {
            r = (r shl 1) or (v and 1)
            v = v ushr 1
        }
        r
    }

    // Valid ETS 300 706 Hamming 8/4 codewords (already bit-reversed to MSB-first bit order: P1 D1 P2 D2 P3 D3 P4 D4)
    private val HAMMING_8_4_CODEWORDS = intArrayOf(
        0x15, 0x02, 0x49, 0x5E, 0x64, 0x73, 0x38, 0x2F,
        0xD0, 0xC7, 0x8C, 0x9B, 0xA1, 0xB6, 0xFD, 0xEA,
    )

    /**
     * Hamming 8/4 lookup table indexed by RAW (LSB-first) DVB byte (0..255).
     * Performs single-bit error correction; returns 0..15 or -1 on uncorrectable double-bit error.
     */
    private val HAMMING_8_4_RAW_DECODE: IntArray = IntArray(256) { raw ->
        val rev = BIT_REVERSE[raw]
        var decoded = -1
        for (nibble in 0 until 16) {
            val diff = rev xor HAMMING_8_4_CODEWORDS[nibble]
            if (diff == 0 || (diff and (diff - 1)) == 0) {
                decoded = nibble
                break
            }
        }
        decoded
    }

    fun decodeHamming84(rawByte: Int): Int = HAMMING_8_4_RAW_DECODE[rawByte and 0xFF]

    /**
     * Decodes a 7-bit odd-parity Teletext byte from a raw LSB-first DVB byte.
     * Returns 0x00..0x7F (parity bit stripped).
     */
    fun decodeOddParity7Bit(rawByte: Int): Int = BIT_REVERSE[rawByte and 0xFF] and 0x7F

    /**
     * Decodes a 24-bit Hamming 24/18 triplet from 3 raw LSB-first DVB bytes (ETS 300 706 Section 8.3).
     * Returns the 18-bit data word (bits 0..17), or -1 if a double-bit error is detected.
     */
    fun decodeHamming2418(b0Raw: Int, b1Raw: Int, b2Raw: Int): Int {
        // In DVB transmission order, bit 1 of the codeword is bit 7 of b0Raw, bit 8 is bit 0 of b0Raw, etc.
        // Reversing each byte puts bit 1 at bit 0, bit 8 at bit 7, bit 9 at bit 8, ..., bit 24 at bit 23.
        val r0 = BIT_REVERSE[b0Raw and 0xFF]
        val r1 = BIT_REVERSE[b1Raw and 0xFF]
        val r2 = BIT_REVERSE[b2Raw and 0xFF]
        var word = r0 or (r1 shl 8) or (r2 shl 16)

        // Compute parity check bits A..F (1-indexed bits 1..24 -> 0-indexed bits 0..23)
        val a = parity(word and 0x555555) // odd bit positions 1,3,5,...,23
        val b = parity(word and 0x666666) // 2,3,6,7,10,11,14,15,18,19,22,23
        val c = parity(word and 0x787878) // 4..7, 12..15, 20..23
        val d = parity(word and 0x007F80) // 8..15
        val e = parity(word and 0x7F8000) // 16..23
        val f = parity(word and 0xFFFFFF) // all 24 bits

        val syndrome = a or (b shl 1) or (c shl 2) or (d shl 3) or (e shl 4)

        if (syndrome != 0) {
            if (f == 0) {
                // Double-bit error (uncorrectable)
                return -1
            }
            // Single-bit error at 1-based position `syndrome` (if 1..24)
            val errPos = syndrome - 1
            if (errPos in 0..23) {
                word = word xor (1 shl errPos)
            }
        }

        // Extract 18 data bits (skipping parity bits at 0-based positions 0, 1, 3, 7, 15, 23):
        // D1 = bit 2
        // D2..D4 = bits 4..6
        // D5..D11 = bits 8..14
        // D12..D18 = bits 16..22
        val d1 = (word ushr 2) and 0x01
        val d2to4 = (word ushr 4) and 0x07
        val d5to11 = (word ushr 8) and 0x7F
        val d12to18 = (word ushr 16) and 0x7F
        return d1 or (d2to4 shl 1) or (d5to11 shl 4) or (d12to18 shl 11)
    }

    private fun parity(x: Int): Int = Integer.bitCount(x) and 1

    // The 13 national option positions in Latin G0 (ETS 300 706 Table 36)
    private val NATIONAL_POSITIONS = intArrayOf(
        0x23, 0x24, 0x40, 0x5B, 0x5C, 0x5D, 0x5E, 0x5F, 0x60, 0x7B, 0x7C, 0x7D, 0x7E,
    )

    /**
     * ETS 300 706 Table 36 Latin G0 National Option sub-sets indexed by
     * `nationalOption = (C12 << 2) | (C13 << 1) | C14` (0..7).
     */
    private val NATIONAL_TABLES: Array<CharArray> = arrayOf(
        // 000 (0): English
        charArrayOf('£', '$', '@', '←', '½', '→', '↑', '#', '—', '¼', '‖', '¾', '÷'),
        // 001 (1): German
        charArrayOf('#', '$', '§', 'Ä', 'Ö', 'Ü', '^', '_', '°', 'ä', 'ö', 'ü', 'ß'),
        // 010 (2): Swedish / Finnish / Hungarian
        charArrayOf('#', '¤', 'É', 'Ä', 'Ö', 'Å', 'Ü', '_', 'é', 'ä', 'ö', 'å', 'ü'),
        // 011 (3): Italian
        charArrayOf('£', '$', 'é', '°', 'ç', '→', '↑', '#', 'ù', 'à', 'ò', 'è', 'ì'),
        // 100 (4): French
        charArrayOf('é', 'ï', 'à', 'ë', 'ê', 'ù', 'î', '#', 'è', 'â', 'ô', 'û', 'ç'),
        // 101 (5): Portuguese / Spanish
        charArrayOf('ç', '$', '¡', 'á', 'é', 'í', 'ó', 'ú', '¿', 'ü', 'ñ', 'è', 'à'),
        // 110 (6): Czech / Slovak
        charArrayOf('#', 'ů', 'č', 'ť', 'ž', 'ý', 'í', 'ř', 'é', 'á', 'ě', 'ú', 'š'),
        // 111 (7): Fallback (English)
        charArrayOf('£', '$', '@', '←', '½', '→', '↑', '#', '—', '¼', '‖', '¾', '÷'),
    )

    /**
     * Maps a 7-bit G0 character code (0x20..0x7F) using the active national option subset (0..7).
     */
    fun mapG0Char(code: Int, nationalOption: Int): Char {
        if (code < 0x20 || code > 0x7F) return ' '
        if (code == 0x7F) return '■'
        val table = NATIONAL_TABLES[nationalOption and 0x07]
        for (i in NATIONAL_POSITIONS.indices) {
            if (NATIONAL_POSITIONS[i] == code) {
                return table[i]
            }
        }
        return code.toChar()
    }

    /**
     * ETS 300 706 Table 37 Latin G2 Supplementary Character Set (codes 0x20..0x7F).
     */
    private val G2_LATIN_TABLE: String = buildString {
        // 0x20..0x2F
        append(" ¡¢£\$¥#§¤‘“«←↑→↓")
        // 0x30..0x3F
        append("°±²³×µ¶·÷’”»¼½¾¿")
        // 0x40..0x4F (diacritic spacing equivalents)
        append(" `´ˆ˜¯˘˙¨.˚¸˝˛ˇ—")
        // 0x50..0x5F
        append("—¹®©™♪¬¦        ")
        // 0x60..0x6F
        append("ΩÆĐªĦ ĲĿŁØŒºÞŦŊŉ")
        // 0x70..0x7F
        append("ĸæđðħıĳŀłøœßþŧŋ■")
    }

    fun mapG2Char(code: Int): Char {
        val idx = code - 0x20
        return if (idx in G2_LATIN_TABLE.indices) G2_LATIN_TABLE[idx] else ' '
    }

    /**
     * Composes a G0 base ASCII letter with an ETS 300 706 X/26 diacritical mark (mode 0x11..0x1F).
     * Mode mapping (ETS 300 706 Section 12.3.1, Table 28):
     *  0x11: Grave (`)
     *  0x12: Acute (´)
     *  0x13: Circumflex (^)
     *  0x14: Tilde (~)
     *  0x15: Macron (¯)
     *  0x16: Breve (˘)
     *  0x17: Dot above (˙)
     *  0x18: Diaeresis / Umlaut (¨)
     *  0x19: (Reserved / dot below)
     *  0x1A: Ring above (˚)
     *  0x1B: Cedilla (¸)
     *  0x1C: Underline / Non-spacing underline
     *  0x1D: Double acute (˝)
     *  0x1E: Ogonek (˛)
     *  0x1F: Caron (ˇ)
     */
    fun composeDiacritic(mode: Int, rawData: Int): Char {
        val base = (rawData and 0x7F).toChar()
        if (rawData == 0x20) {
            return when (mode) {
                0x11 -> '`'
                0x12 -> '´'
                0x13 -> '^'
                0x14 -> '~'
                0x18 -> '¨'
                0x1A -> '°'
                0x1B -> '¸'
                else -> ' '
            }
        }
        return when (mode) {
            0x11 -> when (base) { // Grave
                'A' -> 'À'; 'E' -> 'È'; 'I' -> 'Ì'; 'O' -> 'Ò'; 'U' -> 'Ù'
                'a' -> 'à'; 'e' -> 'è'; 'i' -> 'ì'; 'o' -> 'ò'; 'u' -> 'ù'
                else -> base
            }
            0x12 -> when (base) { // Acute
                'A' -> 'Á'; 'C' -> 'Ć'; 'E' -> 'É'; 'I' -> 'Í'; 'L' -> 'Ĺ'
                'N' -> 'Ń'; 'O' -> 'Ó'; 'R' -> 'Ŕ'; 'S' -> 'Ś'; 'U' -> 'Ú'
                'Y' -> 'Ý'; 'Z' -> 'Ź'
                'a' -> 'á'; 'c' -> 'ć'; 'e' -> 'é'; 'i' -> 'í'; 'l' -> 'ĺ'
                'n' -> 'ń'; 'o' -> 'ó'; 'r' -> 'ŕ'; 's' -> 'ś'; 'u' -> 'ú'
                'y' -> 'ý'; 'z' -> 'ź'
                else -> base
            }
            0x13 -> when (base) { // Circumflex
                'A' -> 'Â'; 'C' -> 'Ĉ'; 'E' -> 'Ê'; 'G' -> 'Ĝ'; 'H' -> 'Ĥ'
                'I' -> 'Î'; 'J' -> 'Ĵ'; 'O' -> 'Ô'; 'S' -> 'Ŝ'; 'U' -> 'Û'
                'W' -> 'Ŵ'; 'Y' -> 'Ŷ'
                'a' -> 'â'; 'c' -> 'ĉ'; 'e' -> 'ê'; 'g' -> 'ĝ'; 'h' -> 'ĥ'
                'i' -> 'î'; 'j' -> 'ĵ'; 'o' -> 'ô'; 's' -> 'ŝ'; 'u' -> 'û'
                'w' -> 'ŵ'; 'y' -> 'ŷ'
                else -> base
            }
            0x14 -> when (base) { // Tilde (Portuguese ã, õ, ñ)
                'A' -> 'Ã'; 'I' -> 'Ĩ'; 'N' -> 'Ñ'; 'O' -> 'Õ'; 'U' -> 'Ũ'
                'a' -> 'ã'; 'i' -> 'ĩ'; 'n' -> 'ñ'; 'o' -> 'õ'; 'u' -> 'ũ'
                else -> base
            }
            0x15 -> when (base) { // Macron
                'A' -> 'Ā'; 'E' -> 'Ē'; 'I' -> 'Ī'; 'O' -> 'Ō'; 'U' -> 'Ū'
                'a' -> 'ā'; 'e' -> 'ē'; 'i' -> 'ī'; 'o' -> 'ō'; 'u' -> 'ū'
                else -> base
            }
            0x16 -> when (base) { // Breve
                'A' -> 'Ă'; 'G' -> 'Ğ'; 'U' -> 'Ŭ'
                'a' -> 'ă'; 'g' -> 'ğ'; 'u' -> 'ŭ'
                else -> base
            }
            0x17 -> when (base) { // Dot above
                'C' -> 'Ċ'; 'E' -> 'Ė'; 'G' -> 'Ġ'; 'I' -> 'İ'; 'Z' -> 'Ż'
                'c' -> 'ċ'; 'e' -> 'ė'; 'g' -> 'ġ'; 'z' -> 'ż'
                else -> base
            }
            0x18 -> when (base) { // Diaeresis
                'A' -> 'Ä'; 'E' -> 'Ë'; 'I' -> 'Ï'; 'O' -> 'Ö'; 'U' -> 'Ü'; 'Y' -> 'Ÿ'
                'a' -> 'ä'; 'e' -> 'ë'; 'i' -> 'ï'; 'o' -> 'ö'; 'u' -> 'ü'; 'y' -> 'ÿ'
                else -> base
            }
            0x1A -> when (base) { // Ring above
                'A' -> 'Å'; 'U' -> 'Ů'
                'a' -> 'å'; 'u' -> 'ů'
                else -> base
            }
            0x1B -> when (base) { // Cedilla
                'C' -> 'Ç'; 'G' -> 'Ģ'; 'K' -> 'Ķ'; 'L' -> 'Ļ'; 'N' -> 'Ņ'
                'R' -> 'Ŗ'; 'S' -> 'Ş'; 'T' -> 'Ţ'
                'c' -> 'ç'; 'g' -> 'ģ'; 'k' -> 'ķ'; 'l' -> 'ļ'; 'n' -> 'ņ'
                'r' -> 'ŗ'; 's' -> 'ş'; 't' -> 'ţ'
                else -> base
            }
            0x1D -> when (base) { // Double acute
                'O' -> 'Ő'; 'U' -> 'Ű'
                'o' -> 'ő'; 'u' -> 'ű'
                else -> base
            }
            0x1E -> when (base) { // Ogonek
                'A' -> 'Ą'; 'E' -> 'Ę'; 'I' -> 'Į'; 'U' -> 'Ų'
                'a' -> 'ą'; 'e' -> 'ę'; 'i' -> 'į'; 'u' -> 'ų'
                else -> base
            }
            0x1F -> when (base) { // Caron
                'C' -> 'Č'; 'D' -> 'Ď'; 'E' -> 'Ě'; 'L' -> 'Ľ'; 'N' -> 'Ň'
                'R' -> 'Ř'; 'S' -> 'Š'; 'T' -> 'Ť'; 'Z' -> 'Ž'
                'c' -> 'č'; 'd' -> 'ď'; 'e' -> 'ě'; 'l' -> 'ľ'; 'n' -> 'ň'
                'r' -> 'ř'; 's' -> 'š'; 't' -> 'ť'; 'z' -> 'ž'
                else -> base
            }
            else -> base
        }
    }

    /**
     * Converts a 7-bit mosaic code (0x20..0x3F or 0x60..0x7F) to a 6-bit pattern:
     * bit 0 = top-left, bit 1 = top-right, bit 2 = mid-left,
     * bit 3 = mid-right, bit 4 = bot-left, bit 5 = bot-right.
     */
    fun mosaicCodeToBits(code: Int): Int {
        return when (code) {
            in 0x20..0x3F -> code - 0x20
            in 0x60..0x7F -> (code - 0x60) or 0x20
            else -> 0
        }
    }
}
