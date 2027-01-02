package com.retrotv.directiptv.tuner

import com.retrotv.directiptv.model.TunerFrequencyEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

data class DvbCountryOption(
    val code: String,
    val displayName: String,
    val standard: String,
    val scanTableUrls: List<String>,
)

data class CountryFrequencyTableResult(
    val country: DvbCountryOption,
    val frequencies: List<TunerFrequencyEntry>,
    val downloadedFromInternet: Boolean,
)

/**
 * Provides the selectable country list for DVB / ISDB-T / ATSC / DTMB scanning,
 * downloads official LinuxTV dtv-scan-tables from the Internet, parses both DVBv5 and legacy
 * w_scan formats, and provides accurate ITU-R regional fallback tables when offline.
 */
object DvbFrequencyCatalog {

    private const val LINUXTV_BASE = "https://raw.githubusercontent.com/LinuxTV/dtv-scan-tables/master"

    val COUNTRIES: List<DvbCountryOption> = listOf(
        DvbCountryOption("BR", "Brasil (ISDB-T)", "ISDB-T", listOf("$LINUXTV_BASE/isdb-t/br-All", "$LINUXTV_BASE/dvb-t/br-All")),
        DvbCountryOption("GB", "United Kingdom (DVB-T/T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/uk-CrystalPalace", "$LINUXTV_BASE/dvb-t/uk-WinterHill")),
        DvbCountryOption("US", "United States (ATSC)", "ATSC", listOf("$LINUXTV_BASE/atsc/us-ATSC-center-frequencies-8VSB")),
        DvbCountryOption("PT", "Portugal (DVB-T)", "DVB-T", listOf("$LINUXTV_BASE/dvb-t/pt-All")),
        DvbCountryOption("ES", "España (DVB-T)", "DVB-T", listOf("$LINUXTV_BASE/dvb-t/es-Alfabia", "$LINUXTV_BASE/dvb-t/es-Madrid")),
        DvbCountryOption("AR", "Argentina (ISDB-T)", "ISDB-T", listOf("$LINUXTV_BASE/isdb-t/ar-All")),
        DvbCountryOption("MX", "México (ATSC)", "ATSC", listOf("$LINUXTV_BASE/atsc/us-ATSC-center-frequencies-8VSB")),
        DvbCountryOption("CL", "Chile (ISDB-T)", "ISDB-T", listOf("$LINUXTV_BASE/isdb-t/cl-All")),
        DvbCountryOption("CO", "Colombia (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/co-All")),
        DvbCountryOption("PE", "Perú (ISDB-T)", "ISDB-T", listOf("$LINUXTV_BASE/isdb-t/pe-All")),
        DvbCountryOption("FR", "France (DVB-T)", "DVB-T", listOf("$LINUXTV_BASE/dvb-t/fr-All")),
        DvbCountryOption("IT", "Italia (DVB-T/T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/it-All")),
        DvbCountryOption("DE", "Deutschland (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/de-Berlin", "$LINUXTV_BASE/dvb-t/de-Muenchen")),
        DvbCountryOption("PL", "Polska (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/pl-Warszawa", "$LINUXTV_BASE/dvb-t/pl-Krakow")),
        DvbCountryOption("TR", "Türkiye (DVB-T)", "DVB-T", listOf("$LINUXTV_BASE/dvb-t/tr-Istanbul")),
        DvbCountryOption("RU", "Россия (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/ru-Moscow")),
        DvbCountryOption("UA", "Україна (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/ua-Kyiv")),
        DvbCountryOption("JP", "日本 / Japan (ISDB-T)", "ISDB-T", listOf("$LINUXTV_BASE/isdb-t/jp-Tokyo")),
        DvbCountryOption("CN", "中国 / China (DTMB)", "DTMB", listOf("$LINUXTV_BASE/dvb-t/cn-Beijing")),
        DvbCountryOption("SA", "Saudi Arabia / MENA (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/auto-Default")),
        DvbCountryOption("CA", "Canada (ATSC)", "ATSC", listOf("$LINUXTV_BASE/atsc/ca-AB-Calgary", "$LINUXTV_BASE/atsc/us-ATSC-center-frequencies-8VSB")),
        DvbCountryOption("AU", "Australia (DVB-T)", "DVB-T", listOf("$LINUXTV_BASE/dvb-t/au-Sydney")),
        DvbCountryOption("NL", "Nederland (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/nl-All")),
        DvbCountryOption("SE", "Sverige (DVB-T2)", "DVB-T2", listOf("$LINUXTV_BASE/dvb-t/se-Stockholm")),
    )

    /**
     * Downloads the country's frequency scan table from the Internet (LinuxTV dtv-scan-tables).
     * Falls back to standard ITU-R regional broadcast channels if the remote table is unreachable.
     */
    suspend fun fetchCountryFrequencies(
        httpClient: OkHttpClient,
        country: DvbCountryOption,
        deviceId: String,
    ): CountryFrequencyTableResult = withContext(Dispatchers.IO) {
        for (url in country.scanTableUrls) {
            val downloaded = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "InternetTVNeo/1.6.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseScanTable(body, deviceId, country.standard)
                    if (parsed.isNotEmpty()) parsed else null
                }
            }.getOrNull()

            if (!downloaded.isNullOrEmpty()) {
                return@withContext CountryFrequencyTableResult(
                    country = country,
                    frequencies = downloaded,
                    downloadedFromInternet = true,
                )
            }
        }

        CountryFrequencyTableResult(
            country = country,
            frequencies = generateRegionalFallbackFrequencies(country, deviceId),
            downloadedFromInternet = false,
        )
    }

    /**
     * Parses both LinuxTV DVBv5 (`[CHANNEL]` blocks with `FREQUENCY = ...`, `SYMBOL_RATE = ...`, `INNER_FEC = ...`)
     * and legacy dvb-apps/w_scan lines (`T 533143000 ...`, `C 546000000 6900000 ...`, `S 11727000 H 27500000 3/4`, `A 533000000 8VSB`).
     */
    fun parseScanTable(
        rawText: String,
        deviceId: String,
        defaultStandard: String,
    ): List<TunerFrequencyEntry> {
        val entries = LinkedHashMap<Long, TunerFrequencyEntry>()

        // 1. Parse DVBv5 [CHANNEL] blocks
        var inBlock = false
        var freqHz: Long? = null
        var symbolRate = ""
        var fec = ""
        var delivery = defaultStandard

        fun flushBlock() {
            val f = freqHz
            if (f != null && f > 0L) {
                entries.putIfAbsent(
                    f,
                    TunerFrequencyEntry(
                        deviceId = deviceId,
                        frequencyHz = f,
                        symbolRate = symbolRate,
                        fec = fec,
                        standard = delivery.ifBlank { defaultStandard },
                    )
                )
            }
            freqHz = null
            symbolRate = ""
            fec = ""
            delivery = defaultStandard
        }

        for (rawLine in rawText.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue

            if (line.startsWith("[") && line.endsWith("]")) {
                if (inBlock) flushBlock()
                inBlock = true
                continue
            }

            if (inBlock && line.contains('=')) {
                val key = line.substringBefore('=').trim().uppercase(Locale.US)
                val value = line.substringAfter('=').trim()
                when (key) {
                    "FREQUENCY" -> freqHz = normalizeFrequencyToHz(value)
                    "SYMBOL_RATE" -> symbolRate = formatSymbolRate(value)
                    "INNER_FEC", "CODE_RATE_HP", "FEC" -> fec = normalizeFec(value)
                    "DELIVERY_SYSTEM" -> delivery = normalizeDeliverySystem(value, defaultStandard)
                }
                continue
            }

            // 2. Legacy w_scan / dvb-apps single-line formats: T / C / S / A
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 2) {
                when (parts[0].uppercase(Locale.US)) {
                    "T", "T2" -> {
                        val f = normalizeFrequencyToHz(parts[1])
                        val lineFec = parts.getOrNull(3)?.let { normalizeFec(it) }.orEmpty()
                        if (f != null && f > 0L) {
                            entries.putIfAbsent(
                                f,
                                TunerFrequencyEntry(
                                    deviceId = deviceId,
                                    frequencyHz = f,
                                    fec = lineFec,
                                    standard = if (parts[0].equals("T2", true)) "DVB-T2" else defaultStandard,
                                )
                            )
                        }
                    }
                    "C" -> {
                        val f = normalizeFrequencyToHz(parts[1])
                        val sr = parts.getOrNull(2)?.let { formatSymbolRate(it) }.orEmpty()
                        val lineFec = parts.getOrNull(3)?.let { normalizeFec(it) }.orEmpty()
                        if (f != null && f > 0L) {
                            entries.putIfAbsent(
                                f,
                                TunerFrequencyEntry(
                                    deviceId = deviceId,
                                    frequencyHz = f,
                                    symbolRate = sr,
                                    fec = lineFec,
                                    standard = "DVB-C",
                                )
                            )
                        }
                    }
                    "S", "S2" -> {
                        val f = normalizeFrequencyToHz(parts[1])
                        val sr = parts.getOrNull(3)?.let { formatSymbolRate(it) }.orEmpty()
                        val lineFec = parts.getOrNull(4)?.let { normalizeFec(it) }.orEmpty()
                        if (f != null && f > 0L) {
                            entries.putIfAbsent(
                                f,
                                TunerFrequencyEntry(
                                    deviceId = deviceId,
                                    frequencyHz = f,
                                    symbolRate = sr,
                                    fec = lineFec,
                                    standard = if (parts[0].equals("S2", true)) "DVB-S2" else "DVB-S",
                                )
                            )
                        }
                    }
                    "A" -> {
                        val f = normalizeFrequencyToHz(parts[1])
                        if (f != null && f > 0L) {
                            entries.putIfAbsent(
                                f,
                                TunerFrequencyEntry(
                                    deviceId = deviceId,
                                    frequencyHz = f,
                                    standard = "ATSC",
                                )
                            )
                        }
                    }
                }
            }
        }
        if (inBlock) flushBlock()

        return entries.values.sortedBy { it.frequencyHz }
    }

    /**
     * Parses user-entered frequency text (accepts MHz like "533.143" or "533,143 MHz", kHz like "533143", or Hz like "533143000").
     */
    fun parseFrequencyInputToHz(raw: String): Long? {
        val cleaned = raw.trim()
            .replace(",", ".")
            .lowercase(Locale.US)
        val numStr = Regex("""[0-9]+(?:\.[0-9]+)?""").find(cleaned)?.value ?: return null
        val num = numStr.toDoubleOrNull() ?: return null
        if (num <= 0.0) return null
        return when {
            cleaned.contains("ghz") -> (num * 1_000_000_000.0).toLong()
            cleaned.contains("mhz") -> (num * 1_000_000.0).toLong()
            cleaned.contains("khz") -> (num * 1_000.0).toLong()
            num < 20_000.0 -> (num * 1_000_000.0).toLong()     // e.g. 533.143 or 11727 MHz
            num < 20_000_000.0 -> (num * 1_000.0).toLong()     // e.g. 533143 kHz
            else -> num.toLong()                               // already Hz
        }
    }

    private fun normalizeFrequencyToHz(raw: String): Long? {
        val num = raw.trim().toLongOrNull() ?: return parseFrequencyInputToHz(raw)
        if (num <= 0L) return null
        return when {
            num < 20_000L -> num * 1_000_000L
            num < 20_000_000L -> num * 1_000L
            else -> num
        }
    }

    private fun formatSymbolRate(raw: String): String {
        val trimmed = raw.trim()
        val n = trimmed.filter { it.isDigit() }.toLongOrNull() ?: return trimmed
        if (n <= 0L) return ""
        return if (n >= 100_000L) "${n / 1000L} kS/s" else "$n kS/s"
    }

    private fun normalizeFec(raw: String): String {
        val u = raw.trim().uppercase(Locale.US)
        return when {
            u.isBlank() || u == "NONE" -> ""
            u == "AUTO" -> "AUTO"
            u.startsWith("FEC_") -> u.removePrefix("FEC_").replace('_', '/')
            else -> u.replace('_', '/')
        }
    }

    private fun normalizeDeliverySystem(raw: String, fallback: String): String {
        val u = raw.trim().uppercase(Locale.US)
        return when {
            u.contains("ISDBT") -> "ISDB-T"
            u.contains("DVBT2") -> "DVB-T2"
            u.contains("DVBT") -> "DVB-T"
            u.contains("DVBS2") -> "DVB-S2"
            u.contains("DVBS") -> "DVB-S"
            u.contains("DVBC") -> "DVB-C"
            u.contains("ATSC") -> "ATSC"
            u.contains("DTMB") -> "DTMB"
            else -> fallback
        }
    }

    fun generateRegionalFallbackFrequencies(
        country: DvbCountryOption,
        deviceId: String,
    ): List<TunerFrequencyEntry> {
        val list = mutableListOf<TunerFrequencyEntry>()
        when (country.standard.uppercase(Locale.US)) {
            "ISDB-T" -> {
                // ISDB-T 6 MHz UHF channels 14..51 (473.143 MHz .. 695.143 MHz)
                for (ch in 14..51) {
                    val hz = 473_143_000L + (ch - 14) * 6_000_000L
                    list.add(TunerFrequencyEntry(deviceId = deviceId, frequencyHz = hz, fec = "3/4", standard = "ISDB-T"))
                }
            }
            "ATSC" -> {
                // ATSC 6 MHz VHF 7..13 & UHF 14..36
                for (ch in 7..13) {
                    val hz = 177_000_000L + (ch - 7) * 6_000_000L
                    list.add(TunerFrequencyEntry(deviceId = deviceId, frequencyHz = hz, standard = "ATSC"))
                }
                for (ch in 14..36) {
                    val hz = 473_000_000L + (ch - 14) * 6_000_000L
                    list.add(TunerFrequencyEntry(deviceId = deviceId, frequencyHz = hz, standard = "ATSC"))
                }
            }
            "DTMB" -> {
                // China DTMB 8 MHz UHF channels 13..48
                for (ch in 13..48) {
                    val hz = 474_000_000L + (ch - 13) * 8_000_000L
                    list.add(TunerFrequencyEntry(deviceId = deviceId, frequencyHz = hz, standard = "DTMB"))
                }
            }
            else -> {
                // DVB-T / DVB-T2 8 MHz UHF channels 21..48 (474 MHz .. 690 MHz)
                for (ch in 21..48) {
                    val hz = 474_000_000L + (ch - 21) * 8_000_000L
                    list.add(TunerFrequencyEntry(deviceId = deviceId, frequencyHz = hz, fec = "AUTO", standard = country.standard))
                }
            }
        }
        return list
    }
}
