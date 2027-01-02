package com.retrotv.directiptv.model

data class AudioTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val languageCode: String?,
    val isSelected: Boolean,
    val tvTrackId: String? = null,
)

data class SubtitleTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val languageCode: String?,
    val isSelected: Boolean,
    val isOff: Boolean = false,
    val tvTrackId: String? = null,
)
