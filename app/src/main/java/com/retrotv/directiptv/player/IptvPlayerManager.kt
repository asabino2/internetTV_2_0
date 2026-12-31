package com.retrotv.directiptv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaChunkExtractor
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.retrotv.directiptv.data.ContentLoader
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.i18n.AppStringsProvider
import com.retrotv.directiptv.model.AudioTrackOption
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.SubtitleTrackOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class PlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    ERROR,
}

data class PlayerStateSnapshot(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val errorMessage: String? = null,
    val isReconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val subtitleTracks: List<SubtitleTrackOption> = listOf(
        SubtitleTrackOption(
            groupIndex = -1,
            trackIndex = -1,
            label = AppStringsProvider.forLanguage(AppLanguage.fromDeviceLocale()).subtitleOffOption,
            languageCode = null,
            isSelected = true,
            isOff = true,
        )
    ),
    val currentAudioLanguageLabel: String = AppStringsProvider.forLanguage(AppLanguage.fromDeviceLocale()).defaultAudioLabel,
    val subtitlesEnabled: Boolean = false,
)

@OptIn(UnstableApi::class)
class IptvPlayerManager(
    private val context: Context,
    okHttpClient: OkHttpClient,
    initialStrings: AppStrings = AppStringsProvider.forLanguage(AppLanguage.fromDeviceLocale()),
) {
    private var strings: AppStrings = initialStrings
    private var currentChannel: Channel? = null
    private var isAutoReconnecting: Boolean = false
    private var reconnectAttempt: Int = 0

    private val mainHandler = Handler(Looper.getMainLooper())

    private val tuningTimeoutRunnable = Runnable {
        val activeChannel = currentChannel ?: return@Runnable
        val currentStatus = _state.value.status
        if (currentStatus == PlaybackStatus.BUFFERING || (currentStatus == PlaybackStatus.ERROR && isAutoReconnecting)) {
            player.stop()
            enterNoSignalState(strings.signalTimeoutReason, activeChannel)
        }
    }

    private val reconnectRunnable = Runnable {
        val ch = currentChannel ?: return@Runnable
        if (!isAutoReconnecting) return@Runnable

        reconnectAttempt++
        _state.value = _state.value.copy(
            status = PlaybackStatus.ERROR,
            isReconnecting = true,
            reconnectAttempt = reconnectAttempt,
        )

        applyChannelHeaders(ch)
        scheduleTuningTimeout()
        player.setMediaSource(createMediaSource(ch))
        player.prepare()
        player.playWhenReady = true
    }

    private val _state = MutableStateFlow(
        PlayerStateSnapshot(
            subtitleTracks = listOf(
                SubtitleTrackOption(
                    groupIndex = -1,
                    trackIndex = -1,
                    label = initialStrings.subtitleOffOption,
                    languageCode = null,
                    isSelected = true,
                    isOff = true,
                )
            ),
            currentAudioLanguageLabel = initialStrings.defaultAudioLabel,
        )
    )
    val state: StateFlow<PlayerStateSnapshot> = _state.asStateFlow()

    // Dedicated playback OkHttpClient with responsive timeouts so offline streams fail promptly
    private val playbackHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val okHttpDataSourceFactory = OkHttpDataSource.Factory(playbackHttpClient)
        .setUserAgent(ContentLoader.DEFAULT_USER_AGENT)

    private val dataSourceFactory = DefaultDataSource.Factory(context, okHttpDataSourceFactory)

    // Custom HLS extractor wrapper: treats empty muxedCaptionFormats (e.g. broken CLOSED-CAPTIONS=NONE)
    // the same as missing declarations so embedded CEA-608/708 SEI captions in .ts segments are always exposed.
    private val hlsExtractorFactory = object : HlsExtractorFactory {
        private val delegate = DefaultHlsExtractorFactory(
            /* payloadReaderFactoryFlags = */ 0,
            /* exposeCea608WhenMissingDeclarations = */ true,
        )

        override fun createExtractor(
            uri: Uri,
            format: Format,
            muxedCaptionFormats: MutableList<Format>?,
            timestampAdjuster: TimestampAdjuster,
            responseHeaders: MutableMap<String, MutableList<String>>,
            sniffingExtractorInput: ExtractorInput,
            playerId: PlayerId,
        ): HlsMediaChunkExtractor {
            val effectiveCaptions = if (muxedCaptionFormats.isNullOrEmpty()) null else muxedCaptionFormats
            return delegate.createExtractor(
                uri,
                format,
                effectiveCaptions,
                timestampAdjuster,
                responseHeaders,
                sniffingExtractorInput,
                playerId,
            )
        }

        override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): HlsExtractorFactory {
            delegate.setSubtitleParserFactory(subtitleParserFactory)
            return this
        }

        override fun experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction: Boolean): HlsExtractorFactory {
            delegate.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
            return this
        }

        override fun experimentalSetCodecsToParseWithinGopSampleDependencies(
            codecsToParseWithinGopSampleDependencies: Int,
        ): HlsExtractorFactory {
            delegate.experimentalSetCodecsToParseWithinGopSampleDependencies(codecsToParseWithinGopSampleDependencies)
            return this
        }

        override fun getOutputTextFormat(sourceTextFormat: Format): Format {
            return delegate.getOutputTextFormat(sourceTextFormat)
        }
    }

    // HLS factory with chunkless preparation disabled so embedded CEA-608/708 closed captions
    // inside MPEG-TS segments (e.g. CBS News) are discovered even when omitted from master.m3u8
    private val hlsMediaSourceFactory = HlsMediaSource.Factory(dataSourceFactory)
        .setAllowChunklessPreparation(false)
        .setExtractorFactory(hlsExtractorFactory)
        .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1))

    // Custom ExtractorsFactory for non-HLS raw MPEG-TS streams so embedded CEA-608 captions are also exposed
    private val tsCaptionExtractorsFactory = ExtractorsFactory {
        val base = DefaultExtractorsFactory().createExtractors()
        val cea608Format = Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_CEA608).build()
        base.map { ext ->
            if (ext is TsExtractor) {
                TsExtractor(
                    TsExtractor.MODE_SINGLE_PMT,
                    0,
                    DefaultSubtitleParserFactory(),
                    TimestampAdjuster(0),
                    DefaultTsPayloadReaderFactory(
                        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
                        listOf(cea608Format),
                    ),
                    TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES,
                )
            } else {
                ext
            }
        }.toTypedArray()
    }

    private val defaultMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, tsCaptionExtractorsFactory)
        .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1))

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(defaultMediaSourceFactory)
        .build()
        .apply {
            playWhenReady = true
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setPreferredAudioLanguages(initialStrings.language.code, "en")
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    scheduleTuningTimeout()
                    // Keep the SEM SINAL alert steadily visible during background auto-reconnect checks
                    if (!isAutoReconnecting) {
                        _state.value = _state.value.copy(
                            status = PlaybackStatus.BUFFERING,
                            errorMessage = null,
                            isReconnecting = false,
                        )
                    }
                }

                Player.STATE_READY -> {
                    // Signal recovered (or initial tune succeeded) — dismiss any SEM SINAL overlay
                    cancelTuningTimeout()
                    cancelReconnect()
                    isAutoReconnecting = false
                    reconnectAttempt = 0
                    _state.value = _state.value.copy(
                        status = PlaybackStatus.PLAYING,
                        errorMessage = null,
                        isReconnecting = false,
                        reconnectAttempt = 0,
                    )
                    refreshTracks(player.currentTracks)
                }

                Player.STATE_ENDED -> {
                    cancelTuningTimeout()
                    val activeChannel = currentChannel
                    if (activeChannel != null) {
                        enterNoSignalState(strings.signalStreamEndedReason, activeChannel)
                    } else {
                        _state.value = _state.value.copy(
                            status = PlaybackStatus.IDLE,
                            errorMessage = null,
                            isReconnecting = false,
                            reconnectAttempt = 0,
                        )
                    }
                }

                Player.STATE_IDLE -> {
                    cancelTuningTimeout()
                    if (_state.value.status != PlaybackStatus.ERROR) {
                        _state.value = _state.value.copy(status = PlaybackStatus.IDLE)
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            cancelTuningTimeout()
            val activeChannel = currentChannel
            val reason = buildReadableErrorReason(error)
            if (activeChannel != null) {
                enterNoSignalState(reason, activeChannel)
            } else {
                _state.value = _state.value.copy(
                    status = PlaybackStatus.ERROR,
                    errorMessage = reason,
                    isReconnecting = false,
                )
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }
    }

    init {
        player.addListener(listener)
    }

    fun updateStrings(newStrings: AppStrings) {
        strings = newStrings
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setPreferredAudioLanguages(newStrings.language.code, "en")
            .build()
        refreshTracks(player.currentTracks)
    }

    fun playChannel(channel: Channel) {
        currentChannel = channel
        isAutoReconnecting = false
        reconnectAttempt = 0
        cancelTuningTimeout()
        cancelReconnect()

        applyChannelHeaders(channel)

        // Clear stale per-channel track overrides when switching channels
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()

        _state.value = _state.value.copy(
            status = PlaybackStatus.BUFFERING,
            errorMessage = null,
            isReconnecting = false,
            reconnectAttempt = 0,
        )
        scheduleTuningTimeout()

        player.setMediaSource(createMediaSource(channel))
        player.prepare()
        player.playWhenReady = true
    }

    fun refreshCurrentTracks() {
        refreshTracks(player.currentTracks)
    }

    fun selectAudioTrack(option: AudioTrackOption) {
        val groups = player.currentTracks.groups
        val group = groups.getOrNull(option.groupIndex) ?: return
        if (group.type != C.TRACK_TYPE_AUDIO) return

        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(override)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .build()
        refreshTracks(player.currentTracks)
    }

    fun selectSubtitleTrack(option: SubtitleTrackOption) {
        val builder = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        if (option.isOff) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex)
            if (group != null && group.type == C.TRACK_TYPE_TEXT) {
                val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
                builder
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .addOverride(override)
            }
        }
        player.trackSelectionParameters = builder.build()
        refreshTracks(player.currentTracks)
    }

    fun stop() {
        currentChannel = null
        isAutoReconnecting = false
        reconnectAttempt = 0
        cancelTuningTimeout()
        cancelReconnect()
        player.stop()
        player.clearMediaItems()
        _state.value = PlayerStateSnapshot(
            subtitleTracks = listOf(
                SubtitleTrackOption(
                    groupIndex = -1,
                    trackIndex = -1,
                    label = strings.subtitleOffOption,
                    languageCode = null,
                    isSelected = true,
                    isOff = true,
                )
            ),
            currentAudioLanguageLabel = strings.defaultAudioLabel,
        )
    }

    fun release() {
        currentChannel = null
        isAutoReconnecting = false
        reconnectAttempt = 0
        cancelTuningTimeout()
        cancelReconnect()
        player.removeListener(listener)
        player.release()
    }

    private fun createMediaSource(channel: Channel): MediaSource {
        val uri = Uri.parse(channel.streamUrl)
        val mediaItem = MediaItem.fromUri(uri)
        val isHls = Util.inferContentType(uri) == C.CONTENT_TYPE_HLS ||
            channel.streamUrl.contains("m3u8", ignoreCase = true)
        return if (isHls) {
            hlsMediaSourceFactory.createMediaSource(mediaItem)
        } else {
            defaultMediaSourceFactory.createMediaSource(mediaItem)
        }
    }

    private fun enterNoSignalState(reason: String, channel: Channel) {
        // Ignore stale callbacks if the user already tuned to another channel
        if (currentChannel?.id != channel.id || currentChannel?.streamUrl != channel.streamUrl) return

        isAutoReconnecting = true
        _state.value = _state.value.copy(
            status = PlaybackStatus.ERROR,
            errorMessage = reason,
            isReconnecting = true,
            reconnectAttempt = reconnectAttempt,
        )
        scheduleReconnect()
    }

    private fun applyChannelHeaders(channel: Channel) {
        val headers = mutableMapOf<String, String>()
        if (!channel.referrer.isNullOrBlank()) {
            headers["Referer"] = channel.referrer
        }
        okHttpDataSourceFactory.setDefaultRequestProperties(headers)
        okHttpDataSourceFactory.setUserAgent(
            channel.userAgent?.takeIf { it.isNotBlank() } ?: ContentLoader.DEFAULT_USER_AGENT
        )
    }

    private fun scheduleTuningTimeout() {
        cancelTuningTimeout()
        mainHandler.postDelayed(tuningTimeoutRunnable, TUNING_TIMEOUT_MS)
    }

    private fun cancelTuningTimeout() {
        mainHandler.removeCallbacks(tuningTimeoutRunnable)
    }

    private fun scheduleReconnect() {
        cancelReconnect()
        mainHandler.postDelayed(reconnectRunnable, RECONNECT_INTERVAL_MS)
    }

    private fun cancelReconnect() {
        mainHandler.removeCallbacks(reconnectRunnable)
    }

    private fun buildReadableErrorReason(error: PlaybackException): String {
        val rootCause = generateSequence<Throwable>(error.cause) { it.cause }.lastOrNull()
        val causeChain = generateSequence<Throwable>(error) { it.cause }.toList()

        val httpResponseEx = causeChain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (httpResponseEx != null) {
            val base = strings.signalHttpErrorReason.replace("{code}", httpResponseEx.responseCode.toString())
            val detail = httpResponseEx.responseMessage?.takeIf { it.isNotBlank() }
            return if (detail != null) "$base ($detail)" else base
        }

        if (causeChain.any { it is SocketTimeoutException } ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        ) {
            return "${strings.signalTimeoutReason} (${error.errorCodeName})"
        }

        if (causeChain.any { it is UnknownHostException || it is ConnectException || it is HttpDataSource.HttpDataSourceException } ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        ) {
            val detail = rootCause?.localizedMessage?.takeIf { it.isNotBlank() } ?: error.errorCodeName
            return "${strings.signalNetworkErrorReason} ($detail)"
        }

        if (causeChain.any { it is UnrecognizedInputFormatException || it is ParserException } ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        ) {
            return "${strings.signalFormatErrorReason} (${error.errorCodeName})"
        }

        val detail = rootCause?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: strings.streamFailureFallback
        return "${error.errorCodeName}: $detail"
    }

    private fun refreshTracks(tracks: Tracks) {
        val audioList = mutableListOf<AudioTrackOption>()
        val subtitleList = mutableListOf<SubtitleTrackOption>()
        val textDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

        var anySubtitleSelected = false
        var selectedAudioLabel: String? = null

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx, /* allowExceedsCapabilities = */ true)) continue
                        val format = group.getTrackFormat(trackIdx)
                        val isSelected = group.isTrackSelected(trackIdx)
                        val langName = formatLanguageName(
                            format.language,
                            format.label,
                            "${strings.audioTrackFallback} ${audioList.size + 1}",
                        )
                        val channelsSuffix = when (format.channelCount) {
                            6 -> " (5.1)"
                            2 -> strings.stereoSuffix
                            1 -> strings.monoSuffix
                            else -> ""
                        }
                        val fullLabel = "$langName$channelsSuffix"
                        if (isSelected) selectedAudioLabel = langName
                        audioList.add(
                            AudioTrackOption(
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = fullLabel,
                                languageCode = format.language,
                                isSelected = isSelected,
                            )
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx, /* allowExceedsCapabilities = */ true)) continue
                        val format = group.getTrackFormat(trackIdx)
                        val isSelected = !textDisabled && group.isTrackSelected(trackIdx)
                        if (isSelected) anySubtitleSelected = true
                        val fallbackLabel = buildSubtitleFallbackLabel(format, subtitleList.size + 1)
                        val langName = formatLanguageName(
                            format.language,
                            format.label,
                            fallbackLabel,
                        )
                        subtitleList.add(
                            SubtitleTrackOption(
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = langName,
                                languageCode = format.language,
                                isSelected = isSelected,
                                isOff = false,
                            )
                        )
                    }
                }
            }
        }

        val offOption = SubtitleTrackOption(
            groupIndex = -1,
            trackIndex = -1,
            label = strings.subtitleOffOption,
            languageCode = null,
            isSelected = textDisabled || !anySubtitleSelected,
            isOff = true,
        )

        _state.value = _state.value.copy(
            audioTracks = audioList,
            subtitleTracks = listOf(offOption) + subtitleList,
            currentAudioLanguageLabel = selectedAudioLabel ?: strings.defaultAudioLabel,
            subtitlesEnabled = !textDisabled && anySubtitleSelected,
        )
    }

    private fun buildSubtitleFallbackLabel(format: Format, index: Int): String {
        val ccChannel = format.accessibilityChannel.takeIf { it != Format.NO_VALUE && it > 0 }
        return when (format.sampleMimeType) {
            MimeTypes.APPLICATION_CEA608 -> {
                if (ccChannel != null) "${strings.subtitleTrackFallback} CC$ccChannel (CEA-608)"
                else "${strings.subtitleTrackFallback} CC$index (CEA-608)"
            }
            MimeTypes.APPLICATION_CEA708 -> {
                if (ccChannel != null) "${strings.subtitleTrackFallback} CC$ccChannel (CEA-708)"
                else "${strings.subtitleTrackFallback} CC$index (CEA-708)"
            }
            MimeTypes.APPLICATION_DVBSUBS -> "${strings.subtitleTrackFallback} $index (DVB)"
            else -> "${strings.subtitleTrackFallback} $index"
        }
    }

    private fun formatLanguageName(languageCode: String?, rawLabel: String?, fallback: String): String {
        val code = languageCode?.trim()?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
        val displayLocale = strings.language.locale
        val fromCode = code?.let {
            val loc = Locale.forLanguageTag(it)
            loc.getDisplayLanguage(displayLocale)
                .takeIf { name -> name.isNotBlank() && !name.equals(it, ignoreCase = true) }
                ?.replaceFirstChar { ch -> ch.titlecase(displayLocale) }
        }
        val cleanLabel = rawLabel?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            fromCode != null && cleanLabel != null && !cleanLabel.equals(fromCode, ignoreCase = true) ->
                "$fromCode — $cleanLabel"
            fromCode != null -> fromCode
            cleanLabel != null -> cleanLabel
            else -> fallback
        }
    }

    companion object {
        private const val TUNING_TIMEOUT_MS = 15_000L
        private const val RECONNECT_INTERVAL_MS = 5_000L
    }
}
