package com.retrotv.directiptv.data

import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.Program
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory

object XmltvParser {

    fun parse(inputStream: InputStream, isDummy: Boolean = false): EpgData {
        val buffered = BufferedInputStream(inputStream)
        val actualStream = if (isGzipStream(buffered)) {
            GZIPInputStream(buffered)
        } else {
            buffered
        }

        val programsByChannel = mutableMapOf<String, MutableList<Program>>()
        val channelNameToKey = mutableMapOf<String, String>()
        val channelLogos = mutableMapOf<String, String>()

        val saxParser = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
        }.newSAXParser()

        val handler = object : DefaultHandler() {
            private val textBuffer = StringBuilder()

            private var currentChannelId: String? = null
            private var inProgramme = false
            private var inRating = false

            private var progChannelId = ""
            private var progStartMs: Long? = null
            private var progStopMs: Long? = null
            private var progTitle = ""
            private var progSubtitle: String? = null
            private var progDesc = ""
            private var progCategory = ""
            private var progRating = ""

            override fun startElement(
                uri: String?,
                localName: String?,
                qName: String?,
                attributes: Attributes?,
            ) {
                textBuffer.setLength(0)
                when (qName?.lowercase(Locale.US)) {
                    "channel" -> {
                        val id = attributes?.getValue("id")?.trim().orEmpty()
                        currentChannelId = id.takeIf { it.isNotEmpty() }
                        if (id.isNotEmpty()) {
                            channelNameToKey[id.lowercase(Locale.US)] = id
                            channelNameToKey[EpgData.normalizeKey(id)] = id
                        }
                    }

                    "icon" -> {
                        val chId = currentChannelId
                        val src = attributes?.getValue("src")?.trim()
                        if (!chId.isNullOrEmpty() && !src.isNullOrBlank() && !channelLogos.containsKey(chId)) {
                            channelLogos[chId] = src
                        }
                    }

                    "programme" -> {
                        inProgramme = true
                        inRating = false
                        progChannelId = attributes?.getValue("channel")?.trim().orEmpty()
                        progStartMs = parseXmltvTime(attributes?.getValue("start").orEmpty())
                        progStopMs = parseXmltvTime(attributes?.getValue("stop").orEmpty())
                        progTitle = ""
                        progSubtitle = null
                        progDesc = ""
                        progCategory = ""
                        progRating = ""
                    }

                    "rating" -> {
                        if (inProgramme) inRating = true
                    }
                }
            }

            override fun characters(ch: CharArray?, start: Int, length: Int) {
                if (ch != null && length > 0) {
                    textBuffer.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val text = textBuffer.toString().trim()
                when (qName?.lowercase(Locale.US)) {
                    "display-name" -> {
                        val chId = currentChannelId
                        if (!chId.isNullOrEmpty() && text.isNotBlank()) {
                            channelNameToKey[EpgData.normalizeKey(text)] = chId
                        }
                    }

                    "channel" -> {
                        currentChannelId = null
                    }

                    "title" -> {
                        if (inProgramme && progTitle.isEmpty() && text.isNotBlank()) {
                            progTitle = text
                        }
                    }

                    "sub-title" -> {
                        if (inProgramme && progSubtitle == null && text.isNotBlank()) {
                            progSubtitle = text
                        }
                    }

                    "desc" -> {
                        if (inProgramme && progDesc.isEmpty() && text.isNotBlank()) {
                            progDesc = text
                        }
                    }

                    "category" -> {
                        if (inProgramme && progCategory.isEmpty() && text.isNotBlank()) {
                            progCategory = text
                        }
                    }

                    "value" -> {
                        if (inProgramme && inRating && progRating.isEmpty() && text.isNotBlank()) {
                            progRating = text
                        }
                    }

                    "rating" -> {
                        inRating = false
                    }

                    "programme" -> {
                        val startMs = progStartMs
                        val stopMs = progStopMs ?: startMs?.plus(60 * 60 * 1000L)
                        if (progChannelId.isNotEmpty() && startMs != null && stopMs != null && stopMs > startMs) {
                            programsByChannel
                                .getOrPut(progChannelId) { mutableListOf() }
                                .add(
                                    Program(
                                        channelId = progChannelId,
                                        title = progTitle.ifBlank { "Programação Local" },
                                        subtitle = progSubtitle,
                                        description = progDesc.ifBlank {
                                            "Sem sinopse disponível para este programa no guia XMLTV."
                                        },
                                        startTimeMs = startMs,
                                        endTimeMs = stopMs,
                                        category = progCategory.ifBlank { "Família" },
                                        rating = progRating.ifBlank { "Não censurado" },
                                    )
                                )
                        }
                        inProgramme = false
                        inRating = false
                    }
                }
                textBuffer.setLength(0)
            }
        }

        saxParser.parse(actualStream, handler)

        val sortedPrograms = programsByChannel.mapValues { (_, list) ->
            list.sortedBy { it.startTimeMs }
        }

        return EpgData(
            programsByChannelKey = sortedPrograms,
            channelNameToKey = channelNameToKey,
            channelLogos = channelLogos,
            isDummy = isDummy,
        )
    }

    private fun isGzipStream(buffered: BufferedInputStream): Boolean {
        buffered.mark(2)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        return b1 == 0x1F && b2 == 0x8B
    }

    internal fun parseXmltvTime(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.length < 12) return null

        val parts = cleaned.split(Regex("\\s+"))
        val digits = parts[0].filter { it.isDigit() }
        val tzRaw = parts.getOrNull(1)

        val pattern = when {
            digits.length >= 14 -> "yyyyMMddHHmmss"
            digits.length >= 12 -> "yyyyMMddHHmm"
            else -> return null
        }

        val datePart = digits.take(pattern.length)
        return try {
            if (!tzRaw.isNullOrBlank() && (tzRaw.startsWith("+") || tzRaw.startsWith("-"))) {
                val sdf = SimpleDateFormat("$pattern Z", Locale.US)
                sdf.parse("$datePart $tzRaw")?.time
            } else if (tzRaw.equals("UTC", ignoreCase = true) || tzRaw.equals("Z", ignoreCase = true)) {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(datePart)?.time
            } else {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getDefault()
                }
                sdf.parse(datePart)?.time
            }
        } catch (_: Exception) {
            null
        }
    }
}
