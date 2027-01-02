package com.retrotv.directiptv.model

data class EpgData(
    val programsByChannelKey: Map<String, List<Program>> = emptyMap(),
    val channelNameToKey: Map<String, String> = emptyMap(),
    val channelLogos: Map<String, String> = emptyMap(),
    val isDummy: Boolean = true,
) {
    fun resolveChannelKey(channel: Channel): String? {
        if (channel.tvgId.isNotBlank()) {
            val exact = channel.tvgId.trim()
            if (programsByChannelKey.containsKey(exact)) return exact
            val lower = exact.lowercase()
            channelNameToKey[lower]?.let { return it }
        }
        if (programsByChannelKey.containsKey(channel.id)) return channel.id

        val candidates = listOf(
            channel.tvgName,
            channel.name,
            channel.callsign,
        ).map { normalizeKey(it) }.filter { it.isNotBlank() }

        for (candidate in candidates) {
            channelNameToKey[candidate]?.let { return it }
        }
        return null
    }

    fun getProgramsForChannel(channel: Channel): List<Program> {
        val key = resolveChannelKey(channel) ?: return emptyList()
        return programsByChannelKey[key].orEmpty()
    }

    fun getCurrentProgram(channel: Channel, nowMs: Long): Program? {
        val programs = getProgramsForChannel(channel)
        return programs.firstOrNull { it.isAiringAt(nowMs) }
            ?: programs.lastOrNull { it.startTimeMs <= nowMs }
            ?: programs.firstOrNull()
    }

    fun getNextProgram(channel: Channel, nowMs: Long): Program? {
        val programs = getProgramsForChannel(channel)
        if (programs.isEmpty()) return null
        val current = getCurrentProgram(channel, nowMs)
        if (current != null) {
            val idx = programs.indexOf(current)
            if (idx >= 0 && idx + 1 < programs.size) {
                return programs[idx + 1]
            }
            return programs.firstOrNull { it.startTimeMs >= current.endTimeMs }
        }
        return programs.firstOrNull { it.startTimeMs > nowMs }
    }

    fun getProgramsInRange(channel: Channel, startMs: Long, endMs: Long): List<Program> {
        return getProgramsForChannel(channel).filter { it.overlaps(startMs, endMs) }
    }

    fun resolveLogoUrl(channel: Channel): String? {
        if (!channel.logoUrl.isNullOrBlank()) return channel.logoUrl
        val key = resolveChannelKey(channel) ?: return null
        return channelLogos[key]
    }

    companion object {
        fun normalizeKey(value: String): String {
            return value.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "")
        }
    }
}
