package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.StreamStats
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyLaPanelBrush
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyWhiteStripBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel
import java.util.Locale

/**
 * Late-1990s DIRECTV beveled technical Stream Statistics popup,
 * triggered by holding the "More Info" icon for > 3 seconds.
 */
@Composable
fun StreamStatsDialog(
    channel: Channel,
    stats: StreamStats,
    scrollState: ScrollState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val hasMultipleAudio = stats.audioTracks.size > 1
    val hasSubtitles = stats.subtitleTracks.isNotEmpty()

    val realtimeBitrateFormatted = buildString {
        append(formatBitrate(stats.realtimeBitrateBps, strings.statsUnavailable))
        if (stats.videoFormatBitrateBps > 0) {
            append("  (Stream: ${formatBitrate(stats.videoFormatBitrateBps.toLong(), strings.statsUnavailable)})")
        }
    }

    val transferSpeedFormatted = buildString {
        append(formatTransferSpeed(stats.transferSpeedBytesPerSec, strings.statsUnavailable))
        if (stats.estimatedBandwidthBps > 0L) {
            append("  •  Est: ${formatBitrate(stats.estimatedBandwidthBps, strings.statsUnavailable)}")
        }
    }

    val audioBitrateFormatted = buildString {
        append(formatBitrate(stats.audioBitrateBps.toLong(), strings.statsUnavailable))
        if (stats.audioChannels.isNotBlank()) append("  •  ${stats.audioChannels}")
        if (stats.audioSampleRateHz > 0) {
            val khz = stats.audioSampleRateHz / 1000.0
            append("  •  ${String.format(Locale.US, "%.1f kHz", khz)}")
        }
    }

    val fpsFormatted = if (stats.videoFrameRate > 0f) {
        val rounded = kotlin.math.round(stats.videoFrameRate)
        if (kotlin.math.abs(stats.videoFrameRate - rounded) < 0.02f) {
            "${rounded.toInt()} fps"
        } else {
            String.format(Locale.US, "%.2f fps", stats.videoFrameRate)
        }
    } else {
        ""
    }
    val qualityDetails = listOf(
        stats.videoResolution,
        fpsFormatted,
        stats.videoAspectRatio,
    ).filter { it.isNotBlank() }

    val qualityValue = if (qualityDetails.isNotEmpty()) {
        "${stats.videoQualityTier}  (${qualityDetails.joinToString("  •  ")})"
    } else {
        stats.videoQualityTier.ifBlank { strings.statsUnavailable }
    }

    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003

    Column(
        modifier = modifier
            .widthIn(min = 600.dp, max = 820.dp)
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .border(2.dp, Color.White)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(SkyUkColors.BackdropMid, SkyUkColors.BackdropGlow)
                            )
                        )
                    AppTheme.SKY_LA_2003 -> Modifier
                        .border(1.5.dp, SkyLaColors.OsdBevelLight)
                        .background(SkyLaOsdBrush)
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(RetroColors.PanelGrey)
                        .directvRaisedBevel(thickness = 3.dp)
                        .padding(4.dp)
                }
            ),
    ) {
        // Title Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    when (theme) {
                        AppTheme.SKY_UK_2000S -> Modifier.background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    SkyUkColors.HeaderBlueLeft,
                                    SkyUkColors.HeaderBlueMid,
                                    SkyUkColors.HeaderBlueRight,
                                )
                            )
                        )
                        AppTheme.SKY_LA_2003 -> Modifier.background(SkyLaColors.OsdNavyDeep)
                        AppTheme.DIRECTV_90S -> Modifier.background(RetroColors.DirectvNavy)
                    }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "${strings.statsDialogTitle} — ${strings.channelPrefix} ${channel.number} ${channel.name}",
                    color = when (theme) {
                        AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                        AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                        AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = strings.backCloseShort,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onDismiss() },
            )
        }
        if (isSky || isSkyLa) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isSky) 2.dp else 1.dp)
                    .background(if (isSky) Color.White else SkyLaColors.OsdPanelBorder),
            )
        }

        // Scrollable Stats Body
        val isTuner = stats.isTunerSource || channel.isTunerChannel
        val tunerStats = stats.tunerStats
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .padding(12.dp)
                .then(
                    when (theme) {
                        AppTheme.SKY_UK_2000S -> Modifier
                            .border(1.5.dp, Color.White)
                            .background(SkyUkColors.RoyalBlueDark)
                        AppTheme.SKY_LA_2003 -> Modifier
                            .border(1.dp, SkyLaColors.OsdPanelBorder)
                            .background(SkyLaColors.OsdNavyDeep)
                        AppTheme.DIRECTV_90S -> Modifier
                            .background(Color(0xFF6B737E))
                            .directvSunkenBevel(thickness = 2.dp)
                    }
                )
                .verticalScroll(scrollState)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isTuner) {
                val freqVal = tunerStats?.frequency?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable
                val symVal = tunerStats?.symbolRate?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable
                val fecVal = tunerStats?.fec?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable
                val virtualVal = tunerStats?.virtualChannel.orEmpty()
                val realVal = tunerStats?.realChannel?.ifBlank { channel.number.toString() } ?: channel.number.toString()

                StatsKeyValueRow(
                    label = strings.statsTunerFrequencyLabel,
                    value = freqVal,
                )
                StatsKeyValueRow(
                    label = strings.statsTunerSymbolRateLabel,
                    value = symVal,
                )
                StatsKeyValueRow(
                    label = strings.statsTunerFecLabel,
                    value = fecVal,
                )
                if (virtualVal.isNotBlank()) {
                    StatsKeyValueRow(
                        label = strings.statsTunerVirtualChannelLabel,
                        value = virtualVal,
                    )
                }
                StatsKeyValueRow(
                    label = strings.statsTunerRealChannelLabel,
                    value = realVal,
                )
            } else {
                StatsKeyValueRow(
                    label = strings.statsUrlLabel,
                    value = stats.streamUrl.ifBlank { channel.streamUrl },
                    maxLines = 2,
                )
            }
            StatsKeyValueRow(
                label = strings.statsQualityLabel,
                value = qualityValue,
                highlightBadge = stats.videoQualityTier.takeIf { it.startsWith("HD") || it == "SD" || it == "LQ" },
            )
            StatsKeyValueRow(
                label = strings.statsDynamicRangeLabel,
                value = stats.videoDynamicRangeDetail.ifBlank { strings.statsUnavailable },
                highlightBadge = stats.videoDynamicRange.takeIf { it == "HDR" || it == "SDR" },
            )
            StatsKeyValueRow(
                label = strings.statsVideoCodecLabel,
                value = stats.videoCodec.ifBlank { strings.statsUnavailable },
            )
            StatsKeyValueRow(
                label = strings.statsContainerLabel,
                value = stats.container.ifBlank { strings.statsUnavailable },
            )
            StatsKeyValueRow(
                label = strings.statsRealtimeBitrateLabel,
                value = realtimeBitrateFormatted,
            )
            StatsKeyValueRow(
                label = strings.statsTransferSpeedLabel,
                value = transferSpeedFormatted,
            )
            StatsKeyValueRow(
                label = strings.statsAudioCodecLabel,
                value = stats.audioCodec.ifBlank { strings.statsUnavailable },
            )
            StatsKeyValueRow(
                label = strings.statsAudioBitrateLabel,
                value = audioBitrateFormatted,
            )
            StatsKeyValueRow(
                label = strings.statsMultipleAudioLabel,
                value = if (hasMultipleAudio) {
                    "${strings.statsYes} (${stats.audioTracks.size})"
                } else {
                    "${strings.statsNo} (${stats.audioTracks.size})"
                },
            )

            // Audio Tracks List
            if (stats.audioTracks.isNotEmpty()) {
                StatsSubHeader(text = "${strings.statsAudioTracksHeader} (${stats.audioTracks.size})")
                stats.audioTracks.forEachIndexed { idx, track ->
                    val bitrateStr = if (track.bitrateBps > 0) " • ${formatBitrate(track.bitrateBps.toLong(), "")}" else ""
                    val chStr = if (track.channels.isNotBlank()) " • ${track.channels}" else ""
                    StatsListItemRow(
                        text = "${idx + 1}. ${track.name}  |  ${track.codec}$chStr$bitrateStr  |  ${track.language}",
                        isActive = track.isSelected,
                        activeBadge = strings.activeBadge,
                    )
                }
            }

            StatsKeyValueRow(
                label = strings.statsHasSubtitlesLabel,
                value = if (hasSubtitles) {
                    "${strings.statsYes} (${stats.subtitleTracks.size})"
                } else {
                    strings.statsNo
                },
            )

            // Subtitle Tracks List (Language + Format + Charset)
            if (hasSubtitles) {
                StatsSubHeader(text = "${strings.statsSubtitleTracksHeader} (${stats.subtitleTracks.size})")
                stats.subtitleTracks.forEachIndexed { idx, sub ->
                    StatsListItemRow(
                        text = "${idx + 1}. ${sub.language}  |  ${sub.format}  |  ${strings.statsCharsetLabel}: ${sub.charset}",
                        isActive = sub.isSelected,
                        activeBadge = strings.activeBadge,
                    )
                }
            }

            // Stream Metadata Group (all metadata found in stream, excluding audio & subtitle tracks)
            StatsSubHeader(
                text = if (stats.metadataEntries.isNotEmpty()) {
                    "${strings.statsMetadataHeader} (${stats.metadataEntries.size})"
                } else {
                    strings.statsMetadataHeader
                }
            )
            if (stats.metadataEntries.isEmpty()) {
                StatsListItemRow(
                    text = strings.statsNoMetadataFound,
                    isActive = false,
                    activeBadge = "",
                )
            } else {
                stats.metadataEntries.forEach { entry ->
                    StatsKeyValueRow(
                        label = entry.key,
                        value = entry.value,
                        maxLines = 2,
                    )
                }
            }

            // Server Section (IPTV: Server Name, OS, IP, Location, ISP, Content-Type;
            // Internal Tuner: Local TV Name, OS, Location, Content-Type, DEVICE — no IP/ISP)
            val srv = stats.serverInfo
            StatsSubHeader(text = strings.statsServerSectionHeader)
            StatsKeyValueRow(
                label = strings.statsServerNameLabel,
                value = srv.serverName.ifBlank { strings.statsUnavailable },
                maxLines = 2,
            )
            StatsKeyValueRow(
                label = strings.statsServerOsLabel,
                value = srv.operatingSystem.ifBlank { strings.statsUnavailable },
            )
            if (!isTuner) {
                StatsKeyValueRow(
                    label = strings.statsServerIpLabel,
                    value = srv.ipAddress.ifBlank { strings.statsUnavailable },
                )
            }
            StatsKeyValueRow(
                label = strings.statsServerLocationLabel,
                value = srv.location.ifBlank { strings.statsUnavailable },
                maxLines = 2,
            )
            if (!isTuner) {
                StatsKeyValueRow(
                    label = strings.statsServerIspLabel,
                    value = srv.isp.ifBlank { strings.statsUnavailable },
                    maxLines = 2,
                )
            }
            StatsKeyValueRow(
                label = strings.statsServerContentTypeLabel,
                value = srv.contentType.ifBlank { strings.statsUnavailable },
                maxLines = 2,
            )
            if (isTuner) {
                StatsKeyValueRow(
                    label = strings.statsServerDeviceLabel,
                    value = srv.deviceName.ifBlank { tunerStats?.deviceDisplay.orEmpty() }
                        .ifBlank { strings.statsUnavailable },
                    maxLines = 2,
                )
            }
        }

        // Bottom Hint Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    when (theme) {
                        AppTheme.SKY_UK_2000S -> Modifier.background(SkyUkColors.HeaderBlueLeft)
                        AppTheme.SKY_LA_2003 -> Modifier.background(SkyLaColors.OsdNavyDeep)
                        AppTheme.DIRECTV_90S -> Modifier
                    }
                )
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.statsDialogHint,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.TextDark
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "INTERNET TV NEO",
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun StatsKeyValueRow(
    label: String,
    value: String,
    highlightBadge: String? = null,
    maxLines: Int = 1,
) {
    val theme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .background(SkyWhiteStripBrush)
                        .border(1.dp, SkyUkColors.DividerLightBlue)
                    AppTheme.SKY_LA_2003 -> Modifier
                        .background(SkyLaPanelBrush)
                        .border(1.dp, SkyLaColors.OsdPanelBorder)
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(Color(0xFFB3BBC6))
                        .directvRaisedBevel(thickness = 1.dp)
                }
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$label:",
            color = when (theme) {
                AppTheme.SKY_UK_2000S -> SkyUkColors.BannerHeaderText
                AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.width(215.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (highlightBadge != null) {
            val badgeBg = when {
                highlightBadge == "HDR" -> Color(0xFF8A2BE2)
                highlightBadge == "SDR" -> Color(0xFF3E5673)
                highlightBadge.startsWith("HD") -> Color(0xFF1F6A3B)
                highlightBadge == "SD" -> when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.RoyalBlue
                    AppTheme.SKY_LA_2003 -> Color(0xFF0A4CA8)
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                }
                else -> Color(0xFF8C5319)
            }
            Box(
                modifier = Modifier
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = highlightBadge,
                    color = when (theme) {
                        AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                        AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                        AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = value,
            color = when (theme) {
                AppTheme.SKY_UK_2000S -> SkyUkColors.FocusTextDark
                AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
                AppTheme.DIRECTV_90S -> RetroColors.TextBlack
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatsSubHeader(text: String) {
    val theme = LocalAppTheme.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.HeaderBlueMid
                    AppTheme.SKY_LA_2003 -> Color(0xFF0A4CA8)
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                }
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = if (theme == AppTheme.SKY_UK_2000S) text.uppercase() else text,
            color = when (theme) {
                AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun StatsListItemRow(
    text: String,
    isActive: Boolean,
    activeBadge: String,
) {
    val theme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .background(if (isActive) SkyRoyalRowBrush else SkyWhiteStripBrush)
                        .border(1.dp, if (isActive) SkyUkColors.FocusYellowTop else SkyUkColors.DividerLightBlue)
                    AppTheme.SKY_LA_2003 -> (
                        if (isActive) Modifier.background(SkyLaColors.FocusRowBg)
                        else Modifier.background(SkyLaPanelBrush)
                    ).border(1.dp, if (isActive) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder)
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(if (isActive) RetroColors.EpgCellBlue else Color(0xFF9EA7B3))
                        .directvRaisedBevel(thickness = 1.dp)
                }
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = when (theme) {
                AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.TextWhite else SkyUkColors.FocusTextDark
                AppTheme.SKY_LA_2003 -> if (isActive) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite
                AppTheme.DIRECTV_90S -> if (isActive) RetroColors.TextWhite else RetroColors.TextBlack
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isActive) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = activeBadge,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

private fun formatBitrate(bps: Long, fallback: String): String {
    if (bps <= 0L) return fallback
    return when {
        bps >= 1_000_000L -> String.format(Locale.US, "%.2f Mbps", bps / 1_000_000.0)
        else -> "${bps / 1_000L} kbps"
    }
}

private fun formatTransferSpeed(bytesPerSec: Long, fallback: String): String {
    if (bytesPerSec <= 0L) return fallback
    return when {
        bytesPerSec >= 1_048_576L -> String.format(Locale.US, "%.2f MB/s", bytesPerSec / 1_048_576.0)
        bytesPerSec >= 1_024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1_024.0)
        else -> "$bytesPerSec B/s"
    }
}
