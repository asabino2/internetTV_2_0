package com.retrotv.directiptv.model

import java.util.UUID

enum class TunerSourceKind {
    ANDROID_TV_INPUT,
    LINUX_DVB,
    USB_DVB,
    ANDROID_TUNER_HAL,
    ANDROID_DVB_DRIVER,
}

/**
 * Represents a detected built-in, USB-connected, or virtual (LiveTV app) digital TV tuner
 * (DVB-T, DVB-T2, DVB-S, DVB-S2, DVB-C, ISDB-T, ATSC, DTMB, etc.).
 */
data class TunerDeviceInfo(
    val id: String,
    val name: String,
    val model: String,
    val standard: String,
    val sourceKind: TunerSourceKind,
    val isVirtualTuner: Boolean = false,
    val tvInputId: String? = null,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null,
    val dvbAdapterPath: String? = null,
) {
    val displayNameWithModel: String
        get() = when {
            model.isBlank() || model.equals(name, ignoreCase = true) -> name
            name.contains(model, ignoreCase = true) -> name
            else -> "$name ($model)"
        }
}

/**
 * RF broadcast tuning parameters for a channel provided by an internal or USB TV tuner.
 */
data class TunerChannelParams(
    val tunerInputId: String? = null,
    val tvChannelUri: String? = null,
    val tunerDeviceId: String = "",
    val tunerDeviceName: String = "",
    val tunerDeviceModel: String = "",
    val standard: String = "",
    val frequencyHz: Long? = null,
    val frequencyLabel: String = "",
    val symbolRate: String = "",
    val fec: String = "",
    val virtualChannel: String = "",
    val realChannel: String = "",
    val originalNetworkId: Int = 0,
    val transportStreamId: Int = 0,
    val serviceId: Int = 0,
    val pmtPid: Int = 0,
)

/**
 * A single saved or scanned broadcast RF frequency entry belonging to a physical tuner device.
 */
data class TunerFrequencyEntry(
    val id: String = UUID.randomUUID().toString(),
    val deviceId: String,
    val frequencyHz: Long,
    val symbolRate: String = "",
    val fec: String = "",
    val standard: String = "",
    val channelsFound: Int = 0,
) {
    val frequencyMhzLabel: String
        get() = String.format(java.util.Locale.US, "%.3f MHz", frequencyHz / 1_000_000.0)

    private fun toJsonString(): String = buildString {
        append('{')
        appendStr("id", id, first = true)
        appendStr("deviceId", deviceId)
        append(",\"frequencyHz\":")
        append(frequencyHz)
        appendStr("symbolRate", symbolRate)
        appendStr("fec", fec)
        appendStr("standard", standard)
        append(",\"channelsFound\":")
        append(channelsFound)
        append('}')
    }

    companion object {
        fun serializeList(list: List<TunerFrequencyEntry>): String =
            list.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toJsonString() }

        fun deserializeList(json: String?): List<TunerFrequencyEntry> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val objects = parseSimpleFlatJsonObjects(json)
                objects.mapNotNull { map ->
                    val freq = map["frequencyHz"]?.toLongOrNull() ?: return@mapNotNull null
                    if (freq <= 0L) return@mapNotNull null
                    TunerFrequencyEntry(
                        id = map["id"]?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                        deviceId = map["deviceId"].orEmpty(),
                        frequencyHz = freq,
                        symbolRate = map["symbolRate"].orEmpty(),
                        fec = map["fec"].orEmpty(),
                        standard = map["standard"].orEmpty(),
                        channelsFound = map["channelsFound"]?.toIntOrNull() ?: 0,
                    )
                }
            }.getOrDefault(emptyList())
        }

        private fun StringBuilder.appendStr(key: String, value: String, first: Boolean = false) {
            if (!first) append(',')
            append('"').append(escapeJsonStr(key)).append("\":\"").append(escapeJsonStr(value)).append('"')
        }

        private fun escapeJsonStr(s: String): String = buildString(s.length) {
            for (ch in s) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
                }
            }
        }
    }
}

/**
 * Lightweight persisted scanned channel entry associated with a physical DVB tuner & frequency.
 */
data class ScannedTunerChannelRecord(
    val id: String = UUID.randomUUID().toString(),
    val deviceId: String,
    val frequencyHz: Long,
    val number: Int,
    val name: String,
    val virtualChannel: String = "",
    val realChannel: String = "",
    val standard: String = "",
    val symbolRate: String = "",
    val fec: String = "",
    val tvInputId: String = "",
    val tvChannelUri: String = "",
    val serviceId: Int = 0,
    val pmtPid: Int = 0,
    val bandwidthHz: Long = 0L,
) {
    private fun toJsonString(): String = buildString {
        append('{')
        appendStr("id", id, first = true)
        appendStr("deviceId", deviceId)
        append(",\"frequencyHz\":")
        append(frequencyHz)
        append(",\"number\":")
        append(number)
        appendStr("name", name)
        appendStr("virtualChannel", virtualChannel)
        appendStr("realChannel", realChannel)
        appendStr("standard", standard)
        appendStr("symbolRate", symbolRate)
        appendStr("fec", fec)
        appendStr("tvInputId", tvInputId)
        appendStr("tvChannelUri", tvChannelUri)
        append(",\"serviceId\":")
        append(serviceId)
        append(",\"pmtPid\":")
        append(pmtPid)
        append(",\"bandwidthHz\":")
        append(bandwidthHz)
        append('}')
    }

    companion object {
        fun serializeList(list: List<ScannedTunerChannelRecord>): String =
            list.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toJsonString() }

        fun deserializeList(json: String?): List<ScannedTunerChannelRecord> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                parseSimpleFlatJsonObjects(json).mapNotNull { map ->
                    val name = map["name"].orEmpty().trim()
                    if (name.isBlank()) return@mapNotNull null
                    ScannedTunerChannelRecord(
                        id = map["id"]?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                        deviceId = map["deviceId"].orEmpty(),
                        frequencyHz = map["frequencyHz"]?.toLongOrNull() ?: 0L,
                        number = map["number"]?.toIntOrNull() ?: 1,
                        name = name,
                        virtualChannel = map["virtualChannel"].orEmpty(),
                        realChannel = map["realChannel"].orEmpty(),
                        standard = map["standard"].orEmpty(),
                        symbolRate = map["symbolRate"].orEmpty(),
                        fec = map["fec"].orEmpty(),
                        tvInputId = map["tvInputId"].orEmpty(),
                        tvChannelUri = map["tvChannelUri"].orEmpty(),
                        serviceId = map["serviceId"]?.toIntOrNull() ?: 0,
                        pmtPid = map["pmtPid"]?.toIntOrNull() ?: 0,
                        bandwidthHz = map["bandwidthHz"]?.toLongOrNull() ?: 0L,
                    )
                }
            }.getOrDefault(emptyList())
        }

        private fun StringBuilder.appendStr(key: String, value: String, first: Boolean = false) {
            if (!first) append(',')
            append('"').append(escapeJsonStr(key)).append("\":\"").append(escapeJsonStr(value)).append('"')
        }

        private fun escapeJsonStr(s: String): String = buildString(s.length) {
            for (ch in s) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
                }
            }
        }
    }
}

/**
 * Live state snapshot while downloading a country's frequency list and scanning each frequency.
 */
data class TunerScanUiState(
    val deviceId: String = "",
    val deviceName: String = "",
    val countryName: String = "",
    val isDownloadingTable: Boolean = false,
    val isScanning: Boolean = false,
    val isCompleted: Boolean = false,
    val downloadedFromInternet: Boolean = false,
    val halAccessRestricted: Boolean = false,
    val hasNativeTvSetupIntent: Boolean = false,
    val returnToFrequencyListOnClose: Boolean = false,
    val currentIndex: Int = 0,
    val totalFrequencies: Int = 0,
    val currentFrequencyLabel: String = "",
    val lockedFrequenciesCount: Int = 0,
    val detectedChannelsCount: Int = 0,
    val statusNote: String = "",
)

/**
 * Pure-Kotlin flat JSON array-of-objects parser shared by tuner persistence models.
 */
internal fun parseSimpleFlatJsonObjects(src: String): List<Map<String, String>> {
    var i = 0
    fun skipWs() {
        while (i < src.length && src[i].isWhitespace()) i++
    }
    fun peek(): Char? = src.getOrNull(i)
    fun consume(expected: Char): Boolean {
        if (i < src.length && src[i] == expected) {
            i++
            return true
        }
        return false
    }
    fun parseString(): String {
        if (!consume('"')) return ""
        val sb = StringBuilder()
        while (i < src.length) {
            val ch = src[i++]
            if (ch == '"') break
            if (ch == '\\' && i < src.length) {
                when (val esc = src[i++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'u' -> if (i + 4 <= src.length) {
                        src.substring(i, i + 4).toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        i += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }
    fun parsePrimitive(): String {
        val start = i
        while (i < src.length && src[i] !in charArrayOf(',', '}', ']', ' ', '\n', '\r', '\t')) i++
        val raw = src.substring(start, i)
        return if (raw == "null") "" else raw
    }
    fun parseObject(): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        if (!consume('{')) return map
        skipWs()
        if (consume('}')) return map
        while (i < src.length) {
            skipWs()
            val key = parseString()
            skipWs()
            if (!consume(':')) break
            skipWs()
            val value = if (peek() == '"') parseString() else parsePrimitive()
            map[key] = value
            skipWs()
            if (consume(',')) continue
            consume('}')
            break
        }
        return map
    }

    val result = mutableListOf<Map<String, String>>()
    skipWs()
    if (!consume('[')) return result
    skipWs()
    if (peek() == ']') return result
    while (i < src.length) {
        skipWs()
        result.add(parseObject())
        skipWs()
        if (consume(',')) continue
        consume(']')
        break
    }
    return result
}
