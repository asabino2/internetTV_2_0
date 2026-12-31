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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.Program
import com.retrotv.directiptv.ui.theme.RetroColors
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
