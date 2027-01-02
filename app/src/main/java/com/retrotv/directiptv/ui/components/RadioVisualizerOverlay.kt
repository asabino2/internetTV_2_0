package com.retrotv.directiptv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaBackdrop
import com.retrotv.directiptv.ui.theme.SkyLaBrandWatermark
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyRoyalBannerBrush
import com.retrotv.directiptv.ui.theme.SkyUkBackdrop
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyWhiteStripBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Retro late-1990s DIRECTV Music/Radio Channel animated visualizer shown whenever
 * the active channel is a radio or audio-only stream (no video track).
 */
@Composable
fun RadioVisualizerOverlay(
    channel: Channel,
    logoUrl: String?,
    stationName: String?,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val infiniteTransition = rememberInfiniteTransition(label = "radio_visualizer")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spectrum_phase",
    )

    if (theme == AppTheme.SKY_LA_2003) {
        SkyLaBackdrop(modifier = modifier) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .width(660.dp)
                        .border(1.5.dp, SkyLaColors.OsdBevelLight)
                        .background(SkyLaOsdBrush)
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.radioAudioOnlyBadge,
                                color = SkyLaColors.AmberGoldBright,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "${channel.number}  ${channel.name}",
                                color = SkyLaColors.TextWhite,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!stationName.isNullOrBlank() && !stationName.equals(channel.name, ignoreCase = true)) {
                                Text(
                                    text = stationName,
                                    color = SkyLaColors.TextIceBlue,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        SkyLaBrandWatermark()
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                            .background(SkyLaColors.OsdNavyDeep)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val barCount = 20
                            val segments = 12
                            val barGap = 8f
                            val segGap = 4f
                            val totalGap = barGap * (barCount - 1)
                            val barW = ((size.width - totalGap) / barCount).coerceAtLeast(6f)
                            val segH = ((size.height - segGap * (segments - 1)) / segments).coerceAtLeast(4f)

                            for (i in 0 until barCount) {
                                val freq1 = sin(phase + i * 0.55f)
                                val freq2 = sin(phase * 2f - i * 0.35f) * 0.45f
                                val centerBoost = 1f - abs((i - barCount / 2f) / (barCount / 1.6f)) * 0.32f
                                val normalized = (((freq1 + freq2 + 1.45f) / 2.9f) * centerBoost).coerceIn(0.12f, 0.98f)
                                val activeSegs = (normalized * segments).toInt().coerceIn(1, segments)

                                val x = i * (barW + barGap)
                                for (s in 0 until segments) {
                                    val y = size.height - (s + 1) * segH - s * segGap
                                    val color = if (s < activeSegs) {
                                        when {
                                            s >= segments - 2 -> SkyLaColors.AmberGoldBright
                                            s >= segments - 5 -> SkyLaColors.TextIceBlue
                                            else -> Color(0xFF1A72E0)
                                        }
                                    } else {
                                        Color(0xFF041C48)
                                    }
                                    drawRect(
                                        color = color,
                                        topLeft = Offset(x, y),
                                        size = Size(barW, segH),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (isSky) {
        SkyUkBackdrop(modifier = modifier) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .width(660.dp)
                        .border(2.dp, Color.White)
                        .background(SkyRoyalBannerBrush),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SkyWhiteStripBrush)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${channel.number}  ${channel.name}",
                            color = SkyUkColors.BannerHeaderText,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .background(SkyUkColors.RoyalBlue)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = strings.radioAudioOnlyBadge,
                                color = SkyUkColors.FocusYellowTop,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!stationName.isNullOrBlank() && !stationName.equals(channel.name, ignoreCase = true)) {
                            Text(
                                text = stationName,
                                color = SkyUkColors.TextIceBlue,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .border(1.5.dp, Color.White)
                                .background(SkyUkColors.RoyalBlueDark)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val barCount = 20
                                val segments = 12
                                val barGap = 8f
                                val segGap = 4f
                                val totalGap = barGap * (barCount - 1)
                                val barW = ((size.width - totalGap) / barCount).coerceAtLeast(6f)
                                val segH = ((size.height - segGap * (segments - 1)) / segments).coerceAtLeast(4f)

                                for (i in 0 until barCount) {
                                    val freq1 = sin(phase + i * 0.55f)
                                    val freq2 = sin(phase * 2f - i * 0.35f) * 0.45f
                                    val centerBoost = 1f - abs((i - barCount / 2f) / (barCount / 1.6f)) * 0.32f
                                    val normalized = (((freq1 + freq2 + 1.45f) / 2.9f) * centerBoost).coerceIn(0.12f, 0.98f)
                                    val activeSegs = (normalized * segments).toInt().coerceIn(1, segments)

                                    val x = i * (barW + barGap)
                                    for (s in 0 until segments) {
                                        val y = size.height - (s + 1) * segH - s * segGap
                                        val color = if (s < activeSegs) {
                                            when {
                                                s >= segments - 2 -> SkyUkColors.FocusYellowTop
                                                s >= segments - 5 -> Color(0xFF7DD4FF)
                                                else -> Color(0xFF1F8BFF)
                                            }
                                        } else {
                                            Color(0xFF001454)
                                        }
                                        drawRect(
                                            color = color,
                                            topLeft = Offset(x, y),
                                            size = Size(barW, segH),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A1424),
                        Color(0xFF132744),
                        Color(0xFF09111E),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(640.dp)
                .background(Color(0xCC16263E))
                .directvRaisedBevel(thickness = 2.5.dp)
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Channel Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DirectvChannelLogoBox(
                    callsign = channel.callsign,
                    logoUrl = logoUrl,
                    width = 104.dp,
                    height = 76.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .background(RetroColors.DirectvNavy)
                            .directvRaisedBevel(thickness = 1.dp)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = strings.radioAudioOnlyBadge,
                            color = RetroColors.FocusGoldBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${strings.channelPrefix} ${channel.number} — ${channel.name}",
                        color = RetroColors.TextWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!stationName.isNullOrBlank() && !stationName.equals(channel.name, ignoreCase = true)) {
                        Text(
                            text = stationName,
                            color = RetroColors.TextMutedLight,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Classic Segmented LED / VFD Retro Spectrum Equalizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(Color(0xFF070C14))
                    .directvSunkenBevel(thickness = 2.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val barCount = 20
                    val segments = 12
                    val barGap = 8f
                    val segGap = 4f
                    val totalGap = barGap * (barCount - 1)
                    val barW = ((size.width - totalGap) / barCount).coerceAtLeast(6f)
                    val segH = ((size.height - segGap * (segments - 1)) / segments).coerceAtLeast(4f)

                    for (i in 0 until barCount) {
                        val freq1 = sin(phase + i * 0.55f)
                        val freq2 = sin(phase * 2f - i * 0.35f) * 0.45f
                        val centerBoost = 1f - abs((i - barCount / 2f) / (barCount / 1.6f)) * 0.32f
                        val normalized = (((freq1 + freq2 + 1.45f) / 2.9f) * centerBoost).coerceIn(0.12f, 0.98f)
                        val activeSegs = (normalized * segments).toInt().coerceIn(1, segments)

                        val x = i * (barW + barGap)
                        for (s in 0 until segments) {
                            val y = size.height - (s + 1) * segH - s * segGap
                            val color = if (s < activeSegs) {
                                when {
                                    s >= segments - 2 -> RetroColors.FocusGoldBright
                                    s >= segments - 5 -> Color(0xFF4FB6F0)
                                    else -> Color(0xFF286BB5)
                                }
                            } else {
                                Color(0xFF141F30)
                            }
                            drawRect(
                                color = color,
                                topLeft = Offset(x, y),
                                size = Size(barW, segH),
                            )
                        }
                    }
                }
            }
        }
    }
}
