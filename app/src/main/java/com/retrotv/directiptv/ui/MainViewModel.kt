package com.retrotv.directiptv.ui

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retrotv.directiptv.data.ConfigRepository
import com.retrotv.directiptv.data.ContentLoader
import com.retrotv.directiptv.data.DemoPlaylist
import com.retrotv.directiptv.data.DummyXmltvGenerator
import com.retrotv.directiptv.data.M3uParser
import com.retrotv.directiptv.data.XmltvParser
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.i18n.AppStringsProvider
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.PlaylistProfile
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerFrequencyEntry
import com.retrotv.directiptv.model.TunerScanUiState
import com.retrotv.directiptv.model.TunerSourceKind
import com.retrotv.directiptv.model.XmltvSourceMode
import com.retrotv.directiptv.player.IptvPlayerManager
import com.retrotv.directiptv.player.PlayerStateSnapshot
import com.retrotv.directiptv.teletext.TeletextUiSnapshot
import com.retrotv.directiptv.tuner.AndroidDvbDriverClient
import com.retrotv.directiptv.tuner.DvbDriverConnectOutcome
import com.retrotv.directiptv.tuner.DvbFrequencyCatalog
import com.retrotv.directiptv.tuner.DvbTunerRepository
import com.retrotv.directiptv.tuner.HardwareTuneResultKind
import com.retrotv.directiptv.tuner.HardwareTunerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.retrotv.directiptv.ui.components.BannerActionIcon
import com.retrotv.directiptv.ui.components.EPG_SLOT_DURATION_MS
import com.retrotv.directiptv.ui.components.EPG_WINDOW_DURATION_MS
import com.retrotv.directiptv.ui.components.TeletextToolbarAction
import com.retrotv.directiptv.ui.components.findProgramAtCursor
import com.retrotv.directiptv.ui.theme.AppTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class OverlayMode {
    NONE,
    BANNER,
    AUDIO_DIALOG,
    SUBTITLE_DIALOG,
    STATS_DIALOG,
    TELETEXT,
    EPG,
    SETTINGS,
    PLAYLIST_MANAGER,
    PLAYLIST_EDITOR,
    PLAYLIST_DELETE_CONFIRM,
    TUNER_EDITOR,
    TUNER_COUNTRY_PICKER,
    TUNER_SCANNING,
    TUNER_FREQUENCY_LIST,
    TUNER_FREQUENCY_EDITOR,
    TUNER_FREQUENCY_DELETE_CONFIRM,
    TUNER_FREQUENCY_CHANNELS,
    LANGUAGE_DIALOG,
    THEME_DIALOG,
}

data class MainUiState(
    val appLanguage: AppLanguage = AppLanguage.fromDeviceLocale(),
    val appTheme: AppTheme = AppTheme.DIRECTV_90S,
    val strings: AppStrings = AppStringsProvider.forLanguage(AppLanguage.fromDeviceLocale()),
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
    val editingProfile: PlaylistProfile? = null,
    val isCreatingNewProfile: Boolean = false,
    val pendingDeleteProfile: PlaylistProfile? = null,
    val availableTunerDevices: List<TunerDeviceInfo> = emptyList(),
    val editingTunerDeviceId: String = "",
    val targetTunerDeviceId: String = "",
    val tunerScanState: TunerScanUiState = TunerScanUiState(),
    val virtualTunerChannelNames: List<String> = emptyList(),
    val editingFrequencyId: String? = null,
    val editingFrequencyRaw: String = "",
    val editingSymbolRateRaw: String = "",
    val editingFecRaw: String = "",
    val pendingDeleteFrequency: TunerFrequencyEntry? = null,
    val viewingFrequencyEntry: TunerFrequencyEntry? = null,
    val viewingFrequencyChannels: List<ScannedTunerChannelRecord> = emptyList(),
    val editorErrorMessage: String? = null,
    val isLoadingContent: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val channelDigitBuffer: String = "",
    val playerState: PlayerStateSnapshot = PlayerStateSnapshot(),
    val teletextState: TeletextUiSnapshot = TeletextUiSnapshot(),
    val focusedTeletextToolbarIndex: Int = 0,
    val isTeletextKeypadOpen: Boolean = false,
    val focusedTeletextKeypadIndex: Int = 0,
) {
    val currentChannel: Channel?
        get() = channels.getOrNull(currentChannelIndex)
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val initialLanguage = AppLanguage.fromDeviceLocale()
    private val initialStrings = AppStringsProvider.forLanguage(initialLanguage)

    private val contentLoader = ContentLoader(application)
    private val configRepository = ConfigRepository(application)
    private val dvbTunerRepository = DvbTunerRepository(application)
    private val dvbDriverClient = AndroidDvbDriverClient()
    private val hardwareTunerEngine = HardwareTunerEngine(application, dvbTunerRepository, dvbDriverClient)
    val playerManager = IptvPlayerManager(application, contentLoader.httpClient, initialStrings)

    private val _uiState = MutableStateFlow(
        MainUiState(
            appLanguage = initialLanguage,
            strings = initialStrings,
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var bannerAutoHideJob: Job? = null
    private var digitTuneJob: Job? = null
    private var tunerScanJob: Job? = null
    private var dvbDriverPlayJob: Job? = null

    private val _statsScrollEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val statsScrollEvents: SharedFlow<Int> = _statsScrollEvents.asSharedFlow()

    private val _dvbDriverConnectRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val dvbDriverConnectRequests: SharedFlow<Unit> = _dvbDriverConnectRequests.asSharedFlow()

    fun onDvbDriverActivityResult(resultCode: Int, data: Intent?) {
        dvbDriverClient.deliverActivityResult(resultCode, data)
    }

    fun isAwaitingDvbDriverHandshake(): Boolean = dvbDriverClient.isAwaitingHandshake()

    /**
     * Releases the external DVB-T Driver TCP session (sending REQ_EXIT so DvbService closes
     * the USB dongle cleanly and never blocks other apps like DVB Televizor).
     */
    fun releaseDvbDriverSessionOnBackground() {
        if (dvbDriverClient.isAwaitingHandshake()) return
        if (tunerScanJob?.isActive == true) {
            tunerScanJob?.cancel()
            tunerScanJob = null
        }
        dvbDriverPlayJob?.cancel()
        dvbDriverPlayJob = null
        if (dvbDriverClient.isConnected()) {
            dvbDriverClient.stopLiveStreamBridge()
            viewModelScope.launch {
                dvbDriverClient.disconnectAsync()
            }
        }
    }

    private suspend fun ensureDvbDriverConnected(): DvbDriverConnectOutcome {
        val outcome = dvbDriverClient.ensureConnected(
            launchDriverIntent = { _dvbDriverConnectRequests.tryEmit(Unit) }
        )
        if (outcome is DvbDriverConnectOutcome.Connected && outcome.hardwareDeviceName.isNotBlank()) {
            _uiState.update { st ->
                val updatedDevices = st.availableTunerDevices.map { dev ->
                    if (dev.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
                        val baseModel = dev.model.substringAfter(" • ", dev.model)
                        val enrichedModel = if (baseModel.isNotBlank() && !outcome.hardwareDeviceName.contains(baseModel, ignoreCase = true)) {
                            "${outcome.hardwareDeviceName} • $baseModel"
                        } else {
                            outcome.hardwareDeviceName
                        }
                        dev.copy(model = enrichedModel)
                    } else dev
                }
                st.copy(availableTunerDevices = updatedDevices)
            }
            val updatedDriver = _uiState.value.availableTunerDevices
                .firstOrNull { it.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER }
            if (updatedDriver != null && _uiState.value.config.selectedTunerDeviceId == updatedDriver.id) {
                playerManager.setActiveTunerDevice(updatedDriver)
            }
        }
        return outcome
    }

    init {
        // Observe ExoPlayer state
        viewModelScope.launch {
            playerManager.state.collect { snapshot ->
                _uiState.update { it.copy(playerState = snapshot) }
            }
        }

        // Observe DVB Teletext engine state
        viewModelScope.launch {
            playerManager.teletextState.collect { ttSnap ->
                _uiState.update { state ->
                    val safeIconIdx = if (!ttSnap.hasTeletext &&
                        state.focusedBannerIconIndex == BannerActionIcon.TELETEXT.ordinal
                    ) {
                        0
                    } else {
                        state.focusedBannerIconIndex
                    }
                    state.copy(
                        teletextState = ttSnap,
                        focusedBannerIconIndex = safeIconIdx,
                    )
                }
            }
        }

        // Live 1-second clock tick for authentic DIRECTV banner, EPG clock, and live stream stats
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update { it.copy(nowMs = System.currentTimeMillis()) }
                if (_uiState.value.overlayMode == OverlayMode.STATS_DIALOG) {
                    playerManager.refreshStatsSnapshot()
                }
            }
        }

        // Restore persisted config (including saved language, theme & detected DVB tuners) on launch
        viewModelScope.launch {
            val detectedTuners = dvbTunerRepository.detectConnectedTuners()
            val saved = configRepository.readConfig()
            val resolvedLang = AppLanguage.resolve(saved.appLanguageCode)
            val resolvedTheme = AppTheme.fromId(saved.appThemeId)
            val resolvedStrings = AppStringsProvider.forLanguage(resolvedLang)
            playerManager.updateStrings(resolvedStrings)

            val resolvedTunerId = saved.selectedTunerDeviceId.takeIf { id ->
                detectedTuners.any { it.id == id }
            } ?: detectedTuners.firstOrNull()?.id.orEmpty()
            val normalizedSaved = if (resolvedTunerId != saved.selectedTunerDeviceId) {
                saved.copy(selectedTunerDeviceId = resolvedTunerId)
            } else {
                saved
            }

            _uiState.update {
                it.copy(
                    appLanguage = resolvedLang,
                    appTheme = resolvedTheme,
                    strings = resolvedStrings,
                    config = normalizedSaved,
                    draftConfig = normalizedSaved,
                    availableTunerDevices = detectedTuners,
                    editingTunerDeviceId = resolvedTunerId,
                )
            }
            if (normalizedSaved.hasCompletedInitialSetup && normalizedSaved.hasValidM3uSource()) {
                loadPlaylistAndEpg(normalizedSaved, keepSettingsOpenOnError = true)
            } else {
                _uiState.update {
                    it.copy(
                        overlayMode = OverlayMode.SETTINGS,
                        statusMessage = resolvedStrings.initialSetupPrompt,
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

    fun reportFilePickerUnavailable(isM3u: Boolean) {
        val s = _uiState.value.strings
        val msg = if (isM3u) s.filePickerUnavailableM3u else s.filePickerUnavailableXmltv
        _uiState.update { state ->
            if (state.overlayMode == OverlayMode.PLAYLIST_EDITOR) {
                state.copy(editorErrorMessage = msg)
            } else {
                state.copy(errorMessage = msg)
            }
        }
    }

    fun onM3uFilePicked(uriString: String, displayName: String) {
        _uiState.update { state ->
            if (state.overlayMode == OverlayMode.PLAYLIST_EDITOR && state.editingProfile != null) {
                state.copy(
                    editingProfile = state.editingProfile.copy(
                        m3uMode = M3uSourceMode.FILE,
                        m3uFileUri = uriString,
                        m3uFileName = displayName,
                    ),
                    editorErrorMessage = null,
                )
            } else {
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
    }

    fun onXmltvFilePicked(uriString: String, displayName: String) {
        _uiState.update { state ->
            if (state.overlayMode == OverlayMode.PLAYLIST_EDITOR && state.editingProfile != null) {
                state.copy(
                    editingProfile = state.editingProfile.copy(
                        xmltvMode = XmltvSourceMode.FILE,
                        xmltvFileUri = uriString,
                        xmltvFileName = displayName,
                    ),
                    editorErrorMessage = null,
                )
            } else {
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
    }

    fun saveAndLoadConfig(configToSave: AppConfig) {
        val s = _uiState.value.strings
        if (!configToSave.hasValidM3uSource()) {
            _uiState.update { it.copy(errorMessage = s.invalidM3uError) }
            return
        }
        val defaultName = when (configToSave.m3uMode) {
            M3uSourceMode.DEMO -> s.modeDemo
            M3uSourceMode.INTERNAL_TUNER -> s.internalTunerName
            M3uSourceMode.FILE -> configToSave.m3uFileName.ifBlank { "${s.playlistDefaultNamePrefix} 1" }
            M3uSourceMode.URL -> "${s.playlistDefaultNamePrefix} ${(configToSave.profiles.size).coerceAtLeast(1)}"
        }
        val activeProf = when (configToSave.m3uMode) {
            M3uSourceMode.DEMO -> PlaylistProfile.fixedDemoProfile(s.modeDemo)
            M3uSourceMode.INTERNAL_TUNER -> PlaylistProfile.fixedInternalTunerProfile(s.internalTunerName)
            else -> configToSave.toProfileSnapshot(defaultName)
        }
        val normalized = configToSave.withActiveProfile(activeProf).copy(hasCompletedInitialSetup = true)
        viewModelScope.launch {
            configRepository.saveConfig(normalized)
            loadPlaylistAndEpg(normalized, keepSettingsOpenOnError = true)
        }
    }

    /**
     * Re-reads the active M3U (file or URL) and XMLTV (file, URL, or Dummy) and refreshes channels & EPG.
     */
    fun reloadCurrentList() {
        val state = _uiState.value
        val s = state.strings
        val rawConfig = when {
            state.draftConfig.hasValidM3uSource() -> state.draftConfig
            state.config.hasValidM3uSource() -> state.config
            else -> {
                _uiState.update { it.copy(errorMessage = s.invalidM3uError) }
                return
            }
        }
        val activeProf = when (rawConfig.m3uMode) {
            M3uSourceMode.DEMO -> PlaylistProfile.fixedDemoProfile(s.modeDemo)
            M3uSourceMode.INTERNAL_TUNER -> PlaylistProfile.fixedInternalTunerProfile(s.internalTunerName)
            else -> rawConfig.toProfileSnapshot("${s.playlistDefaultNamePrefix} 1")
        }
        val targetConfig = rawConfig.withActiveProfile(activeProf).copy(hasCompletedInitialSetup = true)
        viewModelScope.launch {
            configRepository.saveConfig(targetConfig)
            loadPlaylistAndEpg(
                config = targetConfig,
                keepSettingsOpenOnError = true,
                initialStatus = s.reloadingListStatus,
            )
        }
    }

    fun loadDemoQuick() {
        val state = _uiState.value
        val s = state.strings
        val demoProfile = PlaylistProfile.fixedDemoProfile(s.modeDemo)
        val demoConfig = state.config.withActiveProfile(demoProfile).copy(hasCompletedInitialSetup = true)
        _uiState.update { it.copy(draftConfig = demoConfig) }
        viewModelScope.launch {
            configRepository.saveConfig(demoConfig)
            loadPlaylistAndEpg(demoConfig, keepSettingsOpenOnError = true)
        }
    }

    // --- DVB / ISDB-T / ATSC Tuner Discovery & Fixed Internal Tuner ---

    fun refreshTunerDevices() {
        val detected = dvbTunerRepository.detectConnectedTuners()
        _uiState.update { state ->
            val validSelected = state.config.selectedTunerDeviceId.takeIf { id ->
                detected.any { it.id == id }
            } ?: detected.firstOrNull()?.id.orEmpty()
            val validEditing = state.editingTunerDeviceId.takeIf { id ->
                detected.any { it.id == id }
            } ?: validSelected
            state.copy(
                availableTunerDevices = detected,
                config = state.config.copy(selectedTunerDeviceId = validSelected),
                draftConfig = state.draftConfig.copy(selectedTunerDeviceId = validSelected),
                editingTunerDeviceId = validEditing,
            )
        }
    }

    fun selectInternalTunerPlaylist() {
        val state = _uiState.value
        val s = state.strings
        val devices = dvbTunerRepository.detectConnectedTuners()
        val chosenId = state.config.selectedTunerDeviceId.takeIf { id ->
            devices.any { it.id == id }
        } ?: devices.firstOrNull()?.id.orEmpty()
        val tunerProfile = PlaylistProfile.fixedInternalTunerProfile(s.internalTunerName)
        val updatedConfig = state.config
            .withActiveProfile(tunerProfile)
            .copy(
                selectedTunerDeviceId = chosenId,
                hasCompletedInitialSetup = true,
            )
        _uiState.update {
            it.copy(
                availableTunerDevices = devices,
                config = updatedConfig,
                draftConfig = updatedConfig,
                overlayMode = OverlayMode.SETTINGS,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            configRepository.saveConfig(updatedConfig)
            loadPlaylistAndEpg(updatedConfig, keepSettingsOpenOnError = true)
        }
    }

    fun openInternalTunerEditor() {
        val devices = dvbTunerRepository.detectConnectedTuners()
        val state = _uiState.value
        val currentSelected = state.config.selectedTunerDeviceId.takeIf { id ->
            devices.any { it.id == id }
        } ?: devices.firstOrNull()?.id.orEmpty()
        _uiState.update {
            it.copy(
                availableTunerDevices = devices,
                editingTunerDeviceId = currentSelected,
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_EDITOR,
            )
        }
    }

    fun selectEditingTunerDevice(deviceId: String) {
        _uiState.update {
            it.copy(
                editingTunerDeviceId = deviceId,
                editorErrorMessage = null,
            )
        }
    }

    fun closeInternalTunerEditor() {
        tunerScanJob?.cancel()
        _uiState.update {
            it.copy(
                editorErrorMessage = null,
                overlayMode = OverlayMode.PLAYLIST_MANAGER,
            )
        }
    }

    /**
     * Immediately selects [deviceId] as the Internal Tuner device and loads its channels & EPG.
     */
    fun useTunerDeviceNow(deviceId: String) {
        val state = _uiState.value
        val s = state.strings
        val device = state.availableTunerDevices.firstOrNull { it.id == deviceId } ?: return
        val tunerProfile = PlaylistProfile.fixedInternalTunerProfile(s.internalTunerName)
        val updatedConfig = state.config
            .withActiveProfile(tunerProfile)
            .copy(
                selectedTunerDeviceId = device.id,
                hasCompletedInitialSetup = true,
            )
        _uiState.update {
            it.copy(
                config = updatedConfig,
                draftConfig = updatedConfig,
                editingTunerDeviceId = device.id,
                editorErrorMessage = null,
                overlayMode = OverlayMode.SETTINGS,
            )
        }
        viewModelScope.launch {
            configRepository.saveConfig(updatedConfig)
            loadPlaylistAndEpg(updatedConfig, keepSettingsOpenOnError = true)
        }
    }

    /**
     * Opens the country selector popup for RF frequency scanning on a physical tuner device.
     */
    fun openTunerCountryPicker(deviceId: String) {
        val device = _uiState.value.availableTunerDevices.firstOrNull { it.id == deviceId } ?: return
        if (device.isVirtualTuner) return
        val deviceCountry = java.util.Locale.getDefault().country
        val defaultIdx = DvbFrequencyCatalog.COUNTRIES
            .indexOfFirst { it.code.equals(deviceCountry, ignoreCase = true) }
            .coerceAtLeast(0)
        _uiState.update {
            it.copy(
                targetTunerDeviceId = device.id,
                editingTunerDeviceId = device.id,
                focusedDialogIndex = defaultIdx,
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_COUNTRY_PICKER,
            )
        }
    }

    fun closeTunerCountryPicker() {
        _uiState.update { it.copy(overlayMode = OverlayMode.TUNER_EDITOR) }
    }

    /**
     * Downloads the selected country's frequency list from the Internet and scans each frequency.
     * Locked frequencies are added to the device's frequency list and detected channels to the channel list.
     */
    fun startTunerCountryScan(countryIndex: Int) {
        val state = _uiState.value
        val s = state.strings
        val country = DvbFrequencyCatalog.COUNTRIES.getOrNull(countryIndex) ?: return
        val device = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId }
            ?: state.availableTunerDevices.firstOrNull { !it.isVirtualTuner }
            ?: return

        tunerScanJob?.cancel()
        val hasNativeSetup = dvbTunerRepository.getNativeTunerSetupIntent(device) != null
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.TUNER_SCANNING,
                tunerScanState = TunerScanUiState(
                    deviceId = device.id,
                    deviceName = device.displayNameWithModel,
                    countryName = country.displayName,
                    isDownloadingTable = true,
                    isScanning = true,
                    isCompleted = false,
                    hasNativeTvSetupIntent = hasNativeSetup,
                    returnToFrequencyListOnClose = false,
                    statusNote = s.tunerDownloadingTableStatus,
                ),
            )
        }

        tunerScanJob = viewModelScope.launch {
            val tableResult = DvbFrequencyCatalog.fetchCountryFrequencies(
                httpClient = contentLoader.httpClient,
                country = country,
                deviceId = device.id,
            )
            val freqs = tableResult.frequencies

            var activeDevice = device
            if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
                _uiState.update { st ->
                    st.copy(
                        tunerScanState = st.tunerScanState.copy(
                            isDownloadingTable = false,
                            downloadedFromInternet = tableResult.downloadedFromInternet,
                            totalFrequencies = freqs.size,
                            statusNote = st.strings.tunerDriverConnectingStatus,
                        )
                    )
                }
                when (val conn = ensureDvbDriverConnected()) {
                    is DvbDriverConnectOutcome.Failed -> {
                        _uiState.update { st ->
                            st.copy(
                                tunerScanState = st.tunerScanState.copy(
                                    isDownloadingTable = false,
                                    isScanning = false,
                                    isCompleted = true,
                                    statusNote = st.strings.formatTunerDriverError(conn.errorCode),
                                )
                            )
                        }
                        return@launch
                    }
                    is DvbDriverConnectOutcome.Connected -> {
                        activeDevice = _uiState.value.availableTunerDevices
                            .firstOrNull { it.id == device.id } ?: device
                        _uiState.update { st ->
                            st.copy(
                                tunerScanState = st.tunerScanState.copy(
                                    deviceName = activeDevice.displayNameWithModel,
                                )
                            )
                        }
                    }
                }
            }

            val availableDeviceChannels = withContext(Dispatchers.IO) {
                dvbTunerRepository.queryRawDeviceChannels(activeDevice)
            }

            val lockedFreqs = mutableListOf<TunerFrequencyEntry>()
            val detectedChannels = mutableListOf<ScannedTunerChannelRecord>()
            val seenChannelIds = HashSet<String>()
            var halRestricted = false

            _uiState.update { st ->
                st.copy(
                    tunerScanState = st.tunerScanState.copy(
                        isDownloadingTable = false,
                        downloadedFromInternet = tableResult.downloadedFromInternet,
                        totalFrequencies = freqs.size,
                    )
                )
            }

            for ((idx, freqEntry) in freqs.withIndex()) {
                val curNum = idx + 1
                val freqLabel = freqEntry.frequencyMhzLabel
                _uiState.update { st ->
                    st.copy(
                        tunerScanState = st.tunerScanState.copy(
                            currentIndex = curNum,
                            currentFrequencyLabel = freqLabel,
                            statusNote = st.strings.formatTunerScanProgress(curNum, freqs.size, freqLabel),
                        )
                    )
                }

                val outcome = hardwareTunerEngine.tuneAndScanFrequency(
                    device = activeDevice,
                    freqEntry = freqEntry,
                    cachedTifChannels = availableDeviceChannels,
                )

                if (outcome.kind == HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED &&
                    activeDevice.sourceKind != TunerSourceKind.ANDROID_DVB_DRIVER
                ) {
                    halRestricted = true
                }

                if (outcome.kind == HardwareTuneResultKind.LOCKED_WITH_CHANNELS ||
                    outcome.kind == HardwareTuneResultKind.LOCKED_NO_PSI
                ) {
                    lockedFreqs.add(freqEntry.copy(channelsFound = outcome.channels.size))
                    outcome.channels.forEach { rec ->
                        if (seenChannelIds.add(rec.id)) {
                            detectedChannels.add(rec)
                        }
                    }
                    _uiState.update { st ->
                        st.copy(
                            tunerScanState = st.tunerScanState.copy(
                                halAccessRestricted = halRestricted,
                                lockedFrequenciesCount = lockedFreqs.size,
                                detectedChannelsCount = detectedChannels.size,
                            )
                        )
                    }
                } else if (halRestricted) {
                    _uiState.update { st ->
                        st.copy(tunerScanState = st.tunerScanState.copy(halAccessRestricted = true))
                    }
                }
            }

            // If Android TV TIF already has tuned channels whose OEM hid RF frequencies completely,
            // recover them into the channel list so real tuned channels on the TV are never missed.
            if (detectedChannels.isEmpty() && availableDeviceChannels.isNotEmpty()) {
                val defaultFreq = freqs.firstOrNull()?.frequencyHz ?: 0L
                availableDeviceChannels.forEach { ch ->
                    val tp = ch.tunerParams
                    val chFreq = tp?.frequencyHz ?: defaultFreq
                    val rec = ScannedTunerChannelRecord(
                        id = "scan_${device.id}_${ch.id}",
                        deviceId = device.id,
                        frequencyHz = chFreq,
                        number = ch.number,
                        name = ch.name,
                        virtualChannel = tp?.virtualChannel.orEmpty(),
                        realChannel = tp?.realChannel.orEmpty(),
                        standard = tp?.standard?.ifBlank { country.standard } ?: country.standard,
                        symbolRate = tp?.symbolRate.orEmpty(),
                        fec = tp?.fec.orEmpty(),
                        tvInputId = tp?.tunerInputId.orEmpty(),
                        tvChannelUri = tp?.tvChannelUri.orEmpty(),
                    )
                    if (seenChannelIds.add(rec.id)) {
                        detectedChannels.add(rec)
                    }
                    if (chFreq > 0L && lockedFreqs.none { kotlin.math.abs(it.frequencyHz - chFreq) <= 750_000L }) {
                        lockedFreqs.add(
                            TunerFrequencyEntry(
                                deviceId = device.id,
                                frequencyHz = chFreq,
                                standard = rec.standard,
                                channelsFound = 1,
                            )
                        )
                    }
                }
            }

            // Persist newly locked frequencies & detected channels (merging with existing manual entries)
            val currentCfg = _uiState.value.config
            val mergedFreqs = mergeFrequencyEntries(currentCfg.tunerFrequencies, lockedFreqs)
            val mergedChannels = mergeScannedChannels(currentCfg.scannedTunerChannels, detectedChannels)

            val updatedConfig = currentCfg.copy(
                selectedTunerDeviceId = device.id,
                tunerFrequencies = mergedFreqs,
                scannedTunerChannels = mergedChannels,
            )
            configRepository.saveTunerScanData(mergedFreqs, mergedChannels)

            if (activeDevice.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
                dvbDriverClient.disconnectAsync()
            }

            _uiState.update { st ->
                st.copy(
                    config = updatedConfig,
                    draftConfig = updatedConfig,
                    tunerScanState = st.tunerScanState.copy(
                        isDownloadingTable = false,
                        isScanning = false,
                        isCompleted = true,
                        halAccessRestricted = halRestricted && detectedChannels.isEmpty(),
                        lockedFrequenciesCount = lockedFreqs.size,
                        detectedChannelsCount = detectedChannels.size,
                        statusNote = st.strings.tunerScanCompletedStatus,
                    ),
                )
            }
        }
    }

    fun getNativeTunerSetupIntentForScan(): Intent? {
        val devId = _uiState.value.tunerScanState.deviceId.ifBlank { _uiState.value.targetTunerDeviceId }
        val device = _uiState.value.availableTunerDevices.firstOrNull { it.id == devId } ?: return null
        return dvbTunerRepository.getNativeTunerSetupIntent(device)
    }

    fun stopOrCloseTunerScan() {
        val scan = _uiState.value.tunerScanState
        tunerScanJob?.cancel()
        tunerScanJob = null
        if (scan.deviceId == DvbTunerRepository.ANDROID_DVB_DRIVER_DEVICE_ID && dvbDriverClient.isConnected()) {
            viewModelScope.launch { dvbDriverClient.disconnectAsync() }
        }
        if (scan.isScanning) {
            _uiState.update { st ->
                st.copy(
                    tunerScanState = st.tunerScanState.copy(
                        isDownloadingTable = false,
                        isScanning = false,
                        isCompleted = true,
                        statusNote = st.strings.tunerScanCompletedStatus,
                    )
                )
            }
        } else {
            val backMode = if (scan.returnToFrequencyListOnClose) {
                OverlayMode.TUNER_FREQUENCY_LIST
            } else {
                OverlayMode.TUNER_EDITOR
            }
            _uiState.update { it.copy(overlayMode = backMode) }
        }
    }

    /**
     * Opens the Frequency List popup for [deviceId].
     * For virtual LiveTV tuners, loads read-only channel names instead of RF frequencies.
     */
    fun openTunerFrequencyList(deviceId: String) {
        val device = _uiState.value.availableTunerDevices.firstOrNull { it.id == deviceId } ?: return
        _uiState.update {
            it.copy(
                targetTunerDeviceId = device.id,
                editingTunerDeviceId = device.id,
                virtualTunerChannelNames = emptyList(),
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_FREQUENCY_LIST,
            )
        }
        if (device.isVirtualTuner) {
            viewModelScope.launch {
                val names = withContext(Dispatchers.IO) {
                    dvbTunerRepository.loadVirtualTunerChannelNames(device)
                }
                _uiState.update { st ->
                    if (st.targetTunerDeviceId == device.id) {
                        st.copy(virtualTunerChannelNames = names)
                    } else st
                }
            }
        }
    }

    fun closeTunerFrequencyList() {
        _uiState.update {
            it.copy(
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_EDITOR,
            )
        }
    }

    fun openAddManualFrequency() {
        val state = _uiState.value
        val device = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId }
        if (device?.isVirtualTuner == true) return
        _uiState.update {
            it.copy(
                editingFrequencyId = null,
                editingFrequencyRaw = "",
                editingSymbolRateRaw = "",
                editingFecRaw = "",
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_FREQUENCY_EDITOR,
            )
        }
    }

    fun openEditFrequency(entry: TunerFrequencyEntry) {
        val state = _uiState.value
        val device = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId }
        if (device?.isVirtualTuner == true) return
        val mhzStr = String.format(java.util.Locale.US, "%.3f", entry.frequencyHz / 1_000_000.0)
        _uiState.update {
            it.copy(
                editingFrequencyId = entry.id,
                editingFrequencyRaw = mhzStr,
                editingSymbolRateRaw = entry.symbolRate,
                editingFecRaw = entry.fec,
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_FREQUENCY_EDITOR,
            )
        }
    }

    fun updateEditingFrequencyFields(freq: String, symbolRate: String, fec: String) {
        _uiState.update {
            it.copy(
                editingFrequencyRaw = freq,
                editingSymbolRateRaw = symbolRate,
                editingFecRaw = fec,
                editorErrorMessage = null,
            )
        }
    }

    fun closeTunerFrequencyEditor() {
        _uiState.update {
            it.copy(
                editingFrequencyId = null,
                editorErrorMessage = null,
                overlayMode = OverlayMode.TUNER_FREQUENCY_LIST,
            )
        }
    }

    fun saveEditingFrequency() {
        val state = _uiState.value
        val s = state.strings
        val deviceId = state.targetTunerDeviceId
        val device = state.availableTunerDevices.firstOrNull { it.id == deviceId }
        if (device?.isVirtualTuner == true || deviceId.isBlank()) return

        val parsedHz = DvbFrequencyCatalog.parseFrequencyInputToHz(state.editingFrequencyRaw)
        if (parsedHz == null || parsedHz <= 0L) {
            _uiState.update { it.copy(editorErrorMessage = s.tunerInvalidFrequencyError) }
            return
        }

        val cleanSr = state.editingSymbolRateRaw.trim().let { raw ->
            if (raw.isBlank()) ""
            else if (raw.all { it.isDigit() }) "$raw kS/s"
            else raw
        }
        val cleanFec = state.editingFecRaw.trim().uppercase(java.util.Locale.US)

        val existing = state.config.tunerFrequencies
        val editId = state.editingFrequencyId
        val savedEntry: TunerFrequencyEntry
        val updatedFreqs = if (editId != null && existing.any { it.id == editId }) {
            val prev = existing.first { it.id == editId }
            savedEntry = prev.copy(
                frequencyHz = parsedHz,
                symbolRate = cleanSr,
                fec = cleanFec,
            )
            existing.map { item -> if (item.id == editId) savedEntry else item }
        } else {
            savedEntry = TunerFrequencyEntry(
                deviceId = deviceId,
                frequencyHz = parsedHz,
                symbolRate = cleanSr,
                fec = cleanFec,
                standard = device?.standard.orEmpty(),
            )
            mergeFrequencyEntries(existing, listOf(savedEntry))
        }

        val updatedConfig = state.config.copy(tunerFrequencies = updatedFreqs)
        _uiState.update {
            it.copy(
                config = updatedConfig,
                draftConfig = updatedConfig,
                editingFrequencyId = null,
                editorErrorMessage = null,
            )
        }

        viewModelScope.launch {
            configRepository.saveTunerScanData(updatedFreqs, updatedConfig.scannedTunerChannels)
        }

        // Immediately attempt to tune this frequency and recover all broadcast channels on it
        if (device != null) {
            tuneSingleFrequencyNow(device, savedEntry)
        } else {
            _uiState.update { it.copy(overlayMode = OverlayMode.TUNER_FREQUENCY_LIST) }
        }
    }

    private fun tuneSingleFrequencyNow(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
    ) {
        val s = _uiState.value.strings
        val hasNativeSetup = dvbTunerRepository.getNativeTunerSetupIntent(device) != null
        tunerScanJob?.cancel()
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.TUNER_SCANNING,
                tunerScanState = TunerScanUiState(
                    deviceId = device.id,
                    deviceName = device.displayNameWithModel,
                    countryName = freqEntry.frequencyMhzLabel,
                    isDownloadingTable = false,
                    isScanning = true,
                    isCompleted = false,
                    hasNativeTvSetupIntent = hasNativeSetup,
                    returnToFrequencyListOnClose = true,
                    currentIndex = 1,
                    totalFrequencies = 1,
                    currentFrequencyLabel = freqEntry.frequencyMhzLabel,
                    statusNote = s.formatTunerScanProgress(1, 1, freqEntry.frequencyMhzLabel),
                ),
            )
        }

        tunerScanJob = viewModelScope.launch {
            var activeDevice = device
            if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
                _uiState.update { st ->
                    st.copy(
                        tunerScanState = st.tunerScanState.copy(
                            statusNote = st.strings.tunerDriverConnectingStatus,
                        )
                    )
                }
                when (val conn = ensureDvbDriverConnected()) {
                    is DvbDriverConnectOutcome.Failed -> {
                        _uiState.update { st ->
                            st.copy(
                                tunerScanState = st.tunerScanState.copy(
                                    isScanning = false,
                                    isCompleted = true,
                                    statusNote = st.strings.formatTunerDriverError(conn.errorCode),
                                )
                            )
                        }
                        return@launch
                    }
                    is DvbDriverConnectOutcome.Connected -> {
                        activeDevice = _uiState.value.availableTunerDevices
                            .firstOrNull { it.id == device.id } ?: device
                        _uiState.update { st ->
                            st.copy(
                                tunerScanState = st.tunerScanState.copy(
                                    deviceName = activeDevice.displayNameWithModel,
                                    statusNote = st.strings.formatTunerScanProgress(1, 1, freqEntry.frequencyMhzLabel),
                                )
                            )
                        }
                    }
                }
            }

            val availableDeviceChannels = withContext(Dispatchers.IO) {
                dvbTunerRepository.queryRawDeviceChannels(activeDevice)
            }
            val outcome = hardwareTunerEngine.tuneAndScanFrequency(
                device = activeDevice,
                freqEntry = freqEntry,
                cachedTifChannels = availableDeviceChannels,
            )

            val lockedCount = if (outcome.kind == HardwareTuneResultKind.LOCKED_WITH_CHANNELS ||
                outcome.kind == HardwareTuneResultKind.LOCKED_NO_PSI
            ) 1 else 0
            val halRestricted = activeDevice.sourceKind != TunerSourceKind.ANDROID_DVB_DRIVER &&
                outcome.kind == HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED &&
                outcome.channels.isEmpty()

            val currentCfg = _uiState.value.config
            val updatedFreqs = currentCfg.tunerFrequencies.map { f ->
                if (f.id == freqEntry.id ||
                    (f.deviceId == freqEntry.deviceId && kotlin.math.abs(f.frequencyHz - freqEntry.frequencyHz) <= 500_000L)
                ) {
                    f.copy(channelsFound = outcome.channels.size)
                } else f
            }
            val mergedChannels = mergeScannedChannels(currentCfg.scannedTunerChannels, outcome.channels)
            val updatedConfig = currentCfg.copy(
                tunerFrequencies = updatedFreqs,
                scannedTunerChannels = mergedChannels,
            )
            configRepository.saveTunerScanData(updatedFreqs, mergedChannels)

            if (activeDevice.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
                dvbDriverClient.disconnectAsync()
            }

            _uiState.update { st ->
                st.copy(
                    config = updatedConfig,
                    draftConfig = updatedConfig,
                    tunerScanState = st.tunerScanState.copy(
                        isScanning = false,
                        isCompleted = true,
                        halAccessRestricted = halRestricted,
                        lockedFrequenciesCount = lockedCount,
                        detectedChannelsCount = outcome.channels.size,
                        statusNote = st.strings.tunerScanCompletedStatus,
                    ),
                )
            }
        }
    }

    fun requestDeleteFrequency(entry: TunerFrequencyEntry) {
        val state = _uiState.value
        val device = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId }
        if (device?.isVirtualTuner == true) return
        _uiState.update {
            it.copy(
                pendingDeleteFrequency = entry,
                overlayMode = OverlayMode.TUNER_FREQUENCY_DELETE_CONFIRM,
            )
        }
    }

    fun cancelDeleteFrequency() {
        _uiState.update {
            it.copy(
                pendingDeleteFrequency = null,
                overlayMode = OverlayMode.TUNER_FREQUENCY_LIST,
            )
        }
    }

    fun confirmDeleteFrequency() {
        val target = _uiState.value.pendingDeleteFrequency ?: return
        _uiState.update {
            it.copy(
                pendingDeleteFrequency = null,
                overlayMode = OverlayMode.TUNER_FREQUENCY_LIST,
            )
        }
        deleteFrequencyEntry(target.id)
    }

    fun openFrequencyChannels(entry: TunerFrequencyEntry) {
        val state = _uiState.value
        val device = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId } ?: return
        if (device.isVirtualTuner) return
        _uiState.update {
            it.copy(
                viewingFrequencyEntry = entry,
                viewingFrequencyChannels = emptyList(),
                overlayMode = OverlayMode.TUNER_FREQUENCY_CHANNELS,
            )
        }
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                dvbTunerRepository.getChannelsForFrequency(device, entry, state.config.scannedTunerChannels)
            }
            _uiState.update { st ->
                if (st.viewingFrequencyEntry?.id == entry.id) {
                    st.copy(viewingFrequencyChannels = found)
                } else st
            }
        }
    }

    fun closeFrequencyChannels() {
        _uiState.update {
            it.copy(
                viewingFrequencyEntry = null,
                viewingFrequencyChannels = emptyList(),
                overlayMode = OverlayMode.TUNER_FREQUENCY_LIST,
            )
        }
    }

    fun deleteFrequencyEntry(entryId: String) {
        val state = _uiState.value
        val device = state.availableTunerDevices.firstOrNull { it.id == state.targetTunerDeviceId }
        if (device?.isVirtualTuner == true) return
        val target = state.config.tunerFrequencies.firstOrNull { it.id == entryId } ?: return
        val remainingFreqs = state.config.tunerFrequencies.filterNot { it.id == entryId }
        val remainingChannels = state.config.scannedTunerChannels.filterNot { ch ->
            ch.deviceId == target.deviceId &&
                kotlin.math.abs(ch.frequencyHz - target.frequencyHz) <= 500_000L
        }
        val updatedConfig = state.config.copy(
            tunerFrequencies = remainingFreqs,
            scannedTunerChannels = remainingChannels,
        )
        _uiState.update {
            it.copy(
                config = updatedConfig,
                draftConfig = updatedConfig,
            )
        }
        viewModelScope.launch {
            configRepository.saveTunerScanData(remainingFreqs, remainingChannels)
        }
    }

    private fun mergeFrequencyEntries(
        existing: List<TunerFrequencyEntry>,
        incoming: List<TunerFrequencyEntry>,
    ): List<TunerFrequencyEntry> {
        val result = existing.toMutableList()
        for (entry in incoming) {
            val matchIdx = result.indexOfFirst {
                it.deviceId == entry.deviceId &&
                    kotlin.math.abs(it.frequencyHz - entry.frequencyHz) <= 500_000L
            }
            if (matchIdx >= 0) {
                val prev = result[matchIdx]
                result[matchIdx] = prev.copy(
                    frequencyHz = entry.frequencyHz,
                    symbolRate = entry.symbolRate.ifBlank { prev.symbolRate },
                    fec = entry.fec.ifBlank { prev.fec },
                    standard = entry.standard.ifBlank { prev.standard },
                    channelsFound = maxOf(prev.channelsFound, entry.channelsFound),
                )
            } else {
                result.add(entry)
            }
        }
        return result.sortedWith(compareBy<TunerFrequencyEntry> { it.deviceId }.thenBy { it.frequencyHz })
    }

    private fun mergeScannedChannels(
        existing: List<ScannedTunerChannelRecord>,
        incoming: List<ScannedTunerChannelRecord>,
    ): List<ScannedTunerChannelRecord> {
        val map = LinkedHashMap<String, ScannedTunerChannelRecord>()
        existing.forEach { map[it.id] = it }
        incoming.forEach { map[it.id] = it }
        return map.values.sortedBy { it.number }
    }

    fun saveInternalTunerSelection(activateImmediately: Boolean) {
        val state = _uiState.value
        val s = state.strings
        val chosenId = state.editingTunerDeviceId.takeIf { id ->
            state.availableTunerDevices.any { it.id == id }
        } ?: state.availableTunerDevices.firstOrNull()?.id.orEmpty()

        if (chosenId.isBlank()) {
            _uiState.update { it.copy(editorErrorMessage = s.internalTunerNoDevicesFound) }
            return
        }

        val isCurrentlyTunerActive = state.config.activeProfileId == PlaylistProfile.FIXED_TUNER_PROFILE_ID
        val updatedConfig = if (activateImmediately || isCurrentlyTunerActive) {
            val tunerProfile = PlaylistProfile.fixedInternalTunerProfile(s.internalTunerName)
            state.config
                .withActiveProfile(tunerProfile)
                .copy(
                    selectedTunerDeviceId = chosenId,
                    hasCompletedInitialSetup = if (activateImmediately) true else state.config.hasCompletedInitialSetup,
                )
        } else {
            state.config.copy(selectedTunerDeviceId = chosenId)
        }

        if (activateImmediately) {
            _uiState.update {
                it.copy(
                    config = updatedConfig,
                    draftConfig = updatedConfig,
                    editorErrorMessage = null,
                    overlayMode = OverlayMode.SETTINGS,
                )
            }
            viewModelScope.launch {
                configRepository.saveConfig(updatedConfig)
                loadPlaylistAndEpg(updatedConfig, keepSettingsOpenOnError = true)
            }
        } else {
            _uiState.update {
                it.copy(
                    config = updatedConfig,
                    draftConfig = updatedConfig,
                    editorErrorMessage = null,
                    overlayMode = OverlayMode.PLAYLIST_MANAGER,
                )
            }
            viewModelScope.launch {
                configRepository.saveSelectedTunerDeviceId(chosenId)
            }
        }
    }

    // --- Multi-Playlist Profile Manager & Editor ---

    fun openPlaylistManager() {
        refreshTunerDevices()
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.PLAYLIST_MANAGER,
                pendingDeleteProfile = null,
                editorErrorMessage = null,
            )
        }
    }

    fun closePlaylistManager() {
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.SETTINGS,
                pendingDeleteProfile = null,
                editorErrorMessage = null,
            )
        }
    }

    fun openCreatePlaylistDialog() {
        val state = _uiState.value
        val s = state.strings
        val nextNum = state.config.profiles.size + 1
        _uiState.update {
            it.copy(
                editingProfile = PlaylistProfile(
                    name = "${s.playlistDefaultNamePrefix} $nextNum",
                    m3uMode = M3uSourceMode.URL,
                    xmltvMode = XmltvSourceMode.DUMMY,
                ),
                isCreatingNewProfile = true,
                editorErrorMessage = null,
                overlayMode = OverlayMode.PLAYLIST_EDITOR,
            )
        }
    }

    fun openEditPlaylistDialog(profile: PlaylistProfile) {
        if (profile.isFixedDemo) return
        if (profile.isFixedInternalTuner) {
            openInternalTunerEditor()
            return
        }
        val editableMode = if (profile.m3uMode == M3uSourceMode.FILE) M3uSourceMode.FILE else M3uSourceMode.URL
        _uiState.update {
            it.copy(
                editingProfile = profile.copy(m3uMode = editableMode),
                isCreatingNewProfile = false,
                editorErrorMessage = null,
                overlayMode = OverlayMode.PLAYLIST_EDITOR,
            )
        }
    }

    fun updateEditingProfile(updated: PlaylistProfile) {
        _uiState.update {
            it.copy(
                editingProfile = updated,
                editorErrorMessage = null,
            )
        }
    }

    fun closePlaylistEditor() {
        _uiState.update {
            it.copy(
                editingProfile = null,
                editorErrorMessage = null,
                overlayMode = OverlayMode.PLAYLIST_MANAGER,
            )
        }
    }

    fun saveEditingProfile(activateImmediately: Boolean) {
        val state = _uiState.value
        val s = state.strings
        val rawDraft = state.editingProfile ?: return
        val enforcedMode = if (rawDraft.m3uMode == M3uSourceMode.FILE) M3uSourceMode.FILE else M3uSourceMode.URL
        val draft = rawDraft.copy(m3uMode = enforcedMode)
        if (!draft.hasValidM3uSource()) {
            _uiState.update { it.copy(editorErrorMessage = s.invalidM3uError) }
            return
        }

        val fallbackName = when (draft.m3uMode) {
            M3uSourceMode.FILE -> draft.m3uFileName.ifBlank { "${s.playlistDefaultNamePrefix} ${state.config.profiles.size + 1}" }
            else -> "${s.playlistDefaultNamePrefix} ${state.config.profiles.size + 1}"
        }
        val cleanProfile = draft.copy(
            name = draft.name.trim().ifBlank { fallbackName },
            m3uUrl = draft.m3uUrl.trim(),
            m3uUsername = if (draft.m3uMode == M3uSourceMode.URL) draft.m3uUsername.trim() else "",
            m3uPassword = if (draft.m3uMode == M3uSourceMode.URL) draft.m3uPassword else "",
            xmltvUrl = draft.xmltvUrl.trim(),
            xmltvUsername = if (draft.xmltvMode == XmltvSourceMode.URL) draft.xmltvUsername.trim() else "",
            xmltvPassword = if (draft.xmltvMode == XmltvSourceMode.URL) draft.xmltvPassword else "",
        )

        val currentProfiles = state.config.profiles.filterNot { it.isFixed }
        val updatedProfiles = if (currentProfiles.any { it.id == cleanProfile.id }) {
            currentProfiles.map { if (it.id == cleanProfile.id) cleanProfile else it }
        } else {
            currentProfiles + cleanProfile
        }

        val shouldActivate = activateImmediately
        val isEditingActive = state.config.activeProfileId == cleanProfile.id

        val updatedConfig = when {
            shouldActivate || isEditingActive -> state.config
                .copy(profiles = updatedProfiles)
                .withActiveProfile(cleanProfile)
                .copy(hasCompletedInitialSetup = if (shouldActivate) true else state.config.hasCompletedInitialSetup)
            else -> state.config.copy(profiles = updatedProfiles)
        }

        if (shouldActivate) {
            _uiState.update {
                it.copy(
                    config = updatedConfig,
                    draftConfig = updatedConfig,
                    editingProfile = null,
                    editorErrorMessage = null,
                    overlayMode = OverlayMode.SETTINGS,
                )
            }
            viewModelScope.launch {
                configRepository.saveConfig(updatedConfig)
                loadPlaylistAndEpg(updatedConfig, keepSettingsOpenOnError = true)
            }
        } else {
            _uiState.update {
                it.copy(
                    config = updatedConfig,
                    draftConfig = updatedConfig,
                    editingProfile = null,
                    editorErrorMessage = null,
                    overlayMode = OverlayMode.PLAYLIST_MANAGER,
                )
            }
            viewModelScope.launch {
                configRepository.saveConfig(updatedConfig)
            }
        }
    }

    fun selectPlaylistProfile(profileId: String) {
        when (profileId) {
            PlaylistProfile.FIXED_DEMO_PROFILE_ID -> {
                loadDemoQuick()
                return
            }
            PlaylistProfile.FIXED_TUNER_PROFILE_ID -> {
                selectInternalTunerPlaylist()
                return
            }
        }
        val state = _uiState.value
        val target = state.config.profiles.firstOrNull { it.id == profileId } ?: return
        val updatedConfig = state.config.withActiveProfile(target).copy(hasCompletedInitialSetup = true)
        _uiState.update {
            it.copy(
                config = updatedConfig,
                draftConfig = updatedConfig,
                overlayMode = OverlayMode.SETTINGS,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            configRepository.saveConfig(updatedConfig)
            loadPlaylistAndEpg(updatedConfig, keepSettingsOpenOnError = true)
        }
    }

    fun requestDeletePlaylist(profile: PlaylistProfile) {
        if (profile.isFixed) return
        _uiState.update {
            it.copy(
                pendingDeleteProfile = profile,
                overlayMode = OverlayMode.PLAYLIST_DELETE_CONFIRM,
            )
        }
    }

    fun cancelDeletePlaylist() {
        _uiState.update {
            it.copy(
                pendingDeleteProfile = null,
                overlayMode = OverlayMode.PLAYLIST_MANAGER,
            )
        }
    }

    fun confirmDeletePlaylist() {
        val target = _uiState.value.pendingDeleteProfile ?: return
        _uiState.update {
            it.copy(
                pendingDeleteProfile = null,
                overlayMode = OverlayMode.PLAYLIST_MANAGER,
            )
        }
        deletePlaylistProfile(target.id)
    }

    fun deletePlaylistProfile(profileId: String) {
        if (profileId == PlaylistProfile.FIXED_DEMO_PROFILE_ID ||
            profileId == PlaylistProfile.FIXED_TUNER_PROFILE_ID
        ) return
        val state = _uiState.value
        val remaining = state.config.profiles.filterNot { it.id == profileId || it.isFixed }
        val deletedWasActive = state.config.activeProfileId == profileId

        val updatedConfig = if (deletedWasActive) {
            val nextActive = remaining.firstOrNull()
            if (nextActive != null) {
                state.config.copy(profiles = remaining).withActiveProfile(nextActive)
            } else {
                AppConfig(
                    appLanguageCode = state.config.appLanguageCode,
                    appThemeId = state.config.appThemeId,
                    selectedTunerDeviceId = state.config.selectedTunerDeviceId,
                    hasCompletedInitialSetup = false,
                    profiles = emptyList(),
                    activeProfileId = "",
                )
            }
        } else {
            state.config.copy(profiles = remaining)
        }

        _uiState.update {
            it.copy(
                config = updatedConfig,
                draftConfig = updatedConfig,
            )
        }
        viewModelScope.launch {
            configRepository.saveConfig(updatedConfig)
            if (deletedWasActive && updatedConfig.activeProfile != null && updatedConfig.hasValidM3uSource()) {
                loadPlaylistAndEpg(updatedConfig, keepSettingsOpenOnError = true)
            } else if (deletedWasActive && updatedConfig.profiles.isEmpty()) {
                playerManager.stop()
                _uiState.update { st -> st.copy(channels = emptyList(), currentChannelIndex = 0) }
            }
        }
    }

    fun openLanguageDialog() {
        val currentIdx = AppLanguage.entries.indexOf(_uiState.value.appLanguage).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.LANGUAGE_DIALOG,
                focusedDialogIndex = currentIdx,
            )
        }
    }

    fun selectLanguageAt(index: Int) {
        val chosen = AppLanguage.entries.getOrNull(index) ?: return
        val newStrings = AppStringsProvider.forLanguage(chosen)
        playerManager.updateStrings(newStrings)

        _uiState.update { state ->
            val updatedConfig = state.config.copy(appLanguageCode = chosen.code)
            val updatedDraft = state.draftConfig.copy(appLanguageCode = chosen.code)
            state.copy(
                appLanguage = chosen,
                strings = newStrings,
                config = updatedConfig,
                draftConfig = updatedDraft,
                overlayMode = OverlayMode.SETTINGS,
                statusMessage = if (state.channels.isEmpty()) newStrings.initialSetupPrompt else null,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            configRepository.saveLanguageCode(chosen.code)
        }
    }

    fun closeLanguageDialog() {
        _uiState.update { it.copy(overlayMode = OverlayMode.SETTINGS) }
    }

    fun openThemeDialog() {
        val currentIdx = AppTheme.entries.indexOf(_uiState.value.appTheme).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.THEME_DIALOG,
                focusedDialogIndex = currentIdx,
            )
        }
    }

    fun selectThemeAt(index: Int) {
        val chosen = AppTheme.entries.getOrNull(index) ?: return
        _uiState.update { state ->
            val updatedConfig = state.config.copy(appThemeId = chosen.id)
            val updatedDraft = state.draftConfig.copy(appThemeId = chosen.id)
            state.copy(
                appTheme = chosen,
                config = updatedConfig,
                draftConfig = updatedDraft,
                overlayMode = OverlayMode.SETTINGS,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            configRepository.saveThemeId(chosen.id)
        }
    }

    fun closeThemeDialog() {
        _uiState.update { it.copy(overlayMode = OverlayMode.SETTINGS) }
    }

    fun epgPageStep(deltaRows: Int) {
        val state = _uiState.value
        val channels = state.channels
        if (channels.isEmpty()) return
        val nextCh = (state.epgFocusedChannelIndex + deltaRows).coerceIn(0, channels.lastIndex)
        _uiState.update { it.copy(epgFocusedChannelIndex = nextCh) }
    }

    fun epgShiftHours(hours: Int) {
        val deltaMs = hours * 60L * 60L * 1000L
        _uiState.update { state ->
            val nextCursor = state.epgFocusedTimeCursorMs + deltaMs
            val nextWindow = alignTimeToHalfHour(state.epgWindowStartMs + deltaMs)
            state.copy(
                epgFocusedTimeCursorMs = nextCursor,
                epgWindowStartMs = nextWindow,
            )
        }
    }

    fun dismissSettings() {
        if (_uiState.value.channels.isNotEmpty()) {
            _uiState.update { it.copy(overlayMode = OverlayMode.NONE, errorMessage = null) }
        }
    }

    private fun loadPlaylistAndEpg(
        config: AppConfig,
        keepSettingsOpenOnError: Boolean,
        initialStatus: String? = null,
    ) {
        viewModelScope.launch {
            val s = _uiState.value.strings
            _uiState.update {
                it.copy(
                    isLoadingContent = true,
                    errorMessage = null,
                    statusMessage = initialStatus ?: s.loadingM3uStatus,
                )
            }

            try {
                if (config.m3uMode == M3uSourceMode.INTERNAL_TUNER) {
                    val devices = dvbTunerRepository.detectConnectedTuners()
                    val selectedDevice = devices.firstOrNull { it.id == config.selectedTunerDeviceId }
                        ?: devices.firstOrNull()
                        ?: throw IllegalStateException(_uiState.value.strings.internalTunerNoDevicesFound)

                    playerManager.setStreamCredentials("", "", "")
                    playerManager.setActiveTunerDevice(selectedDevice)
                    _uiState.update {
                        it.copy(
                            availableTunerDevices = devices,
                            statusMessage = it.strings.internalTunerLoadingStatus,
                        )
                    }

                    val now = System.currentTimeMillis()
                    val tunerResult = withContext(Dispatchers.IO) {
                        dvbTunerRepository.loadChannelsAndEpg(
                            device = selectedDevice,
                            nowMs = now,
                            missingEpgBehavior = config.missingEpgBehavior,
                            savedFrequencies = config.tunerFrequencies,
                            scannedChannels = config.scannedTunerChannels,
                        )
                    }
                    if (tunerResult.channels.isEmpty()) {
                        throw IllegalStateException(_uiState.value.strings.internalTunerNoChannelsError)
                    }

                    val currentStrings = _uiState.value.strings
                    val safeIndex = config.lastChannelIndex.coerceIn(0, tunerResult.channels.lastIndex)
                    val epgLabel = if (tunerResult.epgData.isDummy) currentStrings.dummyXmltvTag else currentStrings.internalTunerEpgTag
                    val normalizedConfig = config.copy(selectedTunerDeviceId = selectedDevice.id)

                    _uiState.update {
                        it.copy(
                            channels = tunerResult.channels,
                            currentChannelIndex = safeIndex,
                            epgData = tunerResult.epgData,
                            config = normalizedConfig,
                            draftConfig = normalizedConfig,
                            isLoadingContent = false,
                            statusMessage = currentStrings.formatChannelsReady(tunerResult.channels.size, epgLabel),
                            errorMessage = null,
                            overlayMode = OverlayMode.BANNER,
                            isInfoExpanded = false,
                            focusedBannerIconIndex = 0,
                        )
                    }

                    tuneToChannelIndex(safeIndex, showBanner = true, autoHideMs = 6000L)
                    return@launch
                }

                playerManager.setActiveTunerDevice(null)
                if (config.m3uMode == M3uSourceMode.URL) {
                    playerManager.setStreamCredentials(config.m3uUrl, config.m3uUsername, config.m3uPassword)
                } else {
                    playerManager.setStreamCredentials("", "", "")
                }

                val m3uText = when (config.m3uMode) {
                    M3uSourceMode.DEMO -> DemoPlaylist.M3U_CONTENT
                    M3uSourceMode.URL -> contentLoader.loadTextFromUrl(
                        url = config.m3uUrl,
                        username = config.m3uUsername,
                        password = config.m3uPassword,
                    )
                    M3uSourceMode.FILE -> contentLoader.loadTextFromUriOrPath(config.m3uFileUri)
                    M3uSourceMode.INTERNAL_TUNER -> ""
                }

                val parsedChannels = M3uParser.parse(m3uText)
                if (parsedChannels.isEmpty()) {
                    throw IllegalStateException(_uiState.value.strings.noChannelsFoundError)
                }

                _uiState.update {
                    it.copy(statusMessage = it.strings.formatChannelsFound(parsedChannels.size))
                }

                val now = System.currentTimeMillis()
                val epgData = loadOrGenerateEpg(config, parsedChannels, now)

                val currentStrings = _uiState.value.strings
                val safeIndex = config.lastChannelIndex.coerceIn(0, parsedChannels.lastIndex)
                val epgLabel = if (epgData.isDummy) currentStrings.dummyXmltvTag else currentStrings.xmltvLoadedTag

                _uiState.update {
                    it.copy(
                        channels = parsedChannels,
                        currentChannelIndex = safeIndex,
                        epgData = epgData,
                        config = config,
                        draftConfig = config,
                        isLoadingContent = false,
                        statusMessage = currentStrings.formatChannelsReady(parsedChannels.size, epgLabel),
                        errorMessage = null,
                        overlayMode = OverlayMode.BANNER,
                        isInfoExpanded = false,
                        focusedBannerIconIndex = 0,
                    )
                }

                tuneToChannelIndex(safeIndex, showBanner = true, autoHideMs = 6000L)
            } catch (e: Exception) {
                val currentStrings = _uiState.value.strings
                _uiState.update {
                    it.copy(
                        isLoadingContent = false,
                        errorMessage = e.message ?: currentStrings.m3uLoadFailedError,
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
            return DummyXmltvGenerator.generateEpgData(channels, nowMs, config.missingEpgBehavior)
        }

        return try {
            val realEpg = when (config.xmltvMode) {
                XmltvSourceMode.URL -> contentLoader.useStreamFromUrl(
                    url = config.xmltvUrl,
                    username = config.xmltvUsername,
                    password = config.xmltvPassword,
                ) { stream ->
                    XmltvParser.parse(stream, isDummy = false)
                }
                XmltvSourceMode.FILE -> contentLoader.useStreamFromUriOrPath(config.xmltvFileUri) { stream ->
                    XmltvParser.parse(stream, isDummy = false)
                }
                XmltvSourceMode.DUMMY -> DummyXmltvGenerator.generateEpgData(channels, nowMs, config.missingEpgBehavior)
            }
            if (realEpg.programsByChannelKey.isEmpty()) {
                DummyXmltvGenerator.generateEpgData(channels, nowMs, config.missingEpgBehavior)
            } else {
                DummyXmltvGenerator.fillMissingChannelsWithDummy(channels, realEpg, nowMs, config.missingEpgBehavior)
            }
        } catch (_: Exception) {
            DummyXmltvGenerator.generateEpgData(channels, nowMs, config.missingEpgBehavior)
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

        dvbDriverPlayJob?.cancel()
        val isDvbDriverChannel = channel.isTunerChannel &&
            (channel.tunerParams?.tunerDeviceId == DvbTunerRepository.ANDROID_DVB_DRIVER_DEVICE_ID ||
                channel.streamUrl.startsWith("dvbdriver://"))

        if (isDvbDriverChannel) {
            playerManager.prepareExternalTunerBuffering(channel)
            dvbDriverPlayJob = viewModelScope.launch {
                when (val conn = ensureDvbDriverConnected()) {
                    is DvbDriverConnectOutcome.Failed -> {
                        playerManager.reportExternalTunerError(
                            channel,
                            _uiState.value.strings.formatTunerDriverError(conn.errorCode),
                        )
                    }
                    is DvbDriverConnectOutcome.Connected -> {
                        val streamUrl = dvbDriverClient.prepareLiveStreamUrl(channel)
                        if (streamUrl != null) {
                            playerManager.playChannel(channel.copy(streamUrl = streamUrl))
                        } else {
                            playerManager.reportExternalTunerError(
                                channel,
                                _uiState.value.strings.formatTunerDriverError("TUNE_FAILED"),
                            )
                        }
                    }
                }
            }
        } else {
            dvbDriverClient.stopLiveStreamBridge()
            if (dvbDriverClient.isConnected()) {
                viewModelScope.launch { dvbDriverClient.disconnectAsync() }
            }
            playerManager.playChannel(channel)
        }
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

            BannerActionIcon.STATS -> {
                openStreamStats()
            }

            BannerActionIcon.AUDIO -> {
                cancelBannerAutoHide()
                playerManager.refreshCurrentTracks()
                val tracks = playerManager.state.value.audioTracks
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
                playerManager.refreshCurrentTracks()
                val tracks = playerManager.state.value.subtitleTracks
                val selectedIdx = tracks.indexOfFirst { it.isSelected }.coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        overlayMode = OverlayMode.SUBTITLE_DIALOG,
                        focusedDialogIndex = selectedIdx,
                    )
                }
            }

            BannerActionIcon.TELETEXT -> {
                if (_uiState.value.teletextState.hasTeletext) {
                    openTeletext()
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

    fun openStreamStats() {
        cancelBannerAutoHide()
        playerManager.refreshCurrentTracks()
        playerManager.refreshStatsSnapshot()
        _uiState.update { it.copy(overlayMode = OverlayMode.STATS_DIALOG) }
    }

    fun openTeletext() {
        if (!_uiState.value.teletextState.hasTeletext) return
        cancelBannerAutoHide()
        playerManager.teletextEngine.setViewerOpen(true)
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.TELETEXT,
                isInfoExpanded = false,
                focusedTeletextToolbarIndex = 0,
                isTeletextKeypadOpen = false,
                focusedTeletextKeypadIndex = 0,
            )
        }
    }

    fun closeTeletext() {
        playerManager.teletextEngine.setViewerOpen(false)
        _uiState.update {
            it.copy(
                overlayMode = OverlayMode.NONE,
                isTeletextKeypadOpen = false,
            )
        }
    }

    fun closeTeletextKeypad() {
        _uiState.update { it.copy(isTeletextKeypadOpen = false) }
    }

    fun onTeletextKeypadDigit(digit: Int) {
        if (digit < 0) {
            playerManager.teletextEngine.clearDigitBuffer()
            return
        }
        val wasTwoDigits = _uiState.value.teletextState.digitBuffer.length == 2
        playerManager.teletextEngine.inputDigit(digit)
        if (wasTwoDigits) {
            _uiState.update { it.copy(isTeletextKeypadOpen = false) }
        }
    }

    fun executeTeletextToolbarAction(action: TeletextToolbarAction) {
        _uiState.update { it.copy(focusedTeletextToolbarIndex = action.ordinal) }
        val engine = playerManager.teletextEngine
        when (action) {
            TeletextToolbarAction.FASTEXT_RED -> engine.activateFastext(0)
            TeletextToolbarAction.FASTEXT_GREEN -> engine.activateFastext(1)
            TeletextToolbarAction.FASTEXT_YELLOW -> engine.activateFastext(2)
            TeletextToolbarAction.FASTEXT_BLUE -> engine.activateFastext(3)
            TeletextToolbarAction.KEYPAD -> {
                _uiState.update {
                    it.copy(
                        isTeletextKeypadOpen = !it.isTeletextKeypadOpen,
                        focusedTeletextKeypadIndex = 0,
                    )
                }
            }
            TeletextToolbarAction.INDEX -> engine.goToIndex()
            TeletextToolbarAction.SUBPAGE_PREV -> engine.stepSubpage(-1)
            TeletextToolbarAction.SUBPAGE_NEXT -> engine.stepSubpage(+1)
            TeletextToolbarAction.HOLD -> engine.toggleHold()
            TeletextToolbarAction.REVEAL -> engine.toggleReveal()
            TeletextToolbarAction.MIX -> engine.toggleTransparentMix()
            TeletextToolbarAction.ZOOM -> engine.cycleZoomMode()
            TeletextToolbarAction.CLOSE -> closeTeletext()
        }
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
     * Centralized Android TV remote control key-down handler.
     * Returns true if the key event was consumed.
     */
    fun handleRemoteKeyDown(keyCode: Int): Boolean {
        val state = _uiState.value

        if (state.overlayMode == OverlayMode.PLAYLIST_DELETE_CONFIRM) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                cancelDeletePlaylist()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_DELETE_CONFIRM) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                cancelDeleteFrequency()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_CHANNELS) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                closeFrequencyChannels()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_EDITOR) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                closeTunerFrequencyEditor()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.TUNER_FREQUENCY_LIST) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                closeTunerFrequencyList()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.TUNER_SCANNING) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                stopOrCloseTunerScan()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.TUNER_EDITOR) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                closeInternalTunerEditor()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.PLAYLIST_EDITOR) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                closePlaylistEditor()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.PLAYLIST_MANAGER) {
            if (keyCode == KeyEvent.KEYCODE_BACK && !state.isLoadingContent) {
                closePlaylistManager()
                return true
            }
            return false
        }

        if (state.overlayMode == OverlayMode.SETTINGS) {
            if (keyCode == KeyEvent.KEYCODE_BACK && state.channels.isNotEmpty() && !state.isLoadingContent) {
                dismissSettings()
                return true
            }
            return false
        }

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
            OverlayMode.STATS_DIALOG -> handleKeyInStatsDialog(keyCode)
            OverlayMode.TELETEXT -> handleKeyInTeletext(keyCode)
            OverlayMode.LANGUAGE_DIALOG -> handleKeyInLanguageDialog(keyCode)
            OverlayMode.THEME_DIALOG -> handleKeyInThemeDialog(keyCode)
            OverlayMode.TUNER_COUNTRY_PICKER -> handleKeyInTunerCountryPicker(keyCode)
            OverlayMode.EPG -> handleKeyInEpg(keyCode)
            OverlayMode.SETTINGS,
            OverlayMode.PLAYLIST_MANAGER,
            OverlayMode.PLAYLIST_EDITOR,
            OverlayMode.PLAYLIST_DELETE_CONFIRM,
            OverlayMode.TUNER_EDITOR,
            OverlayMode.TUNER_SCANNING,
            OverlayMode.TUNER_FREQUENCY_LIST,
            OverlayMode.TUNER_FREQUENCY_EDITOR,
            OverlayMode.TUNER_FREQUENCY_DELETE_CONFIRM,
            OverlayMode.TUNER_FREQUENCY_CHANNELS,
            -> false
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
        KeyEvent.KEYCODE_TV_TELETEXT, KeyEvent.KEYCODE_T -> {
            if (_uiState.value.teletextState.hasTeletext) {
                openTeletext()
                true
            } else {
                false
            }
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
                var next = (state.focusedBannerIconIndex - 1 + iconCount) % iconCount
                if (!state.teletextState.hasTeletext && next == BannerActionIcon.TELETEXT.ordinal) {
                    next = (next - 1 + iconCount) % iconCount
                }
                _uiState.update { it.copy(focusedBannerIconIndex = next) }
                scheduleBannerAutoHide(15000L)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                var next = (state.focusedBannerIconIndex + 1) % iconCount
                if (!state.teletextState.hasTeletext && next == BannerActionIcon.TELETEXT.ordinal) {
                    next = (next + 1) % iconCount
                }
                _uiState.update { it.copy(focusedBannerIconIndex = next) }
                scheduleBannerAutoHide(15000L)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                activateBannerIcon(state.focusedBannerIconIndex)
                true
            }
            KeyEvent.KEYCODE_TV_TELETEXT, KeyEvent.KEYCODE_T -> {
                if (state.teletextState.hasTeletext) {
                    openTeletext()
                    true
                } else {
                    false
                }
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

    private fun handleKeyInStatsDialog(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> {
            _statsScrollEvents.tryEmit(-160)
            true
        }
        KeyEvent.KEYCODE_DPAD_DOWN -> {
            _statsScrollEvents.tryEmit(160)
            true
        }
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        -> {
            closeSubDialogToBanner()
            true
        }
        else -> true
    }

    private fun handleKeyInTeletext(keyCode: Int): Boolean {
        val state = _uiState.value
        val engine = playerManager.teletextEngine

        // Direct 0-9 hardware digit entry works whether keypad popup is open or not
        val digit = keyCodeToDigit(keyCode)
        if (digit != null) {
            onTeletextKeypadDigit(digit)
            return true
        }

        if (state.isTeletextKeypadOpen) {
            val idx = state.focusedTeletextKeypadIndex
            return when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    val col = (idx % 3 + 2) % 3
                    _uiState.update { it.copy(focusedTeletextKeypadIndex = (idx / 3) * 3 + col) }
                    true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val col = (idx % 3 + 1) % 3
                    _uiState.update { it.copy(focusedTeletextKeypadIndex = (idx / 3) * 3 + col) }
                    true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    val row = (idx / 3 + 3) % 4
                    _uiState.update { it.copy(focusedTeletextKeypadIndex = row * 3 + (idx % 3)) }
                    true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val row = (idx / 3 + 1) % 4
                    _uiState.update { it.copy(focusedTeletextKeypadIndex = row * 3 + (idx % 3)) }
                    true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    when (idx) {
                        in 0..8 -> onTeletextKeypadDigit(idx + 1)
                        9 -> onTeletextKeypadDigit(-1) // CLR
                        10 -> onTeletextKeypadDigit(0)
                        11 -> closeTeletextKeypad()
                    }
                    true
                }
                KeyEvent.KEYCODE_BACK -> {
                    closeTeletextKeypad()
                    true
                }
                else -> true
            }
        }

        val actions = TeletextToolbarAction.entries
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                engine.stepPage(+1)
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                engine.stepPage(-1)
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                val next = (state.focusedTeletextToolbarIndex - 1 + actions.size) % actions.size
                _uiState.update { it.copy(focusedTeletextToolbarIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val next = (state.focusedTeletextToolbarIndex + 1) % actions.size
                _uiState.update { it.copy(focusedTeletextToolbarIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                executeTeletextToolbarAction(actions[state.focusedTeletextToolbarIndex.coerceIn(0, actions.lastIndex)])
                true
            }
            KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_R -> {
                engine.activateFastext(0)
                true
            }
            KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_G -> {
                engine.activateFastext(1)
                true
            }
            KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_Y -> {
                engine.activateFastext(2)
                true
            }
            KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_B -> {
                engine.activateFastext(3)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_H -> {
                engine.toggleHold()
                true
            }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_V -> {
                engine.toggleReveal()
                true
            }
            KeyEvent.KEYCODE_M -> {
                engine.toggleTransparentMix()
                true
            }
            KeyEvent.KEYCODE_Z -> {
                engine.cycleZoomMode()
                true
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_TV_TELETEXT -> {
                if (state.teletextState.digitBuffer.isNotEmpty()) {
                    engine.clearDigitBuffer()
                } else {
                    closeTeletext()
                }
                true
            }
            else -> true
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

    private fun handleKeyInLanguageDialog(keyCode: Int): Boolean {
        val state = _uiState.value
        val count = AppLanguage.entries.size
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                val next = (state.focusedDialogIndex - 1 + count) % count
                _uiState.update { it.copy(focusedDialogIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val next = (state.focusedDialogIndex + 1) % count
                _uiState.update { it.copy(focusedDialogIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                selectLanguageAt(state.focusedDialogIndex)
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                closeLanguageDialog()
                true
            }
            else -> true
        }
    }

    private fun handleKeyInThemeDialog(keyCode: Int): Boolean {
        val state = _uiState.value
        val count = AppTheme.entries.size
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                val next = (state.focusedDialogIndex - 1 + count) % count
                _uiState.update { it.copy(focusedDialogIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val next = (state.focusedDialogIndex + 1) % count
                _uiState.update { it.copy(focusedDialogIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                selectThemeAt(state.focusedDialogIndex)
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                closeThemeDialog()
                true
            }
            else -> true
        }
    }

    private fun handleKeyInTunerCountryPicker(keyCode: Int): Boolean {
        val state = _uiState.value
        val count = DvbFrequencyCatalog.COUNTRIES.size
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                val next = (state.focusedDialogIndex - 1 + count) % count
                _uiState.update { it.copy(focusedDialogIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val next = (state.focusedDialogIndex + 1) % count
                _uiState.update { it.copy(focusedDialogIndex = next) }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                startTunerCountryScan(state.focusedDialogIndex)
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                closeTunerCountryPicker()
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
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PROG_RED -> {
                epgPageStep(-8)
                true
            }
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_PROG_GREEN -> {
                epgPageStep(8)
                true
            }
            KeyEvent.KEYCODE_PROG_YELLOW -> {
                epgShiftHours(24)
                true
            }
            KeyEvent.KEYCODE_PROG_BLUE -> {
                epgShiftHours(-24)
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
        tunerScanJob?.cancel()
        dvbDriverPlayJob?.cancel()
        dvbDriverClient.close()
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
