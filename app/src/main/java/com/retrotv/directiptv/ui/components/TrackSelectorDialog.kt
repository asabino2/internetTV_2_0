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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaActionCircleBadge
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaGoldRing
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyLaPanelBrush
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkySelectBadge
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyYellowHighlightBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel

data class TrackDialogItem(
    val label: String,
    val isCurrentlyActive: Boolean,
)

/**
 * Late-1990s DIRECTV beveled popup dialog for selecting Audio, Subtitles, or App Language.
 */
@Composable
fun TrackSelectorDialog(
    title: String,
    subtitle: String,
    items: List<TrackDialogItem>,
    emptyMessage: String,
    focusedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val listState = rememberLazyListState()

    LaunchedEffect(focusedIndex, items.size) {
        if (items.isNotEmpty() && focusedIndex in items.indices) {
            listState.animateScrollToItem(focusedIndex)
        }
    }

    if (LocalAppTheme.current == AppTheme.SKY_LA_2003) {
        Column(
            modifier = modifier
                .widthIn(min = 480.dp, max = 640.dp)
                .border(1.5.dp, SkyLaColors.OsdBevelLight)
                .background(SkyLaOsdBrush),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyLaColors.OsdNavyDeep)
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = SkyLaColors.AmberGoldBright,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable { onDismiss() },
                ) {
                    SkyLaActionCircleBadge("?", size = 18.dp)
                    Text(
                        text = strings.backCloseShort,
                        color = SkyLaColors.FocusTextGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SkyLaColors.OsdPanelBorder),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    text = subtitle,
                    color = SkyLaColors.TextIceBlue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SkyLaColors.OsdPanelBorder)
                            .background(SkyLaPanelBrush)
                            .padding(16.dp),
                    ) {
                        Text(
                            text = emptyMessage,
                            color = SkyLaColors.TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .border(1.dp, SkyLaColors.OsdPanelBorder)
                            .background(SkyLaPanelBrush)
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(items) { index, item ->
                            val isFocused = index == focusedIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isFocused) {
                                            Modifier
                                                .background(SkyLaColors.FocusRowBg)
                                                .border(1.5.dp, SkyLaColors.FocusRowBorder)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { onSelectIndex(index) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (isFocused) {
                                        SkyLaGoldRing(size = 18.dp)
                                    } else {
                                        Spacer(modifier = Modifier.width(18.dp))
                                    }
                                    Text(
                                        text = item.label,
                                        color = if (isFocused) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite,
                                        fontSize = 18.sp,
                                        fontWeight = if (isFocused || item.isCurrentlyActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (item.isCurrentlyActive) {
                                    Text(
                                        text = strings.activeBadge,
                                        color = SkyLaColors.AmberGoldBright,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyLaColors.OsdNavyDeep)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SkyLaGoldRing(size = 15.dp)
                Text(
                    text = strings.dialogNavigationHint,
                    color = SkyLaColors.TextIceBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        return
    }

    if (LocalAppTheme.current == AppTheme.SKY_UK_2000S) {
        Column(
            modifier = modifier
                .widthIn(min = 480.dp, max = 620.dp)
                .border(2.dp, Color.White)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            SkyUkColors.BackdropMid,
                            SkyUkColors.BackdropGlow,
                        )
                    )
                ),
        ) {
            // Vivid Sky Digital Blue Title Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                SkyUkColors.HeaderBlueLeft,
                                SkyUkColors.HeaderBlueMid,
                                SkyUkColors.HeaderBlueRight,
                            )
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title.uppercase(),
                    color = SkyUkColors.TextWhite,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp,
                )
                Text(
                    text = strings.backCloseShort,
                    color = SkyUkColors.FocusYellowTop,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clickable { onDismiss() },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    text = subtitle,
                    color = SkyUkColors.TextNavy,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.White)
                            .background(SkyRoyalRowBrush)
                            .padding(16.dp),
                    ) {
                        Text(
                            text = emptyMessage,
                            color = SkyUkColors.TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    // Authentic Sky UK numbered menu bars (Image 2 style)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .border(2.dp, Color.White)
                            .background(SkyUkColors.DividerWhite),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(items) { index, item ->
                            val isFocused = index == focusedIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isFocused) SkyYellowHighlightBrush else SkyRoyalRowBrush)
                                    .clickable { onSelectIndex(index) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = if (isFocused) SkyUkColors.FocusTextDark else SkyUkColors.TextIceBlue,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.width(30.dp),
                                    )
                                    Text(
                                        text = item.label.uppercase(),
                                        color = if (isFocused) SkyUkColors.FocusTextDark else SkyUkColors.TextWhite,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (item.isCurrentlyActive) {
                                    Text(
                                        text = strings.activeBadge,
                                        color = if (isFocused) SkyUkColors.RoyalBlueDark else SkyUkColors.FocusYellowTop,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sky Digital Blue Footer Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyUkColors.HeaderBlueLeft)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.dialogNavigationHint,
                    color = SkyUkColors.TextWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                SkySelectBadge(label = strings.skyEpgSelectKey)
            }
        }
        return
    }

    Column(
        modifier = modifier
            .widthIn(min = 440.dp, max = 580.dp)
            .background(RetroColors.PanelGrey)
            .directvRaisedBevel(thickness = 3.dp)
            .padding(4.dp),
    ) {
        // Classic DIRECTV Navy Title Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(RetroColors.DirectvNavy)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = RetroColors.TextWhite,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = strings.backCloseShort,
                color = RetroColors.TextMutedLight,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { onDismiss() },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(
                text = subtitle,
                color = RetroColors.TextBlack,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RetroColors.PanelLightGrey)
                        .directvSunkenBevel(thickness = 2.dp)
                        .padding(16.dp),
                ) {
                    Text(
                        text = emptyMessage,
                        color = RetroColors.TextBlack,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .background(Color(0xFF6B737E))
                        .directvSunkenBevel(thickness = 2.dp)
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    itemsIndexed(items) { index, item ->
                        val isFocused = index == focusedIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    when {
                                        isFocused -> RetroColors.FocusGold
                                        item.isCurrentlyActive -> RetroColors.EpgCellBlue
                                        else -> Color(0xFF9EA6B2)
                                    }
                                )
                                .then(
                                    if (isFocused) Modifier.border(2.dp, RetroColors.FocusGoldBright)
                                    else Modifier.directvRaisedBevel(thickness = 1.5.dp)
                                )
                                .clickable { onSelectIndex(index) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (isFocused) "▶" else " ",
                                    color = RetroColors.TextBlack,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.width(20.dp),
                                )
                                Text(
                                    text = item.label,
                                    color = if (!isFocused && item.isCurrentlyActive) RetroColors.TextWhite else RetroColors.TextBlack,
                                    fontSize = 17.sp,
                                    fontWeight = if (isFocused || item.isCurrentlyActive) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (item.isCurrentlyActive) {
                                Text(
                                    text = strings.activeBadge,
                                    color = if (isFocused) RetroColors.DirectvNavyDark else RetroColors.FocusGoldBright,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = strings.dialogNavigationHint,
                color = RetroColors.TextDark,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
