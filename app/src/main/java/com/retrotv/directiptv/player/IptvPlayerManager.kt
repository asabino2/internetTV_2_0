package com.retrotv.directiptv.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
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
        player.setMediaItem(MediaItem.fromUri(ch.streamUrl))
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

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(context, okHttpDataSourceFactory)
            ).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1))
        )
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

        _state.value = _state.value.copy(
            status = PlaybackStatus.BUFFERING,
            errorMessage = null,
            isReconnecting = false,
            reconnectAttempt = 0,
        )
        scheduleTuningTimeout()

        val mediaItem = MediaItem.fromUri(channel.streamUrl)
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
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
                        if (!group.isTrackSupported(trackIdx)) continue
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
                        if (!group.isTrackSupported(trackIdx)) continue
                        val format = group.getTrackFormat(trackIdx)
                        val isSelected = !textDisabled && group.isTrackSelected(trackIdx)
                        if (isSelected) anySubtitleSelected = true
                        val langName = formatLanguageName(
                            format.language,
                            format.label,
                            "${strings.subtitleTrackFallback} ${subtitleList.size + 1}",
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
