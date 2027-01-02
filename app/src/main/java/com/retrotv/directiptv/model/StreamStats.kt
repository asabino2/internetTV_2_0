package com.retrotv.directiptv.model

data class AudioTrackStatsInfo(
    val name: String,
    val codec: String,
    val language: String,
    val channels: String,
    val bitrateBps: Int,
    val isSelected: Boolean,
)

data class SubtitleTrackStatsInfo(
    val name: String,
    val language: String,
    val format: String,
    val charset: String,
    val isSelected: Boolean,
)

data class MetadataEntryStats(
    val key: String,
    val value: String,
)

data class ServerStatsInfo(
    val serverName: String = "",
    val operatingSystem: String = "",
    val ipAddress: String = "",
    val hostAndPort: String = "",
    val location: String = "",
    val isp: String = "",
    val contentType: String = "",
    val httpStatusLine: String = "",
    val tlsInfo: String = "",
    val deviceName: String = "",
)

data class TunerStatsInfo(
    val frequency: String = "",
    val symbolRate: String = "",
    val fec: String = "",
    val virtualChannel: String = "",
    val realChannel: String = "",
    val standard: String = "",
    val deviceDisplay: String = "",
)

data class StreamStats(
    val streamUrl: String = "",
    val container: String = "",
    val videoCodec: String = "",
    val videoResolution: String = "",
    val videoQualityTier: String = "", // HD, SD, LQ, or Audio-only
    val videoAspectRatio: String = "", // e.g. 16:9, 4:3, 21:9
    val videoDynamicRange: String = "", // HDR or SDR
    val videoDynamicRangeDetail: String = "", // e.g. HDR10 / PQ • BT.2020 • 10-bit
    val videoFrameRate: Float = 0f,
    val videoFormatBitrateBps: Int = -1,
    val realtimeBitrateBps: Long = 0L,
    val transferSpeedBytesPerSec: Long = 0L,
    val estimatedBandwidthBps: Long = 0L,
    val audioCodec: String = "",
    val audioBitrateBps: Int = -1,
    val audioChannels: String = "",
    val audioSampleRateHz: Int = -1,
    val audioTracks: List<AudioTrackStatsInfo> = emptyList(),
    val subtitleTracks: List<SubtitleTrackStatsInfo> = emptyList(),
    val metadataEntries: List<MetadataEntryStats> = emptyList(),
    val serverInfo: ServerStatsInfo = ServerStatsInfo(),
    val isAudioOnly: Boolean = false,
    val isTunerSource: Boolean = false,
    val tunerStats: TunerStatsInfo? = null,
)

data class MediaTrackMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val station: String? = null,
) {
    fun hasDisplayableInfo(): Boolean =
        !title.isNullOrBlank() || !artist.isNullOrBlank() || !album.isNullOrBlank()
}
