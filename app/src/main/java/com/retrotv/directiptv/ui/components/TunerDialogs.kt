package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerFrequencyEntry
import com.retrotv.directiptv.model.TunerScanUiState
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyLaPanelBrush
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyWhiteStripBrush
import com.retrotv.directiptv.ui.theme.SkyYellowHighlightBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel
import kotlinx.coroutines.delay

/**
 * Live RF scanning progress popup shown after selecting a country for a physical DVB/ISDB-T/ATSC tuner.
 */
@Composable
fun TunerScanProgressDialog(
    scanState: TunerScanUiState,
    onStopOrClose: () -> Unit,
    onOpenNativeTvSetup: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val actionFocus = remember { FocusRequester() }

    LaunchedEffect(scanState.isCompleted) {
        delay(50L)
        runCatching { actionFocus.requestFocus() }
    }

    val progressFraction = if (scanState.totalFrequencies > 0) {
        (scanState.currentIndex.toFloat() / scanState.totalFrequencies.toFloat()).coerceIn(0f, 1f)
    } else if (scanState.isCompleted) {
        1f
    } else {
        0.08f
    }

    Column(
        modifier = modifier
            .widthIn(min = 560.dp, max = 720.dp)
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
            Text(
                text = strings.tunerScanningTitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = scanState.countryName,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = scanState.deviceName,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.BannerHeaderText
                    AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )

            Text(
                text = scanState.statusNote,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextNavy
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
                    AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )

            // Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .then(
                        when (theme) {
                            AppTheme.SKY_UK_2000S -> Modifier
                                .border(1.5.dp, Color.White)
                                .background(SkyUkColors.RoyalBlueDark)
                            AppTheme.SKY_LA_2003 -> Modifier
                                .border(1.dp, SkyLaColors.OsdPanelBorder)
                                .background(SkyLaColors.OsdNavyDeep)
                            AppTheme.DIRECTV_90S -> Modifier
                                .background(Color(0xFF555E6A))
                                .directvSunkenBevel(thickness = 2.dp)
                        }
                    )
                    .padding(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .fillMaxHeight()
                        .then(
                            when (theme) {
                                AppTheme.SKY_UK_2000S -> Modifier.background(SkyYellowHighlightBrush)
                                AppTheme.SKY_LA_2003 -> Modifier.background(SkyLaColors.AmberGoldBright)
                                AppTheme.DIRECTV_90S -> Modifier.background(RetroColors.FocusGold)
                            }
                        ),
                )
            }

            Text(
                text = strings.formatTunerScanFoundSummary(
                    scanState.lockedFrequenciesCount,
                    scanState.detectedChannelsCount,
                ),
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.BannerHeaderText
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )

            if (scanState.halAccessRestricted) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            when (theme) {
                                AppTheme.SKY_UK_2000S -> SkyUkColors.RoyalBlueDark
                                AppTheme.SKY_LA_2003 -> SkyLaColors.OsdNavyDeep
                                AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = strings.tunerScanHalRestrictedNote,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (scanState.hasNativeTvSetupIntent && !scanState.isScanning) {
                    RetroActionButton(
                        label = strings.tunerOpenTvSetupBtn,
                        highlighted = false,
                        onClick = onOpenNativeTvSetup,
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                RetroActionButton(
                    label = if (scanState.isScanning) strings.tunerScanStopBtn else strings.playlistCloseBtn,
                    highlighted = !scanState.isScanning,
                    onClick = onStopOrClose,
                    modifier = Modifier.focusRequester(actionFocus),
                )
            }
        }
    }
}

/**
 * Frequency List popup for an Internal Tuner device.
 * - Physical tuner: displays saved/scanned RF frequencies with Edit, Delete, and Add Manually options.
 * - Virtual tuner (e.g. LiveTV app): displays channel names only (read-only: NO add, edit, or delete).
 */
@Composable
fun TunerFrequencyListDialog(
    device: TunerDeviceInfo,
    frequencies: List<TunerFrequencyEntry>,
    virtualChannelNames: List<String>,
    isActiveLayer: Boolean,
    onAddManual: () -> Unit,
    onOpenChannels: (TunerFrequencyEntry) -> Unit,
    onEditFrequency: (TunerFrequencyEntry) -> Unit,
    onRequestDeleteFrequency: (TunerFrequencyEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val isVirtual = device.isVirtualTuner
    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(isActiveLayer, frequencies.size, isVirtual) {
        if (isActiveLayer) {
            delay(50L)
            runCatching { initialFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .widthIn(min = 660.dp, max = 880.dp)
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
            Text(
                text = "${strings.tunerFrequencyListTitle} — ${device.name}",
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = strings.backCloseShort,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = isActiveLayer) { onDismiss() },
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = if (isVirtual) strings.tunerVirtualChannelListSubtitle else strings.tunerFrequencyListSubtitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextNavy
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.TextDark
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 350.dp)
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
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (isVirtual) {
                    // Virtual Tuner (LiveTV): channel names only — NO add, edit, or delete
                    if (virtualChannelNames.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 26.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.tunerVirtualChannelListEmpty,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        virtualChannelNames.forEach { channelTitle ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when (theme) {
                                            AppTheme.SKY_UK_2000S -> Modifier
                                                .background(SkyRoyalRowBrush)
                                                .border(1.dp, Color.White)
                                            AppTheme.SKY_LA_2003 -> Modifier
                                                .background(SkyLaPanelBrush)
                                                .border(1.dp, SkyLaColors.OsdPanelBorder)
                                            AppTheme.DIRECTV_90S -> Modifier
                                                .background(Color(0xFFB3BBC6))
                                                .directvRaisedBevel(thickness = 1.dp)
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = channelTitle,
                                    color = when (theme) {
                                        AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                                        AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
                                        AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else {
                    // Physical Tuner: RF frequency rows with Edit & Delete actions
                    if (frequencies.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 26.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.tunerFrequencyListEmpty,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        frequencies.forEachIndexed { idx, entry ->
                            val details = buildList {
                                if (entry.symbolRate.isNotBlank()) add("${strings.statsTunerSymbolRateLabel}: ${entry.symbolRate}")
                                if (entry.fec.isNotBlank()) add("${strings.statsTunerFecLabel}: ${entry.fec}")
                                if (entry.standard.isNotBlank()) add(entry.standard)
                                if (entry.channelsFound > 0) add("${entry.channelsFound} ch")
                            }.joinToString("  •  ")

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when (theme) {
                                            AppTheme.SKY_UK_2000S -> Modifier
                                                .background(SkyWhiteStripBrush)
                                                .border(1.dp, Color.White)
                                            AppTheme.SKY_LA_2003 -> Modifier
                                                .background(SkyLaPanelBrush)
                                                .border(1.dp, SkyLaColors.OsdPanelBorder)
                                            AppTheme.DIRECTV_90S -> Modifier
                                                .background(Color(0xFFB3BBC6))
                                                .directvRaisedBevel(thickness = 1.5.dp)
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.frequencyMhzLabel,
                                        color = when (theme) {
                                            AppTheme.SKY_UK_2000S -> SkyUkColors.BannerHeaderText
                                            AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                                            AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                                        },
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                    )
                                    if (details.isNotBlank()) {
                                        Text(
                                            text = details,
                                            color = when (theme) {
                                                AppTheme.SKY_UK_2000S -> SkyUkColors.BannerTimeText
                                                AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                                                AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RetroActionButton(
                                        label = strings.tunerFreqChannelsBtn,
                                        highlighted = false,
                                        enabled = isActiveLayer,
                                        onClick = { onOpenChannels(entry) },
                                        modifier = if (idx == 0) Modifier.focusRequester(initialFocus) else Modifier,
                                    )
                                    RetroActionButton(
                                        label = strings.playlistEditBtn,
                                        highlighted = false,
                                        enabled = isActiveLayer,
                                        onClick = { onEditFrequency(entry) },
                                    )
                                    RetroActionButton(
                                        label = strings.playlistDeleteBtn,
                                        highlighted = false,
                                        enabled = isActiveLayer,
                                        onClick = { onRequestDeleteFrequency(entry) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isVirtual) {
                    RetroActionButton(
                        label = "+ ${strings.tunerAddManualFreqBtn}",
                        highlighted = true,
                        enabled = isActiveLayer,
                        onClick = onAddManual,
                        modifier = if (frequencies.isEmpty()) Modifier.focusRequester(initialFocus) else Modifier,
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                RetroActionButton(
                    label = strings.playlistCloseBtn,
                    highlighted = false,
                    enabled = isActiveLayer,
                    onClick = onDismiss,
                    modifier = if (isVirtual) Modifier.focusRequester(initialFocus) else Modifier,
                )
            }
        }
    }
}

/**
 * Manual Add / Edit RF Frequency popup (Frequency required; Symbol Rate & FEC optional).
 */
@Composable
fun TunerFrequencyEditorDialog(
    isEditing: Boolean,
    frequencyText: String,
    symbolRateText: String,
    fecText: String,
    errorMessage: String?,
    onFieldsChanged: (freq: String, symbolRate: String, fec: String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val labelColor = when (theme) {
        AppTheme.SKY_UK_2000S -> SkyUkColors.TextNavy
        AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
        AppTheme.DIRECTV_90S -> RetroColors.TextBlack
    }
    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { initialFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .widthIn(min = 520.dp, max = 680.dp)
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
            Text(
                text = if (isEditing) strings.tunerFreqEditorEditTitle else strings.tunerFreqEditorCreateTitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = strings.backCloseShort,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onCancel() },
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.tunerFreqRequiredLabel,
                    color = labelColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                RetroTextInput(
                    value = frequencyText,
                    onValueChange = { onFieldsChanged(it, symbolRateText, fecText) },
                    placeholder = "533.143",
                    modifier = Modifier.focusRequester(initialFocus),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.tunerSymbolRateOptionalLabel,
                    color = labelColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                RetroTextInput(
                    value = symbolRateText,
                    onValueChange = { onFieldsChanged(frequencyText, it, fecText) },
                    placeholder = "6900 kS/s",
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.tunerFecOptionalLabel,
                    color = labelColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                RetroTextInput(
                    value = fecText,
                    onValueChange = { onFieldsChanged(frequencyText, symbolRateText, it) },
                    placeholder = "3/4",
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF8B2222))
                        .directvSunkenBevel(thickness = 2.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "${strings.errorPrefix}: $errorMessage",
                        color = RetroColors.TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    when (theme) {
                        AppTheme.SKY_UK_2000S -> Modifier.background(SkyUkColors.HeaderBlueLeft)
                        AppTheme.SKY_LA_2003 -> Modifier.background(SkyLaColors.OsdNavyDeep)
                        AppTheme.DIRECTV_90S -> Modifier
                            .background(RetroColors.PanelGreyDark)
                            .directvRaisedBevel(thickness = 1.5.dp)
                    }
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RetroActionButton(
                label = strings.playlistCancelBtn,
                highlighted = false,
                onClick = onCancel,
            )
            Spacer(modifier = Modifier.widthIn(min = 10.dp))
            RetroActionButton(
                label = strings.playlistSaveOnlyBtn,
                highlighted = true,
                onClick = onSave,
            )
        }
    }
}

/**
 * Confirmation popup shown before deleting a frequency from the Frequency List
 * (matching the same themed confirmation popup used when deleting a playlist).
 */
@Composable
fun DeleteFrequencyConfirmDialog(
    entry: TunerFrequencyEntry,
    onConfirmDelete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val cancelFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { cancelFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .widthIn(min = 480.dp, max = 640.dp)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when (theme) {
                        AppTheme.SKY_UK_2000S -> SkyUkColors.AlertRed
                        AppTheme.SKY_LA_2003 -> SkyLaColors.AlertRed
                        AppTheme.DIRECTV_90S -> Color(0xFF8B1E1E)
                    }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.deleteFreqConfirmTitle,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = strings.backCloseShort,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onCancel() },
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(
                text = strings.formatDeleteFreqConfirm(entry.frequencyMhzLabel),
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextNavy
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
                    AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RetroActionButton(
                    label = strings.playlistCancelBtn,
                    highlighted = false,
                    onClick = onCancel,
                    modifier = Modifier.focusRequester(cancelFocus),
                )
                Spacer(modifier = Modifier.width(10.dp))
                RetroActionButton(
                    label = strings.deletePlaylistConfirmBtn,
                    highlighted = true,
                    onClick = onConfirmDelete,
                )
            }
        }
    }
}

/**
 * Popup displaying all broadcast channels discovered on a specific RF frequency
 * (triggered by the "Canais" button on each frequency row for non-virtual tuner devices).
 */
@Composable
fun TunerFrequencyChannelsDialog(
    entry: TunerFrequencyEntry,
    channels: List<ScannedTunerChannelRecord>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { closeFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .widthIn(min = 560.dp, max = 760.dp)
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
            Text(
                text = "${strings.tunerFreqChannelsDialogTitle} — ${entry.frequencyMhzLabel}",
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 340.dp)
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
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (channels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.tunerFreqChannelsEmpty,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    channels.forEach { ch ->
                        val displayNum = ch.virtualChannel.ifBlank { ch.number.toString() }
                        val meta = listOf(ch.realChannel, ch.standard).filter { it.isNotBlank() }.joinToString(" • ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    when (theme) {
                                        AppTheme.SKY_UK_2000S -> Modifier
                                            .background(SkyRoyalRowBrush)
                                            .border(1.dp, Color.White)
                                        AppTheme.SKY_LA_2003 -> Modifier
                                            .background(SkyLaPanelBrush)
                                            .border(1.dp, SkyLaColors.OsdPanelBorder)
                                        AppTheme.DIRECTV_90S -> Modifier
                                            .background(Color(0xFFB3BBC6))
                                            .directvRaisedBevel(thickness = 1.dp)
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$displayNum  —  ${ch.name}",
                                color = when (theme) {
                                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
                                    AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (meta.isNotBlank()) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = meta,
                                    color = when (theme) {
                                        AppTheme.SKY_UK_2000S -> SkyUkColors.TextIceBlue
                                        AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                                        AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                RetroActionButton(
                    label = strings.playlistCloseBtn,
                    highlighted = true,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocus),
                )
            }
        }
    }
}
