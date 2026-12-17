package com.example.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.media.VideoFormats
import com.example.data.model.AspectRatioMode
import com.example.data.model.DecoderPreference
import com.example.data.model.UserPreferences
import com.example.data.model.VideoRecord
import com.example.data.repository.VideoRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TrackOption(
    val id: String,
    val label: String,
    val details: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

sealed class PlaybackError {
    data class UnsupportedCodec(val detail: String) : PlaybackError()
    data class FileMissing(val detail: String) : PlaybackError()
    data class CorruptedFile(val detail: String) : PlaybackError()
    data class Generic(val detail: String) : PlaybackError()
}

data class PlayerUiState(
    val currentVideo: VideoRecord? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val skipSeconds: Int = 10,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val videoAspectRatio: Float = 16f / 9f,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val isControlsLocked: Boolean = false,
    val decoderPreference: DecoderPreference = DecoderPreference.HARDWARE_FIRST,
    val subtitleSizeSp: Float = 18f,
    val subtitleBgOpacity: Float = 0.6f,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val pipEnabled: Boolean = false,
    val backgroundPlayEnabled: Boolean = false,
    val error: PlaybackError? = null,
    val transientToast: String? = null
)

@OptIn(UnstableApi::class)
class PlayerViewModel(
    private val appContext: Context,
    private val repository: VideoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow: StateFlow<ExoPlayer?> = _playerFlow

    private var exoPlayer: ExoPlayer? = null
    private var playlistUris: List<String> = emptyList()
    private var currentPlaylistIndex: Int = -1
    private var positionTickerJob: Job? = null
    private var activeUri: String? = null
    private var lastAppliedDecoder: DecoderPreference? = null

    init {
        viewModelScope.launch {
            repository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        skipSeconds = prefs.skipSeconds,
                        subtitleSizeSp = prefs.subtitleSizeSp,
                        subtitleBgOpacity = prefs.subtitleBgOpacity,
                        decoderPreference = prefs.decoderPreference,
                        pipEnabled = prefs.pipEnabled,
                        backgroundPlayEnabled = prefs.backgroundPlayEnabled
                    )
                }
            }
        }
    }

    fun startPlayback(videoUri: String, queueUris: List<String>) {
        playlistUris = if (queueUris.isNotEmpty() && videoUri in queueUris) {
            queueUris
        } else {
            listOf(videoUri)
        }
        currentPlaylistIndex = playlistUris.indexOf(videoUri).coerceAtLeast(0)
        loadUri(videoUri, forceRestart = false)
    }

    private fun loadUri(videoUri: String, forceRestart: Boolean) {
        saveCurrentPositionImmediate()
        activeUri = videoUri

        viewModelScope.launch {
            val prefs = repository.preferences.first()
            var record = repository.getVideo(videoUri)
            if (record == null) {
                record = repository.openDirectVideo(Uri.parse(videoUri))
            }
            val startPos = when {
                forceRestart -> 0L
                record != null && !record.isCompleted && record.lastPositionMs > 0L ->
                    record.lastPositionMs
                else -> 0L
            }

            ensurePlayerInitialized(prefs)

            _uiState.update {
                it.copy(
                    currentVideo = record,
                    isEnded = false,
                    error = null,
                    positionMs = startPos,
                    durationMs = record?.durationMs ?: 0L,
                    playbackSpeed = prefs.defaultSpeed,
                    skipSeconds = prefs.skipSeconds,
                    hasPrevious = currentPlaylistIndex > 0,
                    hasNext = currentPlaylistIndex in 0 until (playlistUris.size - 1)
                )
            }

            val player = exoPlayer ?: return@launch
            val mediaItem = buildMediaItem(videoUri, record?.externalSubtitleUri)
            player.setPlaybackSpeed(prefs.defaultSpeed)
            player.setMediaItem(mediaItem, startPos)
            player.prepare()
            player.playWhenReady = true
            startPositionTicker()
        }
    }

    private fun ensurePlayerInitialized(prefs: UserPreferences) {
        if (exoPlayer != null && lastAppliedDecoder == prefs.decoderPreference) return

        exoPlayer?.release()
        lastAppliedDecoder = prefs.decoderPreference

        val extensionMode = when (prefs.decoderPreference) {
            DecoderPreference.HARDWARE_FIRST -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderPreference.SOFTWARE_PREFERRED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }

        val renderersFactory = DefaultRenderersFactory(appContext).apply {
            setExtensionRendererMode(extensionMode)
            setEnableDecoderFallback(true)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(playerListener)
        exoPlayer = player
        _playerFlow.value = player
    }

    private fun buildMediaItem(videoUri: String, externalSubtitleUri: String?): MediaItem {
        val builder = MediaItem.Builder().setUri(Uri.parse(videoUri))
        if (!externalSubtitleUri.isNullOrBlank()) {
            val subUri = Uri.parse(externalSubtitleUri)
            val subReadable = runCatching {
                appContext.contentResolver.openInputStream(subUri)?.use { true } ?: false
            }.getOrDefault(false)

            if (subReadable) {
                val subName = subUri.lastPathSegment ?: "subtitle.srt"
                val subMime = VideoFormats.resolveSubtitleMimeType(
                    subName,
                    appContext.contentResolver.getType(subUri)
                )
                val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                    .setMimeType(subMime)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .setLabel("External ($subName)")
                    .build()
                builder.setSubtitleConfigurations(listOf(subConfig))
            } else {
                _uiState.update {
                    it.copy(transientToast = "External subtitle file is no longer accessible")
                }
            }
        }
        return builder.build()
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val player = exoPlayer ?: return
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying && player.playbackState != Player.STATE_ENDED) {
                saveCurrentPositionImmediate()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _uiState.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    val realDuration = player.duration.takeIf { it > 0 } ?: _uiState.value.durationMs
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isEnded = false,
                            durationMs = realDuration
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            isEnded = true,
                            positionMs = it.durationMs
                        )
                    }
                    val uri = activeUri
                    if (uri != null) {
                        val dur = player.duration.takeIf { it > 0 } ?: _uiState.value.durationMs
                        repository.savePlaybackProgressAsync(
                            uriString = uri,
                            positionMs = 0L,
                            durationMs = dur,
                            isCompleted = true
                        )
                    }
                }
                Player.STATE_IDLE -> {
                    _uiState.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                _uiState.update {
                    it.copy(
                        videoAspectRatio = ratio.coerceIn(0.4f, 3.0f),
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height
                    )
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val audioList = mutableListOf<TrackOption>()
            val subtitleList = mutableListOf<TrackOption>()

            tracks.groups.forEachIndexed { groupIdx, group ->
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        for (trackIdx in 0 until group.length) {
                            if (!group.isTrackSupported(trackIdx)) continue
                            val format = group.getTrackFormat(trackIdx)
                            val lang = format.language?.uppercase() ?: "UND"
                            val label = format.label ?: "Audio ${audioList.size + 1}"
                            val codec = format.codecs ?: format.sampleMimeType?.substringAfter('/') ?: ""
                            val channels = if (format.channelCount > 0) "${format.channelCount}ch" else ""
                            val details = listOf(lang, codec, channels).filter { it.isNotBlank() }.joinToString(" · ")
                            audioList.add(
                                TrackOption(
                                    id = format.id ?: "$groupIdx:$trackIdx",
                                    label = label,
                                    details = details,
                                    groupIndex = groupIdx,
                                    trackIndex = trackIdx,
                                    isSelected = group.isTrackSelected(trackIdx)
                                )
                            )
                        }
                    }
                    C.TRACK_TYPE_TEXT -> {
                        for (trackIdx in 0 until group.length) {
                            if (!group.isTrackSupported(trackIdx)) continue
                            val format = group.getTrackFormat(trackIdx)
                            val lang = format.language?.uppercase() ?: "SUB"
                            val label = format.label ?: "Track ${subtitleList.size + 1}"
                            subtitleList.add(
                                TrackOption(
                                    id = format.id ?: "$groupIdx:$trackIdx",
                                    label = label,
                                    details = lang,
                                    groupIndex = groupIdx,
                                    trackIndex = trackIdx,
                                    isSelected = group.isTrackSelected(trackIdx)
                                )
                            )
                        }
                    }
                }
            }

            val textDisabled = exoPlayer?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true
            _uiState.update {
                it.copy(
                    audioTracks = audioList,
                    subtitleTracks = subtitleList,
                    subtitlesDisabled = textDisabled || subtitleList.none { t -> t.isSelected }
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            saveCurrentPositionImmediate()
            val mapped = when (error.errorCode) {
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> {
                    PlaybackError.UnsupportedCodec(error.localizedMessage ?: "Unsupported codec")
                }
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> {
                    PlaybackError.FileMissing(error.localizedMessage ?: "File unavailable")
                }
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> {
                    PlaybackError.CorruptedFile(error.localizedMessage ?: "Unsupported container")
                }
                else -> PlaybackError.Generic(error.localizedMessage ?: "Playback error")
            }
            _uiState.update { it.copy(error = mapped, isPlaying = false, isBuffering = false) }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                val player = exoPlayer
                if (player != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0 } ?: _uiState.value.durationMs
                    _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
                    tickCount++
                    if (player.isPlaying && tickCount % 6 == 0) {
                        saveCurrentPositionImmediate()
                    }
                }
                delay(500L)
            }
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            player.playWhenReady = true
            _uiState.update { it.copy(isEnded = false) }
        } else if (player.isPlaying) {
            player.pause()
            saveCurrentPositionImmediate()
        } else {
            player.play()
        }
    }

    fun pauseForMinimize() {
        val player = exoPlayer
        if (player != null && (player.isPlaying || player.playWhenReady)) {
            player.playWhenReady = false
            player.pause()
        }
        saveCurrentPositionImmediate()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _uiState.value.durationMs.coerceAtLeast(0L))
        player.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped, isEnded = false) }
        saveCurrentPositionImmediate()
    }

    fun skipForward() {
        val player = exoPlayer ?: return
        val skipMs = _uiState.value.skipSeconds * 1000L
        val target = (player.currentPosition + skipMs).coerceAtMost(
            _uiState.value.durationMs.coerceAtLeast(player.currentPosition + skipMs)
        )
        seekTo(target)
    }

    fun skipBackward() {
        val player = exoPlayer ?: return
        val skipMs = _uiState.value.skipSeconds * 1000L
        val target = (player.currentPosition - skipMs).coerceAtLeast(0L)
        seekTo(target)
    }

    fun startFromBeginning() {
        seekTo(0L)
        exoPlayer?.playWhenReady = true
    }

    fun playNext() {
        if (currentPlaylistIndex < playlistUris.lastIndex) {
            currentPlaylistIndex++
            loadUri(playlistUris[currentPlaylistIndex], forceRestart = false)
        }
    }

    fun playPrevious() {
        val player = exoPlayer
        if (player != null && player.currentPosition > 4_000L) {
            seekTo(0L)
            return
        }
        if (currentPlaylistIndex > 0) {
            currentPlaylistIndex--
            loadUri(playlistUris[currentPlaylistIndex], forceRestart = false)
        } else {
            seekTo(0L)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun setAspectRatioMode(mode: AspectRatioMode) {
        _uiState.update { it.copy(aspectRatioMode = mode) }
    }

    fun cycleAspectRatio(): AspectRatioMode {
        val values = AspectRatioMode.entries
        val next = values[(values.indexOf(_uiState.value.aspectRatioMode) + 1) % values.size]
        _uiState.update { it.copy(aspectRatioMode = next) }
        return next
    }

    fun toggleScreenLock() {
        _uiState.update { it.copy(isControlsLocked = !it.isControlsLocked) }
    }

    fun selectAudioTrack(option: TrackOption) {
        val player = exoPlayer ?: return
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        activeUri?.let { uri ->
            viewModelScope.launch { repository.updatePreferredAudio(uri, option.id) }
        }
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val player = exoPlayer ?: return
        val builder = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            _uiState.update { it.copy(subtitlesDisabled = true) }
        } else {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            _uiState.update { it.copy(subtitlesDisabled = false) }
        }
        player.trackSelectionParameters = builder.build()
    }

    fun attachExternalSubtitle(subtitleUri: Uri) {
        val uri = activeUri ?: return
        viewModelScope.launch {
            val readable = runCatching {
                appContext.contentResolver.openInputStream(subtitleUri)?.use { true } ?: false
            }.getOrDefault(false)

            if (!readable) {
                _uiState.update {
                    it.copy(transientToast = "Could not open subtitle file")
                }
                return@launch
            }

            repository.updateExternalSubtitle(uri, subtitleUri.toString())
            val player = exoPlayer ?: return@launch
            val currentPos = player.currentPosition.coerceAtLeast(0L)
            val wasPlaying = player.isPlaying
            val item = buildMediaItem(uri, subtitleUri.toString())
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
            player.setMediaItem(item, currentPos)
            player.prepare()
            player.playWhenReady = wasPlaying
            _uiState.update {
                it.copy(transientToast = "Subtitle loaded")
            }
        }
    }

    fun switchToSoftwareDecoderAndRetry() {
        val uri = activeUri ?: return
        val resumePos = _uiState.value.positionMs
        viewModelScope.launch {
            repository.setDecoderPreference(DecoderPreference.SOFTWARE_PREFERRED)
            val prefs = repository.preferences.first()
            lastAppliedDecoder = null
            ensurePlayerInitialized(prefs)
            val player = exoPlayer ?: return@launch
            val record = repository.getVideo(uri)
            val item = buildMediaItem(uri, record?.externalSubtitleUri)
            _uiState.update { it.copy(error = null) }
            player.setPlaybackSpeed(_uiState.value.playbackSpeed)
            player.setMediaItem(item, resumePos)
            player.prepare()
            player.playWhenReady = true
        }
    }

    fun retryPlayback() {
        val uri = activeUri ?: return
        loadUri(uri, forceRestart = false)
    }

    fun clearTransientToast() {
        _uiState.update { it.copy(transientToast = null) }
    }

    fun saveCurrentPositionImmediate() {
        val uri = activeUri ?: return
        val player = exoPlayer ?: return
        if (player.playbackState == Player.STATE_IDLE && _uiState.value.error != null) return

        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it > 0 } ?: _uiState.value.durationMs
        val nearEnd = dur > 0L && pos >= (dur - 1_500L)
        val completed = player.playbackState == Player.STATE_ENDED || nearEnd

        repository.savePlaybackProgressAsync(
            uriString = uri,
            positionMs = pos,
            durationMs = dur,
            isCompleted = completed
        )
    }

    override fun onCleared() {
        saveCurrentPositionImmediate()
        positionTickerJob?.cancel()
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()
        exoPlayer = null
        _playerFlow.value = null
        super.onCleared()
    }
}
