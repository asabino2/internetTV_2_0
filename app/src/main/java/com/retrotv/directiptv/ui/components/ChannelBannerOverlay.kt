package com.retrotv.directiptv.ui.components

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyDiamondIndicator
import com.retrotv.directiptv.ui.theme.SkyLaActionCircleBadge
import com.retrotv.directiptv.ui.theme.SkyLaArrowDir
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaGoldRing
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyLaRatingCircle
import com.retrotv.directiptv.ui.theme.SkyLaTriangle
import com.retrotv.directiptv.ui.theme.SkyRoyalBannerBrush
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyWhiteStripBrush
import com.retrotv.directiptv.ui.theme.SkyYellowHighlightBrush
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
    nextProgram: Program? = null,
    nowMs: Long,
    audioLanguageLabel: String,
    subtitlesEnabled: Boolean,
    hasTeletext: Boolean,
    focusedIconIndex: Int,
    isInfoExpanded: Boolean,
    onIconClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (LocalAppTheme.current) {
        AppTheme.SKY_UK_2000S -> {
            SkyUkChannelBannerOverlay(
                channel = channel,
                program = program,
                nextProgram = nextProgram,
                nowMs = nowMs,
                audioLanguageLabel = audioLanguageLabel,
                subtitlesEnabled = subtitlesEnabled,
                hasTeletext = hasTeletext,
                focusedIconIndex = focusedIconIndex,
                isInfoExpanded = isInfoExpanded,
                onIconClick = onIconClick,
                modifier = modifier,
            )
            return
        }
        AppTheme.SKY_LA_2003 -> {
            SkyLaChannelBannerOverlay(
                channel = channel,
                program = program,
                nowMs = nowMs,
                audioLanguageLabel = audioLanguageLabel,
                subtitlesEnabled = subtitlesEnabled,
                hasTeletext = hasTeletext,
                focusedIconIndex = focusedIconIndex,
                isInfoExpanded = isInfoExpanded,
                onIconClick = onIconClick,
                modifier = modifier,
            )
            return
        }
        AppTheme.DIRECTV_90S -> Unit
    }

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

/**
 * Authentic early-2000s Sky Digital (SKY UK) bottom Search & Scan channel banner.
 * Features the white top channel/time strip, vivid royal-blue NOW / NEXT band,
 * white bottom strip with orange diamond indicators & themed action buttons,
 * and an expandable Sky Digital synopsis panel above the banner.
 */
@Composable
private fun SkyUkChannelBannerOverlay(
    channel: Channel,
    program: Program?,
    nextProgram: Program?,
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

    val currentTitle = program?.title ?: channel.name
    val nextTimeLabel = nextProgram?.let { TimeFormatters.formatSkyTime(it.startTimeMs, locale) }.orEmpty()
    val nextTitle = nextProgram?.title ?: strings.skyBannerNextUnavailable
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
            .padding(horizontal = 64.dp, vertical = 26.dp),
    ) {
        // Expandable Sky Digital Program Synopsis Box (opens directly above the Search & Scan banner)
        if (isInfoExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, Color.White)
                    .background(SkyUkColors.RoyalBlueDark),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SkyWhiteStripBrush)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$currentTitle  •  $timeRange",
                        color = SkyUkColors.BannerHeaderText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "$rating  •  $category",
                        color = SkyUkColors.BannerTimeText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .background(SkyRoyalBannerBrush)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    if (!program?.subtitle.isNullOrBlank()) {
                        Text(
                            text = program!!.subtitle!!,
                            color = SkyUkColors.FocusYellowTop,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = description,
                        color = SkyUkColors.TextWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 23.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${strings.audioLabel}: $audioLanguageLabel  •  ${strings.subtitleLabel}: ${if (subtitlesEnabled) strings.statusOn else strings.statusOff}",
                        color = SkyUkColors.TextIceBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Main 3-Band Sky Digital Search & Scan Banner (faithful to Image 1)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0xCCFFFFFF)),
        ) {
            // 1. TOP WHITE STRIP: Channel Number + Name (left) & Time + Date (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyWhiteStripBrush)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = channel.number.toString(),
                        color = SkyUkColors.BannerHeaderText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = channel.name,
                        color = SkyUkColors.BannerHeaderText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = TimeFormatters.formatSkyDateTime(nowMs, locale),
                    color = SkyUkColors.BannerTimeText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            // 2. MIDDLE VIVID ROYAL SKY BLUE BAND: NOW & NEXT programme rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyRoyalBannerBrush)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Row 1: NOW + Current Title + compact status badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.skyBannerNowLabel,
                        color = SkyUkColors.TextWhite,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.width(104.dp),
                        maxLines = 1,
                    )
                    Text(
                        text = currentTitle,
                        color = SkyUkColors.TextWhite,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = audioLanguageLabel,
                            color = SkyUkColors.TextIceBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        if (subtitlesEnabled) {
                            Box(
                                modifier = Modifier
                                    .background(SkyYellowHighlightBrush)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "CC",
                                    color = SkyUkColors.FocusTextDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                        if (hasTeletext) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFF007AE6))
                                    .border(1.dp, Color.White)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "TXT",
                                    color = SkyUkColors.TextWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }

                // Row 2: Next Time + Next Title (pale ice-blue matching Image 1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = nextTimeLabel.ifBlank { "—" },
                        color = SkyUkColors.BannerNextText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(104.dp),
                        maxLines = 1,
                    )
                    Text(
                        text = nextTitle,
                        color = SkyUkColors.BannerNextText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = category,
                        color = Color(0xCC9CD6FF),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            // 3. BOTTOM WHITE STRIP: Orange diamond indicators + Sky action buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyWhiteStripBrush)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    SkyDiamondIndicator(size = 18.dp)
                    Text(
                        text = focusedIcon.localizedLabel(strings),
                        color = SkyUkColors.BannerHeaderText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SkyDiamondIndicator(size = 16.dp)
                    Text(
                        text = "▲▼ ${strings.channelPrefix}",
                        color = SkyUkColors.BannerTimeText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icons.forEachIndexed { index, actionIcon ->
                        val isEnabled = actionIcon != BannerActionIcon.TELETEXT || hasTeletext
                        val isFocused = index == safeFocusIndex && isEnabled
                        val isActive = (actionIcon == BannerActionIcon.INFO && isInfoExpanded) ||
                            (actionIcon == BannerActionIcon.SUBTITLE && subtitlesEnabled)
                        SkyBannerActionPill(
                            icon = actionIcon,
                            focused = isFocused,
                            active = isActive,
                            enabled = isEnabled,
                            onClick = { onIconClick(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyBannerActionPill(
    icon: BannerActionIcon,
    focused: Boolean,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shortCode = when (icon) {
        BannerActionIcon.INFO -> "i"
        BannerActionIcon.STATS -> "STAT"
        BannerActionIcon.AUDIO -> "AUD"
        BannerActionIcon.SUBTITLE -> "CC"
        BannerActionIcon.TELETEXT -> "TXT"
        BannerActionIcon.EPG -> "GUIDE"
        BannerActionIcon.SETTINGS -> "MENU"
    }

    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .then(
                when {
                    focused -> Modifier
                        .background(SkyYellowHighlightBrush)
                        .border(1.5.dp, SkyUkColors.RoyalBlueDark)
                    active -> Modifier
                        .background(SkyUkColors.HeaderBlueMid)
                        .border(1.dp, SkyUkColors.RoyalBlueDark)
                    else -> Modifier
                        .background(SkyRoyalRowBrush)
                        .border(1.dp, Color(0xAA88BDF5))
                }
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = shortCode,
            color = if (focused) SkyUkColors.FocusTextDark else SkyUkColors.TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
        )
    }
}

/**
 * Authentic 2003 SKY Latin America (OpenTV) bottom OSD zapping banner (faithful to the reference video).
 * Features deep cobalt-navy surface, left ▲ / ◯ / ▼ amber-gold navigation column, ice-blue channel line,
 * bold white program title, ◄ HH:mm - HH:mm ► time line, white circular rating badge, boxed live clock,
 * "Sinopsis ⊕" amber circle badge, and compact OpenTV rounded-square action buttons.
 */
@Composable
private fun SkyLaChannelBannerOverlay(
    channel: Channel,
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

    val currentTitle = program?.title ?: channel.name
    val timeRange = if (program != null) {
        "${TimeFormatters.formatHourMinute(program.startTimeMs, locale)} - ${TimeFormatters.formatHourMinute(program.endTimeMs, locale)}"
    } else {
        strings.liveBroadcast
    }
    val rating = program?.rating?.takeIf { it.isNotBlank() } ?: strings.unrated
    val category = program?.category?.takeIf { it.isNotBlank() } ?: channel.groupTitle.ifBlank { strings.defaultCategory }
    val description = program?.description?.takeIf { it.isNotBlank() } ?: strings.noDescriptionAvailable

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 56.dp, vertical = 24.dp),
    ) {
        // Expandable SKY LA 2003 Synopsis panel (appears directly above the bottom OSD bar)
        if (isInfoExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SkyLaColors.FocusRowBorder)
                    .background(SkyLaOsdBrush)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        SkyLaActionCircleBadge("+", size = 20.dp)
                        Text(
                            text = "${strings.skyLaSynopsisLabel}: $currentTitle",
                            color = SkyLaColors.FocusTextGold,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "$category  •  $rating",
                        color = SkyLaColors.TextIceBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SkyLaColors.OsdPanelBorder),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 165.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (!program?.subtitle.isNullOrBlank()) {
                        Text(
                            text = program!!.subtitle!!,
                            color = SkyLaColors.AmberGoldBright,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = description,
                        color = SkyLaColors.TextWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 23.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${strings.audioLabel}: $audioLanguageLabel  •  ${strings.subtitleLabel}: ${if (subtitlesEnabled) strings.statusOn else strings.statusOff}",
                        color = SkyLaColors.TextIceBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Main Deep Cobalt-Navy OpenTV Banner (faithful to reference video)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                .background(SkyLaOsdBrush),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left vertical amber-gold ▲ / ◯ / ▼ column
                Column(
                    modifier = Modifier.width(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    SkyLaTriangle(SkyLaArrowDir.UP, size = 12.dp)
                    SkyLaGoldRing(size = 18.dp)
                    SkyLaTriangle(SkyLaArrowDir.DOWN, size = 12.dp)
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Center 3 rows: Channel (ice blue), Program Title (white), Time Range (◄ time ►)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = channel.number.toString(),
                            color = SkyLaColors.TextIceBlue,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = channel.name,
                            color = SkyLaColors.TextIceBlue,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = currentTitle,
                        color = SkyLaColors.TextWhite,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkyLaTriangle(SkyLaArrowDir.LEFT, size = 10.dp, color = SkyLaColors.AmberGold)
                        Text(
                            text = timeRange,
                            color = SkyLaColors.TextIceBlue,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        SkyLaTriangle(SkyLaArrowDir.RIGHT, size = 10.dp, color = SkyLaColors.AmberGold)
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Right metadata column: Rating Circle + Badges + Boxed Clock (top), Sinopsis ⊕ (bottom)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SkyLaRatingCircle(rating = rating, size = 34.dp)

                        if (subtitlesEnabled) {
                            Box(
                                modifier = Modifier
                                    .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                                    .background(SkyLaColors.OsdNavyDeep)
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "CC",
                                    color = SkyLaColors.AmberGoldBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                        if (hasTeletext) {
                            Box(
                                modifier = Modifier
                                    .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                                    .background(SkyLaColors.OsdNavyDeep)
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "TXT",
                                    color = SkyLaColors.TextIceBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }

                        // Iconic boxed live clock (e.g. [19:11])
                        Box(
                            modifier = Modifier
                                .border(1.5.dp, Color(0xCCDAEBF8))
                                .background(SkyLaColors.OsdNavyDark)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = TimeFormatters.formatHourMinute(nowMs, locale),
                                color = SkyLaColors.TextWhite,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.clickable { onIconClick(BannerActionIcon.INFO.ordinal) },
                    ) {
                        Text(
                            text = strings.skyLaSynopsisLabel,
                            color = SkyLaColors.TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SkyLaActionCircleBadge("+", size = 20.dp)
                    }
                }
            }

            // Sleek OpenTV bottom action bar with rounded-square white-bordered action pills
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SkyLaColors.OsdPanelBorder),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyLaColors.OsdNavyDeep)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    SkyLaGoldRing(size = 14.dp)
                    Text(
                        text = focusedIcon.localizedLabel(strings),
                        color = SkyLaColors.FocusTextGold,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "•  $audioLanguageLabel",
                        color = SkyLaColors.TextMutedBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icons.forEachIndexed { index, actionIcon ->
                        val isEnabled = actionIcon != BannerActionIcon.TELETEXT || hasTeletext
                        val isFocused = index == safeFocusIndex && isEnabled
                        val isActive = (actionIcon == BannerActionIcon.INFO && isInfoExpanded) ||
                            (actionIcon == BannerActionIcon.SUBTITLE && subtitlesEnabled)
                        SkyLaBannerActionChip(
                            icon = actionIcon,
                            focused = isFocused,
                            active = isActive,
                            enabled = isEnabled,
                            onClick = { onIconClick(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyLaBannerActionChip(
    icon: BannerActionIcon,
    focused: Boolean,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shortCode = when (icon) {
        BannerActionIcon.INFO -> "+"
        BannerActionIcon.STATS -> "STAT"
        BannerActionIcon.AUDIO -> "AUD"
        BannerActionIcon.SUBTITLE -> "CC"
        BannerActionIcon.TELETEXT -> "TXT"
        BannerActionIcon.EPG -> "EPG"
        BannerActionIcon.SETTINGS -> "MENU"
    }
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.32f)
            .clip(shape)
            .background(
                when {
                    focused -> SkyLaColors.FocusRowBg
                    active -> Color(0xFF0E4EA8)
                    else -> SkyLaColors.OsdNavySolid
                }
            )
            .border(
                width = if (focused) 2.dp else 1.2.dp,
                color = when {
                    focused -> SkyLaColors.AmberGoldBright
                    active -> SkyLaColors.TextIceBlue
                    else -> Color(0xCCFFFFFF)
                },
                shape = shape,
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = shortCode,
            color = if (focused) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}
