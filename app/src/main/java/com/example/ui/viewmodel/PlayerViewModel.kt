package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlin.math.roundToInt
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import okhttp3.Credentials
import com.example.data.lan.SmbDataSource
import com.example.data.local.PlaylistWithCount
import com.example.data.local.SubtitleCue
import com.example.data.local.VideoItemEntity
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.LiveSubtitleMode
import com.example.data.preferences.PlayerPreferences
import com.example.data.preferences.ScreenOrientationOption
import com.example.data.preferences.TranslationTargetLanguage
import com.example.data.preferences.VideoEnhancePreset
import com.example.data.preferences.VideoResizeOption
import com.example.data.repository.MediaLibraryRepository
import android.speech.SpeechRecognizer
import com.example.player.AudioPlaybackService
import com.example.player.AudioPlaybackSnapshot
import com.example.player.AudioSessionBridge
import com.example.player.AudioSessionCallbacks
import com.example.player.effects.VideoEnhanceGlEffect
import com.example.player.format.DetectedContainerFormat
import com.example.player.format.DetectedFormatResult
import com.example.player.format.M2ts192DataSource
import com.example.player.format.MediaFormatDetector
import com.example.player.format.OffsetSkippingDataSource
import com.example.player.format.SmartExtractorsFactory
import com.example.player.subtitle.ExternalSubtitleParser
import com.example.player.subtitle.LiveDialogueAudioSink
import com.example.player.subtitle.ModelDownloadState
import com.example.player.subtitle.OfflineLanguageStatus
import com.example.player.subtitle.OfflineSpeechException
import com.example.player.subtitle.OfflineSpeechSubtitleEngine
import com.example.player.subtitle.OfflineTranslationStatus
import com.example.player.subtitle.OfflineVietnameseTranslator
import com.example.player.subtitle.TranslationDownloadState
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "PlayerViewModel"

enum class RepeatModeOption(val labelVi: String, val labelEn: String) {
    OFF("Không lặp", "Off"),
    ONE("Lặp 1 video", "Repeat 1"),
    ALL("Lặp danh sách", "Repeat All");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

data class MediaTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val trackType: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean,
    val group: Tracks.Group
)

data class PlayerUiState(
    val queue: List<VideoItemEntity> = emptyList(),
    val currentIndex: Int = 0,
    val currentVideo: VideoItemEntity? = null,
    val playlists: List<PlaylistWithCount> = emptyList(),
    val selectedSheetPlaylistId: Long? = null,
    val selectedSheetPlaylistVideos: List<VideoItemEntity> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isSpeedBoostActive: Boolean = false,
    val resizeOption: VideoResizeOption = VideoResizeOption.STRETCH,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val videoZoomScale: Float = 1f,
    val videoPanX: Float = 0f,
    val videoPanY: Float = 0f,
    val orientationOption: ScreenOrientationOption = ScreenOrientationOption.LANDSCAPE,
    val videoEnhancePreset: VideoEnhancePreset = VideoEnhancePreset.OFF,
    val videoSharpness: Float = 0f,
    val videoSmoothness: Float = 0f,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val loopPointAMs: Long? = null,
    val loopPointBMs: Long? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val isControlsLocked: Boolean = false,
    val isLiveAiEnabled: Boolean = false,
    val liveSubtitleMode: LiveSubtitleMode = LiveSubtitleMode.TRANSLATE_VI,
    val translationTargetLanguage: TranslationTargetLanguage = TranslationTargetLanguage.VIETNAMESE,
    val offlineSpeechLanguage: String = "en-US",
    val isNetworkOnline: Boolean = true,
    val isOfflineSpeechSupported: Boolean = false,
    val offlineLanguageStatus: OfflineLanguageStatus? = null,
    val offlineModelDownloadState: ModelDownloadState = ModelDownloadState(),
    val offlineTranslationStatus: OfflineTranslationStatus? = null,
    val translationDownloadState: TranslationDownloadState = TranslationDownloadState(),
    val needsRecordAudioPermission: Boolean = false,
    val showCachedSubtitles: Boolean = true,
    val cachedSubtitlesCount: Int = 0,
    val isAiProcessingSegment: Boolean = false,
    val isTranslatingExternalSubtitles: Boolean = false,
    val liveAiError: String? = null,
    val activeLiveCue: SubtitleCue? = null,
    val liveTranscriptCues: List<SubtitleCue> = emptyList(),
    val externalSubtitles: List<SubtitleCue> = emptyList(),
    val activeExternalCue: SubtitleCue? = null,
    val embeddedAudioTracks: List<MediaTrackInfo> = emptyList(),
    val embeddedSubtitleTracks: List<MediaTrackInfo> = emptyList(),
    val subtitleFontSizeSp: Int = 18,
    val showSubtitleBackground: Boolean = true,
    val subtitleDelayMs: Int = 0,
    val autoEnterPip: Boolean = true,
    val isCurrentAudio: Boolean = false,
    val allowBackgroundAudio: Boolean = true,
    val detectedFormatNote: String? = null,
    val playerError: String? = null
) {
    fun effectiveTargetLanguage(): TranslationTargetLanguage = when (liveSubtitleMode) {
        LiveSubtitleMode.TRANSLATE_VI -> TranslationTargetLanguage.VIETNAMESE
        LiveSubtitleMode.TRANSLATE_EN -> TranslationTargetLanguage.ENGLISH
        else -> translationTargetLanguage
    }
}

@UnstableApi
class PlayerViewModel(
    private val appContext: Context,
    private val mediaRepository: MediaLibraryRepository,
    private val preferences: PlayerPreferences,
    private val offlineSubtitleEngine: OfflineSpeechSubtitleEngine,
    private val offlineTranslator: OfflineVietnameseTranslator
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val liveDialogueSink = LiveDialogueAudioSink()
    private val videoEnhanceEffect = VideoEnhanceGlEffect()
    private var sheetPlaylistJob: Job? = null
    private var compatibilityRetryAttemptedForUri: String? = null

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request()
            val url = req.url
            val nextReq = if ((url.username.isNotEmpty() || url.password.isNotEmpty()) &&
                req.header("Authorization") == null
            ) {
                req.newBuilder()
                    .header("Authorization", Credentials.basic(url.username, url.password))
                    .build()
            } else {
                req
            }
            chain.proceed(nextReq)
        }
        .build()

    private val dataSourceFactory: DataSource.Factory = DataSource.Factory {
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("HDPlayerAndroid/1.0")
        val defaultFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val smbFactory = SmbDataSource.Factory()
        DelegatingMediaDataSource(defaultFactory, smbFactory)
    }

    private val primaryExtractorsFactory: DefaultExtractorsFactory by lazy {
        DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTextTrackTranscodingEnabled(false)
    }

    private val compatibilityExtractorsFactory: DefaultExtractorsFactory by lazy {
        DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            .setFragmentedMp4ExtractorFlags(FragmentedMp4Extractor.FLAG_WORKAROUND_EVERY_VIDEO_FRAME_IS_SYNC_FRAME)
            .setMatroskaExtractorFlags(MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTextTrackTranscodingEnabled(false)
    }

    private val decoderManager = DecoderManager(
        DecoderMode.AUTO,
        DecoderMode.AUTO
    )

    private fun isFfmpegAvailable(): Boolean =
        runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)

    private fun resetDecoderModeToAuto() {
        runCatching {
            decoderManager.selectVideoDecoder(DecoderMode.AUTO)
            decoderManager.selectAudioDecoder(DecoderMode.AUTO)
        }
    }

    private fun forceFfmpegDecoderMode() {
        if (!isFfmpegAvailable()) return
        runCatching {
            decoderManager.selectVideoDecoder(DecoderMode.FFMPEG)
            decoderManager.selectAudioDecoder(DecoderMode.FFMPEG)
        }
    }

    @Volatile
    private var isPlayerInitialized = false

    val exoPlayer: ExoPlayer by lazy {
        val renderersFactory = object : NextRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(liveDialogueSink)))
                    .build()
            }
        }
            .setDecoderManager(decoderManager)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, primaryExtractorsFactory)
            .experimentalParseSubtitlesDuringExtraction(false)

        ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                isPlayerInitialized = true
                runCatching { decoderManager.attach(this) }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    setVideoEffects(listOf(videoEnhanceEffect))
                }
                addListener(playerListener)
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                liveDialogueSink.isEnabled = _uiState.value.isLiveAiEnabled
            } else if (_uiState.value.isLiveAiEnabled) {
                liveDialogueSink.forceFlushIfPending()
            }
            syncAudioSessionNotification()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _uiState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                )
            }
            syncAudioSessionNotification()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val idx = exoPlayer.currentMediaItemIndex
            val queue = _uiState.value.queue
            val current = queue.getOrNull(idx)
            val isAudio = inferIsAudio(current, hasVideoTrack = null, hasAudioTrack = null)
            compatibilityRetryAttemptedForUri = null
            resetDecoderModeToAuto()
            liveDialogueSink.reset()
            offlineTranslator.resetContext()
            _uiState.update {
                it.copy(
                    currentIndex = idx,
                    currentVideo = current,
                    isCurrentAudio = isAudio,
                    videoZoomScale = 1f,
                    videoPanX = 0f,
                    videoPanY = 0f,
                    loopPointAMs = null,
                    loopPointBMs = null,
                    liveTranscriptCues = emptyList(),
                    cachedSubtitlesCount = 0,
                    activeLiveCue = null,
                    externalSubtitles = emptyList(),
                    activeExternalCue = null,
                    playerError = null,
                    detectedFormatNote = null,
                    liveAiError = null
                )
            }
            applyAudioPipelineSettings()
            if (current != null) {
                viewModelScope.launch {
                    val cached = mediaRepository.getCachedSubtitles(current.uri)
                    if (cached.isNotEmpty()) {
                        _uiState.update { state ->
                            if (state.currentVideo?.uri == current.uri) {
                                state.copy(
                                    liveTranscriptCues = cached,
                                    cachedSubtitlesCount = cached.size
                                )
                            } else state
                        }
                    }
                }
                if (current.subtitleUri != null) {
                    loadExternalSubtitleFromUri(Uri.parse(current.subtitleUri), persist = false)
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                val displayWidth = (videoSize.width * par).roundToInt().coerceAtLeast(1)
                _uiState.update {
                    it.copy(videoWidth = displayWidth, videoHeight = videoSize.height)
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val audioList = mutableListOf<MediaTrackInfo>()
            val subList = mutableListOf<MediaTrackInfo>()
            var hasVideoTrack = false
            tracks.groups.forEachIndexed { gIdx, group ->
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        if (group.length > 0) {
                            hasVideoTrack = true
                        }
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        for (tIdx in 0 until group.length) {
                            val fmt = group.getTrackFormat(tIdx)
                            val lang = fmt.language ?: "und"
                            val label = fmt.label ?: "Âm thanh ${audioList.size + 1} ($lang)"
                            audioList.add(
                                MediaTrackInfo(
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    trackType = C.TRACK_TYPE_AUDIO,
                                    label = label,
                                    language = lang,
                                    isSelected = group.isTrackSelected(tIdx),
                                    group = group
                                )
                            )
                        }
                    }
                    C.TRACK_TYPE_TEXT -> {
                        for (tIdx in 0 until group.length) {
                            val fmt = group.getTrackFormat(tIdx)
                            val lang = fmt.language ?: "und"
                            val label = fmt.label ?: "Phụ đề ${subList.size + 1} ($lang)"
                            subList.add(
                                MediaTrackInfo(
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    trackType = C.TRACK_TYPE_TEXT,
                                    label = label,
                                    language = lang,
                                    isSelected = group.isTrackSelected(tIdx),
                                    group = group
                                )
                            )
                        }
                    }
                }
            }
            val currentVid = _uiState.value.currentVideo
            val inferredAudio = inferIsAudio(
                vid = currentVid,
                hasVideoTrack = hasVideoTrack,
                hasAudioTrack = audioList.isNotEmpty()
            )
            val audioStatusChanged = inferredAudio != _uiState.value.isCurrentAudio
            _uiState.update {
                it.copy(
                    embeddedAudioTracks = audioList,
                    embeddedSubtitleTracks = subList,
                    isCurrentAudio = inferredAudio
                )
            }
            if (audioStatusChanged) {
                applyAudioPipelineSettings()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "ExoPlayer error (${error.errorCodeName})", error)
            val currentVid = _uiState.value.currentVideo
            val currentUri = currentVid?.uri
            val isRecoverableError =
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK

            if (isRecoverableError &&
                currentVid != null &&
                currentUri != null &&
                compatibilityRetryAttemptedForUri != currentUri
            ) {
                compatibilityRetryAttemptedForUri = currentUri
                val resumePos = _uiState.value.currentPositionMs.coerceAtLeast(0L)
                val ffmpegReady = isFfmpegAvailable()
                Log.w(
                    TAG,
                    "Sniffing & retrying with FFmpeg=$ffmpegReady compatibility mode for $currentUri at ${resumePos}ms"
                )
                viewModelScope.launch {
                    val detected = withContext(Dispatchers.IO) {
                        withTimeoutOrNull(2500L) {
                            MediaFormatDetector.sniffUri(appContext, currentUri, okHttpClient)
                        }
                    } ?: DetectedFormatResult()
                    val formatNote = computeDetectedFormatNote(currentVid, detected)
                        ?: if (ffmpegReady) "FFmpeg" else null
                    runCatching {
                        forceFfmpegDecoderMode()
                        val compatSource = buildSmartMediaSource(
                            vid = currentVid,
                            compatMode = true,
                            detected = detected
                        )
                        _uiState.update {
                            it.copy(
                                playerError = null,
                                detectedFormatNote = formatNote ?: it.detectedFormatNote,
                                isBuffering = true
                            )
                        }
                        exoPlayer.setMediaSource(compatSource, resumePos)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }.onFailure { retryErr ->
                        Log.e(TAG, "FFmpeg compatibility retry failed for $currentUri", retryErr)
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                playerError = formatPlaybackErrorMessage(error)
                            )
                        }
                    }
                }
                return
            }

            _uiState.update {
                it.copy(
                    isBuffering = false,
                    playerError = formatPlaybackErrorMessage(error)
                )
            }
        }
    }

    private fun formatPlaybackErrorMessage(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            "Tệp bị lỗi cấu trúc đóng gói hoặc sai định dạng (${error.errorCodeName})."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
            "Định dạng đóng gói này chưa được hỗ trợ ngay cả qua FFmpeg (${error.errorCodeName})."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            "Không thể giải mã codec video/âm thanh này (${error.errorCodeName})."
        else ->
            "Không thể phát định dạng hoặc luồng này: ${error.errorCodeName}"
    }

    init {
        AudioSessionBridge.callbacks = object : AudioSessionCallbacks {
            override fun onPlayPause() = togglePlayPause()
            override fun onNext() = playNext()
            override fun onPrevious() = playPrevious()
            override fun onSeekTo(positionMs: Long) = seekTo(positionMs)
            override fun onStop() = stopAndClearSession()
        }
        _uiState.update {
            it.copy(
                isNetworkOnline = offlineSubtitleEngine.isNetworkAvailable(),
                isOfflineSpeechSupported = offlineSubtitleEngine.isOnDeviceAudioStreamSupported()
            )
        }

        viewModelScope.launch {
            mediaRepository.playlists.collect { list ->
                val prevId = _uiState.value.selectedSheetPlaylistId
                val resolvedId = when {
                    prevId != null && list.any { it.id == prevId } -> prevId
                    list.isNotEmpty() -> list.first().id
                    else -> null
                }
                _uiState.update {
                    it.copy(playlists = list, selectedSheetPlaylistId = resolvedId)
                }
                if (resolvedId != null && (sheetPlaylistJob == null || resolvedId != prevId)) {
                    selectPlaylistInSheet(resolvedId)
                } else if (resolvedId == null) {
                    sheetPlaylistJob?.cancel()
                    sheetPlaylistJob = null
                    _uiState.update { it.copy(selectedSheetPlaylistVideos = emptyList()) }
                }
            }
        }

        viewModelScope.launch {
            offlineSubtitleEngine.downloadState.collect { dlState ->
                _uiState.update { it.copy(offlineModelDownloadState = dlState) }
            }
        }

        viewModelScope.launch {
            offlineTranslator.downloadState.collect { trState ->
                _uiState.update { it.copy(translationDownloadState = trState) }
            }
        }

        viewModelScope.launch {
            preferences.settingsFlow.collect { prefs ->
                videoEnhanceEffect.updateParameters(prefs.videoSharpness, prefs.videoSmoothness)
                _uiState.update {
                    it.copy(
                        liveSubtitleMode = prefs.liveSubtitleMode,
                        translationTargetLanguage = prefs.translationTargetLanguage,
                        offlineSpeechLanguage = prefs.offlineSpeechLanguage,
                        subtitleFontSizeSp = prefs.subtitleFontSizeSp,
                        showSubtitleBackground = prefs.showSubtitleBackground,
                        subtitleDelayMs = prefs.subtitleDelayMs,
                        autoEnterPip = prefs.autoEnterPip,
                        allowBackgroundAudio = prefs.allowBackgroundAudio,
                        videoEnhancePreset = prefs.videoEnhancePreset,
                        videoSharpness = prefs.videoSharpness,
                        videoSmoothness = prefs.videoSmoothness
                    )
                }
                applyAudioPipelineSettings()
                if (isPlayerInitialized) {
                    refreshOfflineSupportStatus(prefs.offlineSpeechLanguage, prefs.effectiveTargetLanguage())
                }
            }
        }

        // Real-time progress poll, A-B loop enforcer, and active cue sync
        viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                if (isPlayerInitialized) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.coerceAtLeast(0L)
                    liveDialogueSink.currentPlaybackPositionMs = pos

                    val state = _uiState.value
                    val pointA = state.loopPointAMs
                    val pointB = state.loopPointBMs
                    if (pointA != null && pointB != null && pointB > pointA && pos >= pointB && exoPlayer.isPlaying) {
                        exoPlayer.seekTo(pointA)
                    }

                    val subPos = (pos - state.subtitleDelayMs).coerceAtLeast(0L)
                    val activeExternal = state.externalSubtitles.firstOrNull { subPos in it.startMs..it.endMs }
                    val activeLive = if (state.isLiveAiEnabled || state.showCachedSubtitles) {
                        state.liveTranscriptCues.lastOrNull { subPos in (it.startMs - 400L)..(it.endMs + 2800L) }
                    } else null

                    _uiState.update {
                        it.copy(
                            currentPositionMs = pos,
                            durationMs = if (dur > 0) dur else it.durationMs,
                            activeExternalCue = activeExternal,
                            activeLiveCue = activeLive
                        )
                    }

                    tickCount++
                    if (tickCount % 20 == 0 && exoPlayer.isPlaying) {
                        val currentVid = state.currentVideo
                        if (currentVid != null && currentVid.id > 0) {
                            mediaRepository.savePlaybackProgress(currentVid.id, pos)
                        }
                    }
                }
                delay(200L)
            }
        }

        // Collect live dialogue segments directly from audio pipeline and route through on-device offline speech engine
        viewModelScope.launch {
            liveDialogueSink.dialogueChunks.collect { chunk ->
                val snapshot = _uiState.value
                if (!snapshot.isLiveAiEnabled) return@collect

                // Drop stale queued chunks if the user seeked far ahead
                if (isPlayerInitialized && exoPlayer.isPlaying &&
                    (exoPlayer.currentPosition - chunk.endPositionMs) > 15_000L
                ) {
                    return@collect
                }

                val online = offlineSubtitleEngine.isNetworkAvailable()
                val offlineSupported = offlineSubtitleEngine.isOnDeviceAudioStreamSupported()
                _uiState.update {
                    it.copy(
                        isAiProcessingSegment = true,
                        liveAiError = null,
                        isNetworkOnline = online,
                        isOfflineSpeechSupported = offlineSupported
                    )
                }

                val result = offlineSubtitleEngine.transcribeOffline(chunk, snapshot.offlineSpeechLanguage)
                    .map { cue ->
                        if (cue == null) {
                            null
                        } else {
                            applyOfflineTranslationIfRequested(
                                cue = cue,
                                mode = snapshot.liveSubtitleMode,
                                targetLanguage = snapshot.effectiveTargetLanguage(),
                                sourceLanguageTag = snapshot.offlineSpeechLanguage,
                                isOnline = online
                            )
                        }
                    }

                result.onSuccess { cue ->
                    if (cue != null) {
                        val playheadNow = liveDialogueSink.currentPlaybackPositionMs
                        val displayCue = cue.copy(
                            startMs = minOf(cue.startMs, playheadNow),
                            endMs = maxOf(cue.endMs, playheadNow + 2800L)
                        )
                        val activeVideoUri = _uiState.value.currentVideo?.uri
                        if (activeVideoUri != null) {
                            mediaRepository.saveCachedSubtitle(activeVideoUri, displayCue)
                        }
                        _uiState.update { state ->
                            val updatedCues = (state.liveTranscriptCues + displayCue).takeLast(300)
                            state.copy(
                                isAiProcessingSegment = false,
                                activeLiveCue = displayCue,
                                liveTranscriptCues = updatedCues,
                                cachedSubtitlesCount = updatedCues.size
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isAiProcessingSegment = false) }
                    }
                }.onFailure { err ->
                    val speechErr = err as? OfflineSpeechException
                    val needsMicPerm = speechErr?.errorCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    _uiState.update {
                        it.copy(
                            isAiProcessingSegment = false,
                            needsRecordAudioPermission = needsMicPerm,
                            liveAiError = err.localizedMessage ?: "Lỗi tạo phụ đề trực tiếp"
                        )
                    }
                    if (speechErr != null &&
                        (speechErr.errorCode == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            speechErr.errorCode == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
                    ) {
                        refreshOfflineSupportStatus()
                    }
                }
            }
        }
    }

    fun startPlayback(videos: List<VideoItemEntity>, startIndex: Int) {
        if (videos.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, videos.lastIndex)
        val targetVideo = videos[safeIdx]
        val initialIsAudio = targetVideo.isAudio ||
            MediaFormatDetector.isAudioMedia(
                mimeType = targetVideo.mimeType,
                extension = targetVideo.extension
            )
        _uiState.update {
            it.copy(
                queue = videos,
                currentIndex = safeIdx,
                currentVideo = targetVideo,
                isCurrentAudio = initialIsAudio,
                orientationOption = if (initialIsAudio) ScreenOrientationOption.PORTRAIT else it.orientationOption,
                playerError = null,
                liveAiError = null
            )
        }

        viewModelScope.launch {
            val prefs = preferences.settingsFlow.first()
            val cachedCues = mediaRepository.getCachedSubtitles(targetVideo.uri)
            val online = offlineSubtitleEngine.isNetworkAvailable()
            val offlineSupported = offlineSubtitleEngine.isOnDeviceAudioStreamSupported()

            val targetDetected = withContext(Dispatchers.IO) {
                withTimeoutOrNull(2500L) {
                    MediaFormatDetector.sniffUri(appContext, targetVideo.uri, okHttpClient)
                }
            } ?: DetectedFormatResult()
            val detectedNote = computeDetectedFormatNote(targetVideo, targetDetected)

            val mediaSources = withContext(Dispatchers.IO) {
                videos.mapIndexed { idx, vid ->
                    val detected = when {
                        idx == safeIdx -> targetDetected
                        videos.size <= 30 && (vid.uri.startsWith("content://") || vid.uri.startsWith("file://")) ->
                            MediaFormatDetector.sniffUri(appContext, vid.uri, okHttpClient)
                        else -> DetectedFormatResult()
                    }
                    buildSmartMediaSource(vid, compatMode = false, detected = detected)
                }
            }

            compatibilityRetryAttemptedForUri = null
            resetDecoderModeToAuto()
            liveDialogueSink.reset()
            liveDialogueSink.isEnabled = _uiState.value.isLiveAiEnabled
            offlineTranslator.resetContext()
            videoEnhanceEffect.updateParameters(prefs.videoSharpness, prefs.videoSmoothness)
            val targetIsAudio = initialIsAudio || targetDetected.format.isAudioOnly
            _uiState.update {
                it.copy(
                    queue = videos,
                    currentIndex = safeIdx,
                    currentVideo = targetVideo,
                    isCurrentAudio = targetIsAudio,
                    playbackSpeed = prefs.defaultSpeed,
                    resizeOption = prefs.defaultResize,
                    flipHorizontal = false,
                    flipVertical = false,
                    videoZoomScale = 1f,
                    videoPanX = 0f,
                    videoPanY = 0f,
                    orientationOption = if (targetIsAudio) ScreenOrientationOption.PORTRAIT else prefs.defaultOrientation,
                    videoEnhancePreset = prefs.videoEnhancePreset,
                    videoSharpness = prefs.videoSharpness,
                    videoSmoothness = prefs.videoSmoothness,
                    liveSubtitleMode = prefs.liveSubtitleMode,
                    translationTargetLanguage = prefs.translationTargetLanguage,
                    offlineSpeechLanguage = prefs.offlineSpeechLanguage,
                    isNetworkOnline = online,
                    isOfflineSpeechSupported = offlineSupported,
                    needsRecordAudioPermission = false,
                    loopPointAMs = null,
                    loopPointBMs = null,
                    liveTranscriptCues = cachedCues,
                    cachedSubtitlesCount = cachedCues.size,
                    showCachedSubtitles = true,
                    activeLiveCue = null,
                    externalSubtitles = emptyList(),
                    activeExternalCue = null,
                    autoEnterPip = prefs.autoEnterPip,
                    allowBackgroundAudio = prefs.allowBackgroundAudio,
                    detectedFormatNote = detectedNote,
                    playerError = null,
                    liveAiError = null
                )
            }
            refreshOfflineSupportStatus(prefs.offlineSpeechLanguage, prefs.effectiveTargetLanguage())

            val startPos = if (prefs.rememberPlaybackPosition && targetVideo.lastPositionMs > 2000L) {
                targetVideo.lastPositionMs
            } else {
                0L
            }
            exoPlayer.setMediaSources(mediaSources, safeIdx, startPos)
            exoPlayer.setPlaybackSpeed(prefs.defaultSpeed)
            applyAudioPipelineSettings()
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true

            if (!targetVideo.subtitleUri.isNullOrBlank()) {
                loadExternalSubtitleFromUri(Uri.parse(targetVideo.subtitleUri), persist = false)
            }
        }
    }

    fun retryCurrentPlayback() {
        val currentVid = _uiState.value.currentVideo ?: return
        val resumePos = _uiState.value.currentPositionMs.coerceAtLeast(0L)
        compatibilityRetryAttemptedForUri = currentVid.uri
        _uiState.update { it.copy(playerError = null, isBuffering = true) }
        viewModelScope.launch {
            val detected = withContext(Dispatchers.IO) {
                withTimeoutOrNull(2500L) {
                    MediaFormatDetector.sniffUri(appContext, currentVid.uri, okHttpClient)
                }
            } ?: DetectedFormatResult()
            forceFfmpegDecoderMode()
            val compatSource = buildSmartMediaSource(
                vid = currentVid,
                compatMode = true,
                detected = detected
            )
            _uiState.update {
                it.copy(
                    detectedFormatNote = computeDetectedFormatNote(currentVid, detected)
                        ?: if (isFfmpegAvailable()) "FFmpeg" else null
                )
            }
            exoPlayer.setMediaSource(compatSource, resumePos)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    private fun computeDetectedFormatNote(
        vid: VideoItemEntity,
        detected: DetectedFormatResult
    ): String? {
        if (!detected.isDetected) return null
        val detectedExt = detected.format.extensionLabel
        val declaredExt = vid.extension.trim().uppercase(Locale.ROOT)
        val normalizedDeclared = when (declaredExt) {
            "M4V", "MP4V", "F4V" -> "MP4"
            "QT" -> "MOV"
            "MTS", "M2T", "TRP", "TP" -> "TS"
            "MPEG", "MPE", "MPV", "M2V", "VOB", "DAT", "MOD", "TOD" -> "MPG"
            "OGM", "OGG" -> "OGV"
            "DIVX", "XVID" -> "AVI"
            "ASF" -> "WMV"
            "RM" -> "RMVB"
            "M3U" -> "M3U8"
            else -> declaredExt
        }
        val genericExt = declaredExt.isBlank() ||
            declaredExt in setOf("BIN", "DAT", "TMP", "RAW", "FILE", "STREAM")
        val isCompatibleAlias = normalizedDeclared == detectedExt ||
            (detectedExt == "M2TS" && normalizedDeclared == "TS") ||
            (detectedExt == "FMP4" && normalizedDeclared == "MP4") ||
            (detectedExt == "MP4" && normalizedDeclared in setOf("MOV", "3GP", "3G2", "3GPP"))
        return if (genericExt || !isCompatibleAlias) detectedExt else null
    }

    private fun buildSmartMediaSource(
        vid: VideoItemEntity,
        compatMode: Boolean,
        detected: DetectedFormatResult
    ): MediaSource {
        val baseExtractors = if (compatMode) compatibilityExtractorsFactory else primaryExtractorsFactory
        if (detected.format.isStreamingManifest) {
            return DefaultMediaSourceFactory(dataSourceFactory, baseExtractors)
                .experimentalParseSubtitlesDuringExtraction(false)
                .createMediaSource(buildMediaItem(vid, overrideMimeType = detected.format.mimeType))
        }
        val effectiveDataSourceFactory = if (detected.format.isM2ts192Byte || detected.leadingSkipBytes > 0) {
            DataSource.Factory {
                val upstream = dataSourceFactory.createDataSource()
                when {
                    detected.format.isM2ts192Byte ->
                        M2ts192DataSource(upstream, detected.leadingSkipBytes.toLong())
                    detected.leadingSkipBytes > 0 ->
                        OffsetSkippingDataSource(upstream, detected.leadingSkipBytes.toLong())
                    else -> upstream
                }
            }
        } else {
            dataSourceFactory
        }

        val lowerUri = vid.uri.lowercase(Locale.ROOT)
        val isManifestHint = lowerUri.contains(".m3u8") ||
            lowerUri.contains(".mpd") ||
            lowerUri.contains(".ism") ||
            lowerUri.startsWith("rtsp://")
        val needsFfmpegDemuxer = !isManifestHint && (
            compatMode ||
                detected.format.requiresFfmpegDemuxer ||
                MediaFormatDetector.extensionRequiresFfmpegDemuxer(vid.extension)
            )

        if (needsFfmpegDemuxer && isFfmpegAvailable()) {
            val ffmpegSource = runCatching {
                FfmpegMediaSourceFactory(effectiveDataSourceFactory)
                    .createMediaSource(buildMediaItem(vid, forceProgressive = true))
            }.getOrNull()
            if (ffmpegSource != null) {
                return ffmpegSource
            }
        }

        if (detected.isDetected) {
            val smartExtractors = SmartExtractorsFactory(baseExtractors, detected.format)
            return ProgressiveMediaSource.Factory(effectiveDataSourceFactory, smartExtractors)
                .createMediaSource(buildMediaItem(vid, forceProgressive = true))
        }
        return if (compatMode) {
            ProgressiveMediaSource.Factory(effectiveDataSourceFactory, compatibilityExtractorsFactory)
                .createMediaSource(buildMediaItem(vid, forceProgressive = true))
        } else {
            DefaultMediaSourceFactory(effectiveDataSourceFactory, primaryExtractorsFactory)
                .experimentalParseSubtitlesDuringExtraction(false)
                .createMediaSource(buildMediaItem(vid))
        }
    }

    private fun buildMediaItem(
        vid: VideoItemEntity,
        forceProgressive: Boolean = false,
        overrideMimeType: String? = null
    ): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(vid.uri)
            .setMediaId(vid.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(vid.title)
                    .build()
            )
        if (!forceProgressive) {
            val lowerUri = vid.uri.lowercase(Locale.ROOT)
            val lowerMime = vid.mimeType.lowercase(Locale.ROOT)
            val explicitStreamMime = overrideMimeType ?: when {
                lowerUri.contains(".m3u8") || lowerUri.contains(".m3u") || lowerMime.contains("mpegurl") ->
                    MimeTypes.APPLICATION_M3U8
                lowerUri.contains(".mpd") || lowerMime.contains("dash+xml") ->
                    MimeTypes.APPLICATION_MPD
                lowerUri.contains(".ism") || lowerMime.contains("ms-sstr") ->
                    MimeTypes.APPLICATION_SS
                lowerUri.startsWith("rtsp://") ->
                    MimeTypes.APPLICATION_RTSP
                else -> null
            }
            if (explicitStreamMime != null) {
                builder.setMimeType(explicitStreamMime)
            }
        }
        return builder.build()
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
            }
            exoPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val clamped = if (dur > 0) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _uiState.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    fun playNext() {
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
        }
    }

    fun playPrevious() {
        if (exoPlayer.currentPosition > 4000L) {
            exoPlayer.seekTo(0L)
        } else if (exoPlayer.hasPreviousMediaItem()) {
            exoPlayer.seekToPreviousMediaItem()
        }
    }

    fun playQueueItem(index: Int) {
        val queue = _uiState.value.queue
        if (index !in queue.indices) return
        if (exoPlayer.mediaItemCount == queue.size) {
            exoPlayer.seekTo(index, 0L)
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            startPlayback(queue, index)
        }
    }

    fun selectPlaylistInSheet(playlistId: Long?) {
        sheetPlaylistJob?.cancel()
        sheetPlaylistJob = null
        _uiState.update { it.copy(selectedSheetPlaylistId = playlistId) }
        if (playlistId == null) {
            _uiState.update { it.copy(selectedSheetPlaylistVideos = emptyList()) }
            return
        }
        sheetPlaylistJob = viewModelScope.launch {
            mediaRepository.observePlaylistVideos(playlistId).collect { videos ->
                _uiState.update { it.copy(selectedSheetPlaylistVideos = videos) }
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        exoPlayer.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped, isSpeedBoostActive = false) }
    }

    fun setSpeedBoost(active: Boolean) {
        val target = if (active) 2.0f else _uiState.value.playbackSpeed
        exoPlayer.setPlaybackSpeed(target)
        _uiState.update { it.copy(isSpeedBoostActive = active) }
    }

    fun cycleResizeOption() {
        val all = VideoResizeOption.entries
        val next = all[(all.indexOf(_uiState.value.resizeOption) + 1) % all.size]
        setResizeOption(next)
    }

    fun setResizeOption(option: VideoResizeOption) {
        _uiState.update {
            it.copy(
                resizeOption = option,
                videoZoomScale = 1f,
                videoPanX = 0f,
                videoPanY = 0f
            )
        }
    }

    fun toggleFlipHorizontal() {
        _uiState.update { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun toggleFlipVertical() {
        _uiState.update { it.copy(flipVertical = !it.flipVertical) }
    }

    fun updatePinchZoom(
        zoomFactor: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ) {
        _uiState.update { state ->
            val nextZoom = (state.videoZoomScale * zoomFactor).coerceIn(0.5f, 3.5f)
            val isOversizedOriginal = state.resizeOption == VideoResizeOption.ORIGINAL &&
                (state.videoWidth > viewportWidth || state.videoHeight > viewportHeight)
            if (nextZoom <= 1.0f && !isOversizedOriginal) {
                state.copy(
                    videoZoomScale = nextZoom,
                    videoPanX = 0f,
                    videoPanY = 0f
                )
            } else {
                val baseW = if (state.resizeOption == VideoResizeOption.ORIGINAL && state.videoWidth > 0) {
                    state.videoWidth.toFloat()
                } else {
                    viewportWidth
                }
                val baseH = if (state.resizeOption == VideoResizeOption.ORIGINAL && state.videoHeight > 0) {
                    state.videoHeight.toFloat()
                } else {
                    viewportHeight
                }
                val maxPanX = (((baseW * nextZoom) - viewportWidth) / 2f).coerceAtLeast(0f)
                val maxPanY = (((baseH * nextZoom) - viewportHeight) / 2f).coerceAtLeast(0f)
                state.copy(
                    videoZoomScale = nextZoom,
                    videoPanX = (state.videoPanX + panDeltaX).coerceIn(-maxPanX, maxPanX),
                    videoPanY = (state.videoPanY + panDeltaY).coerceIn(-maxPanY, maxPanY)
                )
            }
        }
    }

    fun setZoomScale(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 3.5f)
        _uiState.update { state ->
            if (clamped <= 1.0f) {
                state.copy(videoZoomScale = clamped, videoPanX = 0f, videoPanY = 0f)
            } else {
                state.copy(videoZoomScale = clamped)
            }
        }
    }

    fun resetZoomAndPan() {
        _uiState.update {
            it.copy(
                videoZoomScale = 1f,
                videoPanX = 0f,
                videoPanY = 0f
            )
        }
    }

    fun cycleOrientationOption() {
        val all = ScreenOrientationOption.entries
        val next = all[(all.indexOf(_uiState.value.orientationOption) + 1) % all.size]
        setOrientationOption(next)
    }

    fun setOrientationOption(option: ScreenOrientationOption) {
        _uiState.update { it.copy(orientationOption = option) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.OFF
        }
        exoPlayer.repeatMode = when (next) {
            RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
            RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
        }
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun markLoopA() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        _uiState.update { state ->
            val b = state.loopPointBMs
            state.copy(
                loopPointAMs = pos,
                loopPointBMs = if (b != null && b <= pos) null else b
            )
        }
    }

    fun markLoopB() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val a = _uiState.value.loopPointAMs ?: 0L
        if (pos > a + 500L) {
            _uiState.update { it.copy(loopPointAMs = a, loopPointBMs = pos) }
            exoPlayer.seekTo(a)
        }
    }

    fun clearLoopAB() {
        _uiState.update { it.copy(loopPointAMs = null, loopPointBMs = null) }
    }

    fun toggleControlsLock() {
        _uiState.update { it.copy(isControlsLocked = !it.isControlsLocked) }
    }

    fun setVideoEnhancePreset(preset: VideoEnhancePreset) {
        val sharpness = if (preset == VideoEnhancePreset.CUSTOM && _uiState.value.videoSharpness > 0f) {
            _uiState.value.videoSharpness
        } else {
            preset.defaultSharpness
        }
        val smoothness = if (preset == VideoEnhancePreset.CUSTOM && _uiState.value.videoSmoothness > 0f) {
            _uiState.value.videoSmoothness
        } else {
            preset.defaultSmoothness
        }
        videoEnhanceEffect.updateParameters(sharpness, smoothness)
        _uiState.update {
            it.copy(
                videoEnhancePreset = preset,
                videoSharpness = sharpness,
                videoSmoothness = smoothness
            )
        }
        viewModelScope.launch {
            preferences.setVideoEnhance(preset, sharpness, smoothness)
        }
    }

    fun setVideoEnhanceCustom(sharpness: Float, smoothness: Float) {
        val clampedSharp = sharpness.coerceIn(0f, 1f)
        val clampedSmooth = smoothness.coerceIn(0f, 1f)
        val preset = if (clampedSharp <= 0.01f && clampedSmooth <= 0.01f) {
            VideoEnhancePreset.OFF
        } else {
            VideoEnhancePreset.CUSTOM
        }
        videoEnhanceEffect.updateParameters(clampedSharp, clampedSmooth)
        _uiState.update {
            it.copy(
                videoEnhancePreset = preset,
                videoSharpness = clampedSharp,
                videoSmoothness = clampedSmooth
            )
        }
        viewModelScope.launch {
            preferences.setVideoEnhance(preset, clampedSharp, clampedSmooth)
        }
    }

    fun cycleVideoEnhancePreset() {
        val cycleOrder = listOf(
            VideoEnhancePreset.OFF,
            VideoEnhancePreset.BALANCED,
            VideoEnhancePreset.SHARP,
            VideoEnhancePreset.SMOOTH
        )
        val currentIdx = cycleOrder.indexOf(_uiState.value.videoEnhancePreset)
        val next = if (currentIdx == -1) VideoEnhancePreset.OFF else cycleOrder[(currentIdx + 1) % cycleOrder.size]
        setVideoEnhancePreset(next)
    }

    fun setAllowBackgroundAudio(enabled: Boolean) {
        _uiState.update { it.copy(allowBackgroundAudio = enabled) }
        viewModelScope.launch {
            preferences.setAllowBackgroundAudio(enabled)
        }
        applyAudioPipelineSettings()
    }

    fun toggleAllowBackgroundAudio() {
        setAllowBackgroundAudio(!_uiState.value.allowBackgroundAudio)
    }

    fun pauseForScreenOff() {
        if (!isPlayerInitialized) return
        val state = _uiState.value
        if (state.isCurrentAudio && state.allowBackgroundAudio) {
            syncAudioSessionNotification()
            return
        }
        runCatching { exoPlayer.playWhenReady = false }
        saveProgressAndPause()
    }

    fun handleExitPlayerScreen() {
        val state = _uiState.value
        if (state.isCurrentAudio && state.allowBackgroundAudio && (state.isPlaying || state.isBuffering)) {
            saveCurrentPositionOnly()
            syncAudioSessionNotification()
        } else {
            saveProgressAndPause()
        }
    }

    fun stopAndClearSession() {
        if (_uiState.value.isLiveAiEnabled) {
            liveDialogueSink.forceFlushIfPending()
        }
        saveCurrentPositionOnly()
        if (isPlayerInitialized) {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
        }
        AudioPlaybackService.stop(appContext)
        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                currentVideo = null,
                queue = emptyList(),
                isCurrentAudio = false,
                activeExternalCue = null,
                activeLiveCue = null
            )
        }
    }

    private fun inferIsAudio(
        vid: VideoItemEntity?,
        hasVideoTrack: Boolean?,
        hasAudioTrack: Boolean?
    ): Boolean {
        if (vid?.isAudio == true) return true
        if (hasVideoTrack == false && hasAudioTrack == true) return true
        if (vid != null && MediaFormatDetector.isAudioMedia(mimeType = vid.mimeType, extension = vid.extension)) {
            return true
        }
        return false
    }

    private fun applyAudioPipelineSettings() {
        if (!isPlayerInitialized) return
        val state = _uiState.value
        val audioBackgroundActive = state.isCurrentAudio && state.allowBackgroundAudio
        runCatching {
            val contentType = if (state.isCurrentAudio) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE
            exoPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(contentType)
                    .build(),
                true
            )
            exoPlayer.setHandleAudioBecomingNoisy(state.isCurrentAudio)
            exoPlayer.setWakeMode(if (audioBackgroundActive) C.WAKE_MODE_NETWORK else C.WAKE_MODE_NONE)
        }
        syncAudioSessionNotification()
    }

    private fun syncAudioSessionNotification() {
        val state = _uiState.value
        val video = state.currentVideo
        val shouldRunService = state.isCurrentAudio && state.allowBackgroundAudio && video != null &&
            (state.isPlaying || state.isBuffering || AudioSessionBridge.isForegroundRunning)
        if (!shouldRunService || video == null) {
            if (!state.isCurrentAudio || !state.allowBackgroundAudio || video == null) {
                AudioPlaybackService.stop(appContext)
            }
            return
        }
        val snapshot = AudioPlaybackSnapshot(
            title = video.title,
            artist = video.artist,
            formatLabel = video.extension,
            thumbnailPath = video.thumbnailPath,
            isPlaying = state.isPlaying || state.isBuffering,
            positionMs = if (isPlayerInitialized) exoPlayer.currentPosition.coerceAtLeast(0L) else state.currentPositionMs,
            durationMs = state.durationMs,
            hasPrevious = state.currentIndex > 0,
            hasNext = state.currentIndex < state.queue.lastIndex
        )
        AudioPlaybackService.startOrUpdate(appContext, snapshot)
    }

    private fun saveCurrentPositionOnly() {
        if (!isPlayerInitialized) return
        val pos = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
        val vid = _uiState.value.currentVideo
        if (vid != null && vid.id > 0) {
            viewModelScope.launch {
                runCatching { mediaRepository.savePlaybackProgress(vid.id, pos) }
            }
        }
    }

    fun toggleLiveAiSubtitles(enabled: Boolean? = null) {
        val target = enabled ?: !_uiState.value.isLiveAiEnabled
        liveDialogueSink.isEnabled = target
        if (!target) {
            liveDialogueSink.reset()
        }
        _uiState.update {
            it.copy(
                isLiveAiEnabled = target,
                liveAiError = null,
                isAiProcessingSegment = false,
                activeLiveCue = if (target) it.activeLiveCue else null
            )
        }
    }

    fun setLiveSubtitleMode(mode: LiveSubtitleMode) {
        viewModelScope.launch {
            preferences.setLiveSubtitleMode(mode)
        }
        val nextTarget = when (mode) {
            LiveSubtitleMode.TRANSLATE_VI -> TranslationTargetLanguage.VIETNAMESE
            LiveSubtitleMode.TRANSLATE_EN -> TranslationTargetLanguage.ENGLISH
            else -> _uiState.value.translationTargetLanguage
        }
        _uiState.update {
            it.copy(
                liveSubtitleMode = mode,
                translationTargetLanguage = nextTarget
            )
        }
        refreshOfflineSupportStatus(_uiState.value.offlineSpeechLanguage, nextTarget)
    }

    fun setTranslationTargetLanguage(target: TranslationTargetLanguage) {
        viewModelScope.launch {
            preferences.setTranslationTargetLanguage(target)
        }
        _uiState.update { it.copy(translationTargetLanguage = target) }
        refreshOfflineSupportStatus(_uiState.value.offlineSpeechLanguage, target)
    }

    fun setOfflineSpeechLanguage(langTag: String) {
        viewModelScope.launch {
            preferences.setOfflineSpeechLanguage(langTag)
        }
        _uiState.update {
            it.copy(
                offlineSpeechLanguage = langTag,
                liveAiError = null,
                needsRecordAudioPermission = false
            )
        }
        refreshOfflineSupportStatus(langTag, _uiState.value.effectiveTargetLanguage())
    }

    fun refreshOfflineSupportStatus(
        languageTag: String = _uiState.value.offlineSpeechLanguage,
        targetLanguage: TranslationTargetLanguage = _uiState.value.effectiveTargetLanguage()
    ) {
        viewModelScope.launch {
            runCatching {
                val status = offlineSubtitleEngine.inspectOfflineLanguageSupport(languageTag)
                val trStatus = offlineTranslator.inspectTranslationStatus(languageTag, targetLanguage.mlKitCode)
                _uiState.update {
                    it.copy(
                        offlineLanguageStatus = status,
                        offlineTranslationStatus = trStatus,
                        isNetworkOnline = offlineSubtitleEngine.isNetworkAvailable(),
                        isOfflineSpeechSupported = status.isServiceAvailable
                    )
                }
            }
        }
    }

    fun downloadOfflineLanguagePack(languageTag: String = _uiState.value.offlineSpeechLanguage) {
        offlineSubtitleEngine.downloadOfflineModel(languageTag, viewModelScope) {
            refreshOfflineSupportStatus(languageTag)
        }
    }

    fun downloadOfflineTranslationPack(
        languageTag: String = _uiState.value.offlineSpeechLanguage,
        targetLanguage: TranslationTargetLanguage = _uiState.value.effectiveTargetLanguage()
    ) {
        offlineTranslator.downloadTranslationModel(
            sourceLanguageTag = languageTag,
            targetLanguageCode = targetLanguage.mlKitCode,
            scope = viewModelScope
        ) {
            refreshOfflineSupportStatus(languageTag, targetLanguage)
        }
    }

    private suspend fun applyOfflineTranslationIfRequested(
        cue: SubtitleCue,
        mode: LiveSubtitleMode,
        targetLanguage: TranslationTargetLanguage,
        sourceLanguageTag: String,
        isOnline: Boolean
    ): SubtitleCue {
        if (mode == LiveSubtitleMode.ORIGINAL) return cue
        val mlKitSrc = offlineTranslator.resolveMlKitLanguage(sourceLanguageTag)
        if (mlKitSrc == null || mlKitSrc == targetLanguage.mlKitCode) {
            return cue
        }

        val translated = offlineTranslator.translate(
            text = cue.text,
            sourceLanguageTag = sourceLanguageTag,
            targetLanguageCode = targetLanguage.mlKitCode,
            allowDownloadIfOnline = isOnline,
            uncensoredLiteral = true
        )

        return translated.fold(
            onSuccess = { trText ->
                when (mode) {
                    LiveSubtitleMode.ORIGINAL -> cue
                    LiveSubtitleMode.TRANSLATE_VI, LiveSubtitleMode.TRANSLATE_EN -> cue.copy(text = trText)
                    LiveSubtitleMode.BILINGUAL -> cue.copy(
                        text = cue.text,
                        translatedText = trText.takeIf { it != cue.text }
                    )
                }
            },
            onFailure = {
                refreshOfflineSupportStatus(sourceLanguageTag, targetLanguage)
                cue
            }
        )
    }

    fun openSystemSpeechSettings() {
        offlineSubtitleEngine.openSystemOfflineSpeechSettings()
    }

    fun hasRecordAudioPermission(): Boolean = offlineSubtitleEngine.hasRecordAudioPermission()

    fun onRecordAudioPermissionResult(granted: Boolean) {
        if (granted) {
            _uiState.update {
                it.copy(
                    needsRecordAudioPermission = false,
                    liveAiError = null
                )
            }
            liveDialogueSink.reset()
        } else {
            _uiState.update {
                it.copy(
                    needsRecordAudioPermission = true,
                    liveAiError = "Android 16 yêu cầu quyền Micro để kích hoạt dịch vụ nhận diện giọng nói Offline của hệ thống."
                )
            }
        }
    }

    fun toggleShowCachedSubtitles(show: Boolean) {
        _uiState.update {
            it.copy(
                showCachedSubtitles = show,
                activeLiveCue = if (show || it.isLiveAiEnabled) it.activeLiveCue else null
            )
        }
    }

    fun clearCachedSubtitlesForCurrentVideo() {
        val videoUri = _uiState.value.currentVideo?.uri ?: return
        viewModelScope.launch {
            mediaRepository.clearCachedSubtitles(videoUri)
            _uiState.update {
                it.copy(
                    liveTranscriptCues = emptyList(),
                    cachedSubtitlesCount = 0,
                    activeLiveCue = null
                )
            }
        }
    }

    fun clearLiveAiError() {
        _uiState.update { it.copy(liveAiError = null, needsRecordAudioPermission = false) }
    }

    fun setSubtitleFontSize(sp: Int) {
        viewModelScope.launch {
            preferences.setSubtitleFontSize(sp)
        }
    }

    fun setShowSubtitleBackground(show: Boolean) {
        viewModelScope.launch {
            preferences.setShowSubtitleBackground(show)
        }
    }

    fun setSubtitleDelayMs(delayMs: Int) {
        val clamped = delayMs.coerceIn(-15_000, 15_000)
        _uiState.update { state ->
            val subPos = (state.currentPositionMs - clamped).coerceAtLeast(0L)
            state.copy(
                subtitleDelayMs = clamped,
                activeExternalCue = state.externalSubtitles.firstOrNull { subPos in it.startMs..it.endMs },
                activeLiveCue = if (state.isLiveAiEnabled || state.showCachedSubtitles) {
                    state.liveTranscriptCues.lastOrNull { subPos in (it.startMs - 400L)..(it.endMs + 2800L) }
                } else null
            )
        }
        viewModelScope.launch {
            preferences.setSubtitleDelayMs(clamped)
        }
    }

    fun selectTrack(track: MediaTrackInfo) {
        val params = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(track.trackType, false)
            .setOverrideForType(
                TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex)
            )
            .build()
        exoPlayer.trackSelectionParameters = params
    }

    fun disableEmbeddedSubtitles() {
        val params = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        exoPlayer.trackSelectionParameters = params
    }

    fun loadExternalSubtitleFromUri(uri: Uri, persist: Boolean = true) {
        viewModelScope.launch {
            val cues = ExternalSubtitleParser.loadFromUri(appContext, uri)
            _uiState.update { it.copy(externalSubtitles = cues) }
            if (persist) {
                val vidId = _uiState.value.currentVideo?.id ?: 0L
                if (vidId > 0) {
                    mediaRepository.saveExternalSubtitleUri(vidId, uri.toString())
                }
            }
        }
    }

    fun clearExternalSubtitles() {
        viewModelScope.launch {
            val vidId = _uiState.value.currentVideo?.id ?: 0L
            if (vidId > 0) {
                mediaRepository.saveExternalSubtitleUri(vidId, null)
            }
            _uiState.update { it.copy(externalSubtitles = emptyList(), activeExternalCue = null) }
        }
    }

    fun translateExternalSubtitlesOffline(
        targetLanguage: TranslationTargetLanguage = _uiState.value.effectiveTargetLanguage()
    ) {
        val currentCues = _uiState.value.externalSubtitles
        if (currentCues.isEmpty() || _uiState.value.isTranslatingExternalSubtitles) return
        val sourceTag = _uiState.value.offlineSpeechLanguage
        val mode = _uiState.value.liveSubtitleMode
        val isOnline = offlineSubtitleEngine.isNetworkAvailable()
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslatingExternalSubtitles = true, liveAiError = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = ArrayList<SubtitleCue>(currentCues.size)
                    for (cue in currentCues) {
                        val tr = offlineTranslator.translate(
                            text = cue.text,
                            sourceLanguageTag = sourceTag,
                            targetLanguageCode = targetLanguage.mlKitCode,
                            allowDownloadIfOnline = isOnline,
                            uncensoredLiteral = true
                        ).getOrThrow()
                        val updatedCue = when (mode) {
                            LiveSubtitleMode.BILINGUAL -> cue.copy(
                                translatedText = tr.takeIf { it != cue.text }
                            )
                            else -> cue.copy(text = tr, translatedText = null)
                        }
                        out.add(updatedCue)
                    }
                    out.toList()
                }
            }
            result.onSuccess { translated ->
                _uiState.update {
                    it.copy(
                        externalSubtitles = translated,
                        isTranslatingExternalSubtitles = false
                    )
                }
            }.onFailure { err ->
                refreshOfflineSupportStatus(sourceTag, targetLanguage)
                _uiState.update {
                    it.copy(
                        isTranslatingExternalSubtitles = false,
                        liveAiError = err.localizedMessage ?: "Lỗi dịch phụ đề Offline."
                    )
                }
            }
        }
    }

    fun exportLiveSubtitlesSrt(): String {
        return ExternalSubtitleParser.exportToSrt(_uiState.value.liveTranscriptCues)
    }

    fun saveProgressAndPause() {
        if (_uiState.value.isLiveAiEnabled) {
            liveDialogueSink.forceFlushIfPending()
        }
        if (!isPlayerInitialized) return
        val pos = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
        val vid = _uiState.value.currentVideo
        if (vid != null && vid.id > 0) {
            viewModelScope.launch {
                runCatching { mediaRepository.savePlaybackProgress(vid.id, pos) }
            }
        }
        runCatching {
            exoPlayer.pause()
        }
    }

    override fun onCleared() {
        super.onCleared()
        AudioSessionBridge.callbacks = null
        AudioPlaybackService.stop(appContext)
        liveDialogueSink.isEnabled = false
        if (isPlayerInitialized) {
            runCatching {
                decoderManager.detach()
                exoPlayer.removeListener(playerListener)
                exoPlayer.release()
            }
            isPlayerInitialized = false
        }
    }

    class Factory(
        private val context: Context,
        private val mediaRepository: MediaLibraryRepository,
        private val preferences: PlayerPreferences,
        private val offlineSubtitleEngine: OfflineSpeechSubtitleEngine,
        private val offlineTranslator: OfflineVietnameseTranslator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(
                context.applicationContext,
                mediaRepository,
                preferences,
                offlineSubtitleEngine,
                offlineTranslator
            ) as T
        }
    }
}

@UnstableApi
private class DelegatingMediaDataSource(
    private val defaultFactory: DataSource.Factory,
    private val smbFactory: DataSource.Factory
) : DataSource {

    private var activeSource: DataSource? = null
    private val transferListeners = mutableListOf<TransferListener>()

    override fun addTransferListener(transferListener: TransferListener) {
        if (transferListener !in transferListeners) {
            transferListeners.add(transferListener)
        }
        activeSource?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        val scheme = dataSpec.uri.scheme.orEmpty()
        val chosen = if (scheme.equals("smb", ignoreCase = true)) {
            smbFactory.createDataSource()
        } else {
            defaultFactory.createDataSource()
        }
        transferListeners.forEach { chosen.addTransferListener(it) }
        activeSource = chosen
        return chosen.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeSource?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeSource?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeSource?.close()
        } finally {
            activeSource = null
        }
    }
}
