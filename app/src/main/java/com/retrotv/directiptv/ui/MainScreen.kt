package com.retrotv.directiptv.ui

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.player.PlaybackStatus
import com.retrotv.directiptv.ui.components.ChannelBannerOverlay
import com.retrotv.directiptv.ui.components.DirectvEpgOverlay
import com.retrotv.directiptv.ui.components.MediaMetadataOverlay
import com.retrotv.directiptv.ui.components.PlaylistEditorDialog
import com.retrotv.directiptv.ui.components.PlaylistManagerDialog
import com.retrotv.directiptv.ui.components.RadioVisualizerOverlay
import com.retrotv.directiptv.ui.components.SettingsOverlay
import com.retrotv.directiptv.ui.components.StreamStatsDialog
import com.retrotv.directiptv.ui.components.TeletextFullscreenOverlay
import com.retrotv.directiptv.ui.components.TrackDialogItem
import com.retrotv.directiptv.ui.components.TrackSelectorDialog
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyRoyalBannerBrush
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyWhiteStripBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel

@OptIn(UnstableApi::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onPickM3uFile: () -> Unit,
    onPickXmltvFile: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = state.strings
    val appTheme = state.appTheme
    val currentChannel = state.currentChannel
    val currentProgram = currentChannel?.let { state.epgData.getCurrentProgram(it, state.nowMs) }
    val nextProgram = currentChannel?.let { state.epgData.getNextProgram(it, state.nowMs) }

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalAppTheme provides appTheme,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            // 1. Fullscreen Media3 ExoPlayer surface (handles video + subtitle rendering)
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = viewModel.playerManager.player
                        useController = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        subtitleView?.setStyle(
                            CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.argb(185, 0, 0, 0),
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                AndroidColor.BLACK,
                                null,
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        enabled = state.overlayMode == OverlayMode.NONE,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) {
                        viewModel.showBanner(expandedInfo = false)
                    },
            )

            val isSettingsStack = state.overlayMode == OverlayMode.SETTINGS ||
                state.overlayMode == OverlayMode.PLAYLIST_MANAGER ||
                state.overlayMode == OverlayMode.PLAYLIST_EDITOR ||
                state.overlayMode == OverlayMode.LANGUAGE_DIALOG ||
                state.overlayMode == OverlayMode.THEME_DIALOG

            val isBannerVisible = currentChannel != null &&
                (state.overlayMode == OverlayMode.BANNER ||
                    state.overlayMode == OverlayMode.AUDIO_DIALOG ||
                    state.overlayMode == OverlayMode.SUBTITLE_DIALOG ||
                    state.overlayMode == OverlayMode.STATS_DIALOG)

            // 1b. Radio / Audio-Only Animated Visualizer (shown when channel has audio only, no video)
            if (currentChannel != null &&
                state.playerState.isAudioOnly &&
                state.playerState.status == PlaybackStatus.PLAYING &&
                state.overlayMode != OverlayMode.TELETEXT &&
                state.overlayMode != OverlayMode.EPG &&
                !isSettingsStack
            ) {
                RadioVisualizerOverlay(
                    channel = currentChannel,
                    logoUrl = state.epgData.resolveLogoUrl(currentChannel),
                    stationName = state.playerState.mediaMetadata.station,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 1c. Track Metadata Overlay (Song, Artist, Album for MP3 / ICY / ID3 / Vorbis)
            if (currentChannel != null &&
                state.playerState.mediaMetadata.hasDisplayableInfo() &&
                state.overlayMode != OverlayMode.TELETEXT &&
                state.overlayMode != OverlayMode.EPG &&
                !isSettingsStack
            ) {
                val metadataAlign = if (appTheme == AppTheme.SKY_UK_2000S && isBannerVisible) {
                    Alignment.TopStart
                } else {
                    Alignment.BottomStart
                }
                MediaMetadataOverlay(
                    metadata = state.playerState.mediaMetadata,
                    modifier = Modifier.align(metadataAlign),
                )
            }

            // 2. Retro DIRECTV Buffering / No Signal OSD Box
            if (currentChannel != null &&
                state.overlayMode != OverlayMode.TELETEXT &&
                state.overlayMode != OverlayMode.EPG &&
                !isSettingsStack
            ) {
                when (state.playerState.status) {
                    PlaybackStatus.BUFFERING -> {
                        RetroSignalStatusBox(
                            title = strings.formatTuningTitle(currentChannel.number),
                            message = strings.formatWaitingSignal(currentChannel.name),
                            hint = strings.signalBoxHint,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    PlaybackStatus.ERROR -> {
                        RetroSignalStatusBox(
                            title = strings.formatTuningTitle(currentChannel.number),
                            statusHeading = strings.noSignalHeading,
                            message = state.playerState.errorMessage ?: strings.playbackFailedMsg,
                            reconnectingNote = if (state.playerState.isReconnecting) {
                                strings.signalReconnectingNote
                            } else null,
                            hint = strings.signalBoxHint,
                            isError = true,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> Unit
                }
            }

            // 3. Numeric Channel Entry OSD (when pressing 0-9 on remote)
            if (state.channelDigitBuffer.isNotEmpty()) {
                if (appTheme == AppTheme.SKY_UK_2000S) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 28.dp, end = 42.dp)
                            .border(2.dp, Color.White)
                            .background(SkyRoyalBannerBrush)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = state.channelDigitBuffer,
                            color = SkyUkColors.FocusYellowTop,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 28.dp, end = 42.dp)
                            .background(RetroColors.DirectvNavy)
                            .directvRaisedBevel(thickness = 2.dp)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "${strings.channelPrefix} ${state.channelDigitBuffer}",
                            color = RetroColors.FocusGoldBright,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }

            // 4. Themed Channel Banner Overlay (DIRECTV 90s top banner / SKY UK 2000s bottom Search & Scan banner)
            if (isBannerVisible) {
                ChannelBannerOverlay(
                    channel = currentChannel!!,
                    logoUrl = state.epgData.resolveLogoUrl(currentChannel),
                    program = currentProgram,
                    nextProgram = nextProgram,
                    nowMs = state.nowMs,
                    audioLanguageLabel = state.playerState.currentAudioLanguageLabel,
                    subtitlesEnabled = state.playerState.subtitlesEnabled,
                    hasTeletext = state.teletextState.hasTeletext,
                    focusedIconIndex = state.focusedBannerIconIndex,
                    isInfoExpanded = state.isInfoExpanded && state.overlayMode == OverlayMode.BANNER,
                    onIconClick = { idx -> viewModel.activateBannerIcon(idx) },
                    modifier = Modifier.align(
                        if (appTheme == AppTheme.SKY_UK_2000S) Alignment.BottomCenter else Alignment.TopCenter
                    ),
                )
            }

            // 4b. Stream Statistics Popup (triggered by the Stream Stats icon)
            if (currentChannel != null && state.overlayMode == OverlayMode.STATS_DIALOG) {
                val statsScrollState = rememberScrollState()
                LaunchedEffect(viewModel) {
                    viewModel.statsScrollEvents.collect { delta ->
                        val target = (statsScrollState.value + delta).coerceIn(0, statsScrollState.maxValue)
                        statsScrollState.animateScrollTo(target)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x88000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    StreamStatsDialog(
                        channel = currentChannel,
                        stats = state.playerState.streamStats,
                        scrollState = statsScrollState,
                        onDismiss = { viewModel.closeSubDialogToBanner() },
                    )
                }
            }

            // 5. Audio Language Selector Popup (Icon 2)
            if (state.overlayMode == OverlayMode.AUDIO_DIALOG) {
                val audioItems = state.playerState.audioTracks.map {
                    TrackDialogItem(label = it.label, isCurrentlyActive = it.isSelected)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackSelectorDialog(
                        title = strings.audioDialogTitle,
                        subtitle = strings.formatChannelSubtitle(currentChannel?.number, currentChannel?.name.orEmpty()),
                        items = audioItems,
                        emptyMessage = strings.audioDialogEmpty,
                        focusedIndex = state.focusedDialogIndex,
                        onSelectIndex = { idx -> viewModel.selectAudioAt(idx) },
                        onDismiss = { viewModel.closeSubDialogToBanner() },
                    )
                }
            }

            // 6. Subtitle Language Selector Popup (Icon 3, includes "Off")
            if (state.overlayMode == OverlayMode.SUBTITLE_DIALOG) {
                val subtitleItems = state.playerState.subtitleTracks.map {
                    TrackDialogItem(label = it.label, isCurrentlyActive = it.isSelected)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackSelectorDialog(
                        title = strings.subtitleDialogTitle,
                        subtitle = strings.subtitleDialogSubtitle,
                        items = subtitleItems,
                        emptyMessage = strings.subtitleDialogEmpty,
                        focusedIndex = state.focusedDialogIndex,
                        onSelectIndex = { idx -> viewModel.selectSubtitleAt(idx) },
                        onDismiss = { viewModel.closeSubDialogToBanner() },
                    )
                }
            }

            // 6b. Fullscreen DVB Teletext Viewer (Icon 5 — between Subtitles and EPG)
            if (state.overlayMode == OverlayMode.TELETEXT) {
                TeletextFullscreenOverlay(
                    snapshot = state.teletextState,
                    focusedToolbarIndex = state.focusedTeletextToolbarIndex,
                    isKeypadOpen = state.isTeletextKeypadOpen,
                    focusedKeypadIndex = state.focusedTeletextKeypadIndex,
                    onToolbarAction = { action -> viewModel.executeTeletextToolbarAction(action) },
                    onKeypadDigitClick = { digit -> viewModel.onTeletextKeypadDigit(digit) },
                    onCloseKeypad = { viewModel.closeTeletextKeypad() },
                )
            }

            // 7. Themed EPG Overlay (DIRECTV 90s / SKY UK 2000s)
            if (state.overlayMode == OverlayMode.EPG) {
                DirectvEpgOverlay(
                    channels = state.channels,
                    epgData = state.epgData,
                    nowMs = state.nowMs,
                    windowStartMs = state.epgWindowStartMs,
                    focusedChannelIndex = state.epgFocusedChannelIndex,
                    focusedTimeCursorMs = state.epgFocusedTimeCursorMs,
                    activeChannelIndex = state.currentChannelIndex,
                    onTuneChannel = { idx -> viewModel.tuneToChannelIndex(idx, showBanner = true) },
                    onCellClick = { chIdx, startMs -> viewModel.focusEpgCell(chIdx, startMs) },
                    onPageUp = { viewModel.epgPageStep(-8) },
                    onPageDown = { viewModel.epgPageStep(8) },
                    onPlus24Hours = { viewModel.epgShiftHours(24) },
                    onMinus24Hours = { viewModel.epgShiftHours(-24) },
                )
            }

            // 8. Themed Settings Overlay (Icon 7)
            if (isSettingsStack) {
                val canReload = state.config.hasValidM3uSource()
                SettingsOverlay(
                    config = state.config,
                    activeLanguage = state.appLanguage,
                    activeTheme = state.appTheme,
                    isActiveLayer = state.overlayMode == OverlayMode.SETTINGS,
                    isLoading = state.isLoadingContent,
                    statusMessage = state.statusMessage,
                    errorMessage = state.errorMessage,
                    canDismiss = state.channels.isNotEmpty(),
                    canReload = canReload,
                    onLoadDemo = { viewModel.loadDemoQuick() },
                    onReloadList = { viewModel.reloadCurrentList() },
                    onOpenPlaylistManager = { viewModel.openPlaylistManager() },
                    onOpenLanguageSelector = { viewModel.openLanguageDialog() },
                    onOpenThemeSelector = { viewModel.openThemeDialog() },
                    onDismiss = { viewModel.dismissSettings() },
                )
            }

            // 8b. Multi-Playlist Manager Popup (Create / Edit / Delete / Select M3U+XMLTV pair)
            if (state.overlayMode == OverlayMode.PLAYLIST_MANAGER ||
                state.overlayMode == OverlayMode.PLAYLIST_EDITOR
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    PlaylistManagerDialog(
                        profiles = state.config.profiles,
                        activeProfileId = state.config.activeProfileId,
                        isActiveLayer = state.overlayMode == OverlayMode.PLAYLIST_MANAGER,
                        isLoading = state.isLoadingContent,
                        onSelectProfile = { id -> viewModel.selectPlaylistProfile(id) },
                        onCreateNew = { viewModel.openCreatePlaylistDialog() },
                        onEditProfile = { prof -> viewModel.openEditPlaylistDialog(prof) },
                        onDeleteProfile = { id -> viewModel.deletePlaylistProfile(id) },
                        onDismiss = { viewModel.closePlaylistManager() },
                    )
                }
            }

            // 8c. Create / Edit Playlist Profile Popup (includes optional URL Username & Password)
            if (state.overlayMode == OverlayMode.PLAYLIST_EDITOR && state.editingProfile != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    PlaylistEditorDialog(
                        profile = state.editingProfile!!,
                        isCreatingNew = state.isCreatingNewProfile,
                        errorMessage = state.editorErrorMessage,
                        isLoading = state.isLoadingContent,
                        onUpdateProfile = { viewModel.updateEditingProfile(it) },
                        onPickM3uFile = onPickM3uFile,
                        onPickXmltvFile = onPickXmltvFile,
                        onSaveAndUse = { viewModel.saveEditingProfile(activateImmediately = true) },
                        onSaveOnly = { viewModel.saveEditingProfile(activateImmediately = false) },
                        onCancel = { viewModel.closePlaylistEditor() },
                    )
                }
            }

            // 9. App Language Selector Popup (10 supported languages)
            if (state.overlayMode == OverlayMode.LANGUAGE_DIALOG) {
                val languageItems = AppLanguage.entries.map { lang ->
                    TrackDialogItem(
                        label = lang.nativeName,
                        isCurrentlyActive = lang == state.appLanguage,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x88000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackSelectorDialog(
                        title = strings.languageDialogTitle,
                        subtitle = strings.languageDialogSubtitle,
                        items = languageItems,
                        emptyMessage = "",
                        focusedIndex = state.focusedDialogIndex,
                        onSelectIndex = { idx -> viewModel.selectLanguageAt(idx) },
                        onDismiss = { viewModel.closeLanguageDialog() },
                    )
                }
            }

            // 10. Theme Selector Popup (DIRECTV 90s / SKY UK 2000s)
            if (state.overlayMode == OverlayMode.THEME_DIALOG) {
                val themeItems = AppTheme.entries.map { theme ->
                    TrackDialogItem(
                        label = theme.displayName,
                        isCurrentlyActive = theme == state.appTheme,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x88000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackSelectorDialog(
                        title = strings.themeDialogTitle,
                        subtitle = strings.themeDialogSubtitle,
                        items = themeItems,
                        emptyMessage = "",
                        focusedIndex = state.focusedDialogIndex,
                        onSelectIndex = { idx -> viewModel.selectThemeAt(idx) },
                        onDismiss = { viewModel.closeThemeDialog() },
                    )
                }
            }
        }
    }
}

@Composable
private fun RetroSignalStatusBox(
    title: String,
    message: String,
    hint: String,
    statusHeading: String? = null,
    reconnectingNote: String? = null,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val appTheme = LocalAppTheme.current
    if (appTheme == AppTheme.SKY_UK_2000S) {
        Column(
            modifier = modifier
                .width(580.dp)
                .border(2.dp, Color.White)
                .background(SkyUkColors.RoyalBlueDark),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isError) SkyUkColors.AlertRed else SkyUkColors.HeaderBlueMid
                    )
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    text = title.uppercase(),
                    color = SkyUkColors.TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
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
                    .background(SkyRoyalBannerBrush)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                if (!statusHeading.isNullOrBlank()) {
                    Text(
                        text = statusHeading.uppercase(),
                        color = SkyUkColors.FocusYellowTop,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = message,
                    color = SkyUkColors.TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!reconnectingNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = reconnectingNote,
                        color = SkyUkColors.TextIceBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SkyWhiteStripBrush)
                    .padding(horizontal = 18.dp, vertical = 7.dp),
            ) {
                Text(
                    text = hint,
                    color = SkyUkColors.BannerHeaderText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .width(560.dp)
            .background(RetroColors.PanelGrey)
            .directvRaisedBevel(thickness = 2.5.dp)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isError) Color(0xFF8B1E1E) else RetroColors.DirectvNavy)
                .padding(horizontal = 16.dp, vertical = 7.dp),
        ) {
            Text(
                text = title,
                color = RetroColors.FocusGoldBright,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            if (!statusHeading.isNullOrBlank()) {
                Text(
                    text = statusHeading,
                    color = Color(0xFF8B1616),
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = message,
                color = RetroColors.TextBlack,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (!reconnectingNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = reconnectingNote,
                    color = RetroColors.DirectvNavyDark,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = hint,
                color = RetroColors.TextDark,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
