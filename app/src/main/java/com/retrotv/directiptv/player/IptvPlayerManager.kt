package com.retrotv.directiptv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaChunkExtractor
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.container.MdtaMetadataEntry
import androidx.media3.extractor.metadata.emsg.EventMessage
import androidx.media3.extractor.metadata.icy.IcyHeaders
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.CommentFrame
import androidx.media3.extractor.metadata.id3.PrivFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.id3.UrlLinkFrame
import androidx.media3.extractor.metadata.scte35.SpliceCommand
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.retrotv.directiptv.data.ContentLoader
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.i18n.AppStringsProvider
import com.retrotv.directiptv.model.AudioTrackOption
import com.retrotv.directiptv.model.AudioTrackStatsInfo
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.MediaTrackMetadata
import com.retrotv.directiptv.model.MetadataEntryStats
import com.retrotv.directiptv.model.StreamStats
import com.retrotv.directiptv.model.SubtitleTrackOption
import com.retrotv.directiptv.model.SubtitleTrackStatsInfo
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.teletext.EbuTeletextEngine
import com.retrotv.directiptv.teletext.TeletextSniffingDataSourceFactory
import com.retrotv.directiptv.teletext.TeletextUiSnapshot
import com.retrotv.directiptv.tuner.DvbTunerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.ArrayDeque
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
    val isAudioOnly: Boolean = false,
    val mediaMetadata: MediaTrackMetadata = MediaTrackMetadata(),
    val streamStats: StreamStats = StreamStats(),
)

@OptIn(UnstableApi::class)
class IptvPlayerManager(
    private val context: Context,
    okHttpClient: OkHttpClient,
    initialStrings: AppStrings = AppStringsProvider.forLanguage(AppLanguage.fromDeviceLocale()),
) {
    private var strings: AppStrings = initialStrings
    private var currentChannel: Channel? = null
    private var activeTunerDevice: TunerDeviceInfo? = null
    private var tunerVideoWidth: Int = 0
    private var tunerVideoHeight: Int = 0
    private var tunerAudioTrackStats: List<AudioTrackStatsInfo> = emptyList()
    private var tunerSubtitleTrackStats: List<SubtitleTrackStatsInfo> = emptyList()
    var onTunerTrackSelected: ((isSubtitle: Boolean, tvTrackId: String?) -> Unit)? = null
    private var activeAuthHost: String? = null
    private var activeAuthHeader: String? = null
    private var isAutoReconnecting: Boolean = false
    private var reconnectAttempt: Int = 0
    private var estimatedBandwidthBps: Long = 0L
    private var icyBitrateBps: Int = -1
    private var currentVideoFormat: Format? = null
    private var currentAudioFormat: Format? = null
    private var currentVideoSize: VideoSize = VideoSize.UNKNOWN
    private val collectedStreamMetadata = LinkedHashMap<String, String>()

    // Live measured video FPS (fallback when container/codec Format.frameRate is NO_VALUE)
    private val fpsLock = Any()
    private val framePtsUsWindow = ArrayDeque<Long>()
    @Volatile
    private var measuredVideoFps: Float = 0f

    private val videoFrameMetadataListener = VideoFrameMetadataListener { presentationTimeUs, _, _, _ ->
        synchronized(fpsLock) {
            if (framePtsUsWindow.isNotEmpty() && presentationTimeUs <= framePtsUsWindow.last()) {
                // Discontinuity / seek / loop — restart window cleanly
                framePtsUsWindow.clear()
            }
            framePtsUsWindow.addLast(presentationTimeUs)
            while (framePtsUsWindow.size > 45) {
                framePtsUsWindow.removeFirst()
            }
            if (framePtsUsWindow.size >= 6) {
                val spanUs = framePtsUsWindow.last() - framePtsUsWindow.first()
                if (spanUs > 100_000L) {
                    val fps = ((framePtsUsWindow.size - 1).toDouble() * 1_000_000.0 / spanUs.toDouble()).toFloat()
                    if (fps in 5f..240f) {
                        measuredVideoFps = fps
                    }
                }
            }
        }
    }

    // Rolling transfer throughput window (last 3 seconds) for real-time bitrate & transfer speed
    private data class TransferSample(val timestampMs: Long, val bytes: Long)
    private val transferLock = Any()
    private val transferSamples = ArrayDeque<TransferSample>()

    private val transferListener = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

        override fun onBytesTransferred(
            source: DataSource,
            dataSpec: DataSpec,
            isNetwork: Boolean,
            bytesTransferred: Int,
        ) {
            if (bytesTransferred <= 0) return
            val now = SystemClock.elapsedRealtime()
            synchronized(transferLock) {
                transferSamples.addLast(TransferSample(now, bytesTransferred.toLong()))
                pruneOldTransferSamplesLocked(now)
            }
        }
    }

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

    val teletextEngine = EbuTeletextEngine()
    val teletextState: StateFlow<TeletextUiSnapshot> = teletextEngine.snapshot

    private val serverInspector = ServerInspector(okHttpClient) {
        mainHandler.post { refreshStatsSnapshot() }
    }

    // Dedicated playback OkHttpClient with responsive timeouts so offline streams fail promptly
    private val playbackHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .addNetworkInterceptor(serverInspector.networkInterceptor)
        .build()

    private val okHttpDataSourceFactory = OkHttpDataSource.Factory(playbackHttpClient)
        .setUserAgent(ContentLoader.DEFAULT_USER_AGENT)
        .setTransferListener(transferListener)

    private val baseDataSourceFactory = DefaultDataSource.Factory(context, okHttpDataSourceFactory)
    private val dataSourceFactory = TeletextSniffingDataSourceFactory(baseDataSourceFactory, teletextEngine)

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

    private val analyticsListener = object : AnalyticsListener {
        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long,
        ) {
            if (bitrateEstimate > 0L) {
                estimatedBandwidthBps = bitrateEstimate
            }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
        ) {
            currentVideoFormat = format
            refreshStatsSnapshot()
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
        ) {
            currentAudioFormat = format
            refreshStatsSnapshot()
        }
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

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            currentVideoSize = videoSize
            refreshStatsSnapshot()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            mergeMediaMetadata(mediaMetadata)
        }

        override fun onMetadata(metadata: Metadata) {
            extractStreamMetadataEntries(metadata)
        }
    }

    init {
        player.addListener(listener)
        player.addAnalyticsListener(analyticsListener)
        player.setVideoFrameMetadataListener(videoFrameMetadataListener)
    }

    fun updateStrings(newStrings: AppStrings) {
        strings = newStrings
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setPreferredAudioLanguages(newStrings.language.code, "en")
            .build()
        refreshTracks(player.currentTracks)
    }

    /**
     * Configures optional HTTP Basic credentials inherited from the active M3U URL profile.
     * Credentials are only sent to streams hosted on the same host as the M3U URL.
     */
    fun setStreamCredentials(m3uUrl: String, username: String, password: String) {
        if (username.isBlank() && password.isBlank()) {
            activeAuthHost = null
            activeAuthHeader = null
            return
        }
        activeAuthHost = runCatching { Uri.parse(m3uUrl.trim()).host?.lowercase(Locale.US) }.getOrNull()
        activeAuthHeader = Credentials.basic(username, password)
    }

    fun playChannel(channel: Channel) {
        currentChannel = channel
        isAutoReconnecting = false
        reconnectAttempt = 0
        currentVideoFormat = null
        currentAudioFormat = null
        currentVideoSize = VideoSize.UNKNOWN
        measuredVideoFps = 0f
        synchronized(fpsLock) { framePtsUsWindow.clear() }
        icyBitrateBps = -1
        collectedStreamMetadata.clear()
        teletextEngine.resetForNewChannel()
        if (channel.isTunerChannel) {
            serverInspector.clear()
        } else {
            serverInspector.resetForChannel(channel.streamUrl)
        }
        synchronized(transferLock) { transferSamples.clear() }
        cancelTuningTimeout()
        cancelReconnect()
        tunerVideoWidth = 0
        tunerVideoHeight = 0
        tunerAudioTrackStats = emptyList()
        tunerSubtitleTrackStats = emptyList()

        // Hardware DVB/ISDB-T/ATSC channels backed by Android TV Input Framework are tuned via TvView
        if (channel.isTunerChannel && !channel.tunerParams?.tunerInputId.isNullOrBlank()) {
            player.stop()
            player.clearMediaItems()
            _state.value = _state.value.copy(
                status = PlaybackStatus.BUFFERING,
                errorMessage = null,
                isReconnecting = false,
                reconnectAttempt = 0,
                isAudioOnly = false,
                audioTracks = emptyList(),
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
                subtitlesEnabled = false,
                mediaMetadata = MediaTrackMetadata(),
                streamStats = buildTunerChannelStats(channel),
            )
            return
        }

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
            isAudioOnly = false,
            mediaMetadata = MediaTrackMetadata(),
            streamStats = if (channel.isTunerChannel) buildTunerChannelStats(channel) else StreamStats(streamUrl = channel.streamUrl),
        )
        scheduleTuningTimeout()

        player.setMediaSource(createMediaSource(channel))
        player.prepare()
        player.playWhenReady = true
    }

    fun prepareExternalTunerBuffering(channel: Channel) {
        currentChannel = channel
        isAutoReconnecting = false
        reconnectAttempt = 0
        cancelTuningTimeout()
        cancelReconnect()
        player.stop()
        player.clearMediaItems()
        serverInspector.clear()
        _state.value = _state.value.copy(
            status = PlaybackStatus.BUFFERING,
            errorMessage = null,
            isReconnecting = false,
            reconnectAttempt = 0,
            isAudioOnly = false,
            mediaMetadata = MediaTrackMetadata(),
            streamStats = buildTunerChannelStats(channel),
        )
    }

    fun reportExternalTunerError(channel: Channel, message: String) {
        if (currentChannel?.id != channel.id) return
        cancelTuningTimeout()
        cancelReconnect()
        isAutoReconnecting = false
        player.stop()
        player.clearMediaItems()
        _state.value = _state.value.copy(
            status = PlaybackStatus.ERROR,
            errorMessage = message,
            isReconnecting = false,
            reconnectAttempt = 0,
            streamStats = buildTunerChannelStats(channel),
        )
    }

    fun setActiveTunerDevice(device: TunerDeviceInfo?) {
        activeTunerDevice = device
    }

    fun onTvViewVideoAvailable() {
        val ch = currentChannel ?: return
        if (!ch.isTunerChannel) return
        _state.value = _state.value.copy(
            status = PlaybackStatus.PLAYING,
            errorMessage = null,
            isReconnecting = false,
            streamStats = buildTunerChannelStats(ch),
        )
    }

    fun onTvViewVideoUnavailable(reasonMessage: String?, isBuffering: Boolean) {
        val ch = currentChannel ?: return
        if (!ch.isTunerChannel) return
        _state.value = _state.value.copy(
            status = if (isBuffering) PlaybackStatus.BUFFERING else PlaybackStatus.ERROR,
            errorMessage = if (isBuffering) null else (reasonMessage ?: strings.playbackFailedMsg),
            isReconnecting = false,
            streamStats = buildTunerChannelStats(ch),
        )
    }

    fun onTvViewVideoSizeChanged(width: Int, height: Int) {
        val ch = currentChannel ?: return
        if (!ch.isTunerChannel) return
        tunerVideoWidth = width
        tunerVideoHeight = height
        _state.value = _state.value.copy(
            streamStats = buildTunerChannelStats(ch),
        )
    }

    fun onTvViewTracksUpdated(
        audioOptions: List<AudioTrackOption>,
        subtitleOptions: List<SubtitleTrackOption>,
        audioStats: List<AudioTrackStatsInfo>,
        subtitleStats: List<SubtitleTrackStatsInfo>,
        activeAudioLabel: String,
        subtitlesEnabled: Boolean,
    ) {
        val ch = currentChannel ?: return
        if (!ch.isTunerChannel) return
        tunerAudioTrackStats = audioStats
        tunerSubtitleTrackStats = subtitleStats
        _state.value = _state.value.copy(
            audioTracks = audioOptions,
            subtitleTracks = subtitleOptions,
            currentAudioLanguageLabel = activeAudioLabel.ifBlank { strings.defaultAudioLabel },
            subtitlesEnabled = subtitlesEnabled,
            streamStats = buildTunerChannelStats(ch),
        )
    }

    private fun buildTunerChannelStats(ch: Channel): StreamStats {
        val std = ch.tunerParams?.standard?.ifBlank { activeTunerDevice?.standard.orEmpty() }.orEmpty()
        val resolution = if (tunerVideoWidth > 0 && tunerVideoHeight > 0) "${tunerVideoWidth}x${tunerVideoHeight}" else ""
        val qualityTier = when {
            tunerVideoHeight >= 2160 -> "HD (4K UHD)"
            tunerVideoHeight >= 720 -> "HD"
            tunerVideoHeight >= 480 -> "SD"
            tunerVideoHeight > 0 -> "LQ"
            else -> strings.statsUnavailable
        }
        val aspectRatio = if (tunerVideoWidth > 0 && tunerVideoHeight > 0) {
            formatAspectRatio(tunerVideoWidth, tunerVideoHeight, 1f)
        } else ""
        val activeAudio = tunerAudioTrackStats.firstOrNull { it.isSelected } ?: tunerAudioTrackStats.firstOrNull()
        return StreamStats(
            streamUrl = ch.streamUrl,
            container = if (std.isNotBlank()) "MPEG-TS ($std)" else "MPEG-TS",
            videoCodec = if (std.contains("T2", ignoreCase = true) || std.contains("S2", ignoreCase = true)) {
                "H.264 / H.265 (Broadcast)"
            } else {
                "Broadcast DTV"
            },
            videoResolution = resolution,
            videoQualityTier = qualityTier,
            videoAspectRatio = aspectRatio,
            videoDynamicRange = if (tunerVideoHeight > 0) "SDR" else "",
            videoDynamicRangeDetail = if (tunerVideoHeight > 0) "SDR" else strings.statsUnavailable,
            audioCodec = activeAudio?.codec?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable,
            audioChannels = activeAudio?.channels.orEmpty(),
            audioTracks = tunerAudioTrackStats,
            subtitleTracks = tunerSubtitleTrackStats,
            serverInfo = DvbTunerRepository.buildLocalTvServerStats(activeTunerDevice, ch, strings),
            isAudioOnly = ch.groupTitle.startsWith("Radio", ignoreCase = true) && tunerVideoHeight == 0,
            isTunerSource = true,
            tunerStats = DvbTunerRepository.buildTunerStatsInfo(ch, activeTunerDevice, strings),
        )
    }

    fun refreshCurrentTracks() {
        val ch = currentChannel
        if (ch != null && ch.isTunerChannel) return
        refreshTracks(player.currentTracks)
    }

    fun refreshStatsSnapshot() {
        val ch = currentChannel
        if (ch != null && ch.isTunerChannel) {
            _state.value = _state.value.copy(streamStats = buildTunerChannelStats(ch))
            return
        }
        val tracks = player.currentTracks
        val stats = buildStreamStats(tracks)
        val audioOnly = detectAudioOnly(tracks)
        _state.value = _state.value.copy(
            isAudioOnly = audioOnly,
            streamStats = stats,
        )
    }

    fun selectAudioTrack(option: AudioTrackOption) {
        val ch = currentChannel
        if (ch != null && ch.isTunerChannel && option.tvTrackId != null) {
            onTunerTrackSelected?.invoke(false, option.tvTrackId)
            val updated = _state.value.audioTracks.map { it.copy(isSelected = it.tvTrackId == option.tvTrackId) }
            tunerAudioTrackStats = tunerAudioTrackStats.mapIndexed { idx, stat ->
                stat.copy(isSelected = updated.getOrNull(idx)?.isSelected == true)
            }
            _state.value = _state.value.copy(
                audioTracks = updated,
                currentAudioLanguageLabel = option.label,
                streamStats = buildTunerChannelStats(ch),
            )
            return
        }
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
        val ch = currentChannel
        if (ch != null && ch.isTunerChannel && !ch.tunerParams?.tunerInputId.isNullOrBlank()) {
            onTunerTrackSelected?.invoke(true, if (option.isOff) null else option.tvTrackId)
            val updated = _state.value.subtitleTracks.map {
                it.copy(isSelected = if (option.isOff) it.isOff else it.tvTrackId == option.tvTrackId)
            }
            tunerSubtitleTrackStats = tunerSubtitleTrackStats.map { stat ->
                stat.copy(isSelected = !option.isOff && stat.name == option.label)
            }
            _state.value = _state.value.copy(
                subtitleTracks = updated,
                subtitlesEnabled = !option.isOff,
                streamStats = buildTunerChannelStats(ch),
            )
            return
        }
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
        currentVideoFormat = null
        currentAudioFormat = null
        currentVideoSize = VideoSize.UNKNOWN
        measuredVideoFps = 0f
        synchronized(fpsLock) { framePtsUsWindow.clear() }
        icyBitrateBps = -1
        collectedStreamMetadata.clear()
        teletextEngine.resetForNewChannel()
        serverInspector.clear()
        synchronized(transferLock) { transferSamples.clear() }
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
        teletextEngine.resetForNewChannel()
        serverInspector.release()
        cancelTuningTimeout()
        cancelReconnect()
        player.removeListener(listener)
        player.removeAnalyticsListener(analyticsListener)
        player.clearVideoFrameMetadataListener(videoFrameMetadataListener)
        player.release()
    }

    private fun isHlsUrl(url: String): Boolean {
        val uri = Uri.parse(url)
        return Util.inferContentType(uri) == C.CONTENT_TYPE_HLS ||
            url.contains("m3u8", ignoreCase = true)
    }

    private fun createMediaSource(channel: Channel): MediaSource {
        val uri = Uri.parse(channel.streamUrl)
        val mediaItem = MediaItem.fromUri(uri)
        return if (isHlsUrl(channel.streamUrl)) {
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
        // Request ICY in-stream metadata for Shoutcast/Icecast MP3/AAC radio streams
        if (!isHlsUrl(channel.streamUrl)) {
            headers["Icy-MetaData"] = "1"
        }
        val authHdr = activeAuthHeader
        val authHost = activeAuthHost
        if (authHdr != null && !authHost.isNullOrBlank()) {
            val streamUri = runCatching { Uri.parse(channel.streamUrl) }.getOrNull()
            val streamHost = streamUri?.host?.lowercase(Locale.US)
            val hasEmbeddedAuth = !streamUri?.userInfo.isNullOrBlank()
            if (!hasEmbeddedAuth && streamHost == authHost) {
                headers["Authorization"] = authHdr
            }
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

    private fun pruneOldTransferSamplesLocked(nowMs: Long) {
        val cutoff = nowMs - TRANSFER_WINDOW_MS
        while (transferSamples.isNotEmpty() && transferSamples.first().timestampMs < cutoff) {
            transferSamples.removeFirst()
        }
    }

    private fun computeTransferBytesPerSec(): Long {
        val now = SystemClock.elapsedRealtime()
        synchronized(transferLock) {
            pruneOldTransferSamplesLocked(now)
            if (transferSamples.isEmpty()) return 0L
            val totalBytes = transferSamples.sumOf { it.bytes }
            val oldest = transferSamples.first().timestampMs
            val elapsedMs = (now - oldest).coerceAtLeast(1000L)
            return (totalBytes * 1000L) / elapsedMs
        }
    }

    private fun mergeMediaMetadata(mm: MediaMetadata) {
        val current = _state.value.mediaMetadata
        var rawTitle = mm.title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        var rawArtist = (mm.artist ?: mm.albumArtist)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val rawAlbum = mm.albumTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val rawStation = mm.station?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        // Split common ICY "Artist - Song Title" format if artist wasn't provided separately
        if (rawArtist == null && rawTitle != null && rawTitle.contains(" - ")) {
            val parts = rawTitle.split(" - ", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                rawArtist = parts[0].trim()
                rawTitle = parts[1].trim()
            }
        }

        val updated = current.copy(
            title = rawTitle ?: current.title,
            artist = rawArtist ?: current.artist,
            album = rawAlbum ?: current.album,
            station = rawStation ?: current.station,
        )

        recordMetadataIfPresent("Title", mm.title?.toString())
        recordMetadataIfPresent("Display Title", mm.displayTitle?.toString())
        recordMetadataIfPresent("Subtitle", mm.subtitle?.toString())
        recordMetadataIfPresent("Artist", mm.artist?.toString())
        recordMetadataIfPresent("Album Artist", mm.albumArtist?.toString())
        recordMetadataIfPresent("Album", mm.albumTitle?.toString())
        recordMetadataIfPresent("Station", mm.station?.toString())
        recordMetadataIfPresent("Genre", mm.genre?.toString())
        recordMetadataIfPresent("Description", mm.description?.toString())
        recordMetadataIfPresent("Composer", mm.composer?.toString())
        recordMetadataIfPresent("Writer", mm.writer?.toString())
        recordMetadataIfPresent("Conductor", mm.conductor?.toString())
        mm.recordingYear?.let { recordMetadataIfPresent("Year", it.toString()) }
        mm.trackNumber?.let { recordMetadataIfPresent("Track #", it.toString()) }
        mm.discNumber?.let { recordMetadataIfPresent("Disc #", it.toString()) }

        if (updated != current) {
            _state.value = _state.value.copy(mediaMetadata = updated)
        }
        refreshStatsSnapshot()
    }

    private fun extractStreamMetadataEntries(metadata: Metadata) {
        val current = _state.value.mediaMetadata
        var title = current.title
        var artist = current.artist
        var album = current.album
        var station = current.station

        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                is IcyHeaders -> {
                    if (entry.bitrate > 0) {
                        icyBitrateBps = entry.bitrate
                        recordMetadataIfPresent("ICY Bitrate", "${entry.bitrate / 1000} kbps")
                    }
                    entry.name?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        station = it
                        recordMetadataIfPresent("ICY Station", it)
                    }
                    recordMetadataIfPresent("ICY Genre", entry.genre)
                    recordMetadataIfPresent("ICY URL", entry.url)
                    if (entry.metadataInterval > 0) {
                        recordMetadataIfPresent("ICY Interval", "${entry.metadataInterval} B")
                    }
                }

                is IcyInfo -> {
                    val raw = entry.title?.trim()?.takeIf { it.isNotEmpty() }
                    if (raw != null) {
                        recordMetadataIfPresent("ICY StreamTitle", raw)
                        if (raw.contains(" - ")) {
                            val parts = raw.split(" - ", limit = 2)
                            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                                artist = parts[0].trim()
                                title = parts[1].trim()
                            } else {
                                title = raw
                            }
                        } else {
                            title = raw
                        }
                    }
                    recordMetadataIfPresent("ICY StreamURL", entry.url)
                }

                is TextInformationFrame -> {
                    val value = entry.values.joinToString(", ").trim().takeIf { it.isNotEmpty() }
                    if (value != null) {
                        val descPart = entry.description?.trim()?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                        recordMetadataIfPresent("ID3 ${entry.id}$descPart", value)
                        when (entry.id.uppercase(Locale.US)) {
                            "TIT2" -> title = value
                            "TPE1", "TPE2" -> artist = value
                            "TALB" -> album = value
                        }
                    }
                }

                is PrivFrame -> {
                    val preview = decodePrintablePreview(entry.privateData)
                    recordMetadataIfPresent("ID3 PRIV (${entry.owner})", preview)
                }

                is UrlLinkFrame -> {
                    val descPart = entry.description?.trim()?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                    recordMetadataIfPresent("ID3 ${entry.id}$descPart", entry.url)
                }

                is CommentFrame -> {
                    val descPart = entry.description.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                    recordMetadataIfPresent("ID3 COMM$descPart", entry.text)
                }

                is VorbisComment -> {
                    val value = entry.value.trim().takeIf { it.isNotEmpty() }
                    if (value != null) {
                        recordMetadataIfPresent("Vorbis ${entry.key}", value)
                        when (entry.key.uppercase(Locale.US)) {
                            "TITLE" -> title = value
                            "ARTIST", "ALBUMARTIST" -> artist = value
                            "ALBUM" -> album = value
                        }
                    }
                }

                is MdtaMetadataEntry -> {
                    val value = if (entry.typeIndicator == MdtaMetadataEntry.TYPE_INDICATOR_STRING) {
                        String(entry.value, Charsets.UTF_8).trim()
                    } else {
                        decodePrintablePreview(entry.value)
                    }
                    recordMetadataIfPresent("MP4 ${entry.key}", value)
                }

                is EventMessage -> {
                    val detail = buildString {
                        if (entry.value.isNotBlank()) append(entry.value)
                        if (entry.messageData.isNotEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append(decodePrintablePreview(entry.messageData))
                        }
                    }
                    recordMetadataIfPresent("EMSG (${entry.schemeIdUri})", detail.ifBlank { "id=${entry.id}" })
                }

                is SpliceCommand -> {
                    recordMetadataIfPresent("SCTE-35", entry.toString())
                }

                else -> {
                    val label = entry.javaClass.simpleName.ifBlank { "Metadata" }
                    recordMetadataIfPresent(label, entry.toString())
                }
            }
        }

        val updated = MediaTrackMetadata(
            title = title,
            artist = artist,
            album = album,
            station = station,
        )
        if (updated != current) {
            _state.value = _state.value.copy(mediaMetadata = updated)
        }
        refreshStatsSnapshot()
    }

    private fun recordMetadataIfPresent(key: String, rawValue: String?) {
        val value = rawValue?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (collectedStreamMetadata.size >= 60 && !collectedStreamMetadata.containsKey(key)) return
        collectedStreamMetadata[key] = value
    }

    private fun decodePrintablePreview(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "0 bytes"
        val asText = String(bytes, Charsets.UTF_8).trim()
        val printableCount = asText.count { !it.isISOControl() || it == '\n' || it == '\t' }
        return if (asText.isNotEmpty() && printableCount >= (asText.length * 0.85)) {
            asText.take(140)
        } else {
            val hex = bytes.take(12).joinToString(" ") { "%02X".format(it) }
            "${bytes.size} bytes ($hex${if (bytes.size > 12) "…" else ""})"
        }
    }

    private fun detectAudioOnly(tracks: Tracks): Boolean {
        var hasVideo = false
        var hasAudio = false
        for (group in tracks.groups) {
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> if (group.length > 0) hasVideo = true
                C.TRACK_TYPE_AUDIO -> if (group.length > 0) hasAudio = true
            }
        }
        val activeVideo = player.videoFormat ?: currentVideoFormat
        if (activeVideo != null || (currentVideoSize.width > 0 && currentVideoSize.height > 0)) {
            hasVideo = true
        }
        return hasAudio && !hasVideo
    }

    private fun buildStreamStats(tracks: Tracks): StreamStats {
        val ch = currentChannel
        val url = ch?.streamUrl.orEmpty()
        val videoFormat = player.videoFormat ?: currentVideoFormat
            ?: findSelectedFormat(tracks, C.TRACK_TYPE_VIDEO)
        val audioFormat = player.audioFormat ?: currentAudioFormat
            ?: findSelectedFormat(tracks, C.TRACK_TYPE_AUDIO)

        val isAudioOnly = detectAudioOnly(tracks)

        val width = when {
            videoFormat != null && videoFormat.width > 0 -> videoFormat.width
            currentVideoSize.width > 0 -> currentVideoSize.width
            else -> 0
        }
        val height = when {
            videoFormat != null && videoFormat.height > 0 -> videoFormat.height
            currentVideoSize.height > 0 -> currentVideoSize.height
            else -> 0
        }
        val fps = videoFormat?.frameRate?.takeIf { it > 0f }
            ?: measuredVideoFps.takeIf { it > 0f }
            ?: 0f

        val pixelRatio = currentVideoSize.pixelWidthHeightRatio.takeIf { it > 0f }
            ?: videoFormat?.pixelWidthHeightRatio?.takeIf { it > 0f }
            ?: 1f
        val aspectRatioStr = if (!isAudioOnly && width > 0 && height > 0) {
            formatAspectRatio(width, height, pixelRatio)
        } else {
            ""
        }

        val qualityTier = when {
            isAudioOnly -> strings.statsAudioOnlyValue
            height >= 2160 -> "HD (4K UHD)"
            height >= 720 -> "HD"
            height >= 480 -> "SD"
            height > 0 -> "LQ"
            else -> strings.statsUnavailable
        }

        val (dynamicRangeBadge, dynamicRangeDetail) = detectDynamicRange(videoFormat, isAudioOnly, height > 0)

        val resolutionStr = if (width > 0 && height > 0) {
            "${width}x${height}"
        } else {
            ""
        }

        val container = formatContainerName(
            videoFormat?.containerMimeType ?: audioFormat?.containerMimeType,
            url,
            audioFormat?.sampleMimeType,
        )

        val videoCodecStr = if (isAudioOnly) {
            strings.statsAudioOnlyValue
        } else {
            formatCodecName(videoFormat?.sampleMimeType, videoFormat?.codecs) ?: strings.statsUnavailable
        }

        val audioCodecStr = formatCodecName(audioFormat?.sampleMimeType, audioFormat?.codecs)
            ?: strings.statsUnavailable

        val audioBitrate = when {
            audioFormat != null && audioFormat.bitrate > 0 -> audioFormat.bitrate
            audioFormat != null && audioFormat.averageBitrate > 0 -> audioFormat.averageBitrate
            icyBitrateBps > 0 -> icyBitrateBps
            else -> -1
        }

        val audioChannels = formatChannelLayout(audioFormat?.channelCount ?: Format.NO_VALUE)
        val audioSampleRate = audioFormat?.sampleRate?.takeIf { it > 0 } ?: -1

        val transferBytesPerSec = computeTransferBytesPerSec()
        val realtimeBitrateBps = when {
            transferBytesPerSec > 0L -> transferBytesPerSec * 8L
            videoFormat != null && videoFormat.bitrate > 0 -> videoFormat.bitrate.toLong()
            audioBitrate > 0 -> audioBitrate.toLong()
            else -> 0L
        }

        val textDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        val audioTrackStats = mutableListOf<AudioTrackStatsInfo>()
        val subtitleTrackStats = mutableListOf<SubtitleTrackStatsInfo>()
        val mergedMetadata = LinkedHashMap<String, String>()
        mergedMetadata.putAll(collectedStreamMetadata)

        var metadataTrackIndex = 0
        tracks.groups.forEach { group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (t in 0 until group.length) {
                        if (!group.isTrackSupported(t, true)) continue
                        val f = group.getTrackFormat(t)
                        val langName = formatLanguageName(
                            f.language,
                            null,
                            strings.statsUnavailable,
                        )
                        val trackName = f.label?.trim()?.takeIf { it.isNotEmpty() }
                            ?: "${strings.audioTrackFallback} ${audioTrackStats.size + 1}"
                        val codec = formatCodecName(f.sampleMimeType, f.codecs) ?: strings.statsUnavailable
                        val langWithCode = if (!f.language.isNullOrBlank() && !f.language.equals("und", ignoreCase = true)) {
                            "$langName (${f.language})"
                        } else {
                            langName
                        }
                        audioTrackStats.add(
                            AudioTrackStatsInfo(
                                name = trackName,
                                codec = codec,
                                language = langWithCode,
                                channels = formatChannelLayout(f.channelCount),
                                bitrateBps = f.bitrate.takeIf { it > 0 } ?: f.averageBitrate.takeIf { it > 0 } ?: -1,
                                isSelected = group.isTrackSelected(t),
                            )
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (t in 0 until group.length) {
                        if (!group.isTrackSupported(t, true)) continue
                        val f = group.getTrackFormat(t)
                        val fallbackLabel = buildSubtitleFallbackLabel(f, subtitleTrackStats.size + 1)
                        val langName = formatLanguageName(f.language, f.label, fallbackLabel)
                        val langWithCode = if (!f.language.isNullOrBlank() && !f.language.equals("und", ignoreCase = true)) {
                            "$langName (${f.language})"
                        } else {
                            langName
                        }
                        subtitleTrackStats.add(
                            SubtitleTrackStatsInfo(
                                name = f.label?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackLabel,
                                language = langWithCode,
                                format = formatSubtitleFormatName(f.sampleMimeType, f.codecs),
                                charset = inferSubtitleCharset(f),
                                isSelected = !textDisabled && group.isTrackSelected(t),
                            )
                        )
                    }
                }

                C.TRACK_TYPE_METADATA -> {
                    for (t in 0 until group.length) {
                        metadataTrackIndex++
                        val f = group.getTrackFormat(t)
                        val mime = f.sampleMimeType ?: f.codecs ?: strings.statsUnavailable
                        val key = "${strings.statsMetadataHeader} #$metadataTrackIndex"
                        val detail = buildString {
                            append(mime)
                            f.id?.takeIf { it.isNotBlank() }?.let { append(" (id=$it)") }
                        }
                        if (!mergedMetadata.containsKey(key)) {
                            mergedMetadata[key] = detail
                        }
                        appendFormatMetadataToMap(f.metadata, mergedMetadata)
                    }
                }

                C.TRACK_TYPE_VIDEO -> {
                    for (t in 0 until group.length) {
                        if (group.isTrackSelected(t)) {
                            appendFormatMetadataToMap(group.getTrackFormat(t).metadata, mergedMetadata)
                        }
                    }
                }
            }
        }

        val ttSnap = teletextEngine.snapshot.value
        if (ttSnap.hasTeletext) {
            val ttInfo = buildString {
                append("ETSI EN 300 472 (p.${ttSnap.initialPage}")
                ttSnap.languageCode?.takeIf { it.isNotBlank() }?.let { append(", $it") }
                if (ttSnap.availablePageNumbers.isNotEmpty()) {
                    append(", ${ttSnap.availablePageNumbers.size} pages")
                }
                append(")")
            }
            mergedMetadata.putIfAbsent("DVB Teletext", ttInfo)
        }

        val metadataEntryList = mergedMetadata.entries.map { (k, v) ->
            MetadataEntryStats(key = k, value = v)
        }

        return StreamStats(
            streamUrl = url,
            container = container,
            videoCodec = videoCodecStr,
            videoResolution = resolutionStr,
            videoQualityTier = qualityTier,
            videoAspectRatio = aspectRatioStr,
            videoDynamicRange = dynamicRangeBadge,
            videoDynamicRangeDetail = dynamicRangeDetail,
            videoFrameRate = fps,
            videoFormatBitrateBps = videoFormat?.bitrate?.takeIf { it > 0 }
                ?: videoFormat?.averageBitrate?.takeIf { it > 0 }
                ?: -1,
            realtimeBitrateBps = realtimeBitrateBps,
            transferSpeedBytesPerSec = transferBytesPerSec,
            estimatedBandwidthBps = estimatedBandwidthBps,
            audioCodec = audioCodecStr,
            audioBitrateBps = audioBitrate,
            audioChannels = audioChannels,
            audioSampleRateHz = audioSampleRate,
            audioTracks = audioTrackStats,
            subtitleTracks = subtitleTrackStats,
            metadataEntries = metadataEntryList,
            serverInfo = if (ch?.isTunerChannel == true) {
                DvbTunerRepository.buildLocalTvServerStats(activeTunerDevice, ch, strings)
            } else {
                serverInspector.buildSnapshot(strings)
            },
            isAudioOnly = isAudioOnly,
            isTunerSource = ch?.isTunerChannel == true,
            tunerStats = ch?.takeIf { it.isTunerChannel }?.let {
                DvbTunerRepository.buildTunerStatsInfo(it, activeTunerDevice, strings)
            },
        )
    }

    private fun detectDynamicRange(
        videoFormat: Format?,
        isAudioOnly: Boolean,
        hasVideoFrame: Boolean,
    ): Pair<String, String> {
        if (isAudioOnly || (videoFormat == null && !hasVideoFrame)) {
            return "" to strings.statsUnavailable
        }

        val mime = videoFormat?.sampleMimeType.orEmpty()
        val codecs = videoFormat?.codecs?.lowercase(Locale.US).orEmpty()
        val colorInfo = videoFormat?.colorInfo

        val isDolbyVision = mime == MimeTypes.VIDEO_DOLBY_VISION ||
            codecs.startsWith("dvhe") || codecs.startsWith("dvh1") ||
            codecs.startsWith("dav1") || codecs.startsWith("dva1")

        val transfer = colorInfo?.colorTransfer ?: Format.NO_VALUE
        val isPq = transfer == C.COLOR_TRANSFER_ST2084
        val isHlg = transfer == C.COLOR_TRANSFER_HLG
        val hasHdrStatic = colorInfo?.hdrStaticInfo != null

        val colorSpaceLabel = when (colorInfo?.colorSpace) {
            C.COLOR_SPACE_BT2020 -> "BT.2020"
            C.COLOR_SPACE_BT709 -> "BT.709"
            C.COLOR_SPACE_BT601 -> "BT.601"
            else -> ""
        }
        val bitDepthLabel = colorInfo?.lumaBitdepth?.takeIf { it > 0 }?.let { "${it}-bit" }.orEmpty()

        val badge: String
        val standard: String
        when {
            isDolbyVision -> {
                badge = "HDR"
                standard = "Dolby Vision"
            }
            isPq -> {
                badge = "HDR"
                standard = "HDR10 / PQ"
            }
            isHlg -> {
                badge = "HDR"
                standard = "HLG"
            }
            hasHdrStatic -> {
                badge = "HDR"
                standard = "HDR10"
            }
            else -> {
                badge = "SDR"
                standard = ""
            }
        }

        val extras = listOf(standard, colorSpaceLabel, bitDepthLabel).filter { it.isNotBlank() }
        val detail = if (extras.isNotEmpty()) {
            "$badge (${extras.joinToString(" • ")})"
        } else {
            badge
        }
        return badge to detail
    }

    private fun formatAspectRatio(width: Int, height: Int, pixelWidthHeightRatio: Float): String {
        if (width <= 0 || height <= 0) return ""
        val dar = (width.toDouble() * pixelWidthHeightRatio.toDouble()) / height.toDouble()
        val known = listOf(
            (16.0 / 9.0) to "16:9",
            (4.0 / 3.0) to "4:3",
            (21.0 / 9.0) to "21:9",
            (16.0 / 10.0) to "16:10",
            (3.0 / 2.0) to "3:2",
            (5.0 / 4.0) to "5:4",
            1.0 to "1:1",
            1.85 to "1.85:1",
            2.35 to "2.35:1",
            2.39 to "2.39:1",
            (9.0 / 16.0) to "9:16",
        )
        for ((target, label) in known) {
            if (kotlin.math.abs(dar - target) <= 0.03) return label
        }
        if (kotlin.math.abs(pixelWidthHeightRatio - 1f) < 0.01f) {
            var a = width
            var b = height
            while (b != 0) {
                val t = a % b
                a = b
                b = t
            }
            val rw = width / a
            val rh = height / a
            if (rw <= 32 && rh <= 32) return "$rw:$rh"
        }
        return "${String.format(Locale.US, "%.2f", dar)}:1"
    }

    private fun appendFormatMetadataToMap(metadata: Metadata?, target: MutableMap<String, String>) {
        if (metadata == null) return
        for (i in 0 until metadata.length()) {
            val entry = metadata.get(i)
            val str = entry.toString().trim()
            if (str.isBlank()) continue
            val key = entry.javaClass.simpleName.ifBlank { "StreamTag" }
            if (!target.containsKey(key) && target.size < 60) {
                target[key] = str.take(180)
            }
        }
    }

    private fun findSelectedFormat(tracks: Tracks, trackType: Int): Format? {
        for (group in tracks.groups) {
            if (group.type == trackType) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) return group.getTrackFormat(i)
                }
                if (group.length > 0) return group.getTrackFormat(0)
            }
        }
        return null
    }

    private fun formatContainerName(containerMime: String?, url: String, audioMime: String?): String {
        val isHls = isHlsUrl(url)
        return when {
            isHls && containerMime == MimeTypes.VIDEO_MP2T -> "HLS (MPEG-TS)"
            isHls && containerMime == MimeTypes.VIDEO_MP4 -> "HLS (fMP4)"
            isHls -> "HLS (M3U8)"
            containerMime == MimeTypes.VIDEO_MP2T -> "MPEG-TS"
            containerMime == MimeTypes.VIDEO_MP4 || containerMime == MimeTypes.AUDIO_MP4 -> "MP4"
            containerMime == MimeTypes.VIDEO_WEBM || containerMime == MimeTypes.AUDIO_WEBM -> "WebM / Matroska"
            containerMime == MimeTypes.APPLICATION_MPD || url.contains(".mpd", ignoreCase = true) -> "MPEG-DASH"
            containerMime == MimeTypes.AUDIO_OGG || audioMime == MimeTypes.AUDIO_VORBIS -> "OGG"
            containerMime == MimeTypes.AUDIO_MPEG || audioMime == MimeTypes.AUDIO_MPEG -> "MP3 / Audio Stream"
            audioMime == MimeTypes.AUDIO_AAC -> "AAC / ADTS"
            audioMime == MimeTypes.AUDIO_FLAC -> "FLAC"
            !containerMime.isNullOrBlank() -> containerMime
            else -> strings.statsUnavailable
        }
    }

    private fun formatCodecName(sampleMime: String?, codecs: String?): String? {
        val friendly = when (sampleMime) {
            MimeTypes.VIDEO_H264 -> "H.264 / AVC"
            MimeTypes.VIDEO_H265 -> "H.265 / HEVC"
            MimeTypes.VIDEO_VP9 -> "VP9"
            MimeTypes.VIDEO_VP8 -> "VP8"
            MimeTypes.VIDEO_AV1 -> "AV1"
            MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
            MimeTypes.VIDEO_MP4V -> "MPEG-4"
            MimeTypes.AUDIO_AAC -> "AAC"
            MimeTypes.AUDIO_MPEG -> "MP3"
            MimeTypes.AUDIO_AC3 -> "AC-3 (Dolby Digital)"
            MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3 (Dolby Digital+)"
            MimeTypes.AUDIO_OPUS -> "Opus"
            MimeTypes.AUDIO_VORBIS -> "Vorbis"
            MimeTypes.AUDIO_FLAC -> "FLAC"
            MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD -> "DTS"
            else -> sampleMime?.substringAfter("/")?.uppercase(Locale.US)
        }
        val cleanCodec = codecs?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            friendly != null && cleanCodec != null && !friendly.equals(cleanCodec, ignoreCase = true) ->
                "$friendly ($cleanCodec)"
            friendly != null -> friendly
            cleanCodec != null -> cleanCodec
            else -> null
        }
    }

    private fun formatSubtitleFormatName(sampleMime: String?, codecs: String?): String {
        val raw = if (sampleMime == MimeTypes.APPLICATION_MEDIA3_CUES && !codecs.isNullOrBlank()) {
            codecs.substringBefore(" ")
        } else {
            sampleMime
        }
        return when (raw) {
            MimeTypes.APPLICATION_CEA608, MimeTypes.APPLICATION_MP4CEA608 -> "CEA-608"
            MimeTypes.APPLICATION_CEA708 -> "CEA-708"
            MimeTypes.TEXT_VTT -> "WebVTT"
            MimeTypes.APPLICATION_SUBRIP -> "SubRip (SRT)"
            MimeTypes.APPLICATION_TTML -> "TTML"
            MimeTypes.TEXT_SSA -> "SSA / ASS"
            MimeTypes.APPLICATION_DVBSUBS -> "DVB Subtitles"
            MimeTypes.APPLICATION_PGS -> "PGS"
            else -> raw?.substringAfter("/")?.uppercase(Locale.US) ?: "Subtitle"
        }
    }

    private fun inferSubtitleCharset(format: Format): String {
        val raw = if (format.sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES && !format.codecs.isNullOrBlank()) {
            format.codecs!!.substringBefore(" ")
        } else {
            format.sampleMimeType
        }
        return when (raw) {
            MimeTypes.TEXT_VTT,
            MimeTypes.APPLICATION_TTML,
            MimeTypes.APPLICATION_SUBRIP,
            MimeTypes.TEXT_SSA,
            MimeTypes.APPLICATION_TX3G,
            -> "UTF-8"
            MimeTypes.APPLICATION_CEA608,
            MimeTypes.APPLICATION_MP4CEA608,
            -> "CEA-608 (US-ASCII / Latin)"
            MimeTypes.APPLICATION_CEA708 -> "CEA-708 (ISO-8859-1 / UTF-8)"
            MimeTypes.APPLICATION_DVBSUBS,
            MimeTypes.APPLICATION_PGS,
            MimeTypes.APPLICATION_VOBSUB,
            -> "Bitmap"
            else -> "UTF-8"
        }
    }

    private fun formatChannelLayout(channelCount: Int): String = when (channelCount) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> strings.stereoSuffix.trim().removeSurrounding("(", ")")
        1 -> strings.monoSuffix.trim().removeSurrounding("(", ")")
        else -> if (channelCount > 0) "${channelCount}ch" else ""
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

        val audioOnly = detectAudioOnly(tracks)
        val stats = buildStreamStats(tracks)

        _state.value = _state.value.copy(
            audioTracks = audioList,
            subtitleTracks = listOf(offOption) + subtitleList,
            currentAudioLanguageLabel = selectedAudioLabel ?: strings.defaultAudioLabel,
            subtitlesEnabled = !textDisabled && anySubtitleSelected,
            isAudioOnly = audioOnly,
            streamStats = stats,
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
        private const val TRANSFER_WINDOW_MS = 3_000L
    }
}
