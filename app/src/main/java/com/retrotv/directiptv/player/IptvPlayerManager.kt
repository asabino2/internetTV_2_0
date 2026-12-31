package com.retrotv.directiptv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.retrotv.directiptv.data.ContentLoader
import com.retrotv.directiptv.model.AudioTrackOption
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.SubtitleTrackOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.Locale

enum class PlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    ERROR,
}

data class PlayerStateSnapshot(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val errorMessage: String? = null,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val subtitleTracks: List<SubtitleTrackOption> = listOf(
        SubtitleTrackOption(
            groupIndex = -1,
            trackIndex = -1,
            label = "Desativada (Sem legenda)",
            languageCode = null,
            isSelected = true,
            isOff = true,
        )
    ),
    val currentAudioLanguageLabel: String = "Português",
    val subtitlesEnabled: Boolean = false,
)

@OptIn(UnstableApi::class)
class IptvPlayerManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val _state = MutableStateFlow(PlayerStateSnapshot())
    val state: StateFlow<PlayerStateSnapshot> = _state.asStateFlow()

    private val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent(ContentLoader.DEFAULT_USER_AGENT)

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(context, okHttpDataSourceFactory)
            )
        )
        .build()
        .apply {
            playWhenReady = true
            // Prefer Portuguese audio by default, subtitles disabled by default
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setPreferredAudioLanguages("pt", "por", "pt-BR")
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val mapped = when (playbackState) {
                Player.STATE_IDLE -> PlaybackStatus.IDLE
                Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
                Player.STATE_READY -> PlaybackStatus.PLAYING
                Player.STATE_ENDED -> PlaybackStatus.IDLE
                else -> PlaybackStatus.IDLE
            }
            _state.value = _state.value.copy(
                status = mapped,
                errorMessage = if (mapped != PlaybackStatus.ERROR) null else _state.value.errorMessage,
            )
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                status = PlaybackStatus.ERROR,
                errorMessage = "Sem sinal: ${error.errorCodeName} (${error.localizedMessage ?: "falha na transmissão"})",
            )
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }
    }

    init {
        player.addListener(listener)
    }

    fun playChannel(channel: Channel) {
        val headers = mutableMapOf<String, String>()
        if (!channel.referrer.isNullOrBlank()) {
            headers["Referer"] = channel.referrer
        }
        okHttpDataSourceFactory.setDefaultRequestProperties(headers)
        okHttpDataSourceFactory.setUserAgent(
            channel.userAgent?.takeIf { it.isNotBlank() } ?: ContentLoader.DEFAULT_USER_AGENT
        )

        _state.value = _state.value.copy(
            status = PlaybackStatus.BUFFERING,
            errorMessage = null,
        )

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
        player.stop()
        player.clearMediaItems()
        _state.value = PlayerStateSnapshot()
    }

    fun release() {
        player.removeListener(listener)
        player.release()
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
                        val langName = formatLanguageName(format.language, format.label, "Áudio ${audioList.size + 1}")
                        val channelsSuffix = when (format.channelCount) {
                            6 -> " (5.1)"
                            2 -> " (Estéreo)"
                            1 -> " (Mono)"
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
                        val langName = formatLanguageName(format.language, format.label, "Legenda ${subtitleList.size + 1}")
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
            label = "Desativada (Sem legenda)",
            languageCode = null,
            isSelected = textDisabled || !anySubtitleSelected,
            isOff = true,
        )

        _state.value = _state.value.copy(
            audioTracks = audioList,
            subtitleTracks = listOf(offOption) + subtitleList,
            currentAudioLanguageLabel = selectedAudioLabel ?: "Português",
            subtitlesEnabled = !textDisabled && anySubtitleSelected,
        )
    }

    private fun formatLanguageName(languageCode: String?, rawLabel: String?, fallback: String): String {
        val code = languageCode?.trim()?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
        val ptLocale = Locale("pt", "BR")
        val fromCode = code?.let {
            val loc = Locale.forLanguageTag(it)
            loc.getDisplayLanguage(ptLocale).takeIf { name -> name.isNotBlank() && !name.equals(it, ignoreCase = true) }
                ?.replaceFirstChar { ch -> ch.titlecase(ptLocale) }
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
}
