package com.retrotv.directiptv.ui

import android.graphics.Color as AndroidColor
import android.media.tv.TvInputManager
import android.media.tv.TvTrackInfo
import android.media.tv.TvView
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.AudioTrackOption
import com.retrotv.directiptv.model.AudioTrackStatsInfo
import com.retrotv.directiptv.model.SubtitleTrackOption
import com.retrotv.directiptv.model.SubtitleTrackStatsInfo
import com.retrotv.directiptv.player.PlaybackStatus
import com.retrotv.directiptv.tuner.DvbFrequencyCatalog
import com.retrotv.directiptv.ui.components.ChannelBannerOverlay
import com.retrotv.directiptv.ui.components.DeleteFrequencyConfirmDialog
import com.retrotv.directiptv.ui.components.DeletePlaylistConfirmDialog
import com.retrotv.directiptv.ui.components.DirectvEpgOverlay
import com.retrotv.directiptv.ui.components.InternalTunerEditorDialog
import com.retrotv.directiptv.ui.components.MediaMetadataOverlay
import com.retrotv.directiptv.ui.components.PlaylistEditorDialog
import com.retrotv.directiptv.ui.components.PlaylistManagerDialog
import com.retrotv.directiptv.ui.components.RadioVisualizerOverlay
import com.retrotv.directiptv.ui.components.SettingsOverlay
import com.retrotv.directiptv.ui.components.StreamStatsDialog
import com.retrotv.directiptv.ui.components.TeletextFullscreenOverlay
import com.retrotv.directiptv.ui.components.TrackDialogItem
import com.retrotv.directiptv.ui.components.TrackSelectorDialog
import com.retrotv.directiptv.ui.components.TunerFrequencyChannelsDialog
import com.retrotv.directiptv.ui.components.TunerFrequencyEditorDialog
import com.retrotv.directiptv.ui.components.TunerFrequencyListDialog
import com.retrotv.directiptv.ui.components.TunerScanProgressDialog
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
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
    onOpenNativeTunerSetup: () -> Unit = {},
    onLaunchDvbDriver: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.dvbDriverConnectRequests.collect {
            onLaunchDvbDriver()
        }
    }
    val strings = state.strings
    val appTheme = state.appTheme
    val currentChannel = state.currentChannel
    val currentProgram = currentChannel?.let { state.epgData.getCurrentProgram(it, state.nowMs) }
    val nextProgram = currentChannel?.let { state.epgData.getNextProgram(it, state.nowMs) }

    val layoutDir = if (state.appLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalAppTheme provides appTheme,
        LocalLayoutDirection provides layoutDir,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            // 1. Fullscreen Playback Surface:
            //    Native Android TV TvView for hardware DVB/ISDB-T/ATSC tuner channels,
            //    or Media3 ExoPlayer PlayerView for IPTV / Demo channels.
            val useTvView = currentChannel?.isTunerChannel == true &&
                !currentChannel.tunerParams?.tunerInputId.isNullOrBlank() &&
                !currentChannel.tunerParams?.tvChannelUri.isNullOrBlank()

            if (useTvView) {
                val tvInputId = currentChannel!!.tunerParams!!.tunerInputId!!
                val tvChannelUri = currentChannel.tunerParams!!.tvChannelUri!!
                var tvViewRef by remember { mutableStateOf<TvView?>(null) }

                DisposableEffect(viewModel.playerManager) {
                    viewModel.playerManager.onTunerTrackSelected = { isSubtitle, trackId ->
                        val tv = tvViewRef
                        if (tv != null) {
                            if (isSubtitle) {
                                tv.setCaptionEnabled(trackId != null)
                                tv.selectTrack(TvTrackInfo.TYPE_SUBTITLE, trackId)
                            } else {
                                tv.selectTrack(TvTrackInfo.TYPE_AUDIO, trackId)
                            }
                        }
                    }
                    onDispose {
                        viewModel.playerManager.onTunerTrackSelected = null
                        runCatching { tvViewRef?.reset() }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        TvView(ctx).apply {
                            isFocusable = false
                            isFocusableInTouchMode = false
                            keepScreenOn = true
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setCallback(object : TvView.TvInputCallback() {
                                override fun onConnectionFailed(inputId: String?) {
                                    viewModel.playerManager.onTvViewVideoUnavailable(
                                        reasonMessage = strings.signalNetworkErrorReason,
                                        isBuffering = false,
                                    )
                                }

                                override fun onDisconnected(inputId: String?) {
                                    viewModel.playerManager.onTvViewVideoUnavailable(
                                        reasonMessage = strings.signalStreamEndedReason,
                                        isBuffering = false,
                                    )
                                }

                                override fun onVideoAvailable(inputId: String?) {
                                    viewModel.playerManager.onTvViewVideoAvailable()
                                }

                                override fun onVideoUnavailable(inputId: String?, reason: Int) {
                                    val buffering = reason == TvInputManager.VIDEO_UNAVAILABLE_REASON_TUNING ||
                                        reason == TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING
                                    val msg = when (reason) {
                                        TvInputManager.VIDEO_UNAVAILABLE_REASON_WEAK_SIGNAL -> strings.signalNetworkErrorReason
                                        else -> strings.playbackFailedMsg
                                    }
                                    viewModel.playerManager.onTvViewVideoUnavailable(
                                        reasonMessage = msg,
                                        isBuffering = buffering,
                                    )
                                }

                                override fun onVideoSizeChanged(inputId: String?, width: Int, height: Int) {
                                    viewModel.playerManager.onTvViewVideoSizeChanged(width, height)
                                }

                                override fun onTracksChanged(inputId: String?, tracks: MutableList<TvTrackInfo>?) {
                                    syncTvViewTracks(this@apply, tracks.orEmpty(), viewModel, strings)
                                }

                                override fun onTrackSelected(inputId: String?, type: Int, trackId: String?) {
                                    val audio = runCatching { getTracks(TvTrackInfo.TYPE_AUDIO) }.getOrNull().orEmpty()
                                    val subs = runCatching { getTracks(TvTrackInfo.TYPE_SUBTITLE) }.getOrNull().orEmpty()
                                    syncTvViewTracks(this@apply, audio + subs, viewModel, strings)
                                }
                            })
                            tvViewRef = this
                        }
                    },
                    update = { tvView ->
                        tvViewRef = tvView
                        val key = "$tvInputId|$tvChannelUri"
                        if (tvView.tag != key) {
                            tvView.tag = key
                            runCatching { tvView.tune(tvInputId, Uri.parse(tvChannelUri)) }
                                .onFailure {
                                    viewModel.playerManager.onTvViewVideoUnavailable(
                                        reasonMessage = it.message ?: strings.playbackFailedMsg,
                                        isBuffering = false,
                                    )
                                }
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
            } else {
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
            }

            val isTunerSubModal = state.overlayMode == OverlayMode.TUNER_EDITOR ||
                state.overlayMode == OverlayMode.TUNER_COUNTRY_PICKER ||
                state.overlayMode == OverlayMode.TUNER_SCANNING ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_LIST ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_EDITOR ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_DELETE_CONFIRM ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_CHANNELS

            val isSettingsStack = state.overlayMode == OverlayMode.SETTINGS ||
                state.overlayMode == OverlayMode.PLAYLIST_MANAGER ||
                state.overlayMode == OverlayMode.PLAYLIST_EDITOR ||
                state.overlayMode == OverlayMode.PLAYLIST_DELETE_CONFIRM ||
                isTunerSubModal ||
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
                val metadataAlign = if (appTheme != AppTheme.DIRECTV_90S && isBannerVisible) {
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
                when (appTheme) {
                    AppTheme.SKY_UK_2000S -> {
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
                    }
                    AppTheme.SKY_LA_2003 -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 24.dp, end = 48.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                text = state.channelDigitBuffer,
                                style = TextStyle(
                                    color = SkyLaColors.AmberGoldBright,
                                    fontSize = 54.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    shadow = Shadow(
                                        color = Color(0xDD000000),
                                        offset = Offset(3f, 3f),
                                        blurRadius = 6f,
                                    ),
                                ),
                            )
                        }
                    }
                    AppTheme.DIRECTV_90S -> {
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
            }

            // 3b. Floating Top-Right Amber-Gold Channel Number + Name for SKY Latin America 2003 (Video style)
            if (appTheme == AppTheme.SKY_LA_2003 &&
                isBannerVisible &&
                state.channelDigitBuffer.isEmpty()
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 22.dp, end = 48.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = currentChannel!!.number.toString(),
                        style = TextStyle(
                            color = SkyLaColors.AmberGoldBright,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.ExtraBold,
                            shadow = Shadow(
                                color = Color(0xDD000000),
                                offset = Offset(3f, 3f),
                                blurRadius = 6f,
                            ),
                        ),
                    )
                    Text(
                        text = currentChannel.name,
                        style = TextStyle(
                            color = SkyLaColors.AmberGold,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(
                                color = Color(0xDD000000),
                                offset = Offset(2f, 2f),
                                blurRadius = 4f,
                            ),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 4. Themed Channel Banner Overlay (DIRECTV 90s top / SKY UK & SKY LA bottom)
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
                        if (appTheme == AppTheme.DIRECTV_90S) Alignment.TopCenter else Alignment.BottomCenter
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
                    availableTunerDevices = state.availableTunerDevices,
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

            // 8b. Multi-Playlist Manager Popup (Fixed Demo, Fixed Internal Tuner if hardware present, + User Playlists)
            if (state.overlayMode == OverlayMode.PLAYLIST_MANAGER ||
                state.overlayMode == OverlayMode.PLAYLIST_EDITOR ||
                state.overlayMode == OverlayMode.PLAYLIST_DELETE_CONFIRM ||
                isTunerSubModal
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
                        availableTunerDevices = state.availableTunerDevices,
                        selectedTunerDeviceId = state.config.selectedTunerDeviceId,
                        isActiveLayer = state.overlayMode == OverlayMode.PLAYLIST_MANAGER,
                        isLoading = state.isLoadingContent,
                        onSelectProfile = { id -> viewModel.selectPlaylistProfile(id) },
                        onCreateNew = { viewModel.openCreatePlaylistDialog() },
                        onEditProfile = { prof -> viewModel.openEditPlaylistDialog(prof) },
                        onEditInternalTuner = { viewModel.openInternalTunerEditor() },
                        onRequestDeleteProfile = { prof -> viewModel.requestDeletePlaylist(prof) },
                        onDismiss = { viewModel.closePlaylistManager() },
                    )
                }
            }

            // 8c. Create / Edit Playlist Profile Popup (URL & Local File only; optional URL Username & Password)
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

            // 8d. Delete Playlist Confirmation Popup
            if (state.overlayMode == OverlayMode.PLAYLIST_DELETE_CONFIRM && state.pendingDeleteProfile != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    DeletePlaylistConfirmDialog(
                        profile = state.pendingDeleteProfile!!,
                        onConfirmDelete = { viewModel.confirmDeletePlaylist() },
                        onCancel = { viewModel.cancelDeletePlaylist() },
                    )
                }
            }

            // 8e. Internal Tuner Device Picker Popup (3 buttons per device: Use, Tune, Frequency List)
            if (isTunerSubModal) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    InternalTunerEditorDialog(
                        devices = state.availableTunerDevices,
                        selectedDeviceId = state.config.selectedTunerDeviceId,
                        isActiveLayer = state.overlayMode == OverlayMode.TUNER_EDITOR,
                        errorMessage = state.editorErrorMessage,
                        isLoading = state.isLoadingContent,
                        onUseDevice = { id -> viewModel.useTunerDeviceNow(id) },
                        onTuneDevice = { id -> viewModel.openTunerCountryPicker(id) },
                        onOpenFrequencyList = { id -> viewModel.openTunerFrequencyList(id) },
                        onRefreshDevices = { viewModel.refreshTunerDevices() },
                        onCancel = { viewModel.closeInternalTunerEditor() },
                    )
                }
            }

            // 8f. Country Selector Popup for DVB/ISDB-T/ATSC RF Frequency Scan
            if (state.overlayMode == OverlayMode.TUNER_COUNTRY_PICKER) {
                val countryItems = DvbFrequencyCatalog.COUNTRIES.map { c ->
                    TrackDialogItem(label = c.displayName, isCurrentlyActive = false)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xBB000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackSelectorDialog(
                        title = strings.tunerCountryPickerTitle,
                        subtitle = strings.tunerCountryPickerSubtitle,
                        items = countryItems,
                        emptyMessage = "",
                        focusedIndex = state.focusedDialogIndex,
                        onSelectIndex = { idx -> viewModel.startTunerCountryScan(idx) },
                        onDismiss = { viewModel.closeTunerCountryPicker() },
                    )
                }
            }

            // 8g. Live RF Frequency Scan Progress Popup
            if (state.overlayMode == OverlayMode.TUNER_SCANNING) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xBB000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TunerScanProgressDialog(
                        scanState = state.tunerScanState,
                        onStopOrClose = { viewModel.stopOrCloseTunerScan() },
                        onOpenNativeTvSetup = onOpenNativeTunerSetup,
                    )
                }
            }

            // 8h. Frequency List Popup (physical tuner: RF frequencies + Channels/Edit/Delete/Add; virtual LiveTV tuner: read-only channels)
            if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_LIST ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_EDITOR ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_DELETE_CONFIRM ||
                state.overlayMode == OverlayMode.TUNER_FREQUENCY_CHANNELS
            ) {
                val targetDevice = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId }
                if (targetDevice != null) {
                    val deviceFreqs = state.config.tunerFrequencies.filter { it.deviceId == targetDevice.id }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xBB000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        TunerFrequencyListDialog(
                            device = targetDevice,
                            frequencies = deviceFreqs,
                            virtualChannelNames = state.virtualTunerChannelNames,
                            isActiveLayer = state.overlayMode == OverlayMode.TUNER_FREQUENCY_LIST,
                            onAddManual = { viewModel.openAddManualFrequency() },
                            onOpenChannels = { entry -> viewModel.openFrequencyChannels(entry) },
                            onEditFrequency = { entry -> viewModel.openEditFrequency(entry) },
                            onRequestDeleteFrequency = { entry -> viewModel.requestDeleteFrequency(entry) },
                            onDismiss = { viewModel.closeTunerFrequencyList() },
                        )
                    }
                }
            }

            // 8i. Manual Add / Edit RF Frequency Popup (Frequency required; Symbol Rate & FEC optional)
            if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_EDITOR) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TunerFrequencyEditorDialog(
                        isEditing = state.editingFrequencyId != null,
                        frequencyText = state.editingFrequencyRaw,
                        symbolRateText = state.editingSymbolRateRaw,
                        fecText = state.editingFecRaw,
                        errorMessage = state.editorErrorMessage,
                        onFieldsChanged = { f, sr, fec -> viewModel.updateEditingFrequencyFields(f, sr, fec) },
                        onSave = { viewModel.saveEditingFrequency() },
                        onCancel = { viewModel.closeTunerFrequencyEditor() },
                    )
                }
            }

            // 8j. Delete Frequency Confirmation Popup
            if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_DELETE_CONFIRM && state.pendingDeleteFrequency != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    DeleteFrequencyConfirmDialog(
                        entry = state.pendingDeleteFrequency!!,
                        onConfirmDelete = { viewModel.confirmDeleteFrequency() },
                        onCancel = { viewModel.cancelDeleteFrequency() },
                    )
                }
            }

            // 8k. Channels on Frequency Popup (triggered by "Canais" button on a physical frequency row)
            if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_CHANNELS && state.viewingFrequencyEntry != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    TunerFrequencyChannelsDialog(
                        entry = state.viewingFrequencyEntry!!,
                        channels = state.viewingFrequencyChannels,
                        onDismiss = { viewModel.closeFrequencyChannels() },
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
    if (appTheme == AppTheme.SKY_LA_2003) {
        // Authentic SKY Latin America 2003 OpenTV centered deep-blue system message box (Image 1)
        Column(
            modifier = modifier
                .width(600.dp)
                .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                .background(SkyLaOsdBrush)
                .padding(horizontal = 28.dp, vertical = 22.dp),
        ) {
            Text(
                text = if (!statusHeading.isNullOrBlank()) "$statusHeading  ($title)" else title,
                color = SkyLaColors.AmberGoldBright,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                color = SkyLaColors.TextWhite,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 25.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (!reconnectingNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = reconnectingNote,
                    color = SkyLaColors.TextIceBlue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = hint,
                color = SkyLaColors.TextMutedBlue,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        return
    }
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

private fun syncTvViewTracks(
    tvView: TvView,
    tracks: List<TvTrackInfo>,
    viewModel: MainViewModel,
    strings: com.retrotv.directiptv.i18n.AppStrings,
) {
    val selectedAudioId = runCatching { tvView.getSelectedTrack(TvTrackInfo.TYPE_AUDIO) }.getOrNull()
    val selectedSubId = runCatching { tvView.getSelectedTrack(TvTrackInfo.TYPE_SUBTITLE) }.getOrNull()

    val audioOptions = mutableListOf<AudioTrackOption>()
    val audioStats = mutableListOf<AudioTrackStatsInfo>()
    val subtitleOptions = mutableListOf<SubtitleTrackOption>()
    val subtitleStats = mutableListOf<SubtitleTrackStatsInfo>()

    subtitleOptions.add(
        SubtitleTrackOption(
            groupIndex = -1,
            trackIndex = -1,
            label = strings.subtitleOffOption,
            languageCode = null,
            isSelected = selectedSubId.isNullOrBlank(),
            isOff = true,
            tvTrackId = null,
        )
    )

    tracks.forEachIndexed { idx, info ->
        val lang = info.language?.trim().orEmpty()
        val langLabel = if (lang.isNotBlank()) {
            java.util.Locale.forLanguageTag(lang).displayLanguage.replaceFirstChar { it.uppercase() }.ifBlank { lang }
        } else ""
        when (info.type) {
            TvTrackInfo.TYPE_AUDIO -> {
                val chSuffix = when (info.audioChannelCount) {
                    1 -> strings.monoSuffix
                    2 -> strings.stereoSuffix
                    in 3..16 -> " (${info.audioChannelCount}.0)"
                    else -> ""
                }
                val label = (langLabel.ifBlank { "${strings.audioTrackFallback} ${audioOptions.size + 1}" }) + chSuffix
                val isSel = info.id == selectedAudioId || (selectedAudioId == null && audioOptions.isEmpty())
                audioOptions.add(
                    AudioTrackOption(
                        groupIndex = 0,
                        trackIndex = idx,
                        label = label,
                        languageCode = lang.ifBlank { null },
                        isSelected = isSel,
                        tvTrackId = info.id,
                    )
                )
                audioStats.add(
                    AudioTrackStatsInfo(
                        name = label,
                        codec = "Broadcast Audio",
                        language = langLabel.ifBlank { strings.statsUnavailable },
                        channels = if (info.audioChannelCount > 0) "${info.audioChannelCount} ch" else "",
                        bitrateBps = -1,
                        isSelected = isSel,
                    )
                )
            }
            TvTrackInfo.TYPE_SUBTITLE -> {
                val label = langLabel.ifBlank { "${strings.subtitleTrackFallback} ${subtitleOptions.size}" }
                val isSel = !selectedSubId.isNullOrBlank() && info.id == selectedSubId
                subtitleOptions.add(
                    SubtitleTrackOption(
                        groupIndex = 0,
                        trackIndex = idx,
                        label = label,
                        languageCode = lang.ifBlank { null },
                        isSelected = isSel,
                        isOff = false,
                        tvTrackId = info.id,
                    )
                )
                subtitleStats.add(
                    SubtitleTrackStatsInfo(
                        name = label,
                        language = langLabel.ifBlank { strings.statsUnavailable },
                        format = "DVB / Closed Captions",
                        charset = "UTF-8",
                        isSelected = isSel,
                    )
                )
            }
        }
    }

    val activeAudioLabel = audioOptions.firstOrNull { it.isSelected }?.label ?: strings.defaultAudioLabel
    val subtitlesEnabled = !selectedSubId.isNullOrBlank() && subtitleOptions.any { !it.isOff && it.isSelected }

    viewModel.playerManager.onTvViewTracksUpdated(
        audioOptions = audioOptions,
        subtitleOptions = subtitleOptions,
        audioStats = audioStats,
        subtitleStats = subtitleStats,
        activeAudioLabel = activeAudioLabel,
        subtitlesEnabled = subtitlesEnabled,
    )
}
