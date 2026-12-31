package com.retrotv.directiptv.data

import com.retrotv.directiptv.model.Channel

object M3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(content: String): List<Channel> {
        val channels = mutableListOf<Channel>()
        val lines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingDisplayName: String? = null
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null
        var hasExtInf = false
        var autoNumber = 101

        for (line in lines) {
            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> Unit

                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    hasExtInf = true
                    pendingAttrs = extractAttributes(line)
                    pendingDisplayName = extractDisplayName(line)
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter("#EXTVLCOPT:", "").trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                            pendingUserAgent = opt.substringAfter("=").trim()
                        }
                        opt.startsWith("http-referrer=", ignoreCase = true) -> {
                            pendingReferrer = opt.substringAfter("=").trim()
                        }
                    }
                }

                line.startsWith("#") -> {
                    // Other metadata tags (#EXTGRP, #KODIPROP, etc.)
                    if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                        val grp = line.substringAfter("#EXTGRP:", "").trim()
                        if (grp.isNotEmpty() && !pendingAttrs.containsKey("group-title")) {
                            pendingAttrs = pendingAttrs + ("group-title" to grp)
                        }
                    }
                }

                else -> {
                    // Stream URL line
                    val url = line.trim()
                    if (url.isNotBlank() && !url.startsWith("#")) {
                        val tvgId = pendingAttrs["tvg-id"].orEmpty().trim()
                        val tvgName = pendingAttrs["tvg-name"].orEmpty().trim()
                        val logoUrl = pendingAttrs["tvg-logo"]?.trim()?.takeIf { it.isNotEmpty() }
                        val group = pendingAttrs["group-title"]?.trim()?.takeIf { it.isNotEmpty() }
                            ?: "Família"
                        val rawNumber = pendingAttrs["tvg-chno"]
                            ?: pendingAttrs["channel-id"]
                            ?: pendingAttrs["chno"]
                        val parsedNumber = rawNumber?.filter { it.isDigit() }?.toIntOrNull()
                        val number = parsedNumber ?: autoNumber
                        autoNumber = maxOf(autoNumber + 1, number + 1)

                        val name = when {
                            !pendingDisplayName.isNullOrBlank() -> pendingDisplayName!!.trim()
                            tvgName.isNotBlank() -> tvgName
                            tvgId.isNotBlank() -> tvgId
                            else -> "Canal $number"
                        }

                        val callsign = buildCallsign(name, tvgName)
                        val channelId = tvgId.ifBlank { "ch_${number}_${channels.size + 1}" }

                        channels.add(
                            Channel(
                                id = channelId,
                                number = number,
                                name = name,
                                callsign = callsign,
                                streamUrl = url,
                                logoUrl = logoUrl,
                                groupTitle = group,
                                tvgId = tvgId,
                                tvgName = tvgName,
                                userAgent = pendingUserAgent,
                                referrer = pendingReferrer,
                            )
                        )
                    }
                    // Reset pending metadata after consuming URL
                    hasExtInf = false
                    pendingAttrs = emptyMap()
                    pendingDisplayName = null
                    pendingUserAgent = null
                    pendingReferrer = null
                }
            }
        }
        return channels
    }

    private fun extractAttributes(extInfLine: String): Map<String, String> {
        val headerPart = findHeaderBeforeDisplayName(extInfLine)
        val result = mutableMapOf<String, String>()
        for (match in attrRegex.findAll(headerPart)) {
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2]
            result[key] = value
        }
        return result
    }

    private fun extractDisplayName(extInfLine: String): String {
        val commaIndex = findDisplayNameCommaIndex(extInfLine)
        return if (commaIndex >= 0 && commaIndex < extInfLine.length - 1) {
            extInfLine.substring(commaIndex + 1).trim()
        } else {
            ""
        }
    }

    private fun findHeaderBeforeDisplayName(line: String): String {
        val commaIndex = findDisplayNameCommaIndex(line)
        return if (commaIndex >= 0) line.substring(0, commaIndex) else line
    }

    private fun findDisplayNameCommaIndex(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    internal fun buildCallsign(name: String, tvgName: String): String {
        val source = name.ifBlank { tvgName }.trim()
        if (source.isEmpty()) return "TV"
        // If already short uppercase callsign like "TNT", "SBT", "HBO", keep it
        val cleaned = source.replace(Regex("""\b(HD|FHD|4K|SD|BR|TV)\b""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { source }
        val lettersOnly = cleaned.replace(Regex("[^A-Za-z0-9 ]"), "").trim()
        val words = lettersOnly.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            lettersOnly.length <= 5 -> lettersOnly.uppercase()
            words.size == 1 -> words[0].take(4).uppercase()
            words.size >= 2 -> {
                val first = words[0]
                if (first.length in 2..4) first.uppercase()
                else words.take(4).joinToString("") { it.first().uppercase() }
            }
            else -> source.take(4).uppercase()
        }
    }
}

object DemoPlaylist {
    val M3U_CONTENT = """
        #EXTM3U
        #EXTINF:-1 tvg-id="tnt.br" tvg-chno="509" tvg-name="TNT" group-title="Filmes",TNT
        https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8
        #EXTINF:-1 tvg-id="reco.br" tvg-chno="229" tvg-name="RECO" group-title="Esportes",RECO
        https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8
        #EXTINF:-1 tvg-id="cine.br" tvg-chno="502" tvg-name="CINE" group-title="Filmes",CINE Clássicos
        https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8
        #EXTINF:-1 tvg-id="docu.br" tvg-chno="410" tvg-name="DOCU" group-title="Documentário",Mundo Ciência
        https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_16x9/bipbop_16x9_variant.m3u8
        #EXTINF:-1 tvg-id="fami.br" tvg-chno="305" tvg-name="FAMI" group-title="Família",Canal Família
        https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8
    """.trimIndent()
}
