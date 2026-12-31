package com.retrotv.directiptv.ui

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.retrotv.directiptv.player.PlaybackStatus
import com.retrotv.directiptv.ui.components.ChannelBannerOverlay
import com.retrotv.directiptv.ui.components.DirectvEpgOverlay
import com.retrotv.directiptv.ui.components.SettingsOverlay
import com.retrotv.directiptv.ui.components.TrackDialogItem
import com.retrotv.directiptv.ui.components.TrackSelectorDialog
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.directvRaisedBevel

@OptIn(UnstableApi::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onPickM3uFile: () -> Unit,
    onPickXmltvFile: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentChannel = state.currentChannel
    val currentProgram = currentChannel?.let { state.epgData.getCurrentProgram(it, state.nowMs) }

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
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                ) {
                    if (state.overlayMode == OverlayMode.NONE) {
                        viewModel.showBanner(expandedInfo = false)
                    }
                },
        )

        // 2. Retro DIRECTV Buffering / No Signal OSD Box (shown when tuning or on stream error)
        if (currentChannel != null && state.overlayMode != OverlayMode.EPG && state.overlayMode != OverlayMode.SETTINGS) {
            when (state.playerState.status) {
                PlaybackStatus.BUFFERING -> {
                    RetroSignalStatusBox(
                        title = "SINTONIZANDO CANAL ${currentChannel.number}",
                        message = "Aguardando sinal digital de ${currentChannel.name}...",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                PlaybackStatus.ERROR -> {
                    RetroSignalStatusBox(
                        title = "SINAL INDISPONÍVEL — Ca ${currentChannel.number}",
                        message = state.playerState.errorMessage
                            ?: "Não foi possível reproduzir este canal. Use ▲/▼ para mudar de canal.",
                        isError = true,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> Unit
            }
        }

        // 3. Classic DIRECTV Numeric Channel Entry OSD (when pressing 0-9 on remote)
        if (state.channelDigitBuffer.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 28.dp, end = 42.dp)
                    .background(RetroColors.DirectvNavy)
                    .directvRaisedBevel(thickness = 2.dp)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "Ca ${state.channelDigitBuffer}",
                    color = RetroColors.FocusGoldBright,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        // 4. DIRECTV Channel Banner Overlay (Image 1 & Image 2)
        if (currentChannel != null &&
            (state.overlayMode == OverlayMode.BANNER ||
                state.overlayMode == OverlayMode.AUDIO_DIALOG ||
                state.overlayMode == OverlayMode.SUBTITLE_DIALOG)
        ) {
            ChannelBannerOverlay(
                channel = currentChannel,
                logoUrl = state.epgData.resolveLogoUrl(currentChannel),
                program = currentProgram,
                nowMs = state.nowMs,
                audioLanguageLabel = state.playerState.currentAudioLanguageLabel,
                subtitlesEnabled = state.playerState.subtitlesEnabled,
                focusedIconIndex = state.focusedBannerIconIndex,
                isInfoExpanded = state.isInfoExpanded && state.overlayMode == OverlayMode.BANNER,
                onIconClick = { idx -> viewModel.activateBannerIcon(idx) },
                modifier = Modifier.align(Alignment.TopCenter),
            )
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
                    title = "IDIOMA DO ÁUDIO",
                    subtitle = "Canal ${currentChannel?.number ?: ""} — ${currentChannel?.name.orEmpty()}",
                    items = audioItems,
                    emptyMessage = "Este canal transmite apenas a faixa de áudio padrão.",
                    focusedIndex = state.focusedDialogIndex,
                    onSelectIndex = { idx -> viewModel.selectAudioAt(idx) },
                    onDismiss = { viewModel.closeSubDialogToBanner() },
                )
            }
        }

        // 6. Subtitle Language Selector Popup (Icon 3, includes "Desativada")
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
                    title = "IDIOMA DA LEGENDA (CC)",
                    subtitle = "Selecione um idioma ou desative as legendas:",
                    items = subtitleItems,
                    emptyMessage = "Nenhuma faixa de legenda disponível neste canal.",
                    focusedIndex = state.focusedDialogIndex,
                    onSelectIndex = { idx -> viewModel.selectSubtitleAt(idx) },
                    onDismiss = { viewModel.closeSubDialogToBanner() },
                )
            }
        }

        // 7. Late-90s DIRECTV EPG Overlay (Icon 4)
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
            )
        }

        // 8. Late-90s DIRECTV Settings Overlay (Icon 5)
        if (state.overlayMode == OverlayMode.SETTINGS) {
            SettingsOverlay(
                config = state.draftConfig,
                isLoading = state.isLoadingContent,
                statusMessage = state.statusMessage,
                errorMessage = state.errorMessage,
                canDismiss = state.channels.isNotEmpty(),
                onUpdateDraft = { viewModel.updateDraftConfig(it) },
                onPickM3uFile = onPickM3uFile,
                onPickXmltvFile = onPickXmltvFile,
                onSaveAndLoad = { viewModel.saveAndLoadConfig(it) },
                onLoadDemo = { viewModel.loadDemoQuick() },
                onDismiss = { viewModel.dismissSettings() },
            )
        }
    }
}

@Composable
private fun RetroSignalStatusBox(
    title: String,
    message: String,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(RetroColors.PanelGrey)
            .directvRaisedBevel(thickness = 2.5.dp)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .background(if (isError) Color(0xFF7D1F1F) else RetroColors.DirectvNavy)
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
            Text(
                text = message,
                color = RetroColors.TextBlack,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "[OK] Painel  •  [▲ ▼] Trocar Canal  •  [MENU] Configurações",
                color = RetroColors.TextDark,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
