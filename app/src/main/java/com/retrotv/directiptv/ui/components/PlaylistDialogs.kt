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
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.MissingEpgBehavior
import com.retrotv.directiptv.model.PlaylistProfile
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerSourceKind
import com.retrotv.directiptv.model.XmltvSourceMode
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
import kotlinx.coroutines.delay

/**
 * Retro DIRECTV beveled popup to manage multiple M3U / XMLTV playlist pairs:
 * create new pairs, edit existing ones, delete, and select the single active pair.
 */
@Composable
fun PlaylistManagerDialog(
    profiles: List<PlaylistProfile>,
    activeProfileId: String,
    availableTunerDevices: List<TunerDeviceInfo>,
    selectedTunerDeviceId: String,
    isActiveLayer: Boolean,
    isLoading: Boolean,
    onSelectProfile: (String) -> Unit,
    onCreateNew: () -> Unit,
    onEditProfile: (PlaylistProfile) -> Unit,
    onEditInternalTuner: () -> Unit,
    onRequestDeleteProfile: (PlaylistProfile) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val initialFocus = remember { FocusRequester() }
    val controlsEnabled = isActiveLayer && !isLoading
    val hasInternalTuner = availableTunerDevices.isNotEmpty()
    val totalEntries = profiles.size + 1 + if (hasInternalTuner) 1 else 0
    val selectedTunerDevice = availableTunerDevices.firstOrNull { it.id == selectedTunerDeviceId }
        ?: availableTunerDevices.firstOrNull()

    // Request focus when opening, returning from child dialogs, or after deleting an item
    LaunchedEffect(isActiveLayer, profiles.size, hasInternalTuner) {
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
            Text(
                text = if (isSky) "${strings.playlistManagerTitle.uppercase()} ($totalEntries)"
                else "${strings.playlistManagerTitle} ($totalEntries)",
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                },
                fontSize = 19.sp,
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
                modifier = Modifier.clickable(enabled = controlsEnabled) { onDismiss() },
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
                text = strings.playlistManagerSubtitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextNavy
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.TextDark
                },
                fontSize = 14.sp,
                fontWeight = if (isSky) FontWeight.Bold else FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Profiles List Container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 360.dp)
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                var focusAssigned = false

                // 1. Fixed Internal Tuner playlist (ONLY shown when a DVB / ISDB-T / ATSC tuner is detected; Use + Edit only)
                if (hasInternalTuner) {
                    val tunerActive = activeProfileId == PlaylistProfile.FIXED_TUNER_PROFILE_ID
                    val tunerSummary = selectedTunerDevice?.let { dev ->
                        "${dev.displayNameWithModel}  •  ${dev.standard}"
                    } ?: strings.internalTunerName
                    FixedPlaylistRow(
                        title = strings.internalTunerName,
                        primaryLine = tunerSummary,
                        secondaryLine = strings.internalTunerEpgTag,
                        isActive = tunerActive,
                        showEdit = true,
                        controlsEnabled = controlsEnabled,
                        strings = strings,
                        selectFocusRequester = if (!focusAssigned) {
                            focusAssigned = true
                            initialFocus
                        } else null,
                        onSelect = { onSelectProfile(PlaylistProfile.FIXED_TUNER_PROFILE_ID) },
                        onEdit = onEditInternalTuner,
                    )
                }

                // 2. Fixed Demo Channels playlist (ALWAYS shown; Use only — cannot edit or delete)
                val demoActive = activeProfileId == PlaylistProfile.FIXED_DEMO_PROFILE_ID
                FixedPlaylistRow(
                    title = strings.modeDemo,
                    primaryLine = strings.demoModeDescription,
                    secondaryLine = strings.dummyXmltvTag,
                    isActive = demoActive,
                    showEdit = false,
                    controlsEnabled = controlsEnabled,
                    strings = strings,
                    selectFocusRequester = if (!focusAssigned) {
                        focusAssigned = true
                        initialFocus
                    } else null,
                    onSelect = { onSelectProfile(PlaylistProfile.FIXED_DEMO_PROFILE_ID) },
                    onEdit = null,
                )

                // 3. User-created M3U / XMLTV playlists (Use + Edit + Delete with confirmation popup)
                profiles.forEachIndexed { idx, profile ->
                    val isActive = profile.id == activeProfileId
                    PlaylistProfileRow(
                        profile = profile,
                        index = idx,
                        isActive = isActive,
                        controlsEnabled = controlsEnabled,
                        strings = strings,
                        selectFocusRequester = if (!focusAssigned) {
                            focusAssigned = true
                            initialFocus
                        } else null,
                        onSelect = { onSelectProfile(profile.id) },
                        onEdit = { onEditProfile(profile) },
                        onDelete = { onRequestDeleteProfile(profile) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RetroActionButton(
                    label = "+ ${strings.playlistNewBtn}",
                    highlighted = true,
                    enabled = controlsEnabled,
                    onClick = onCreateNew,
                )
                RetroActionButton(
                    label = strings.playlistCloseBtn,
                    highlighted = false,
                    enabled = controlsEnabled,
                    onClick = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun FixedPlaylistRow(
    title: String,
    primaryLine: String,
    secondaryLine: String,
    isActive: Boolean,
    showEdit: Boolean,
    controlsEnabled: Boolean,
    strings: AppStrings,
    selectFocusRequester: FocusRequester?,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)?,
) {
    val theme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .background(if (isActive) SkyWhiteStripBrush else SkyRoyalRowBrush)
                        .border(1.5.dp, if (isActive) SkyUkColors.FocusYellowMid else Color.White)
                    AppTheme.SKY_LA_2003 -> (
                        if (isActive) Modifier.background(SkyLaColors.FocusRowBg)
                        else Modifier.background(SkyLaPanelBrush)
                    ).border(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                    )
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(if (isActive) Color(0xFFC5D5E8) else Color(0xFFB3BBC6))
                        .directvRaisedBevel(thickness = 1.5.dp)
                }
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    color = when (theme) {
                        AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.BannerHeaderText else SkyUkColors.TextWhite
                        AppTheme.SKY_LA_2003 -> if (isActive) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite
                        AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .background(
                            when (theme) {
                                AppTheme.SKY_UK_2000S -> Color(0xFF2855A8)
                                AppTheme.SKY_LA_2003 -> SkyLaColors.OsdNavyDeep
                                AppTheme.DIRECTV_90S -> Color(0xFF4B5564)
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = strings.fixedPlaylistBadge,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .background(
                                when (theme) {
                                    AppTheme.SKY_UK_2000S -> SkyUkColors.RoyalBlue
                                    AppTheme.SKY_LA_2003 -> Color(0xFF0A4CA8)
                                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                                }
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = strings.activeBadge,
                            color = when (theme) {
                                AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                                AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                                AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = primaryLine,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.FocusTextDark else SkyUkColors.TextIceBlue
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = secondaryLine,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.BannerTimeText else Color(0xCCBCE2FF)
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextMutedBlue
                    AppTheme.DIRECTV_90S -> RetroColors.TextDark
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RetroActionButton(
                label = strings.playlistSelectBtn,
                highlighted = !isActive,
                enabled = controlsEnabled,
                onClick = onSelect,
                modifier = if (selectFocusRequester != null) Modifier.focusRequester(selectFocusRequester) else Modifier,
            )
            if (showEdit && onEdit != null) {
                RetroActionButton(
                    label = strings.playlistEditBtn,
                    highlighted = false,
                    enabled = controlsEnabled,
                    onClick = onEdit,
                )
            }
        }
    }
}

@Composable
private fun PlaylistProfileRow(
    profile: PlaylistProfile,
    index: Int,
    isActive: Boolean,
    controlsEnabled: Boolean,
    strings: AppStrings,
    selectFocusRequester: FocusRequester?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val displayTitle = profile.name.trim().ifBlank { "${strings.playlistDefaultNamePrefix} ${index + 1}" }
    val m3uSummary = when (profile.m3uMode) {
        M3uSourceMode.URL -> buildString {
            append("URL: ")
            append(profile.m3uUrl.ifBlank { "—" })
            if (profile.hasM3uCredentials()) append(" [Auth]")
        }
        M3uSourceMode.FILE -> "File: ${profile.m3uFileName.ifBlank { profile.m3uFileUri.ifBlank { "—" } }}"
        M3uSourceMode.DEMO -> strings.modeDemo
        M3uSourceMode.INTERNAL_TUNER -> strings.internalTunerName
    }
    val xmltvSummary = when (profile.xmltvMode) {
        XmltvSourceMode.DUMMY -> strings.dummyXmltvTag
        XmltvSourceMode.URL -> buildString {
            append("XMLTV URL: ")
            append(profile.xmltvUrl.ifBlank { "—" })
            if (profile.hasXmltvCredentials()) append(" [Auth]")
        }
        XmltvSourceMode.FILE -> "XMLTV: ${profile.xmltvFileName.ifBlank { profile.xmltvFileUri.ifBlank { "—" } }}"
    }

    val theme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .background(if (isActive) SkyWhiteStripBrush else SkyRoyalRowBrush)
                        .border(1.5.dp, if (isActive) SkyUkColors.FocusYellowMid else Color.White)
                    AppTheme.SKY_LA_2003 -> (
                        if (isActive) Modifier.background(SkyLaColors.FocusRowBg)
                        else Modifier.background(SkyLaPanelBrush)
                    ).border(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                    )
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(if (isActive) Color(0xFFC5D5E8) else Color(0xFFB3BBC6))
                        .directvRaisedBevel(thickness = 1.5.dp)
                }
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = displayTitle,
                    color = when (theme) {
                        AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.BannerHeaderText else SkyUkColors.TextWhite
                        AppTheme.SKY_LA_2003 -> if (isActive) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite
                        AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .background(
                                when (theme) {
                                    AppTheme.SKY_UK_2000S -> SkyUkColors.RoyalBlue
                                    AppTheme.SKY_LA_2003 -> Color(0xFF0A4CA8)
                                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                                }
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = strings.activeBadge,
                            color = when (theme) {
                                AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                                AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                                AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = m3uSummary,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.FocusTextDark else SkyUkColors.TextIceBlue
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = xmltvSummary,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> if (isActive) SkyUkColors.BannerTimeText else Color(0xCCBCE2FF)
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextMutedBlue
                    AppTheme.DIRECTV_90S -> RetroColors.TextDark
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RetroActionButton(
                label = strings.playlistSelectBtn,
                highlighted = !isActive,
                enabled = controlsEnabled,
                onClick = onSelect,
                modifier = if (selectFocusRequester != null) Modifier.focusRequester(selectFocusRequester) else Modifier,
            )
            RetroActionButton(
                label = strings.playlistEditBtn,
                highlighted = false,
                enabled = controlsEnabled,
                onClick = onEdit,
            )
            RetroActionButton(
                label = strings.playlistDeleteBtn,
                highlighted = false,
                enabled = controlsEnabled,
                onClick = onDelete,
            )
        }
    }
}

/**
 * Retro DIRECTV beveled Create / Edit Playlist Profile popup.
 * Includes all M3U & XMLTV options (URL, local file, Demo, Dummy XMLTV) PLUS
 * optional Username & Password inputs that ONLY appear when URL mode is selected.
 */
@Composable
fun PlaylistEditorDialog(
    profile: PlaylistProfile,
    isCreatingNew: Boolean,
    errorMessage: String?,
    isLoading: Boolean,
    onUpdateProfile: (PlaylistProfile) -> Unit,
    onPickM3uFile: () -> Unit,
    onPickXmltvFile: () -> Unit,
    onSaveAndUse: () -> Unit,
    onSaveOnly: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val labelPrimaryColor = if (isSkyLa) SkyLaColors.TextWhite else RetroColors.TextBlack
    val labelSecondaryColor = if (isSkyLa) SkyLaColors.TextIceBlue else RetroColors.TextDark
    val hintTextColor = if (isSkyLa) SkyLaColors.TextIceBlue else RetroColors.DirectvNavyDark
    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { initialFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .widthIn(min = 680.dp, max = 900.dp)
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
            Text(
                text = if (isCreatingNew) strings.playlistEditorCreateTitle else strings.playlistEditorEditTitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextWhite
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.TextWhite
                },
                fontSize = 19.sp,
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

        // Scrollable Editor Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 430.dp)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Profile Name Section
            RetroSettingsSection(title = strings.playlistNameLabel) {
                RetroTextInput(
                    value = profile.name,
                    onValueChange = { onUpdateProfile(profile.copy(name = it)) },
                    placeholder = strings.playlistNamePlaceholder,
                    modifier = Modifier.focusRequester(initialFocus),
                )
            }

            // Section 1: M3U Source (URL or Local File only — Demo Channels is a fixed playlist)
            RetroSettingsSection(title = strings.sectionM3uTitle) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RetroChoiceButton(
                        label = strings.modeUrl,
                        selected = profile.m3uMode != M3uSourceMode.FILE,
                        onClick = { onUpdateProfile(profile.copy(m3uMode = M3uSourceMode.URL)) },
                    )
                    RetroChoiceButton(
                        label = strings.modeLocalFile,
                        selected = profile.m3uMode == M3uSourceMode.FILE,
                        onClick = { onUpdateProfile(profile.copy(m3uMode = M3uSourceMode.FILE)) },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                when (profile.m3uMode) {
                    M3uSourceMode.FILE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RetroActionButton(
                                label = strings.pickM3uFileBtn,
                                highlighted = false,
                                onClick = onPickM3uFile,
                            )
                            Text(
                                text = profile.m3uFileName.ifBlank {
                                    profile.m3uFileUri.ifBlank { strings.noFileSelected }
                                },
                                color = hintTextColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.manualPathLabel,
                            color = labelSecondaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        RetroTextInput(
                            value = profile.m3uFileUri,
                            onValueChange = { onUpdateProfile(profile.copy(m3uFileUri = it)) },
                            placeholder = "/sdcard/Download/channels.m3u",
                        )
                    }

                    else -> {
                        Text(
                            text = strings.m3uUrlLabel,
                            color = labelPrimaryColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        RetroTextInput(
                            value = profile.m3uUrl,
                            onValueChange = { onUpdateProfile(profile.copy(m3uUrl = it)) },
                            placeholder = "https://example.com/playlist.m3u",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // Optional Username & Password — ONLY visible when URL mode is chosen
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.urlUsernameLabel,
                                    color = labelSecondaryColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                RetroTextInput(
                                    value = profile.m3uUsername,
                                    onValueChange = { onUpdateProfile(profile.copy(m3uUsername = it)) },
                                    placeholder = strings.urlUsernamePlaceholder,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.urlPasswordLabel,
                                    color = labelSecondaryColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                RetroTextInput(
                                    value = profile.m3uPassword,
                                    onValueChange = { onUpdateProfile(profile.copy(m3uPassword = it)) },
                                    placeholder = strings.urlPasswordPlaceholder,
                                    isPassword = true,
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: XMLTV Source
            RetroSettingsSection(title = strings.sectionXmltvTitle) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RetroChoiceButton(
                        label = strings.modeDummyXmltv,
                        selected = profile.xmltvMode == XmltvSourceMode.DUMMY,
                        onClick = { onUpdateProfile(profile.copy(xmltvMode = XmltvSourceMode.DUMMY)) },
                    )
                    RetroChoiceButton(
                        label = strings.modeXmltvUrl,
                        selected = profile.xmltvMode == XmltvSourceMode.URL,
                        onClick = { onUpdateProfile(profile.copy(xmltvMode = XmltvSourceMode.URL)) },
                    )
                    RetroChoiceButton(
                        label = strings.modeXmltvFile,
                        selected = profile.xmltvMode == XmltvSourceMode.FILE,
                        onClick = { onUpdateProfile(profile.copy(xmltvMode = XmltvSourceMode.FILE)) },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                when (profile.xmltvMode) {
                    XmltvSourceMode.DUMMY -> {
                        Text(
                            text = strings.dummyXmltvDescription,
                            color = hintTextColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    XmltvSourceMode.URL -> {
                        Text(
                            text = strings.xmltvUrlLabel,
                            color = labelPrimaryColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        RetroTextInput(
                            value = profile.xmltvUrl,
                            onValueChange = { onUpdateProfile(profile.copy(xmltvUrl = it)) },
                            placeholder = "https://example.com/epg.xml.gz",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // Optional Username & Password — ONLY visible when XMLTV URL mode is chosen
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.urlUsernameLabel,
                                    color = labelSecondaryColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                RetroTextInput(
                                    value = profile.xmltvUsername,
                                    onValueChange = { onUpdateProfile(profile.copy(xmltvUsername = it)) },
                                    placeholder = strings.urlUsernamePlaceholder,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.urlPasswordLabel,
                                    color = labelSecondaryColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                RetroTextInput(
                                    value = profile.xmltvPassword,
                                    onValueChange = { onUpdateProfile(profile.copy(xmltvPassword = it)) },
                                    placeholder = strings.urlPasswordPlaceholder,
                                    isPassword = true,
                                )
                            }
                        }
                    }

                    XmltvSourceMode.FILE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RetroActionButton(
                                label = strings.pickXmltvFileBtn,
                                highlighted = false,
                                onClick = onPickXmltvFile,
                            )
                            Text(
                                text = profile.xmltvFileName.ifBlank {
                                    profile.xmltvFileUri.ifBlank { strings.noXmltvFileSelected }
                                },
                                color = hintTextColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.manualXmltvPathLabel,
                            color = labelSecondaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        RetroTextInput(
                            value = profile.xmltvFileUri,
                            onValueChange = { onUpdateProfile(profile.copy(xmltvFileUri = it)) },
                            placeholder = "/sdcard/Download/epg.xml",
                        )
                    }
                }
            }

            // Section 3: Missing EPG fallback display option (Dummy title/desc vs Channel Full Name)
            RetroSettingsSection(title = strings.sectionMissingEpgTitle) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RetroChoiceButton(
                        label = strings.missingEpgDummyOption,
                        selected = profile.missingEpgBehavior == MissingEpgBehavior.DUMMY_EPG,
                        onClick = { onUpdateProfile(profile.copy(missingEpgBehavior = MissingEpgBehavior.DUMMY_EPG)) },
                    )
                    RetroChoiceButton(
                        label = strings.missingEpgChannelNameOption,
                        selected = profile.missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME,
                        onClick = { onUpdateProfile(profile.copy(missingEpgBehavior = MissingEpgBehavior.CHANNEL_NAME)) },
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (profile.missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME) {
                        strings.missingEpgChannelNameHint
                    } else {
                        strings.missingEpgDummyHint
                    },
                    color = hintTextColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Validation Error Banner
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

        // Bottom Action Bar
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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RetroActionButton(
                    label = strings.playlistSaveAndUseBtn,
                    highlighted = true,
                    enabled = !isLoading,
                    onClick = onSaveAndUse,
                )
                RetroActionButton(
                    label = strings.playlistSaveOnlyBtn,
                    highlighted = false,
                    enabled = !isLoading,
                    onClick = onSaveOnly,
                )
            }
            RetroActionButton(
                label = strings.playlistCancelBtn,
                highlighted = false,
                enabled = !isLoading,
                onClick = onCancel,
            )
        }
    }
}

/**
 * Confirmation modal shown before deleting any user-created M3U / XMLTV playlist.
 * Follows all active themes (DIRECTV 90s, SKY UK 2000s, SKY Latin America 2003).
 */
@Composable
fun DeletePlaylistConfirmDialog(
    profile: PlaylistProfile,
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

    val profileTitle = profile.name.trim().ifBlank { strings.playlistDefaultNamePrefix }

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
                text = strings.deletePlaylistConfirmTitle,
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
                text = strings.formatDeletePlaylistConfirm(profileTitle),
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
 * Dedicated Editor Dialog for the fixed "Internal Tuner" playlist.
 * Lists all detected built-in, USB-connected, and virtual (LiveTV) tuner devices.
 * Each device row displays 3 action buttons: Use, Tune (country scan), and Frequency List.
 */
@Composable
fun InternalTunerEditorDialog(
    devices: List<TunerDeviceInfo>,
    selectedDeviceId: String,
    isActiveLayer: Boolean,
    errorMessage: String?,
    isLoading: Boolean,
    onUseDevice: (String) -> Unit,
    onTuneDevice: (String) -> Unit,
    onOpenFrequencyList: (String) -> Unit,
    onRefreshDevices: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val theme = LocalAppTheme.current
    val isSky = theme == AppTheme.SKY_UK_2000S
    val isSkyLa = theme == AppTheme.SKY_LA_2003
    val initialFocus = remember { FocusRequester() }
    val controlsEnabled = isActiveLayer && !isLoading

    LaunchedEffect(isActiveLayer, devices.size) {
        if (isActiveLayer) {
            delay(50L)
            runCatching { initialFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .widthIn(min = 720.dp, max = 940.dp)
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
                text = strings.internalTunerEditorTitle,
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
                modifier = Modifier.clickable(enabled = controlsEnabled) { onCancel() },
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
            Text(
                text = strings.internalTunerEditorSubtitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.TextNavy
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                    AppTheme.DIRECTV_90S -> RetroColors.TextDark
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )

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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (devices.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.internalTunerNoDevicesFound,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    devices.forEachIndexed { idx, device ->
                        val isSelected = device.id == selectedDeviceId
                        val kindLabel = when {
                            device.isVirtualTuner -> "LiveTV (Virtual)"
                            device.sourceKind == TunerSourceKind.ANDROID_TV_INPUT -> "Android TV Input"
                            device.sourceKind == TunerSourceKind.USB_DVB -> "USB DVB"
                            device.sourceKind == TunerSourceKind.LINUX_DVB -> "Linux DVB"
                            else -> "Tuner HAL"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    when (theme) {
                                        AppTheme.SKY_UK_2000S -> Modifier
                                            .background(if (isSelected) SkyWhiteStripBrush else SkyRoyalRowBrush)
                                            .border(1.5.dp, if (isSelected) SkyUkColors.FocusYellowMid else Color.White)
                                        AppTheme.SKY_LA_2003 -> (
                                            if (isSelected) Modifier.background(SkyLaColors.FocusRowBg)
                                            else Modifier.background(SkyLaPanelBrush)
                                        ).border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                                        )
                                        AppTheme.DIRECTV_90S -> Modifier
                                            .background(if (isSelected) Color(0xFFC5D5E8) else Color(0xFFB3BBC6))
                                            .directvRaisedBevel(thickness = 1.5.dp)
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = device.displayNameWithModel,
                                        color = when (theme) {
                                            AppTheme.SKY_UK_2000S -> if (isSelected) SkyUkColors.BannerHeaderText else SkyUkColors.TextWhite
                                            AppTheme.SKY_LA_2003 -> if (isSelected) SkyLaColors.FocusTextGold else SkyLaColors.TextWhite
                                            AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                                        },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    when (theme) {
                                                        AppTheme.SKY_UK_2000S -> SkyUkColors.RoyalBlue
                                                        AppTheme.SKY_LA_2003 -> Color(0xFF0A4CA8)
                                                        AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                                                    }
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = strings.activeBadge,
                                                color = when (theme) {
                                                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                                                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                                                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${device.standard}  •  $kindLabel",
                                    color = when (theme) {
                                        AppTheme.SKY_UK_2000S -> if (isSelected) SkyUkColors.BannerTimeText else SkyUkColors.TextIceBlue
                                        AppTheme.SKY_LA_2003 -> SkyLaColors.TextIceBlue
                                        AppTheme.DIRECTV_90S -> RetroColors.DirectvNavyDark
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            // 3 buttons next to each device: Use, Tune, Frequency List
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RetroActionButton(
                                    label = strings.playlistSelectBtn,
                                    highlighted = !isSelected,
                                    enabled = controlsEnabled,
                                    onClick = { onUseDevice(device.id) },
                                    modifier = if (idx == 0) Modifier.focusRequester(initialFocus) else Modifier,
                                )
                                RetroActionButton(
                                    label = strings.tunerTuneBtn,
                                    highlighted = false,
                                    enabled = controlsEnabled && !device.isVirtualTuner,
                                    onClick = { onTuneDevice(device.id) },
                                )
                                RetroActionButton(
                                    label = strings.tunerFrequencyListBtn,
                                    highlighted = false,
                                    enabled = controlsEnabled,
                                    onClick = { onOpenFrequencyList(device.id) },
                                )
                            }
                        }
                    }
                }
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

        // Bottom Action Bar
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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RetroActionButton(
                label = strings.internalTunerRescanBtn,
                highlighted = false,
                enabled = controlsEnabled,
                onClick = onRefreshDevices,
                modifier = if (devices.isEmpty()) Modifier.focusRequester(initialFocus) else Modifier,
            )
            RetroActionButton(
                label = strings.playlistCloseBtn,
                highlighted = false,
                enabled = controlsEnabled,
                onClick = onCancel,
            )
        }
    }
}
