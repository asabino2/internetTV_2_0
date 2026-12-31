package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.Program
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel

/**
 * Reusable black sunken channel logo box matching Image 1 ("TNT") and Image 2 ("RECO").
 */
@Composable
fun DirectvChannelLogoBox(
    callsign: String,
    logoUrl: String?,
    width: Dp = 104.dp,
    height: Dp = 76.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .background(RetroColors.LogoBoxBlack)
            .directvSunkenBevel(thickness = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!logoUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = logoUrl,
                contentDescription = callsign,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(6.dp),
                error = {
                    CallsignFallbackText(callsign)
                },
                loading = {
                    CallsignFallbackText(callsign)
                },
            )
        } else {
            CallsignFallbackText(callsign)
        }
    }
}

@Composable
private fun CallsignFallbackText(callsign: String) {
    Text(
        text = callsign.take(5).uppercase(),
        color = RetroColors.LogoFallbackText,
        fontSize = 24.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.sp,
        maxLines = 1,
    )
}

/**
 * Faithful recreation of the late-1990s DIRECTV top channel banner (Image 1)
 * and its expanded program synopsis view (Image 2).
 */
@Composable
fun ChannelBannerOverlay(
    channel: Channel,
    logoUrl: String?,
    program: Program?,
    nowMs: Long,
    audioLanguageLabel: String,
    subtitlesEnabled: Boolean,
    hasTeletext: Boolean,
    focusedIconIndex: Int,
    isInfoExpanded: Boolean,
    onIconClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val locale = strings.language.locale
    val icons = BannerActionIcon.entries
    val safeFocusIndex = focusedIconIndex.coerceIn(0, icons.lastIndex)
    val focusedIcon = icons[safeFocusIndex]

    val title = program?.title ?: channel.name
    val timeRange = if (program != null) {
        TimeFormatters.formatTimeRange(program.startTimeMs, program.endTimeMs, strings)
    } else {
        strings.liveBroadcast
    }
    val rating = program?.rating?.takeIf { it.isNotBlank() } ?: strings.unrated
    val category = program?.category?.takeIf { it.isNotBlank() } ?: channel.groupTitle.ifBlank { strings.defaultCategory }
    val description = program?.description?.takeIf { it.isNotBlank() } ?: strings.noDescriptionAvailable

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 20.dp)
            .background(if (isInfoExpanded) RetroColors.BannerExpandedSurface else RetroColors.BannerSurface)
            .directvRaisedBevel(thickness = 2.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        // Top Header Section (Image 1 layout)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            // Left Column: Black Logo Box + Channel Prefix/Number + Callsign
            Column(
                modifier = Modifier.width(114.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                DirectvChannelLogoBox(
                    callsign = channel.callsign,
                    logoUrl = logoUrl,
                    width = 104.dp,
                    height = 76.dp,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${strings.channelPrefix} ${channel.number}",
                    color = RetroColors.TextBlack,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = channel.callsign,
                    color = RetroColors.TextBlack,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Center + Right Columns
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    // Program Title, Time Range, Rating, Audio Language
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = RetroColors.TextBlack,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = timeRange,
                            color = RetroColors.TextBlack,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = rating,
                            color = RetroColors.TextBlack,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        if (!isInfoExpanded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = audioLanguageLabel,
                                    color = RetroColors.TextBlack,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                                if (subtitlesEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .background(RetroColors.DirectvNavy)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = "CC",
                                            color = RetroColors.FocusGoldBright,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                if (hasTeletext) {
                                    Box(
                                        modifier = Modifier
                                            .background(RetroColors.DirectvNavy)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = "TXT",
                                            color = Color(0xFF20F0F8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Right-aligned Live Clock, Date, Category
                    Column(horizontalAlignment = Alignment.End) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = TimeFormatters.formatHourMinute(nowMs, locale),
                            color = RetroColors.TextBlack,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = TimeFormatters.formatDirectvDate(nowMs, locale),
                            color = RetroColors.TextBlack,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = category,
                            color = RetroColors.TextBlack,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Bottom row of header: Mini speaker indicator + 5 DIRECTV beveled icon tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!isInfoExpanded) {
                            RetroMiniSpeakerIndicator()
                        }
                        Text(
                            text = "▶ ${focusedIcon.localizedLabel(strings)}",
                            color = RetroColors.DirectvNavyDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        icons.forEachIndexed { index, actionIcon ->
                            val isEnabled = actionIcon != BannerActionIcon.TELETEXT || hasTeletext
                            val isActive = (actionIcon == BannerActionIcon.INFO && isInfoExpanded) ||
                                (actionIcon == BannerActionIcon.SUBTITLE && subtitlesEnabled)
                            DirectvIconButtonTile(
                                icon = actionIcon,
                                focused = index == safeFocusIndex && isEnabled,
                                active = isActive,
                                enabled = isEnabled,
                                modifier = Modifier.clickable(enabled = isEnabled) { onIconClick(index) },
                            )
                        }
                    }
                }
            }
        }

        // Expanded Program Synopsis Section (Image 2 layout)
        if (isInfoExpanded) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color(0x662D343E)),
            )
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (!program?.subtitle.isNullOrBlank()) {
                    Text(
                        text = program!!.subtitle!!,
                        color = RetroColors.TextBlack,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Text(
                    text = description,
                    color = RetroColors.TextBlack,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 27.sp,
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${strings.audioLabel}: $audioLanguageLabel  •  ${strings.subtitleLabel}: ${if (subtitlesEnabled) strings.statusOn else strings.statusOff}",
                        color = RetroColors.DirectvNavyDark,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = strings.bannerExpandedHint,
                        color = RetroColors.TextDark,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
