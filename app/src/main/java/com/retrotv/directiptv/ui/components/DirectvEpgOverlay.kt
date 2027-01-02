package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.Program
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyColorKeyDot
import com.retrotv.directiptv.ui.theme.SkyLaActionCircleBadge
import com.retrotv.directiptv.ui.theme.SkyLaArrowDir
import com.retrotv.directiptv.ui.theme.SkyLaBackdrop
import com.retrotv.directiptv.ui.theme.SkyLaBrandWatermark
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaGoldRing
import com.retrotv.directiptv.ui.theme.SkyLaMenuIconKind
import com.retrotv.directiptv.ui.theme.SkyLaPanelBrush
import com.retrotv.directiptv.ui.theme.SkyLaRatingCircle
import com.retrotv.directiptv.ui.theme.SkyLaTopIconTile
import com.retrotv.directiptv.ui.theme.SkyLaTriangle
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkySelectBadge
import com.retrotv.directiptv.ui.theme.SkyUkBackdrop
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyUkFooterBar
import com.retrotv.directiptv.ui.theme.SkyUkHeaderBar
import com.retrotv.directiptv.ui.theme.SkyYellowHighlightBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel

const val EPG_SLOT_DURATION_MS = 30 * 60 * 1000L
const val EPG_VISIBLE_SLOTS = 4
const val EPG_WINDOW_DURATION_MS = EPG_SLOT_DURATION_MS * EPG_VISIBLE_SLOTS // 2 hours

/**
 * Authentic late-1990s DIRECTV Electronic Program Guide.
 */
@Composable
fun DirectvEpgOverlay(
    channels: List<Channel>,
    epgData: EpgData,
    nowMs: Long,
    windowStartMs: Long,
    focusedChannelIndex: Int,
    focusedTimeCursorMs: Long,
    activeChannelIndex: Int,
    onTuneChannel: (Int) -> Unit,
    onCellClick: (channelIdx: Int, programStartMs: Long) -> Unit,
    onPageUp: () -> Unit = {},
    onPageDown: () -> Unit = {},
    onPlus24Hours: () -> Unit = {},
    onMinus24Hours: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (LocalAppTheme.current) {
        AppTheme.SKY_UK_2000S -> {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SkyUkEpgOverlay(
                    channels = channels,
                    epgData = epgData,
                    nowMs = nowMs,
                    windowStartMs = windowStartMs,
                    focusedChannelIndex = focusedChannelIndex,
                    focusedTimeCursorMs = focusedTimeCursorMs,
                    activeChannelIndex = activeChannelIndex,
                    onTuneChannel = onTuneChannel,
                    onCellClick = onCellClick,
                    onPageUp = onPageUp,
                    onPageDown = onPageDown,
                    onPlus24Hours = onPlus24Hours,
                    onMinus24Hours = onMinus24Hours,
                    modifier = modifier,
                )
            }
            return
        }
        AppTheme.SKY_LA_2003 -> {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SkyLaEpgOverlay(
                    channels = channels,
                    epgData = epgData,
                    nowMs = nowMs,
                    windowStartMs = windowStartMs,
                    focusedChannelIndex = focusedChannelIndex,
                    focusedTimeCursorMs = focusedTimeCursorMs,
                    activeChannelIndex = activeChannelIndex,
                    onTuneChannel = onTuneChannel,
                    onCellClick = onCellClick,
                    modifier = modifier,
                )
            }
            return
        }
        AppTheme.DIRECTV_90S -> Unit
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Directv90sEpgContent(
            channels = channels,
            epgData = epgData,
            nowMs = nowMs,
            windowStartMs = windowStartMs,
            focusedChannelIndex = focusedChannelIndex,
            focusedTimeCursorMs = focusedTimeCursorMs,
            activeChannelIndex = activeChannelIndex,
            onTuneChannel = onTuneChannel,
            onCellClick = onCellClick,
            modifier = modifier,
        )
    }
}

@Composable
private fun Directv90sEpgContent(
    channels: List<Channel>,
    epgData: EpgData,
    nowMs: Long,
    windowStartMs: Long,
    focusedChannelIndex: Int,
    focusedTimeCursorMs: Long,
    activeChannelIndex: Int,
    onTuneChannel: (Int) -> Unit,
    onCellClick: (channelIdx: Int, programStartMs: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val locale = strings.language.locale
    val windowEndMs = windowStartMs + EPG_WINDOW_DURATION_MS
    val safeChannelIdx = focusedChannelIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
    val focusedChannel = channels.getOrNull(safeChannelIdx)
    val focusedProgram = focusedChannel?.let { ch ->
        findProgramAtCursor(epgData.getProgramsForChannel(ch), focusedTimeCursorMs)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(safeChannelIdx) {
        if (channels.isNotEmpty()) {
            val target = (safeChannelIdx - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RetroColors.PanelGrey)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        // 1. TOP DIRECTV PROGRAM PREVIEW HEADER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(RetroColors.BannerSurface)
                .directvRaisedBevel(thickness = 2.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (focusedChannel != null) {
                Column(
                    modifier = Modifier.width(102.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    DirectvChannelLogoBox(
                        callsign = focusedChannel.callsign,
                        logoUrl = epgData.resolveLogoUrl(focusedChannel),
                        width = 92.dp,
                        height = 64.dp,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${strings.channelPrefix} ${focusedChannel.number}  ${focusedChannel.callsign}",
                        color = RetroColors.TextBlack,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = focusedProgram?.title ?: focusedChannel?.name ?: strings.epgTitle,
                    color = RetroColors.TextBlack,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (focusedProgram != null) {
                            TimeFormatters.formatTimeRange(focusedProgram.startTimeMs, focusedProgram.endTimeMs, strings)
                        } else {
                            strings.epgScheduleUnavailable
                        },
                        color = RetroColors.DirectvNavyDark,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = focusedProgram?.rating?.takeIf { it.isNotBlank() } ?: strings.unrated,
                        color = RetroColors.TextBlack,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = focusedProgram?.category?.takeIf { it.isNotBlank() }
                            ?: focusedChannel?.groupTitle
                            ?: strings.defaultCategory,
                        color = RetroColors.TextBlack,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = focusedProgram?.description ?: strings.epgSelectPrompt,
                    color = RetroColors.TextDark,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Right header clock + DIRECTV Guide badge
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .background(RetroColors.DirectvNavy)
                        .directvRaisedBevel(thickness = 1.5.dp)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (epgData.isDummy) strings.epgBadgeDummy else strings.epgBadgeStandard,
                        color = RetroColors.FocusGoldBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = TimeFormatters.formatHourMinute(nowMs, locale),
                    color = RetroColors.TextBlack,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = TimeFormatters.formatDirectvDate(nowMs, locale),
                    color = RetroColors.TextBlack,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2. NAVY TIME AXIS HEADER BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(RetroColors.DirectvNavy)
                .directvRaisedBevel(thickness = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(176.dp)
                    .fillMaxHeight()
                    .background(RetroColors.DirectvNavyDark)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "◄ ${TimeFormatters.formatEpgDayHeader(windowStartMs, locale)}",
                    color = RetroColors.FocusGoldBright,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Row(modifier = Modifier.weight(1f)) {
                for (slot in 0 until EPG_VISIBLE_SLOTS) {
                    val slotMs = windowStartMs + slot * EPG_SLOT_DURATION_MS
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(0.5.dp, Color(0xFF42689B))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = TimeFormatters.formatHourMinute(slotMs, locale),
                                color = RetroColors.TextWhite,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (slot == EPG_VISIBLE_SLOTS - 1) {
                                Text(
                                    text = "►",
                                    color = RetroColors.FocusGoldBright,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. CHANNEL × TIMELINE GRID
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF5D6570))
                .directvSunkenBevel(thickness = 2.dp)
                .padding(3.dp),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(channels, key = { index, ch -> "${ch.id}_$index" }) { index, channel ->
                    val isRowFocused = index == safeChannelIdx
                    val isCurrentlyTuned = index == activeChannelIndex
                    val rowPrograms = epgData.getProgramsInRange(channel, windowStartMs, windowEndMs)

                    EpgChannelRow(
                        channel = channel,
                        programs = rowPrograms,
                        windowStartMs = windowStartMs,
                        windowEndMs = windowEndMs,
                        nowMs = nowMs,
                        isRowFocused = isRowFocused,
                        isCurrentlyTuned = isCurrentlyTuned,
                        focusedProgram = if (isRowFocused) focusedProgram else null,
                        noGuideText = strings.epgNoGuideInfo,
                        onChannelClick = { onTuneChannel(index) },
                        onProgramClick = { prog ->
                            if (isRowFocused && prog == focusedProgram) {
                                onTuneChannel(index)
                            } else {
                                onCellClick(index, prog.startTimeMs.coerceAtLeast(windowStartMs))
                            }
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. CLASSIC BOTTOM LEGEND BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(RetroColors.DirectvNavyDark)
                .directvRaisedBevel(thickness = 1.5.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.epgLegendControls,
                color = RetroColors.TextWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = strings.epgLegendClose,
                color = RetroColors.FocusGoldBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun EpgChannelRow(
    channel: Channel,
    programs: List<Program>,
    windowStartMs: Long,
    windowEndMs: Long,
    nowMs: Long,
    isRowFocused: Boolean,
    isCurrentlyTuned: Boolean,
    focusedProgram: Program?,
    noGuideText: String,
    onChannelClick: () -> Unit,
    onProgramClick: (Program) -> Unit,
) {
    val windowSpan = (windowEndMs - windowStartMs).toFloat()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left fixed Channel Number + Callsign stub
        Row(
            modifier = Modifier
                .width(176.dp)
                .fillMaxHeight()
                .background(
                    when {
                        isRowFocused -> RetroColors.EpgChannelCellFocused
                        isCurrentlyTuned -> Color(0xFF476385)
                        else -> RetroColors.EpgChannelCell
                    }
                )
                .directvRaisedBevel(thickness = 1.5.dp)
                .clickable { onChannelClick() }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = channel.number.toString(),
                color = if (isRowFocused || isCurrentlyTuned) RetroColors.FocusGoldBright else RetroColors.TextBlack,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.width(42.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.callsign,
                    color = if (isRowFocused || isCurrentlyTuned) RetroColors.TextWhite else RetroColors.TextBlack,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = channel.name,
                    color = if (isRowFocused || isCurrentlyTuned) RetroColors.TextMutedLight else RetroColors.TextDark,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(3.dp))

        // Right timeline area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xFF283E5E)),
        ) {
            val totalWidthDp = maxWidth

            if (programs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isRowFocused) RetroColors.FocusGold else RetroColors.EpgCellBlue)
                        .directvRaisedBevel(thickness = 1.5.dp)
                        .clickable { onChannelClick() }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "${channel.name} — $noGuideText",
                        color = if (isRowFocused) RetroColors.TextBlack else RetroColors.TextMutedLight,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                programs.forEachIndexed { idx, program ->
                    val clippedStart = program.startTimeMs.coerceIn(windowStartMs, windowEndMs)
                    val clippedEnd = program.endTimeMs.coerceIn(windowStartMs, windowEndMs)
                    if (clippedEnd <= clippedStart) return@forEachIndexed

                    val startFraction = (clippedStart - windowStartMs) / windowSpan
                    val widthFraction = (clippedEnd - clippedStart) / windowSpan

                    val isCellFocused = isRowFocused && focusedProgram == program
                    val startedBefore = program.startTimeMs < windowStartMs
                    val endsAfter = program.endTimeMs > windowEndMs

                    val cellBg = when {
                        isCellFocused -> RetroColors.FocusGold
                        idx % 2 == 0 -> RetroColors.EpgCellBlue
                        else -> RetroColors.EpgCellBlueAlt
                    }

                    val prefix = if (startedBefore) "◄ " else ""
                    val suffix = if (endsAfter) " ►" else ""

                    Box(
                        modifier = Modifier
                            .offset(x = totalWidthDp * startFraction)
                            .width((totalWidthDp * widthFraction).coerceAtLeast(24.dp))
                            .fillMaxHeight()
                            .padding(end = 2.dp)
                            .background(cellBg)
                            .then(
                                if (isCellFocused) {
                                    Modifier.border(2.5.dp, RetroColors.FocusGoldBright)
                                } else {
                                    Modifier.directvRaisedBevel(
                                        thickness = 1.dp,
                                        lightColor = Color(0xFF7EA1CE),
                                        darkColor = Color(0xFF14243A),
                                    )
                                }
                            )
                            .clickable { onProgramClick(program) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "$prefix${program.title}$suffix",
                            color = if (isCellFocused) RetroColors.TextBlack else RetroColors.TextWhite,
                            fontSize = 15.sp,
                            fontWeight = if (isCellFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Live current-time vertical hairline
            if (nowMs in windowStartMs..windowEndMs) {
                val nowFraction = (nowMs - windowStartMs) / windowSpan
                Box(
                    modifier = Modifier
                        .offset(x = totalWidthDp * nowFraction)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(RetroColors.LiveIndicatorRed),
                )
            }
        }
    }
}

fun findProgramAtCursor(programs: List<Program>, cursorMs: Long): Program? {
    if (programs.isEmpty()) return null
    return programs.firstOrNull { it.isAiringAt(cursorMs) }
        ?: programs.minByOrNull { kotlin.math.abs(it.startTimeMs - cursorMs) }
}

/**
 * Authentic early-2000s Sky Digital (SKY UK) "TV GUIDE LISTINGS" Electronic Program Guide (Image 3).
 */
@Composable
private fun SkyUkEpgOverlay(
    channels: List<Channel>,
    epgData: EpgData,
    nowMs: Long,
    windowStartMs: Long,
    focusedChannelIndex: Int,
    focusedTimeCursorMs: Long,
    activeChannelIndex: Int,
    onTuneChannel: (Int) -> Unit,
    onCellClick: (channelIdx: Int, programStartMs: Long) -> Unit,
    onPageUp: () -> Unit,
    onPageDown: () -> Unit,
    onPlus24Hours: () -> Unit,
    onMinus24Hours: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val locale = strings.language.locale
    val windowEndMs = windowStartMs + EPG_WINDOW_DURATION_MS
    val safeChannelIdx = focusedChannelIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
    val focusedChannel = channels.getOrNull(safeChannelIdx)
    val focusedProgram = focusedChannel?.let { ch ->
        findProgramAtCursor(epgData.getProgramsForChannel(ch), focusedTimeCursorMs)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(safeChannelIdx) {
        if (channels.isNotEmpty()) {
            val target = (safeChannelIdx - 3).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    SkyUkBackdrop(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. TOP SKY GUIDE HEADER BAR (matching Image 3)
            SkyUkHeaderBar(
                brandSubLabel = "guide",
                height = 96.dp,
            ) {
                Column(modifier = Modifier.weight(0.50f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = TimeFormatters.formatSkyDateTime(nowMs, locale),
                            color = SkyUkColors.TextIceBlue,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (epgData.isDummy) {
                            Box(
                                modifier = Modifier
                                    .background(SkyUkColors.RoyalBlueDark)
                                    .border(1.dp, SkyUkColors.DividerLightBlue)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "DUMMY",
                                    color = SkyUkColors.FocusYellowTop,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.epgTitle.uppercase(),
                        color = SkyUkColors.TextWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Focused program quick preview neatly embedded on the right of the blue header
                Column(
                    modifier = Modifier.weight(0.50f),
                    horizontalAlignment = Alignment.End,
                ) {
                    val progTitle = focusedProgram?.title ?: focusedChannel?.name ?: ""
                    val progTime = focusedProgram?.let {
                        TimeFormatters.formatTimeRange(it.startTimeMs, it.endTimeMs, strings)
                    } ?: strings.epgScheduleUnavailable
                    Text(
                        text = "$progTitle  ($progTime)",
                        color = SkyUkColors.FocusYellowTop,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = focusedProgram?.description?.takeIf { it.isNotBlank() } ?: strings.epgSelectPrompt,
                        color = SkyUkColors.TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 2. TIME AXIS ROW ON SKY-BLUE CANVAS (Today   1.30pm   2.00pm   2.30pm)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(226.dp)
                        .padding(end = 10.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = TimeFormatters.formatSkyEpgDay(windowStartMs, nowMs, strings),
                        color = SkyUkColors.TextNavy,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(modifier = Modifier.weight(1f)) {
                    for (slot in 0 until EPG_VISIBLE_SLOTS) {
                        val slotMs = windowStartMs + slot * EPG_SLOT_DURATION_MS
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = TimeFormatters.formatSkyTime(slotMs, locale),
                                color = SkyUkColors.TextNavy,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 3. ROYAL BLUE CHANNEL × TIMELINE ROWS (matching Image 3)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(channels, key = { index, ch -> "${ch.id}_$index" }) { index, channel ->
                    val isRowFocused = index == safeChannelIdx
                    val isCurrentlyTuned = index == activeChannelIndex
                    val rowPrograms = epgData.getProgramsInRange(channel, windowStartMs, windowEndMs)

                    SkyUkEpgChannelRow(
                        channel = channel,
                        programs = rowPrograms,
                        windowStartMs = windowStartMs,
                        windowEndMs = windowEndMs,
                        nowMs = nowMs,
                        isRowFocused = isRowFocused,
                        isCurrentlyTuned = isCurrentlyTuned,
                        focusedProgram = if (isRowFocused) focusedProgram else null,
                        noGuideText = strings.epgNoGuideInfo,
                        onChannelClick = { onTuneChannel(index) },
                        onProgramClick = { prog ->
                            if (isRowFocused && prog == focusedProgram) {
                                onTuneChannel(index)
                            } else {
                                onCellClick(index, prog.startTimeMs.coerceAtLeast(windowStartMs))
                            }
                        },
                    )
                }
            }

            // 4. CLASSIC SKY 4-COLOR LEGEND STRIP (Red / Green / Yellow / Blue)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 42.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkyLegendActionItem(
                    color = SkyUkColors.KeyRed,
                    label = strings.skyEpgPageUp,
                    onClick = onPageUp,
                )
                SkyLegendActionItem(
                    color = SkyUkColors.KeyGreen,
                    label = strings.skyEpgPageDown,
                    onClick = onPageDown,
                )
                SkyLegendActionItem(
                    color = SkyUkColors.KeyYellow,
                    label = strings.skyEpgPlus24h,
                    onClick = onPlus24Hours,
                )
                SkyLegendActionItem(
                    color = SkyUkColors.KeyBlue,
                    label = strings.skyEpgMinus24h,
                    onClick = onMinus24Hours,
                )
            }

            // 5. BOTTOM SKY DIGITAL BLUE FOOTER WITH YELLOW [SELECT] BADGE (Image 3)
            SkyUkFooterBar(height = 48.dp) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = strings.skyEpgChoosePrompt,
                        color = SkyUkColors.TextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    SkySelectBadge(label = strings.skyEpgSelectKey)
                }
                Text(
                    text = strings.epgLegendClose,
                    color = SkyUkColors.FocusYellowTop,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
private fun SkyLegendActionItem(
    color: Color,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        SkyColorKeyDot(color = color, size = 13.dp)
        Text(
            text = label,
            color = SkyUkColors.TextNavy,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun SkyUkEpgChannelRow(
    channel: Channel,
    programs: List<Program>,
    windowStartMs: Long,
    windowEndMs: Long,
    nowMs: Long,
    isRowFocused: Boolean,
    isCurrentlyTuned: Boolean,
    focusedProgram: Program?,
    noGuideText: String,
    onChannelClick: () -> Unit,
    onProgramClick: (Program) -> Unit,
) {
    val windowSpan = (windowEndMs - windowStartMs).toFloat()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left Channel Stub: "101 BBC ONE" in Royal Blue (or Sky Yellow when focused)
        Row(
            modifier = Modifier
                .width(226.dp)
                .fillMaxHeight()
                .background(if (isRowFocused) SkyYellowHighlightBrush else SkyRoyalRowBrush)
                .border(
                    width = if (isRowFocused) 1.5.dp else 1.dp,
                    color = if (isRowFocused) Color.White else SkyUkColors.RoyalBlueEdge,
                )
                .clickable { onChannelClick() }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = channel.number.toString(),
                color = when {
                    isRowFocused -> SkyUkColors.FocusTextDark
                    isCurrentlyTuned -> SkyUkColors.FocusYellowTop
                    else -> SkyUkColors.TextWhite
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.width(42.dp),
                maxLines = 1,
            )
            Text(
                text = channel.name,
                color = if (isRowFocused) SkyUkColors.FocusTextDark else SkyUkColors.TextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right Timeline Programs
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(SkyUkColors.RoyalBlueDark),
        ) {
            val totalWidthDp = maxWidth

            if (programs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isRowFocused) SkyYellowHighlightBrush else SkyRoyalRowBrush)
                        .border(1.dp, if (isRowFocused) Color.White else SkyUkColors.RoyalBlueEdge)
                        .clickable { onChannelClick() }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "...$noGuideText",
                        color = if (isRowFocused) SkyUkColors.FocusTextDark else SkyUkColors.TextIceBlue,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                programs.forEach { program ->
                    val clippedStart = program.startTimeMs.coerceIn(windowStartMs, windowEndMs)
                    val clippedEnd = program.endTimeMs.coerceIn(windowStartMs, windowEndMs)
                    if (clippedEnd <= clippedStart) return@forEach

                    val startFraction = (clippedStart - windowStartMs) / windowSpan
                    val widthFraction = (clippedEnd - clippedStart) / windowSpan
                    val cellWidth = (totalWidthDp * widthFraction).coerceAtLeast(24.dp)

                    val isCellFocused = isRowFocused && focusedProgram == program
                    val startedBefore = program.startTimeMs < windowStartMs
                    val endsAfter = program.endTimeMs > windowEndMs

                    Box(
                        modifier = Modifier
                            .offset(x = totalWidthDp * startFraction)
                            .width(cellWidth)
                            .fillMaxHeight()
                            .padding(end = 2.dp)
                            .background(if (isCellFocused) SkyYellowHighlightBrush else SkyRoyalRowBrush)
                            .border(
                                width = if (isCellFocused) 1.5.dp else 1.dp,
                                color = if (isCellFocused) Color.White else SkyUkColors.DividerLightBlue,
                            )
                            .clickable { onProgramClick(program) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val isTiny = cellWidth < 44.dp
                        val labelText = when {
                            isTiny -> "i"
                            else -> buildString {
                                if (startedBefore) append("◂ ")
                                append(program.title)
                                if (endsAfter) append(" ▸")
                            }
                        }
                        Text(
                            text = labelText,
                            color = if (isCellFocused) SkyUkColors.FocusTextDark else SkyUkColors.TextWhite,
                            fontSize = 15.sp,
                            fontWeight = if (isCellFocused || isTiny) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Live current-time thin vertical indicator
            if (nowMs in windowStartMs..windowEndMs) {
                val nowFraction = (nowMs - windowStartMs) / windowSpan
                Box(
                    modifier = Modifier
                        .offset(x = totalWidthDp * nowFraction)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(SkyUkColors.FocusYellowTop),
                )
            }
        }
    }
}

/**
 * Authentic 2003 SKY Latin America (OpenTV) "Guía de Programación" EPG screen.
 * Built with the swirling sapphire OpenTV wave backdrop, rounded-square white-bordered icon header,
 * dark-navy white-framed focus highlight with amber-gold ring, white rating circle, boxed clock,
 * and amber circular legend badges.
 */
@Composable
private fun SkyLaEpgOverlay(
    channels: List<Channel>,
    epgData: EpgData,
    nowMs: Long,
    windowStartMs: Long,
    focusedChannelIndex: Int,
    focusedTimeCursorMs: Long,
    activeChannelIndex: Int,
    onTuneChannel: (Int) -> Unit,
    onCellClick: (channelIdx: Int, programStartMs: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val locale = strings.language.locale
    val windowEndMs = windowStartMs + EPG_WINDOW_DURATION_MS
    val safeChannelIdx = focusedChannelIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
    val focusedChannel = channels.getOrNull(safeChannelIdx)
    val focusedProgram = focusedChannel?.let { ch ->
        findProgramAtCursor(epgData.getProgramsForChannel(ch), focusedTimeCursorMs)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(safeChannelIdx) {
        if (channels.isNotEmpty()) {
            val target = (safeChannelIdx - 3).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    SkyLaBackdrop(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 16.dp),
        ) {
            // 1. TOP OPENTV HEADER + PROGRAM PREVIEW BOX
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SkyLaTopIconTile(
                        kind = SkyLaMenuIconKind.CHANNEL,
                        active = true,
                        size = 58.dp,
                    )
                    Column {
                        Text(
                            text = strings.epgTitle,
                            color = SkyLaColors.TextWhite,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .border(1.dp, SkyLaColors.FocusRowBorder)
                                    .background(SkyLaColors.OsdNavyDark)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = TimeFormatters.formatHourMinute(nowMs, locale),
                                    color = SkyLaColors.TextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = TimeFormatters.formatDirectvDate(nowMs, locale),
                                color = SkyLaColors.TextIceBlue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Right Focused Program Preview Card (Image 2 framed box aesthetic)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.5.dp, SkyLaColors.OsdBevelLight)
                        .background(SkyLaPanelBrush)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (focusedChannel != null) {
                                Text(
                                    text = "${focusedChannel.number}",
                                    color = SkyLaColors.AmberGoldBright,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Text(
                                text = focusedProgram?.title ?: focusedChannel?.name ?: strings.epgTitle,
                                color = SkyLaColors.FocusTextGold,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = focusedProgram?.description?.takeIf { it.isNotBlank() } ?: strings.epgSelectPrompt,
                            color = SkyLaColors.TextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        SkyLaRatingCircle(
                            rating = focusedProgram?.rating?.takeIf { it.isNotBlank() } ?: strings.unrated,
                            size = 32.dp,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = focusedProgram?.let {
                                "${TimeFormatters.formatHourMinute(it.startTimeMs, locale)}-${TimeFormatters.formatHourMinute(it.endTimeMs, locale)}"
                            } ?: "",
                            color = SkyLaColors.TextIceBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. OPENTV DEEP NAVY TIME AXIS BAR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                    .background(SkyLaColors.OsdNavyDark),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .width(216.dp)
                        .fillMaxHeight()
                        .background(SkyLaColors.OsdNavyDeep)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SkyLaTriangle(SkyLaArrowDir.LEFT, size = 10.dp)
                    Text(
                        text = TimeFormatters.formatEpgDayHeader(windowStartMs, locale),
                        color = SkyLaColors.AmberGoldBright,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }

                Row(modifier = Modifier.weight(1f)) {
                    for (slot in 0 until EPG_VISIBLE_SLOTS) {
                        val slotMs = windowStartMs + slot * EPG_SLOT_DURATION_MS
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(0.5.dp, SkyLaColors.OsdPanelBorder)
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = TimeFormatters.formatHourMinute(slotMs, locale),
                                color = SkyLaColors.TextWhite,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (slot == EPG_VISIBLE_SLOTS - 1) {
                                SkyLaTriangle(SkyLaArrowDir.RIGHT, size = 10.dp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            // 3. CHANNEL × TIMELINE GRID
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                    .background(Color(0x99021A48))
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(channels, key = { index, ch -> "${ch.id}_$index" }) { index, channel ->
                    val isRowFocused = index == safeChannelIdx
                    val isCurrentlyTuned = index == activeChannelIndex
                    val rowPrograms = epgData.getProgramsInRange(channel, windowStartMs, windowEndMs)

                    SkyLaEpgChannelRow(
                        channel = channel,
                        programs = rowPrograms,
                        windowStartMs = windowStartMs,
                        windowEndMs = windowEndMs,
                        nowMs = nowMs,
                        isRowFocused = isRowFocused,
                        isCurrentlyTuned = isCurrentlyTuned,
                        focusedProgram = if (isRowFocused) focusedProgram else null,
                        noGuideText = strings.epgNoGuideInfo,
                        onChannelClick = { onTuneChannel(index) },
                        onProgramClick = { prog ->
                            if (isRowFocused && prog == focusedProgram) {
                                onTuneChannel(index)
                            } else {
                                onCellClick(index, prog.startTimeMs.coerceAtLeast(windowStartMs))
                            }
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4. BOTTOM OPENTV FOOTER WITH AMBER CIRCULAR BADGES & WATERMARK
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        SkyLaGoldRing(size = 18.dp)
                        Text(
                            text = strings.epgLegendControls,
                            color = SkyLaColors.TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        SkyLaActionCircleBadge("?", size = 19.dp)
                        Text(
                            text = strings.epgLegendClose,
                            color = SkyLaColors.FocusTextGold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                SkyLaBrandWatermark()
            }
        }
    }
}

@Composable
private fun SkyLaEpgChannelRow(
    channel: Channel,
    programs: List<Program>,
    windowStartMs: Long,
    windowEndMs: Long,
    nowMs: Long,
    isRowFocused: Boolean,
    isCurrentlyTuned: Boolean,
    focusedProgram: Program?,
    noGuideText: String,
    onChannelClick: () -> Unit,
    onProgramClick: (Program) -> Unit,
) {
    val windowSpan = (windowEndMs - windowStartMs).toFloat()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left Channel Stub
        Row(
            modifier = Modifier
                .width(212.dp)
                .fillMaxHeight()
                .background(
                    when {
                        isRowFocused -> SkyLaColors.FocusRowBg
                        isCurrentlyTuned -> Color(0xFF0A479C)
                        else -> SkyLaColors.OsdNavySolid
                    }
                )
                .border(
                    width = if (isRowFocused) 2.dp else 1.dp,
                    color = if (isRowFocused) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                )
                .clickable { onChannelClick() }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isRowFocused) {
                SkyLaGoldRing(size = 14.dp)
            }
            Text(
                text = channel.number.toString(),
                color = if (isRowFocused || isCurrentlyTuned) SkyLaColors.AmberGoldBright else SkyLaColors.AmberGold,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.width(38.dp),
                maxLines = 1,
            )
            Text(
                text = channel.name,
                color = if (isRowFocused) SkyLaColors.FocusTextGold else SkyLaColors.TextIceBlue,
                fontSize = 15.sp,
                fontWeight = if (isRowFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        // Right Program Timeline
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(SkyLaColors.OsdNavyDeep),
        ) {
            val totalWidthDp = maxWidth

            if (programs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isRowFocused) SkyLaColors.FocusRowBg else SkyLaColors.OsdPanelSurface)
                        .border(
                            width = if (isRowFocused) 2.dp else 1.dp,
                            color = if (isRowFocused) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                        )
                        .clickable { onChannelClick() }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "${channel.name} — $noGuideText",
                        color = if (isRowFocused) SkyLaColors.FocusTextGold else SkyLaColors.TextMutedBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                programs.forEachIndexed { idx, program ->
                    val clippedStart = program.startTimeMs.coerceIn(windowStartMs, windowEndMs)
                    val clippedEnd = program.endTimeMs.coerceIn(windowStartMs, windowEndMs)
                    if (clippedEnd <= clippedStart) return@forEachIndexed

                    val startFraction = (clippedStart - windowStartMs) / windowSpan
                    val widthFraction = (clippedEnd - clippedStart) / windowSpan
                    val cellWidth = (totalWidthDp * widthFraction).coerceAtLeast(24.dp)

                    val isCellFocused = isRowFocused && focusedProgram == program
                    val startedBefore = program.startTimeMs < windowStartMs
                    val endsAfter = program.endTimeMs > windowEndMs

                    val cellBg = when {
                        isCellFocused -> SkyLaColors.FocusRowBg
                        idx % 2 == 0 -> Color(0xFF094294)
                        else -> Color(0xFF06357D)
                    }

                    Box(
                        modifier = Modifier
                            .offset(x = totalWidthDp * startFraction)
                            .width(cellWidth)
                            .fillMaxHeight()
                            .padding(end = 2.dp)
                            .background(cellBg)
                            .border(
                                width = if (isCellFocused) 2.dp else 1.dp,
                                color = if (isCellFocused) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                            )
                            .clickable { onProgramClick(program) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val prefix = if (startedBefore) "◄ " else ""
                        val suffix = if (endsAfter) " ►" else ""
                        Text(
                            text = "$prefix${program.title}$suffix",
                            color = if (isCellFocused) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite,
                            fontSize = 15.sp,
                            fontWeight = if (isCellFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (nowMs in windowStartMs..windowEndMs) {
                val nowFraction = (nowMs - windowStartMs) / windowSpan
                Box(
                    modifier = Modifier
                        .offset(x = totalWidthDp * nowFraction)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(SkyLaColors.AmberGoldBright),
                )
            }
        }
    }
}
