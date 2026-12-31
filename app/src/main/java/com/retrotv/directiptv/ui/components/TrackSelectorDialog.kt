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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.ui.theme.RetroColors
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
