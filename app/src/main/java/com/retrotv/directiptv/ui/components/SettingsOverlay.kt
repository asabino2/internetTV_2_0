package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.R
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.MissingEpgBehavior
import com.retrotv.directiptv.model.PlaylistProfile
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.XmltvSourceMode
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaActionCircleBadge
import com.retrotv.directiptv.ui.theme.SkyLaArrowDir
import com.retrotv.directiptv.ui.theme.SkyLaBackdrop
import com.retrotv.directiptv.ui.theme.SkyLaBrandWatermark
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaGoldRing
import com.retrotv.directiptv.ui.theme.SkyLaMenuIconKind
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyLaPanelBrush
import com.retrotv.directiptv.ui.theme.SkyLaTopIconTile
import com.retrotv.directiptv.ui.theme.SkyLaTriangle
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkySelectBadge
import com.retrotv.directiptv.ui.theme.SkyUkBackdrop
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyUkFooterBar
import com.retrotv.directiptv.ui.theme.SkyUkHeaderBar
import com.retrotv.directiptv.ui.theme.SkyWhiteStripBrush
import com.retrotv.directiptv.ui.theme.SkyYellowHighlightBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel
import kotlinx.coroutines.delay

/**
 * Late-1990s DIRECTV Setup / Settings screen displaying the read-only summary of the
 * active M3U/XMLTV playlist pair (creation & editing happen exclusively in PlaylistDialogs),
 * plus Quick Demo, Reload List, App Language, and Back to TV controls.
 */
@Composable
fun SettingsOverlay(
    config: AppConfig,
    activeLanguage: AppLanguage,
    activeTheme: AppTheme,
    availableTunerDevices: List<TunerDeviceInfo>,
    isActiveLayer: Boolean,
    isLoading: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    canDismiss: Boolean,
    canReload: Boolean,
    onLoadDemo: () -> Unit,
    onReloadList: () -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onOpenLanguageSelector: () -> Unit,
    onOpenThemeSelector: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val primaryFocusRequester = remember { FocusRequester() }

    // Automatically restore focus to Settings whenever a child popup (Playlist Manager / Language / Theme) closes
    LaunchedEffect(isActiveLayer) {
        if (isActiveLayer) {
            delay(50L)
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    val controlsEnabled = isActiveLayer && !isLoading
    val activeProfile = config.activeProfile
    val selectedTunerDevice = availableTunerDevices.firstOrNull { it.id == config.selectedTunerDeviceId }
        ?: availableTunerDevices.firstOrNull()
    val totalPlaylistCount = config.profiles.size + 1 + if (availableTunerDevices.isNotEmpty()) 1 else 0
    val activeName = when (config.activeProfileId) {
        PlaylistProfile.FIXED_DEMO_PROFILE_ID -> strings.modeDemo
        PlaylistProfile.FIXED_TUNER_PROFILE_ID -> strings.internalTunerName
        else -> activeProfile?.name?.takeIf { it.isNotBlank() } ?: when (config.m3uMode) {
            M3uSourceMode.DEMO -> strings.modeDemo
            M3uSourceMode.INTERNAL_TUNER -> strings.internalTunerName
            else -> strings.playlistNoneSelected
        }
    }

    val m3uModeLabel = when (config.m3uMode) {
        M3uSourceMode.URL -> strings.modeUrl
        M3uSourceMode.FILE -> strings.modeLocalFile
        M3uSourceMode.DEMO -> strings.modeDemo
        M3uSourceMode.INTERNAL_TUNER -> strings.internalTunerName
    }
    val m3uDetailValue = when (config.m3uMode) {
        M3uSourceMode.URL -> buildString {
            append(config.m3uUrl.ifBlank { "—" })
            if (config.m3uUsername.isNotBlank() || config.m3uPassword.isNotBlank()) {
                append("  [Auth: ${config.m3uUsername.ifBlank { "***" }}]")
            }
        }
        M3uSourceMode.FILE -> config.m3uFileName.ifBlank { config.m3uFileUri.ifBlank { strings.noFileSelected } }
        M3uSourceMode.DEMO -> strings.demoModeDescription
        M3uSourceMode.INTERNAL_TUNER -> selectedTunerDevice?.let { "${it.displayNameWithModel} • ${it.standard}" }
            ?: strings.internalTunerNoDevicesFound
    }

    val missingEpgLabel = if (config.missingEpgBehavior == MissingEpgBehavior.CHANNEL_NAME) {
        strings.missingEpgChannelNameOption
    } else {
        strings.missingEpgDummyOption
    }
    val xmltvModeLabel = if (config.m3uMode == M3uSourceMode.INTERNAL_TUNER) {
        strings.internalTunerEpgTag
    } else {
        when (config.xmltvMode) {
            XmltvSourceMode.DUMMY -> "${strings.modeDummyXmltv}  •  $missingEpgLabel"
            XmltvSourceMode.URL -> "${strings.modeXmltvUrl}  •  $missingEpgLabel"
            XmltvSourceMode.FILE -> "${strings.modeXmltvFile}  •  $missingEpgLabel"
        }
    }
    val xmltvDetailValue = if (config.m3uMode == M3uSourceMode.INTERNAL_TUNER) {
        selectedTunerDevice?.let { "${it.displayNameWithModel} (${strings.internalTunerEpgTag})" }
            ?: strings.internalTunerEpgTag
    } else {
        when (config.xmltvMode) {
            XmltvSourceMode.DUMMY -> strings.dummyXmltvDescription
            XmltvSourceMode.URL -> buildString {
                append(config.xmltvUrl.ifBlank { "—" })
                if (config.xmltvUsername.isNotBlank() || config.xmltvPassword.isNotBlank()) {
                    append("  [Auth: ${config.xmltvUsername.ifBlank { "***" }}]")
                }
            }
            XmltvSourceMode.FILE -> config.xmltvFileName.ifBlank { config.xmltvFileUri.ifBlank { strings.noXmltvFileSelected } }
        }
    }

    when (activeTheme) {
        AppTheme.SKY_UK_2000S -> {
            SkyUkSettingsOverlay(
                config = config,
                activeName = activeName,
                totalPlaylistCount = totalPlaylistCount,
                m3uModeLabel = m3uModeLabel,
                m3uDetailValue = m3uDetailValue,
                xmltvModeLabel = xmltvModeLabel,
                xmltvDetailValue = xmltvDetailValue,
                activeLanguage = activeLanguage,
                activeTheme = activeTheme,
                controlsEnabled = controlsEnabled,
                isLoading = isLoading,
                statusMessage = statusMessage,
                errorMessage = errorMessage,
                canDismiss = canDismiss,
                canReload = canReload,
                primaryFocusRequester = primaryFocusRequester,
                onLoadDemo = onLoadDemo,
                onReloadList = onReloadList,
                onOpenPlaylistManager = onOpenPlaylistManager,
                onOpenLanguageSelector = onOpenLanguageSelector,
                onOpenThemeSelector = onOpenThemeSelector,
                onDismiss = onDismiss,
                modifier = modifier,
            )
            return
        }
        AppTheme.SKY_LA_2003 -> {
            SkyLaSettingsOverlay(
                config = config,
                activeName = activeName,
                totalPlaylistCount = totalPlaylistCount,
                m3uModeLabel = m3uModeLabel,
                m3uDetailValue = m3uDetailValue,
                xmltvModeLabel = xmltvModeLabel,
                xmltvDetailValue = xmltvDetailValue,
                activeLanguage = activeLanguage,
                activeTheme = activeTheme,
                controlsEnabled = controlsEnabled,
                isLoading = isLoading,
                statusMessage = statusMessage,
                errorMessage = errorMessage,
                canDismiss = canDismiss,
                canReload = canReload,
                primaryFocusRequester = primaryFocusRequester,
                onLoadDemo = onLoadDemo,
                onReloadList = onReloadList,
                onOpenPlaylistManager = onOpenPlaylistManager,
                onOpenLanguageSelector = onOpenLanguageSelector,
                onOpenThemeSelector = onOpenThemeSelector,
                onDismiss = onDismiss,
                modifier = modifier,
            )
            return
        }
        AppTheme.DIRECTV_90S -> Unit
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xDD0D1624))
            .padding(horizontal = 36.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(RetroColors.PanelGrey)
                .directvRaisedBevel(thickness = 3.dp)
                .padding(6.dp),
        ) {
            // Classic DIRECTV Navy Header with Internet TV Neo Logo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RetroColors.DirectvNavy)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White)
                            .directvSunkenBevel(thickness = 1.5.dp)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "Internet TV Neo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column {
                        Text(
                            text = strings.settingsHeaderTitle,
                            color = RetroColors.TextWhite,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = strings.settingsHeaderSubtitle,
                            color = RetroColors.TextMutedLight,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .background(RetroColors.DirectvNavyDark)
                        .directvRaisedBevel(thickness = 1.5.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "INTERNET TV NEO  •  v1.6.0",
                        color = RetroColors.FocusGoldBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ACTIVE PLAYLIST PROFILE BAR + MANAGE PLAYLISTS BUTTON
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFA7B0BC))
                        .directvRaisedBevel(thickness = 2.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.playlistActiveLabel}: $activeName",
                            color = RetroColors.DirectvNavyDark,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.formatPlaylistSavedCount(config.profiles.size),
                            color = RetroColors.TextDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    RetroActionButton(
                        label = "${strings.managePlaylistsBtn} ($totalPlaylistCount)",
                        highlighted = true,
                        enabled = controlsEnabled,
                        onClick = onOpenPlaylistManager,
                        modifier = Modifier.focusRequester(primaryFocusRequester),
                    )
                }

                // READ-ONLY SECTION 1: ACTIVE M3U SUMMARY
                RetroSettingsSection(title = strings.sectionM3uTitle) {
                    if (activeProfile == null && !config.hasValidM3uSource()) {
                        Text(
                            text = strings.playlistEmptyMessage,
                            color = RetroColors.DirectvNavyDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        ReadOnlyInfoRow(label = m3uModeLabel, value = m3uDetailValue)
                    }
                }

                // READ-ONLY SECTION 2: ACTIVE XMLTV SUMMARY
                RetroSettingsSection(title = strings.sectionXmltvTitle) {
                    if (activeProfile == null && !config.hasValidM3uSource()) {
                        Text(
                            text = strings.dummyXmltvDescription,
                            color = RetroColors.DirectvNavyDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        ReadOnlyInfoRow(label = xmltvModeLabel, value = xmltvDetailValue)
                    }
                }

                // SECTION 3: INTERFACE THEMES (DIRECTV 90s / SKY UK 2000s)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFA7B0BC))
                        .directvRaisedBevel(thickness = 2.dp)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.themeActiveLabel}: ${activeTheme.displayName}",
                            color = RetroColors.DirectvNavyDark,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.themeDialogSubtitle,
                            color = RetroColors.TextDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    RetroActionButton(
                        label = "${strings.themeBtnPrefix}: ${activeTheme.displayName}",
                        highlighted = false,
                        enabled = controlsEnabled,
                        onClick = onOpenThemeSelector,
                    )
                }

                // Status / Error Feedback
                if (isLoading || !statusMessage.isNullOrBlank() || !errorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (!errorMessage.isNullOrBlank()) Color(0xFF8B2222)
                                else RetroColors.DirectvNavyDark
                            )
                            .directvSunkenBevel(thickness = 2.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = when {
                                isLoading -> statusMessage ?: strings.loadingPlaylistAndEpg
                                !errorMessage.isNullOrBlank() -> "${strings.errorPrefix}: $errorMessage"
                                else -> statusMessage.orEmpty()
                            },
                            color = RetroColors.TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Bottom Action Bar:
            // [Load Demo (Quick)] [Reload List] [Language: ...]   ...   [Back to TV]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RetroColors.PanelGreyDark)
                    .directvRaisedBevel(thickness = 1.5.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RetroActionButton(
                        label = strings.loadDemoQuickBtn,
                        highlighted = false,
                        enabled = controlsEnabled,
                        onClick = onLoadDemo,
                    )
                    RetroActionButton(
                        label = strings.reloadListBtn,
                        highlighted = false,
                        enabled = controlsEnabled && canReload,
                        onClick = onReloadList,
                    )
                    RetroActionButton(
                        label = "${strings.languageBtnPrefix}: ${activeLanguage.nativeName}",
                        highlighted = false,
                        enabled = controlsEnabled,
                        onClick = onOpenLanguageSelector,
                    )
                }

                if (canDismiss) {
                    RetroActionButton(
                        label = strings.backToTvBtn,
                        highlighted = false,
                        enabled = controlsEnabled,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyInfoRow(
    label: String,
    value: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFC5CDD8))
            .directvSunkenBevel(thickness = 1.5.dp)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            color = RetroColors.DirectvNavy,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = value,
            color = RetroColors.TextBlack,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SkyUkSettingsOverlay(
    config: AppConfig,
    activeName: String,
    totalPlaylistCount: Int,
    m3uModeLabel: String,
    m3uDetailValue: String,
    xmltvModeLabel: String,
    xmltvDetailValue: String,
    activeLanguage: AppLanguage,
    activeTheme: AppTheme,
    controlsEnabled: Boolean,
    isLoading: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    canDismiss: Boolean,
    canReload: Boolean,
    primaryFocusRequester: FocusRequester,
    onLoadDemo: () -> Unit,
    onReloadList: () -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onOpenLanguageSelector: () -> Unit,
    onOpenThemeSelector: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current

    SkyUkBackdrop(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. TOP SKY DIGITAL SERVICES HEADER BAR (Image 2 style)
            SkyUkHeaderBar(
                brandSubLabel = "services",
                height = 94.dp,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.settingsHeaderTitle.uppercase(),
                        color = SkyUkColors.TextWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.settingsHeaderSubtitle,
                        color = SkyUkColors.TextIceBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .background(SkyUkColors.RoyalBlueDark)
                        .border(1.5.dp, Color.White)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "INTERNET TV NEO  •  v1.6.0",
                        color = SkyUkColors.FocusYellowTop,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            // 2. CENTERED SKY DIGITAL NUMBERED SERVICES MENU + ACTIVE SOURCE SUMMARY
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 76.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Iconic Sky UK numbered royal-blue menu stack (Image 2!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, Color.White),
                ) {
                    SkySettingsMenuRow(
                        number = "1",
                        title = "${strings.managePlaylistsBtn} ($totalPlaylistCount)",
                        detail = "${strings.playlistActiveLabel}: $activeName",
                        enabled = controlsEnabled,
                        onClick = onOpenPlaylistManager,
                        modifier = Modifier.focusRequester(primaryFocusRequester),
                    )
                    SkyMenuRowDivider()
                    SkySettingsMenuRow(
                        number = "2",
                        title = strings.themeBtnPrefix,
                        detail = activeTheme.displayName,
                        enabled = controlsEnabled,
                        onClick = onOpenThemeSelector,
                    )
                    SkyMenuRowDivider()
                    SkySettingsMenuRow(
                        number = "3",
                        title = strings.languageBtnPrefix,
                        detail = activeLanguage.nativeName,
                        enabled = controlsEnabled,
                        onClick = onOpenLanguageSelector,
                    )
                    SkyMenuRowDivider()
                    SkySettingsMenuRow(
                        number = "4",
                        title = strings.reloadListBtn,
                        detail = if (canReload) m3uModeLabel else "—",
                        enabled = controlsEnabled && canReload,
                        onClick = onReloadList,
                    )
                    SkyMenuRowDivider()
                    SkySettingsMenuRow(
                        number = "5",
                        title = strings.loadDemoQuickBtn,
                        detail = strings.modeDemo,
                        enabled = controlsEnabled,
                        onClick = onLoadDemo,
                    )
                    if (canDismiss) {
                        SkyMenuRowDivider()
                        SkySettingsMenuRow(
                            number = "6",
                            title = strings.backToTvBtn,
                            detail = "",
                            enabled = controlsEnabled,
                            onClick = onDismiss,
                        )
                    }
                }

                // Read-only active M3U & XMLTV summary card in clean Sky Digital blue/white
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, Color.White)
                        .background(SkyWhiteStripBrush)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "M3U  •  $m3uModeLabel",
                                color = SkyUkColors.BannerHeaderText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = if (config.activeProfile == null && !config.hasValidM3uSource()) {
                                    strings.playlistEmptyMessage
                                } else {
                                    m3uDetailValue
                                },
                                color = SkyUkColors.FocusTextDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "XMLTV  •  $xmltvModeLabel",
                                color = SkyUkColors.BannerHeaderText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = if (config.activeProfile == null && !config.hasValidM3uSource()) {
                                    strings.dummyXmltvDescription
                                } else {
                                    xmltvDetailValue
                                },
                                color = SkyUkColors.FocusTextDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Status / Error Feedback strip
                if (isLoading || !statusMessage.isNullOrBlank() || !errorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.White)
                            .background(
                                if (!errorMessage.isNullOrBlank()) SkyUkColors.AlertRed
                                else SkyUkColors.RoyalBlueDark
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = when {
                                isLoading -> statusMessage ?: strings.loadingPlaylistAndEpg
                                !errorMessage.isNullOrBlank() -> "${strings.errorPrefix}: $errorMessage"
                                else -> statusMessage.orEmpty()
                            },
                            color = SkyUkColors.TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // 3. BOTTOM SKY DIGITAL FOOTER BAR
            SkyUkFooterBar(height = 48.dp) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = strings.skyEpgChoosePrompt,
                        color = SkyUkColors.TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    SkySelectBadge(label = strings.skyEpgSelectKey)
                }
                if (canDismiss) {
                    Text(
                        text = strings.backCloseShort,
                        color = SkyUkColors.FocusYellowTop,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SkyMenuRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(SkyUkColors.DividerWhite),
    )
}

@Composable
private fun SkySettingsMenuRow(
    number: String,
    title: String,
    detail: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled = enabled)
            .onPreviewKeyEvent { ev ->
                if (enabled && ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .then(
                when {
                    !enabled -> Modifier.background(Color(0xAA2A4580))
                    focused -> Modifier.background(SkyYellowHighlightBrush)
                    else -> Modifier.background(SkyRoyalRowBrush)
                }
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = number,
                color = when {
                    !enabled -> Color(0x88FFFFFF)
                    focused -> SkyUkColors.FocusTextDark
                    else -> SkyUkColors.TextWhite
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.width(38.dp),
            )
            Text(
                text = title.uppercase(),
                color = when {
                    !enabled -> Color(0x88FFFFFF)
                    focused -> SkyUkColors.FocusTextDark
                    else -> SkyUkColors.TextWhite
                },
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (detail.isNotBlank()) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = detail,
                color = when {
                    !enabled -> Color(0x88CBE4FF)
                    focused -> SkyUkColors.RoyalBlueDark
                    else -> SkyUkColors.TextIceBlue
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Authentic 2003 SKY Latin America (OpenTV) Settings Menu screen (faithful to Image 2).
 * Features the swirling sapphire wave backdrop, 6 rounded-square white-outlined top icon tiles,
 * split left menu with white-framed dark-navy golden focus bar & amber ring, right framed preview box,
 * bottom ⊕ / ? amber circular badges, and bottom-right brand watermark.
 */
@Composable
private fun SkyLaSettingsOverlay(
    config: AppConfig,
    activeName: String,
    totalPlaylistCount: Int,
    m3uModeLabel: String,
    m3uDetailValue: String,
    xmltvModeLabel: String,
    xmltvDetailValue: String,
    activeLanguage: AppLanguage,
    activeTheme: AppTheme,
    controlsEnabled: Boolean,
    isLoading: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    canDismiss: Boolean,
    canReload: Boolean,
    primaryFocusRequester: FocusRequester,
    onLoadDemo: () -> Unit,
    onReloadList: () -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onOpenLanguageSelector: () -> Unit,
    onOpenThemeSelector: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current

    SkyLaBackdrop(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. TOP ROW OF 6 ROUNDED-SQUARE WHITE-OUTLINED OPENTV ICONS (Image 2)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkyLaTopIconTile(SkyLaMenuIconKind.MAIL, active = false)
                SkyLaTopIconTile(SkyLaMenuIconKind.CHANNEL, active = false)
                SkyLaTopIconTile(SkyLaMenuIconKind.WRENCH, active = true)
                SkyLaTopIconTile(SkyLaMenuIconKind.HELP, active = false)
                SkyLaTopIconTile(SkyLaMenuIconKind.BRAND, active = false)
                SkyLaTopIconTile(SkyLaMenuIconKind.SATELLITE, active = false)
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 2. TWO-PANEL SPLIT: Left OpenTV Menu + Right Framed Preview Box (Image 2)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Left OpenTV Menu Panel
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxSize()
                        .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                        .background(SkyLaPanelBrush)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = strings.settingsHeaderTitle,
                        color = SkyLaColors.TextIceBlue,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    SkyLaSettingsMenuRow(
                        label = "${strings.managePlaylistsBtn} ($totalPlaylistCount)",
                        enabled = controlsEnabled,
                        onClick = onOpenPlaylistManager,
                        modifier = Modifier.focusRequester(primaryFocusRequester),
                    )
                    SkyLaSettingsMenuRow(
                        label = "${strings.themeBtnPrefix}: ${activeTheme.displayName}",
                        enabled = controlsEnabled,
                        onClick = onOpenThemeSelector,
                    )
                    SkyLaSettingsMenuRow(
                        label = "${strings.languageBtnPrefix}: ${activeLanguage.nativeName}",
                        enabled = controlsEnabled,
                        onClick = onOpenLanguageSelector,
                    )
                    SkyLaSettingsMenuRow(
                        label = strings.reloadListBtn,
                        enabled = controlsEnabled && canReload,
                        onClick = onReloadList,
                    )
                    SkyLaSettingsMenuRow(
                        label = strings.loadDemoQuickBtn,
                        enabled = controlsEnabled,
                        onClick = onLoadDemo,
                    )
                    if (canDismiss) {
                        SkyLaSettingsMenuRow(
                            label = strings.backToTvBtn,
                            enabled = controlsEnabled,
                            onClick = onDismiss,
                        )
                    }
                }

                // Right Framed Preview / Status Box (matching the PiP TV frame in Image 2)
                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxSize()
                        .directvRaisedBevel(
                            thickness = 2.5.dp,
                            lightColor = SkyLaColors.OsdBevelLight,
                            darkColor = SkyLaColors.OsdBevelDark,
                        )
                        .background(SkyLaColors.OsdNavyDeep)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(Color.White)
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.app_logo),
                                    contentDescription = "Internet TV Neo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column {
                                Text(
                                    text = "INTERNET TV NEO  •  v1.6.0",
                                    color = SkyLaColors.AmberGoldBright,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = activeTheme.displayName,
                                    color = SkyLaColors.TextIceBlue,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(SkyLaColors.OsdPanelBorder),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "M3U  •  $m3uModeLabel",
                                color = SkyLaColors.AmberGold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = if (config.activeProfile == null && !config.hasValidM3uSource()) {
                                    strings.playlistEmptyMessage
                                } else {
                                    m3uDetailValue
                                },
                                color = SkyLaColors.TextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "XMLTV  •  $xmltvModeLabel",
                                color = SkyLaColors.AmberGold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = if (config.activeProfile == null && !config.hasValidM3uSource()) {
                                    strings.dummyXmltvDescription
                                } else {
                                    xmltvDetailValue
                                },
                                color = SkyLaColors.TextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (isLoading || !statusMessage.isNullOrBlank() || !errorMessage.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, SkyLaColors.OsdPanelBorder)
                                    .background(
                                        if (!errorMessage.isNullOrBlank()) SkyLaColors.AlertRed
                                        else SkyLaColors.OsdNavySolid
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = when {
                                        isLoading -> statusMessage ?: strings.loadingPlaylistAndEpg
                                        !errorMessage.isNullOrBlank() -> "${strings.errorPrefix}: $errorMessage"
                                        else -> statusMessage.orEmpty()
                                    },
                                    color = SkyLaColors.TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Bottom inset blue bar inside right frame (matching "Canal 22" bar in Image 2)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SkyLaColors.OsdPanelBorder)
                            .background(SkyLaOsdBrush)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "${strings.playlistActiveLabel}: $activeName",
                            color = SkyLaColors.FocusTextGold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. BOTTOM FOOTER BAR: ⊕ / ? AMBER CIRCULAR BADGES + WATERMARK (Image 2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkyLaActionCircleBadge("+", size = 22.dp)
                        Text(
                            text = strings.skyLaSynopsisLabel,
                            color = SkyLaColors.FocusTextGold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkyLaActionCircleBadge("?", size = 22.dp)
                        Text(
                            text = if (canDismiss) "${strings.skyLaHelpLabel}  •  ${strings.backCloseShort}"
                            else strings.skyLaHelpLabel,
                            color = SkyLaColors.FocusTextGold,
                            fontSize = 16.sp,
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
private fun SkyLaSettingsMenuRow(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .focusable(enabled = enabled)
                .onPreviewKeyEvent { ev ->
                    if (enabled && ev.type == KeyEventType.KeyDown &&
                        (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                    ) {
                        onClick()
                        true
                    } else {
                        false
                    }
                }
                .then(
                    if (focused && enabled) {
                        Modifier
                            .background(SkyLaColors.FocusRowBg)
                            .border(1.5.dp, SkyLaColors.FocusRowBorder)
                    } else {
                        Modifier
                    }
                )
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (focused && enabled) {
                SkyLaGoldRing(size = 18.dp)
            } else {
                Spacer(modifier = Modifier.width(18.dp))
            }
            Text(
                text = label,
                color = when {
                    !enabled -> Color(0x66FFFFFF)
                    focused -> SkyLaColors.FocusTextGold
                    else -> SkyLaColors.TextWhite
                },
                fontSize = 18.sp,
                fontWeight = if (focused) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (focused && enabled) {
            Box(modifier = Modifier.padding(start = 17.dp, top = 2.dp)) {
                SkyLaTriangle(SkyLaArrowDir.DOWN, size = 11.dp, color = SkyLaColors.AmberGoldBright)
            }
        }
    }
}

@Composable
internal fun RetroSettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    when (LocalAppTheme.current) {
        AppTheme.SKY_UK_2000S -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, Color.White)
                    .background(SkyUkColors.CardSurface),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SkyRoyalRowBrush)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = title.uppercase(),
                        color = SkyUkColors.TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )
                }
                Column(modifier = Modifier.padding(12.dp)) {
                    content()
                }
            }
            return
        }
        AppTheme.SKY_LA_2003 -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                    .background(SkyLaPanelBrush),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SkyLaColors.OsdNavyDeep)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = title,
                        color = SkyLaColors.AmberGoldBright,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Column(modifier = Modifier.padding(12.dp)) {
                    content()
                }
            }
            return
        }
        AppTheme.DIRECTV_90S -> Unit
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFA7B0BC))
            .directvRaisedBevel(thickness = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF284A78))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = title,
                color = RetroColors.TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(modifier = Modifier.padding(12.dp)) {
            content()
        }
    }
}

@Composable
internal fun RetroChoiceButton(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAppTheme.current
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled = enabled)
            .onPreviewKeyEvent { ev ->
                if (enabled && ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> when {
                        !enabled -> Modifier.background(Color(0xFF5D7BB0)).border(1.dp, Color(0x88FFFFFF))
                        focused -> Modifier.background(SkyYellowHighlightBrush).border(2.dp, Color.White)
                        selected -> Modifier.background(SkyRoyalRowBrush).border(2.dp, SkyUkColors.FocusYellowTop)
                        else -> Modifier.background(Color(0xFF2255C2)).border(1.dp, Color(0xCCFFFFFF))
                    }
                    AppTheme.SKY_LA_2003 -> when {
                        !enabled -> Modifier.background(Color(0xFF17366B)).border(1.dp, Color(0x55FFFFFF))
                        focused -> Modifier.background(SkyLaColors.FocusRowBg).border(2.dp, SkyLaColors.FocusRowBorder)
                        selected -> Modifier.background(Color(0xFF0A4CA8)).border(1.5.dp, SkyLaColors.AmberGoldBright)
                        else -> Modifier.background(SkyLaColors.OsdNavyDark).border(1.dp, SkyLaColors.OsdPanelBorder)
                    }
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(
                            when {
                                !enabled -> Color(0xFF7D8590)
                                focused -> RetroColors.FocusGold
                                selected -> RetroColors.DirectvNavy
                                else -> RetroColors.PanelLightGrey
                            }
                        )
                        .then(
                            if (focused && enabled) Modifier.border(2.5.dp, RetroColors.FocusGoldBright)
                            else if (selected) Modifier.directvSunkenBevel(thickness = 2.dp)
                            else Modifier.directvRaisedBevel(thickness = 2.dp)
                        )
                }
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = if (selected) "● $label" else label,
            color = when (theme) {
                AppTheme.SKY_UK_2000S -> when {
                    !enabled -> Color(0xAAFFFFFF)
                    focused -> SkyUkColors.FocusTextDark
                    selected -> SkyUkColors.FocusYellowTop
                    else -> SkyUkColors.TextWhite
                }
                AppTheme.SKY_LA_2003 -> when {
                    !enabled -> Color(0x77FFFFFF)
                    focused -> SkyLaColors.FocusTextGold
                    selected -> SkyLaColors.AmberGoldBright
                    else -> SkyLaColors.TextWhite
                }
                AppTheme.DIRECTV_90S -> when {
                    !enabled -> RetroColors.TextDark
                    focused -> RetroColors.TextBlack
                    selected -> RetroColors.FocusGoldBright
                    else -> RetroColors.TextBlack
                }
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun RetroActionButton(
    label: String,
    highlighted: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAppTheme.current
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled = enabled)
            .onPreviewKeyEvent { ev ->
                if (enabled && ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> when {
                        !enabled -> Modifier.background(Color(0xFF5D7BB0)).border(1.dp, Color(0x88FFFFFF))
                        focused -> Modifier.background(SkyYellowHighlightBrush).border(2.dp, Color.White)
                        highlighted -> Modifier.background(SkyRoyalRowBrush).border(1.5.dp, SkyUkColors.FocusYellowTop)
                        else -> Modifier.background(Color(0xFF1647B3)).border(1.5.dp, Color.White)
                    }
                    AppTheme.SKY_LA_2003 -> when {
                        !enabled -> Modifier.background(Color(0xFF17366B)).border(1.dp, Color(0x55FFFFFF))
                        focused -> Modifier.background(SkyLaColors.FocusRowBg).border(2.dp, SkyLaColors.FocusRowBorder)
                        highlighted -> Modifier.background(Color(0xFF0A4CA8)).border(1.5.dp, SkyLaColors.AmberGoldBright)
                        else -> Modifier.background(SkyLaColors.OsdNavyDark).border(1.5.dp, SkyLaColors.OsdPanelBorder)
                    }
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(
                            when {
                                !enabled -> Color(0xFF7D8590)
                                focused -> RetroColors.FocusGold
                                highlighted -> RetroColors.DirectvNavy
                                else -> RetroColors.PanelLightGrey
                            }
                        )
                        .then(
                            if (focused && enabled) Modifier.border(2.5.dp, RetroColors.FocusGoldBright)
                            else Modifier.directvRaisedBevel(thickness = 2.dp)
                        )
                }
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 13.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = when (theme) {
                AppTheme.SKY_UK_2000S -> when {
                    !enabled -> Color(0xAAFFFFFF)
                    focused -> SkyUkColors.FocusTextDark
                    else -> SkyUkColors.TextWhite
                }
                AppTheme.SKY_LA_2003 -> when {
                    !enabled -> Color(0x77FFFFFF)
                    focused -> SkyLaColors.FocusTextGold
                    else -> SkyLaColors.TextWhite
                }
                AppTheme.DIRECTV_90S -> when {
                    !enabled -> RetroColors.TextDark
                    focused -> RetroColors.TextBlack
                    highlighted -> RetroColors.TextWhite
                    else -> RetroColors.TextBlack
                }
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun RetroTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAppTheme.current
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.InputBg
                    AppTheme.SKY_LA_2003 -> SkyLaColors.InputBg
                    AppTheme.DIRECTV_90S -> RetroColors.InputBackground
                }
            )
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> {
                        if (focused && enabled) Modifier.border(2.5.dp, SkyUkColors.FocusYellowMid)
                        else Modifier.border(1.5.dp, SkyUkColors.RoyalBlue)
                    }
                    AppTheme.SKY_LA_2003 -> {
                        if (focused && enabled) Modifier.border(2.dp, SkyLaColors.AmberGoldBright)
                        else Modifier.border(1.5.dp, SkyLaColors.OsdPanelBorder)
                    }
                    AppTheme.DIRECTV_90S -> {
                        if (focused && enabled) Modifier.border(2.5.dp, RetroColors.FocusGold)
                        else Modifier.directvSunkenBevel(thickness = 2.dp)
                    }
                }
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = if (theme == AppTheme.SKY_LA_2003) SkyLaColors.TextMutedBlue else Color(0xFF6C7684),
                fontSize = 14.sp,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusTextDark
                    AppTheme.SKY_LA_2003 -> SkyLaColors.TextWhite
                    AppTheme.DIRECTV_90S -> RetroColors.TextBlack
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            cursorBrush = SolidColor(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.RoyalBlue
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}
