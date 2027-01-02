package com.retrotv.directiptv.model

import java.util.UUID

enum class M3uSourceMode {
    URL,
    FILE,
    DEMO,
    INTERNAL_TUNER,
}

enum class XmltvSourceMode {
    DUMMY,
    URL,
    FILE,
}

enum class MissingEpgBehavior {
    DUMMY_EPG,
    CHANNEL_NAME,
}

/**
 * A single saved M3U + XMLTV source pair (only one profile is active at a time).
 */
data class PlaylistProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val m3uMode: M3uSourceMode = M3uSourceMode.URL,
    val m3uUrl: String = "",
    val m3uUsername: String = "",
    val m3uPassword: String = "",
    val m3uFileUri: String = "",
    val m3uFileName: String = "",
    val xmltvMode: XmltvSourceMode = XmltvSourceMode.DUMMY,
    val xmltvUrl: String = "",
    val xmltvUsername: String = "",
    val xmltvPassword: String = "",
    val xmltvFileUri: String = "",
    val xmltvFileName: String = "",
    val missingEpgBehavior: MissingEpgBehavior = MissingEpgBehavior.DUMMY_EPG,
    val lastChannelIndex: Int = 0,
) {
    val isFixedDemo: Boolean
        get() = id == FIXED_DEMO_PROFILE_ID || m3uMode == M3uSourceMode.DEMO

    val isFixedInternalTuner: Boolean
        get() = id == FIXED_TUNER_PROFILE_ID || m3uMode == M3uSourceMode.INTERNAL_TUNER

    val isFixed: Boolean
        get() = isFixedDemo || isFixedInternalTuner

    fun hasValidM3uSource(): Boolean = when (m3uMode) {
        M3uSourceMode.DEMO -> true
        M3uSourceMode.INTERNAL_TUNER -> true
        M3uSourceMode.URL -> m3uUrl.isNotBlank()
        M3uSourceMode.FILE -> m3uFileUri.isNotBlank()
    }

    fun hasValidXmltvSource(): Boolean = when (xmltvMode) {
        XmltvSourceMode.DUMMY -> false
        XmltvSourceMode.URL -> xmltvUrl.isNotBlank()
        XmltvSourceMode.FILE -> xmltvFileUri.isNotBlank()
    }

    fun hasM3uCredentials(): Boolean =
        m3uMode == M3uSourceMode.URL && (m3uUsername.isNotBlank() || m3uPassword.isNotBlank())

    fun hasXmltvCredentials(): Boolean =
        xmltvMode == XmltvSourceMode.URL && (xmltvUsername.isNotBlank() || xmltvPassword.isNotBlank())

    private fun toJsonString(): String = buildString {
        append('{')
        appendField("id", id, first = true)
        appendField("name", name)
        appendField("m3uMode", m3uMode.name)
        appendField("m3uUrl", m3uUrl)
        appendField("m3uUsername", m3uUsername)
        appendField("m3uPassword", m3uPassword)
        appendField("m3uFileUri", m3uFileUri)
        appendField("m3uFileName", m3uFileName)
        appendField("xmltvMode", xmltvMode.name)
        appendField("xmltvUrl", xmltvUrl)
        appendField("xmltvUsername", xmltvUsername)
        appendField("xmltvPassword", xmltvPassword)
        appendField("xmltvFileUri", xmltvFileUri)
        appendField("xmltvFileName", xmltvFileName)
        appendField("missingEpgBehavior", missingEpgBehavior.name)
        append(",\"lastChannelIndex\":")
        append(lastChannelIndex)
        append('}')
    }

    companion object {
        const val FIXED_DEMO_PROFILE_ID = "fixed-demo-profile"
        const val FIXED_TUNER_PROFILE_ID = "fixed-internal-tuner-profile"

        fun fixedDemoProfile(displayName: String): PlaylistProfile = PlaylistProfile(
            id = FIXED_DEMO_PROFILE_ID,
            name = displayName,
            m3uMode = M3uSourceMode.DEMO,
            xmltvMode = XmltvSourceMode.DUMMY,
        )

        fun fixedInternalTunerProfile(displayName: String): PlaylistProfile = PlaylistProfile(
            id = FIXED_TUNER_PROFILE_ID,
            name = displayName,
            m3uMode = M3uSourceMode.INTERNAL_TUNER,
            xmltvMode = XmltvSourceMode.DUMMY,
        )

        fun serializeList(list: List<PlaylistProfile>): String =
            list.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toJsonString() }

        fun deserializeList(json: String?): List<PlaylistProfile> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val parser = SimpleJsonArrayParser(json)
                parser.parseObjectArray().map { map ->
                    PlaylistProfile(
                        id = map["id"]?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                        name = map["name"].orEmpty(),
                        m3uMode = runCatching { M3uSourceMode.valueOf(map["m3uMode"].orEmpty()) }
                            .getOrDefault(M3uSourceMode.URL),
                        m3uUrl = map["m3uUrl"].orEmpty(),
                        m3uUsername = map["m3uUsername"].orEmpty(),
                        m3uPassword = map["m3uPassword"].orEmpty(),
                        m3uFileUri = map["m3uFileUri"].orEmpty(),
                        m3uFileName = map["m3uFileName"].orEmpty(),
                        xmltvMode = runCatching { XmltvSourceMode.valueOf(map["xmltvMode"].orEmpty()) }
                            .getOrDefault(XmltvSourceMode.DUMMY),
                        xmltvUrl = map["xmltvUrl"].orEmpty(),
                        xmltvUsername = map["xmltvUsername"].orEmpty(),
                        xmltvPassword = map["xmltvPassword"].orEmpty(),
                        xmltvFileUri = map["xmltvFileUri"].orEmpty(),
                        xmltvFileName = map["xmltvFileName"].orEmpty(),
                        missingEpgBehavior = runCatching {
                            MissingEpgBehavior.valueOf(map["missingEpgBehavior"].orEmpty())
                        }.getOrDefault(MissingEpgBehavior.DUMMY_EPG),
                        lastChannelIndex = map["lastChannelIndex"]?.toIntOrNull() ?: 0,
                    )
                }
            }.getOrDefault(emptyList())
        }

        private fun StringBuilder.appendField(key: String, value: String, first: Boolean = false) {
            if (!first) append(',')
            append('"').append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append('"')
        }

        private fun escapeJson(s: String): String = buildString(s.length) {
            for (ch in s) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) {
                        append("\\u%04x".format(ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }
}

/**
 * Minimal pure-Kotlin JSON parser for flat arrays of objects (zero Android/org.json dependency).
 */
private class SimpleJsonArrayParser(private val src: String) {
    private var i = 0

    fun parseObjectArray(): List<Map<String, String>> {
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

    private fun parseObject(): Map<String, String> {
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

    private fun parseString(): String {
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
                        val hex = src.substring(i, i + 4)
                        hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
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

    private fun parsePrimitive(): String {
        val start = i
        while (i < src.length && src[i] !in charArrayOf(',', '}', ']', ' ', '\n', '\r', '\t')) {
            i++
        }
        val raw = src.substring(start, i)
        return if (raw == "null") "" else raw
    }

    private fun skipWs() {
        while (i < src.length && src[i].isWhitespace()) i++
    }

    private fun peek(): Char? = src.getOrNull(i)

    private fun consume(expected: Char): Boolean {
        if (i < src.length && src[i] == expected) {
            i++
            return true
        }
        return false
    }
}

data class AppConfig(
    val m3uMode: M3uSourceMode = M3uSourceMode.URL,
    val m3uUrl: String = "",
    val m3uUsername: String = "",
    val m3uPassword: String = "",
    val m3uFileUri: String = "",
    val m3uFileName: String = "",
    val xmltvMode: XmltvSourceMode = XmltvSourceMode.DUMMY,
    val xmltvUrl: String = "",
    val xmltvUsername: String = "",
    val xmltvPassword: String = "",
    val xmltvFileUri: String = "",
    val xmltvFileName: String = "",
    val missingEpgBehavior: MissingEpgBehavior = MissingEpgBehavior.DUMMY_EPG,
    val lastChannelIndex: Int = 0,
    val hasCompletedInitialSetup: Boolean = false,
    /** Empty string means auto-detect from device locale (falling back to English). */
    val appLanguageCode: String = "",
    /** Selected UI theme identifier (defaults to DIRECTV 90s when blank/unknown). */
    val appThemeId: String = "",
    /** Selected DVB / ISDB-T / ATSC tuner device ID for the fixed Internal Tuner playlist. */
    val selectedTunerDeviceId: String = "",
    /** Persisted scanned or manually added RF frequencies per physical tuner device. */
    val tunerFrequencies: List<TunerFrequencyEntry> = emptyList(),
    /** Persisted channels detected during RF frequency scans per physical tuner device. */
    val scannedTunerChannels: List<ScannedTunerChannelRecord> = emptyList(),
    /** All user-created M3U/XMLTV playlist profiles (fixed Demo & Internal Tuner are managed separately). */
    val profiles: List<PlaylistProfile> = emptyList(),
    val activeProfileId: String = "",
) {
    val activeProfile: PlaylistProfile?
        get() = when (activeProfileId) {
            PlaylistProfile.FIXED_DEMO_PROFILE_ID -> null
            PlaylistProfile.FIXED_TUNER_PROFILE_ID -> null
            else -> profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
        }

    fun hasValidM3uSource(): Boolean = when (m3uMode) {
        M3uSourceMode.DEMO -> true
        M3uSourceMode.INTERNAL_TUNER -> true
        M3uSourceMode.URL -> m3uUrl.isNotBlank()
        M3uSourceMode.FILE -> m3uFileUri.isNotBlank()
    }

    fun hasValidXmltvSource(): Boolean = when (xmltvMode) {
        XmltvSourceMode.DUMMY -> false
        XmltvSourceMode.URL -> xmltvUrl.isNotBlank()
        XmltvSourceMode.FILE -> xmltvFileUri.isNotBlank()
    }

    /**
     * Produces a copy of [AppConfig] whose active fields mirror [profile], ensuring [profile]
     * is stored in [profiles] and set as [activeProfileId].
     */
    fun withActiveProfile(profile: PlaylistProfile): AppConfig {
        val updatedProfiles = if (profile.isFixed) {
            profiles.filterNot { it.isFixed }
        } else {
            val cleaned = profiles.filterNot { it.isFixed }
            if (cleaned.any { it.id == profile.id }) {
                cleaned.map { if (it.id == profile.id) profile else it }
            } else {
                cleaned + profile
            }
        }
        return copy(
            m3uMode = profile.m3uMode,
            m3uUrl = profile.m3uUrl,
            m3uUsername = profile.m3uUsername,
            m3uPassword = profile.m3uPassword,
            m3uFileUri = profile.m3uFileUri,
            m3uFileName = profile.m3uFileName,
            xmltvMode = profile.xmltvMode,
            xmltvUrl = profile.xmltvUrl,
            xmltvUsername = profile.xmltvUsername,
            xmltvPassword = profile.xmltvPassword,
            xmltvFileUri = profile.xmltvFileUri,
            xmltvFileName = profile.xmltvFileName,
            missingEpgBehavior = profile.missingEpgBehavior,
            lastChannelIndex = profile.lastChannelIndex,
            profiles = updatedProfiles,
            activeProfileId = profile.id,
        )
    }

    /**
     * Extracts the currently configured inline fields as a [PlaylistProfile].
     */
    fun toProfileSnapshot(defaultName: String): PlaylistProfile {
        val existing = activeProfile
        return PlaylistProfile(
            id = existing?.id ?: activeProfileId.ifBlank { UUID.randomUUID().toString() },
            name = existing?.name?.takeIf { it.isNotBlank() } ?: defaultName,
            m3uMode = m3uMode,
            m3uUrl = m3uUrl,
            m3uUsername = m3uUsername,
            m3uPassword = m3uPassword,
            m3uFileUri = m3uFileUri,
            m3uFileName = m3uFileName,
            xmltvMode = xmltvMode,
            xmltvUrl = xmltvUrl,
            xmltvUsername = xmltvUsername,
            xmltvPassword = xmltvPassword,
            xmltvFileUri = xmltvFileUri,
            xmltvFileName = xmltvFileName,
            missingEpgBehavior = missingEpgBehavior,
            lastChannelIndex = lastChannelIndex,
        )
    }
}
