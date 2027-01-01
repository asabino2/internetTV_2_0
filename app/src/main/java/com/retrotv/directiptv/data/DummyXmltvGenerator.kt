package com.retrotv.directiptv.data

import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.MissingEpgBehavior
import com.retrotv.directiptv.model.Program
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Generates an authentic late-90s DIRECTV-style Dummy XMLTV guide whenever the user
 * does not select an XMLTV file/URL (or as a fallback for channels missing from XMLTV).
 */
object DummyXmltvGenerator {

    private data class ShowTemplate(
        val title: String,
        val description: String,
        val durationMinutes: Int,
        val category: String,
        val rating: String,
    )

    private val movieShows = listOf(
        ShowTemplate(
            title = "Rebeldes da Academia",
            description = "Um grupo de jovens estudantes desafia as regras rígidas de um internato tradicional enquanto prepara uma apresentação inesquecível para toda a cidade.",
            durationMinutes = 120,
            category = "Família",
            rating = "Não censurado",
        ),
        ShowTemplate(
            title = "Sessão Clássicos da Tarde",
            description = "Grandes produções que marcaram época no cinema internacional, apresentadas em versão integral com som estéreo digital.",
            durationMinutes = 90,
            category = "Filmes",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Aventura no Horizonte",
            description = "Dois pilotos partem em uma expedição arriscada pelas montanhas para resgatar um antigo mapa perdido há décadas.",
            durationMinutes = 120,
            category = "Filmes",
            rating = "10 anos",
        ),
        ShowTemplate(
            title = "Cine Noite Especial",
            description = "Suspense e ação de tirar o fôlego: um detetive aposentado volta à ativa para desvendar o maior mistério de sua carreira.",
            durationMinutes = 90,
            category = "Filmes",
            rating = "12 anos",
        ),
    )

    private val sportsShows = listOf(
        ShowTemplate(
            title = "Campeonato Paulista de Futebol",
            description = "O melhor do esporte ao vivo. Transmissão completa direto do estádio com narração, comentários técnicos e lances exclusivos do confronto da rodada.",
            durationMinutes = 120,
            category = "Esportes",
            rating = "Não censurado",
        ),
        ShowTemplate(
            title = "Mesa Redonda Esportiva",
            description = "Debates, análises da rodada, entrevistas exclusivas nos vestiários e todos os gols do fim de semana com os principais comentaristas.",
            durationMinutes = 60,
            category = "Esportes",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Velocidade Total",
            description = "Bastidores das pistas, treinos classificatórios e os momentos mais emocionantes do automobilismo nacional e internacional.",
            durationMinutes = 60,
            category = "Esportes",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Grandes Clássicos do Esporte",
            description = "Reapresentação histórica das partidas e conquistas que emocionaram gerações de torcedores pelo Brasil e pelo mundo.",
            durationMinutes = 90,
            category = "Esportes",
            rating = "Não censurado",
        ),
    )

    private val documentaryShows = listOf(
        ShowTemplate(
            title = "Fronteiras do Universo",
            description = "Uma viagem fascinante pelos planetas do sistema solar, nebulosas distantes e as descobertas mais recentes dos telescópios espaciais.",
            durationMinutes = 60,
            category = "Documentário",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Planeta Selvagem",
            description = "Imagens raras da vida selvagem em savanas, florestas tropicais e oceanos profundos revelando estratégias surpreendentes de sobrevivência.",
            durationMinutes = 60,
            category = "Documentário",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Engenharia do Futuro",
            description = "Conheça os bastidores das grandes obras, trens de alta velocidade e inovações tecnológicas que estão transformando o mundo moderno.",
            durationMinutes = 60,
            category = "Documentário",
            rating = "Não censurado",
        ),
        ShowTemplate(
            title = "Civilizações Antigas",
            description = "Arqueólogos e historiadores reconstroem os segredos das grandes cidades da Antiguidade e seus legados culturais.",
            durationMinutes = 90,
            category = "Documentário",
            rating = "Livre",
        ),
    )

    private val newsShows = listOf(
        ShowTemplate(
            title = "Telejornal em Tempo Real",
            description = "As principais manchetes do Brasil e do mundo, economia, previsão do tempo e reportagens ao vivo com correspondentes internacionais.",
            durationMinutes = 60,
            category = "Notícias",
            rating = "Não censurado",
        ),
        ShowTemplate(
            title = "Panorama Econômico",
            description = "Análise do mercado financeiro, cotações do dia e entrevistas com especialistas sobre tendências econômicas.",
            durationMinutes = 30,
            category = "Notícias",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Repórter Especial",
            description = "Grande reportagem investigativa abordando temas atuais de interesse público, ciência, cultura e sociedade.",
            durationMinutes = 60,
            category = "Notícias",
            rating = "Não censurado",
        ),
    )

    private val familyShows = listOf(
        ShowTemplate(
            title = "Revista de Variedades",
            description = "Entretenimento para toda a família com música, culinária, curiosidades, convidados especiais e dicas culturais.",
            durationMinutes = 60,
            category = "Família",
            rating = "Não censurado",
        ),
        ShowTemplate(
            title = "Sessão Família",
            description = "Comédia leve e divertida para assistir reunido na sala: confusões do dia a dia que terminam em grandes lições de amizade.",
            durationMinutes = 90,
            category = "Família",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Estação Musical",
            description = "Os maiores sucessos nacionais e internacionais, videoclipes remasterizados e apresentações ao vivo inesquecíveis.",
            durationMinutes = 60,
            category = "Variedades",
            rating = "Livre",
        ),
        ShowTemplate(
            title = "Clube da Aventura",
            description = "Série clássica repleta de mistério, humor e expedições incríveis em diferentes cantos do planeta.",
            durationMinutes = 60,
            category = "Família",
            rating = "Não censurado",
        ),
    )

    /**
     * Generates a valid XMLTV XML string covering 4 hours before and 20 hours after [baseTimeMs].
     */
    fun generateXmltv(
        channels: List<Channel>,
        baseTimeMs: Long = System.currentTimeMillis(),
        missingEpgBehavior: MissingEpgBehavior = MissingEpgBehavior.DUMMY_EPG,
    ): String {
        val sdf = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val anchorMs = alignToHalfHour(baseTimeMs) - 4 * 60 * 60 * 1000L
        val endLimitMs = anchorMs + 24 * 60 * 60 * 1000L

        val sb = StringBuilder(4096)
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<tv generator-info-name="RetroTV90s-DummyXMLTV">""")

        for (channel in channels) {
            val chKey = channel.tvgId.ifBlank { channel.id }
            sb.appendLine("""  <channel id="${escapeXml(chKey)}">""")
            sb.appendLine("""    <display-name>${escapeXml(channel.name)}</display-name>""")
            if (!channel.logoUrl.isNullOrBlank()) {
                sb.appendLine("""    <icon src="${escapeXml(channel.logoUrl)}" />""")
            }
            sb.appendLine("""  </channel>""")
        }

        for ((channelIndex, channel) in channels.withIndex()) {
            val chKey = channel.tvgId.ifBlank { channel.id }
            val catalog = selectCatalog(channel)
            var cursorMs = anchorMs
            var slotIndex = abs(channel.number + channelIndex) % catalog.size

            while (cursorMs < endLimitMs) {
                val show = catalog[slotIndex % catalog.size]
                val durationMinutes = if (missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME) 60 else show.durationMinutes
                val durationMs = durationMinutes * 60 * 1000L
                val stopMs = cursorMs + durationMs
                val startStr = sdf.format(Date(cursorMs))
                val stopStr = sdf.format(Date(stopMs))

                val title = if (missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME) {
                    channel.name
                } else {
                    show.title
                }
                val description = if (missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME) {
                    channel.name
                } else {
                    "${show.description} (Guia Dummy XMLTV — Canal ${channel.number} ${channel.name})."
                }
                val category = if (missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME) {
                    channel.groupTitle.ifBlank { "TV" }
                } else {
                    show.category
                }

                sb.appendLine(
                    """  <programme start="$startStr" stop="$stopStr" channel="${escapeXml(chKey)}">"""
                )
                sb.appendLine("""    <title lang="pt">${escapeXml(title)}</title>""")
                sb.appendLine("""    <desc lang="pt">${escapeXml(description)}</desc>""")
                sb.appendLine("""    <category lang="pt">${escapeXml(category)}</category>""")
                sb.appendLine("""    <rating system="BR"><value>${escapeXml(show.rating)}</value></rating>""")
                sb.appendLine("""  </programme>""")

                cursorMs = stopMs
                slotIndex++
            }
        }

        sb.appendLine("""</tv>""")
        return sb.toString()
    }

    /**
     * Generates a Dummy XMLTV document and parses it with [XmltvParser] so the app always runs
     * through the exact same XMLTV data pipeline.
     */
    fun generateEpgData(
        channels: List<Channel>,
        baseTimeMs: Long = System.currentTimeMillis(),
        missingEpgBehavior: MissingEpgBehavior = MissingEpgBehavior.DUMMY_EPG,
    ): EpgData {
        if (channels.isEmpty()) return EpgData(isDummy = true)
        val xml = generateXmltv(channels, baseTimeMs, missingEpgBehavior)
        return XmltvParser.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), isDummy = true)
    }

    /**
     * Merges a real XMLTV [EpgData] with fallback programs for any channel missing real EPG entries.
     */
    fun fillMissingChannelsWithDummy(
        channels: List<Channel>,
        realEpg: EpgData,
        baseTimeMs: Long = System.currentTimeMillis(),
        missingEpgBehavior: MissingEpgBehavior = MissingEpgBehavior.DUMMY_EPG,
    ): EpgData {
        val missingChannels = channels.filter { realEpg.getProgramsForChannel(it).isEmpty() }
        if (missingChannels.isEmpty()) return realEpg

        val dummyFallback = generateEpgData(missingChannels, baseTimeMs, missingEpgBehavior)
        val mergedPrograms = realEpg.programsByChannelKey.toMutableMap()
        dummyFallback.programsByChannelKey.forEach { (k, v) ->
            if (!mergedPrograms.containsKey(k)) mergedPrograms[k] = v
        }
        val mergedNames = realEpg.channelNameToKey.toMutableMap()
        dummyFallback.channelNameToKey.forEach { (k, v) ->
            if (!mergedNames.containsKey(k)) mergedNames[k] = v
        }
        val mergedLogos = realEpg.channelLogos.toMutableMap()
        dummyFallback.channelLogos.forEach { (k, v) ->
            if (!mergedLogos.containsKey(k)) mergedLogos[k] = v
        }

        return EpgData(
            programsByChannelKey = mergedPrograms,
            channelNameToKey = mergedNames,
            channelLogos = mergedLogos,
            isDummy = realEpg.programsByChannelKey.isEmpty(),
        )
    }

    private fun selectCatalog(channel: Channel): List<ShowTemplate> {
        val hint = "${channel.groupTitle} ${channel.name}".lowercase()
        return when {
            hint.contains("esport") || hint.contains("sport") || hint.contains("reco") || hint.contains("futebol") -> sportsShows
            hint.contains("film") || hint.contains("cine") || hint.contains("tnt") || hint.contains("hbo") -> movieShows
            hint.contains("doc") || hint.contains("ciênc") || hint.contains("cienc") || hint.contains("discov") -> documentaryShows
            hint.contains("notíc") || hint.contains("notic") || hint.contains("news") || hint.contains("jornal") -> newsShows
            else -> familyShows
        }
    }

    private fun alignToHalfHour(timeMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timeMs
            val mins = get(Calendar.MINUTE)
            set(Calendar.MINUTE, if (mins < 30) 0 else 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
