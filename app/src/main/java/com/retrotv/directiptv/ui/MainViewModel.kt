package com.retrotv.directiptv.ui

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retrotv.directiptv.data.ConfigRepository
import com.retrotv.directiptv.data.ContentLoader
import com.retrotv.directiptv.data.DemoPlaylist
import com.retrotv.directiptv.data.DummyXmltvGenerator
import com.retrotv.directiptv.data.M3uParser
import com.retrotv.directiptv.data.XmltvParser
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.XmltvSourceMode
import com.retrotv.directiptv.player.IptvPlayerManager
import com.retrotv.directiptv.player.PlayerStateSnapshot
import com.retrotv.directiptv.ui.components.BannerActionIcon
import com.retrotv.directiptv.ui.components.EPG_SLOT_DURATION_MS
import com.retrotv.directiptv.ui.components.EPG_WINDOW_DURATION_MS
import com.retrotv.directiptv.ui.components.findProgramAtCursor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class OverlayMode {
    NONE,
    BANNER,
    AUDIO_DIALOG,
    SUBTITLE_DIALOG,
    EPG,
    SETTINGS,
}

data class MainUiState(
    val channels: List<Channel> = emptyList(),
    val currentChannelIndex: Int = 0,
    val epgData: EpgData = EpgData(isDummy = true),
    val overlayMode: OverlayMode = OverlayMode.SETTINGS,
    val isInfoExpanded: Boolean = false,
    val focusedBannerIconIndex: Int = 0,
    val focusedDialogIndex: Int = 0,
    val epgFocusedChannelIndex: Int = 0,
    val epgWindowStartMs: Long = alignTimeToHalfHour(System.currentTimeMillis()),
    val epgFocusedTimeCursorMs: Long = System.currentTimeMillis(),
    val nowMs: Long = System.currentTimeMillis(),
    val config: AppConfig = AppConfig(),
    val draftConfig: AppConfig = AppConfig(),
    val isLoadingContent: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val channelDigitBuffer: String = "",
    val playerState: PlayerStateSnapshot = PlayerStateSnapshot(),
) {
    val currentChannel: Channel?
        get() = channels.getOrNull(currentChannelIndex)
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val contentLoader = ContentLoader(application)
    private val configRepository = ConfigRepository(application)
    val playerManager = IptvPlayerManager(application, contentLoader.httpClient)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var bannerAutoHideJob: Job? = null
    private var digitTuneJob: Job? = null

    init {
        // Observe ExoPlayer state
        viewModelScope.launch {
            playerManager.state.collect { snapshot ->
                _uiState.update { it.copy(playerState = snapshot) }
            }
        }

        // Live 1-second clock tick for authentic DIRECTV banner & EPG clock
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update { it.copy(nowMs = System.currentTimeMillis()) }
            }
        }

        // Restore persisted config on launch
        viewModelScope.launch {
            val saved = configRepository.readConfig()
            _uiState.update {
                it.copy(
                    config = saved,
                    draftConfig = saved,
                )
            }
            if (saved.hasCompletedInitialSetup && saved.hasValidM3uSource()) {
                loadPlaylistAndEpg(saved, keepSettingsOpenOnError = true)
            } else {
                _uiState.update {
                    it.copy(
                        overlayMode = OverlayMode.SETTINGS,
                        statusMessage = "Escolha seu arquivo ou URL M3U e XMLTV, ou clique em Carregar Demo.",
                    )
                }
            }
        }
    }

    fun updateDraftConfig(updated: AppConfig) {
        _uiState.update {
            it.copy(
                draftConfig = updated,
                errorMessage = null,
            )
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun onM3uFilePicked(uriString: String, displayName: String) {
        _uiState.update { state ->
            state.copy(
                draftConfig = state.draftConfig.copy(
                    m3uMode = M3uSourceMode.FILE,
                    m3uFileUri = uriString,
                    m3uFileName = displayName,
                ),
                errorMessage = null,
            )
        }
    }

    fun onXmltvFilePicked(uriString: String, displayName: String) {
        _uiState.update { state ->
            state.copy(
                draftConfig = state.draftConfig.copy(
                    xmltvMode = XmltvSourceMode.FILE,
                    xmltvFileUri = uriString,
                    xmltvFileName = displayName,
                ),
                errorMessage = null,
            )
        }
    }

    fun saveAndLoadConfig(configToSave: AppConfig) {
        val normalized = configToSave.copy(hasCompletedInitialSetup = true)
        if (!normalized.hasValidM3uSource()) {
            _uiState.update {
                it.copy(
                    errorMessage = "Informe uma URL M3U válida, escolha um arquivo M3U ou selecione Canais Demo."
                )
            }
            return
        }
        viewModelScope.launch {
            configRepository.saveConfig(normalized)
            loadPlaylistAndEpg(normalized, keepSettingsOpenOnError = true)
        }
    }

    fun loadDemoQuick() {
        val demoConfig = _uiState.value.draftConfig.copy(
            m3uMode = M3uSourceMode.DEMO,
            xmltvMode = XmltvSourceMode.DUMMY,
            hasCompletedInitialSetup = true,
        )
        _uiState.update { it.copy(draftConfig = demoConfig) }
        saveAndLoadConfig(demoConfig)
    }

    fun dismissSettings() {
        if (_uiState.value.channels.isNotEmpty()) {
            _uiState.update { it.copy(overlayMode = OverlayMode.NONE, errorMessage = null) }
        }
    }

    private fun loadPlaylistAndEpg(config: AppConfig, keepSettingsOpenOnError: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingContent = true,
                    errorMessage = null,
                    statusMessage = "Carregando lista M3U...",
                )
            }

            try {
                val m3uText = when (config.m3uMode) {
                    M3uSourceMode.DEMO -> DemoPlaylist.M3U_CONTENT
                    M3uSourceMode.URL -> contentLoader.loadTextFromUrl(config.m3uUrl)
                    M3uSourceMode.FILE -> contentLoader.loadTextFromUriOrPath(config.m3uFileUri)
                }

                val parsedChannels = M3uParser.parse(m3uText)
                if (parsedChannels.isEmpty()) {
                    throw IllegalStateException("Nenhum canal encontrado na lista M3U.")
                }

                _uiState.update {
                    it.copy(statusMessage = "${parsedChannels.size} canais encontrados. Carregando guia XMLTV...")
                }

                val now = System.currentTimeMillis()
                val epgData = loadOrGenerateEpg(config, parsedChannels, now)

                val safeIndex = config.lastChannelIndex.coerceIn(0, parsedChannels.lastIndex)
                val epgLabel = if (epgData.isDummy) "Dummy XMLTV" else "XMLTV carregado"

                _uiState.update {
                    it.copy(
                        channels = parsedChannels,
                        currentChannelIndex = safeIndex,
                        epgData = epgData,
                        config = config,
                        draftConfig = config,
                        isLoadingContent = false,
                        statusMessage = "${parsedChannels.size} canais prontos ($epgLabel).",
                        errorMessage = null,
                        overlayMode = OverlayMode.BANNER,
                        isInfoExpanded = false,
                        focusedBannerIconIndex = 0,
                    )
                }

                tuneToChannelIndex(safeIndex, showBanner = true, autoHideMs = 6000L)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingContent = false,
                        errorMessage = e.message ?: "Falha ao carregar lista M3U.",
                        overlayMode = if (keepSettingsOpenOnError || it.channels.isEmpty()) {
                            OverlayMode.SETTINGS
                        } else {
                            it.overlayMode
                        },
                    )
                }
            }
        }
    }

    private suspend fun loadOrGenerateEpg(
        config: AppConfig,
        channels: List<Channel>,
        nowMs: Long,
    ): EpgData {
        if (!config.hasValidXmltvSource()) {
            return DummyXmltvGenerator.generateEpgData(channels, nowMs)
        }

        return try {
            val realEpg = when (config.xmltvMode) {
                XmltvSourceMode.URL -> contentLoader.useStreamFromUrl(config.xmltvUrl) { stream ->
                    XmltvParser.parse(stream, isDummy = false)
                }
                XmltvSourceMode.FILE -> contentLoader.useStreamFromUriOrPath(config.xmltvFileUri) { stream ->
                    XmltvParser.parse(stream, isDummy = false)
                }
                XmltvSourceMode.DUMMY -> DummyXmltvGenerator.generateEpgData(channels, nowMs)
            }
            if (realEpg.programsByChannelKey.isEmpty()) {
                DummyXmltvGenerator.generateEpgData(channels, nowMs)
            } else {
                DummyXmltvGenerator.fillMissingChannelsWithDummy(channels, realEpg, nowMs)
            }
        } catch (_: Exception) {
            // Automatic fallback to Dummy XMLTV if remote/local XMLTV fails
            DummyXmltvGenerator.generateEpgData(channels, nowMs)
        }
    }

    fun tuneToChannelIndex(index: Int, showBanner: Boolean = true, autoHideMs: Long = 5500L) {
        val channels = _uiState.value.channels
        if (channels.isEmpty()) return
        val wrapped = ((index % channels.size) + channels.size) % channels.size
        val channel = channels[wrapped]

        _uiState.update { state ->
            state.copy(
                currentChannelIndex = wrapped,
                overlayMode = if (showBanner) OverlayMode.BANNER else state.overlayMode,
                isInfoExpanded = if (state.overlayMode == OverlayMode.BANNER) state.isInfoExpanded else false,
            )
        }

        playerManager.playChannel(channel)
        viewModelScope.launch { configRepository.saveLastChannelIndex(wrapped) }

        if (showBanner && autoHideMs > 0L) {
            scheduleBannerAutoHide(autoHideMs)
        }
    }

    fun channelUp() {
        val state = _uiState.value
        if (state.channels.isEmpty()) return
        tuneToChannelIndex(state.currentChannelIndex + 1, showBanner = true, autoHideMs = 5500L)
    }

    fun channelDown() {
        val state = _uiState.value
        if (state.channels.isEmpty()) return
        tuneToChannelIndex(state.currentChannelIndex - 1, showBanner = true, autoHideMs = 5500L)
    }

    fun showBanner(expandedInfo: Boolean = false) {
        if (_uiState.value.channels.isEmpty()) {
            openSettings()
            return
        }
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.BANNER,
                isInfoExpanded = expandedInfo,
                focusedBannerIconIndex = 0,
            )
        }
        scheduleBannerAutoHide(15000L)
    }

    fun activateBannerIcon(iconIndex: Int) {
        val icons = BannerActionIcon.entries
        val safeIdx = iconIndex.coerceIn(0, icons.lastIndex)
        _uiState.update { it.copy(focusedBannerIconIndex = safeIdx) }

        when (icons[safeIdx]) {
            BannerActionIcon.INFO -> {
                _uiState.update {
                    it.copy(
                        overlayMode = OverlayMode.BANNER,
                        isInfoExpanded = !it.isInfoExpanded,
                    )
                }
                scheduleBannerAutoHide(20000L)
            }

            BannerActionIcon.AUDIO -> {
                cancelBannerAutoHide()
                val tracks = _uiState.value.playerState.audioTracks
                val selectedIdx = tracks.indexOfFirst { it.isSelected }.coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        overlayMode = OverlayMode.AUDIO_DIALOG,
                        focusedDialogIndex = selectedIdx,
                    )
                }
            }

            BannerActionIcon.SUBTITLE -> {
                cancelBannerAutoHide()
                val tracks = _uiState.value.playerState.subtitleTracks
                val selectedIdx = tracks.indexOfFirst { it.isSelected }.coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        overlayMode = OverlayMode.SUBTITLE_DIALOG,
                        focusedDialogIndex = selectedIdx,
                    )
                }
            }

            BannerActionIcon.EPG -> {
                openEpg()
            }

            BannerActionIcon.SETTINGS -> {
                openSettings()
            }
        }
    }

    fun openEpg() {
        cancelBannerAutoHide()
        val now = System.currentTimeMillis()
        val state = _uiState.value
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.EPG,
                epgFocusedChannelIndex = state.currentChannelIndex,
                epgWindowStartMs = alignTimeToHalfHour(now),
                epgFocusedTimeCursorMs = now,
            )
        }
    }

    fun openSettings() {
        cancelBannerAutoHide()
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.SETTINGS,
                draftConfig = it.config,
                errorMessage = null,
            )
        }
    }

    fun selectAudioAt(index: Int) {
        val option = _uiState.value.playerState.audioTracks.getOrNull(index)
        if (option != null) {
            playerManager.selectAudioTrack(option)
        }
        _uiState.update { it.copy(overlayMode = OverlayMode.BANNER) }
        scheduleBannerAutoHide(10000L)
    }

    fun selectSubtitleAt(index: Int) {
        val option = _uiState.value.playerState.subtitleTracks.getOrNull(index)
        if (option != null) {
            playerManager.selectSubtitleTrack(option)
        }
        _uiState.update { it.copy(overlayMode = OverlayMode.BANNER) }
        scheduleBannerAutoHide(10000L)
    }

    fun closeSubDialogToBanner() {
        _uiState.update { it.copy(overlayMode = OverlayMode.BANNER) }
        scheduleBannerAutoHide(10000L)
    }

    fun focusEpgCell(channelIdx: Int, programStartMs: Long) {
        _uiState.update { state ->
            state.copy(
                epgFocusedChannelIndex = channelIdx.coerceIn(0, (state.channels.size - 1).coerceAtLeast(0)),
                epgFocusedTimeCursorMs = programStartMs,
            )
        }
    }

    /**
     * Centralized Android TV remote control handler.
     * Returns true if the key event was consumed.
     */
    fun handleRemoteKeyDown(keyCode: Int): Boolean {
        val state = _uiState.value

        // In SETTINGS mode, let Compose handle D-pad navigation & keyboard input natively,
        // only intercepting BACK to return to live TV when channels are available.
        if (state.overlayMode == OverlayMode.SETTINGS) {
            if (keyCode == KeyEvent.KEYCODE_BACK && state.channels.isNotEmpty() && !state.isLoadingContent) {
                dismissSettings()
                return true
            }
            return false
        }

        // Direct numeric tuning (0..9) on live TV / banner
        if (state.overlayMode == OverlayMode.NONE || state.overlayMode == OverlayMode.BANNER) {
            val digit = keyCodeToDigit(keyCode)
            if (digit != null) {
                appendChannelDigit(digit)
                return true
            }
        }

        return when (state.overlayMode) {
            OverlayMode.NONE -> handleKeyInFullscreen(keyCode)
            OverlayMode.BANNER -> handleKeyInBanner(keyCode)
            OverlayMode.AUDIO_DIALOG -> handleKeyInAudioDialog(keyCode)
            OverlayMode.SUBTITLE_DIALOG -> handleKeyInSubtitleDialog(keyCode)
            OverlayMode.EPG -> handleKeyInEpg(keyCode)
            OverlayMode.SETTINGS -> false
        }
    }

    private fun handleKeyInFullscreen(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
            channelUp()
            true
        }
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
            channelDown()
            true
        }
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            showBanner(expandedInfo = false)
            true
        }
        KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_I -> {
            showBanner(expandedInfo = true)
            true
        }
        KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_G -> {
            openEpg()
            true
        }
        KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_M -> {
            openSettings()
            true
        }
        else -> false
    }

    private fun handleKeyInBanner(keyCode: Int): Boolean {
        val state = _uiState.value
        val iconCount = BannerActionIcon.entries.size
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                channelUp()
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                channelDown()
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                val next = (state.focusedBannerIconIndex - 1 + iconCount) % iconCount
                _uiState.update { it.copy(focusedBannerIconIndex = next) }
                scheduleBannerAutoHide(15000L)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val next = (state.focusedBannerIconIndex + 1) % iconCount
                _uiState.update { it.copy(focusedBannerIconIndex = next) }
                scheduleBannerAutoHide(15000L)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                activateBannerIcon(state.focusedBannerIconIndex)
                true
            }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_I -> {
                activateBannerIcon(BannerActionIcon.INFO.ordinal)
                true
            }
            KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_G -> {
                openEpg()
                true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> {
                openSettings()
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (state.isInfoExpanded) {
                    _uiState.update { it.copy(isInfoExpanded = false) }
                    scheduleBannerAutoHide(12000L)
                } else {
                    cancelBannerAutoHide()
                    _uiState.update { it.copy(overlayMode = OverlayMode.NONE, isInfoExpanded = false) }
                }
                true
            }
            else -> false
        }
    }

    private fun handleKeyInAudioDialog(keyCode: Int): Boolean {
        val state = _uiState.value
        val count = state.playerState.audioTracks.size
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (count > 0) {
                    val next = (state.focusedDialogIndex - 1 + count) % count
                    _uiState.update { it.copy(focusedDialogIndex = next) }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (count > 0) {
                    val next = (state.focusedDialogIndex + 1) % count
                    _uiState.update { it.copy(focusedDialogIndex = next) }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (count > 0) selectAudioAt(state.focusedDialogIndex)
                else closeSubDialogToBanner()
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                closeSubDialogToBanner()
                true
            }
            else -> true
        }
    }

    private fun handleKeyInSubtitleDialog(keyCode: Int): Boolean {
        val state = _uiState.value
        val count = state.playerState.subtitleTracks.size
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (count > 0) {
                    val next = (state.focusedDialogIndex - 1 + count) % count
                    _uiState.update { it.copy(focusedDialogIndex = next) }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (count > 0) {
                    val next = (state.focusedDialogIndex + 1) % count
                    _uiState.update { it.copy(focusedDialogIndex = next) }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (count > 0) selectSubtitleAt(state.focusedDialogIndex)
                else closeSubDialogToBanner()
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                closeSubDialogToBanner()
                true
            }
            else -> true
        }
    }

    private fun handleKeyInEpg(keyCode: Int): Boolean {
        val state = _uiState.value
        val channels = state.channels
        if (channels.isEmpty()) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                _uiState.update { it.copy(overlayMode = OverlayMode.NONE) }
                return true
            }
            return false
        }

        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                val nextCh = (state.epgFocusedChannelIndex - 1 + channels.size) % channels.size
                _uiState.update { it.copy(epgFocusedChannelIndex = nextCh) }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val nextCh = (state.epgFocusedChannelIndex + 1) % channels.size
                _uiState.update { it.copy(epgFocusedChannelIndex = nextCh) }
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                moveEpgHorizontal(forward = true)
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                moveEpgHorizontal(forward = false)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                tuneToChannelIndex(state.epgFocusedChannelIndex, showBanner = true, autoHideMs = 5500L)
                true
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_GUIDE -> {
                _uiState.update { it.copy(overlayMode = OverlayMode.NONE) }
                true
            }
            else -> true
        }
    }

    private fun moveEpgHorizontal(forward: Boolean) {
        val state = _uiState.value
        val channel = state.channels.getOrNull(state.epgFocusedChannelIndex) ?: return
        val programs = state.epgData.getProgramsForChannel(channel)
        val currentProg = findProgramAtCursor(programs, state.epgFocusedTimeCursorMs)

        val newCursorMs = if (currentProg != null && programs.isNotEmpty()) {
            val currentIdx = programs.indexOf(currentProg)
            val targetIdx = if (forward) currentIdx + 1 else currentIdx - 1
            if (targetIdx in programs.indices) {
                programs[targetIdx].startTimeMs + 60_000L
            } else {
                state.epgFocusedTimeCursorMs + if (forward) EPG_SLOT_DURATION_MS else -EPG_SLOT_DURATION_MS
            }
        } else {
            state.epgFocusedTimeCursorMs + if (forward) EPG_SLOT_DURATION_MS else -EPG_SLOT_DURATION_MS
        }

        val windowStart = state.epgWindowStartMs
        val windowEnd = windowStart + EPG_WINDOW_DURATION_MS
        val newWindowStart = when {
            newCursorMs >= windowEnd -> alignTimeToHalfHour(newCursorMs - EPG_SLOT_DURATION_MS * 3)
            newCursorMs < windowStart -> alignTimeToHalfHour(newCursorMs)
            else -> windowStart
        }

        _uiState.update {
            it.copy(
                epgFocusedTimeCursorMs = newCursorMs,
                epgWindowStartMs = newWindowStart,
            )
        }
    }

    private fun appendChannelDigit(digit: Int) {
        val current = (_uiState.value.channelDigitBuffer + digit.toString()).takeLast(4)
        _uiState.update { it.copy(channelDigitBuffer = current) }

        digitTuneJob?.cancel()
        digitTuneJob = viewModelScope.launch {
            delay(1400L)
            val targetNum = _uiState.value.channelDigitBuffer.toIntOrNull()
            _uiState.update { it.copy(channelDigitBuffer = "") }
            if (targetNum != null) {
                val matchIdx = _uiState.value.channels.indexOfFirst { it.number == targetNum }
                if (matchIdx >= 0) {
                    tuneToChannelIndex(matchIdx, showBanner = true, autoHideMs = 5500L)
                }
            }
        }
    }

    private fun keyCodeToDigit(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> 0
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> 1
        KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> 2
        KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> 3
        KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> 4
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> 5
        KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> 6
        KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> 7
        KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> 8
        KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> 9
        else -> null
    }

    private fun scheduleBannerAutoHide(delayMs: Long) {
        bannerAutoHideJob?.cancel()
        bannerAutoHideJob = viewModelScope.launch {
            delay(delayMs)
            _uiState.update { state ->
                if (state.overlayMode == OverlayMode.BANNER) {
                    state.copy(overlayMode = OverlayMode.NONE, isInfoExpanded = false)
                } else {
                    state
                }
            }
        }
    }

    private fun cancelBannerAutoHide() {
        bannerAutoHideJob?.cancel()
        bannerAutoHideJob = null
    }

    override fun onCleared() {
        super.onCleared()
        playerManager.release()
    }
}

private fun alignTimeToHalfHour(timeMs: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = timeMs
        val mins = get(Calendar.MINUTE)
        set(Calendar.MINUTE, if (mins < 30) 0 else 30)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}
