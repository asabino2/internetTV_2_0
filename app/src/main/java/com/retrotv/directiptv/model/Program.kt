package com.retrotv.directiptv.model

data class Program(
    val channelId: String,
    val title: String,
    val subtitle: String? = null,
    val description: String = "",
    val startTimeMs: Long,
    val endTimeMs: Long,
    val category: String = "Família",
    val rating: String = "Não censurado",
) {
    fun isAiringAt(timeMs: Long): Boolean = timeMs in startTimeMs until endTimeMs

    fun overlaps(windowStartMs: Long, windowEndMs: Long): Boolean =
        endTimeMs > windowStartMs && startTimeMs < windowEndMs
}
