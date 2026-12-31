package com.example.player.subtitle

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.data.local.SubtitleCue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

private const val TAG = "OfflineSpeechSub"

class OfflineSpeechException(
    val errorCode: Int,
    message: String
) : IllegalStateException(message)

data class OfflineLanguageStatus(
    val requestedTag: String,
    val resolvedTag: String? = null,
    val isServiceAvailable: Boolean = false,
    val isInstalled: Boolean = false,
    val isPending: Boolean = false,
    val isDownloadable: Boolean = false,
    val usesDedicatedOnDevice: Boolean = true,
    val installedLanguages: List<String> = emptyList(),
    val supportedLanguages: List<String> = emptyList(),
    val diagnosticNote: String = ""
)

data class ModelDownloadState(
    val isDownloading: Boolean = false,
    val progressPercent: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Offline speech-to-subtitle engine hardened for Android 13–16 (API 33–36).
 *
 * Key Android 16 fixes:
 * 1. Serialized recognizer lifecycle via [recognitionMutex] to eliminate ERROR_RECOGNIZER_BUSY.
 * 2. Inspects [SpeechRecognizer.checkRecognitionSupport] on both dedicated on-device
 *    recognizer and default system RecognitionService fallback, resolving exact BCP-47 tags
 *    (e.g. zh-CN -> cmn-Hans-CN) and exposing model download state via [triggerModelDownload].
 * 3. Waits for [RecognitionListener.onReadyForSpeech] before streaming 16kHz mono PCM16
 *    chunks over [ParcelFileDescriptor.createPipe()], appends trailing silence for clean VAD
 *    endpointing, captures [onPartialResults] fallback, and closes both pipe ends on finish.
 */
class OfflineSpeechSubtitleEngine(private val context: Context) {

    private val recognitionMutex = Mutex()

    private val _downloadState = MutableStateFlow(ModelDownloadState())
    val downloadState: StateFlow<ModelDownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var cachedStatus: OfflineLanguageStatus? = null

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun destroyRecognizerOnMain(recognizer: SpeechRecognizer?, cancelFirst: Boolean = false) {
        if (recognizer == null) return
        val block = {
            if (cancelFirst) {
                runCatching { recognizer.cancel() }
            }
            runCatching { recognizer.destroy() }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }

    fun isNetworkAvailable(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    fun hasRecordAudioPermission(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun isOnDeviceAudioStreamSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context) ||
                SpeechRecognizer.isRecognitionAvailable(context)
        }.getOrDefault(false)
    }

    suspend fun inspectOfflineLanguageSupport(languageTag: String): OfflineLanguageStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return OfflineLanguageStatus(
                requestedTag = languageTag,
                isServiceAvailable = false,
                diagnosticNote = "Nhận diện giọng nói Offline trực tiếp yêu cầu Android 13 trở lên. Bạn vẫn dùng được phụ đề đã lưu và tệp .SRT/.VTT."
            )
        }

        val onDeviceAvail = runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        val defaultAvail = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

        if (!onDeviceAvail && !defaultAvail) {
            val status = OfflineLanguageStatus(
                requestedTag = languageTag,
                isServiceAvailable = false,
                diagnosticNote = "Thiết bị chưa bật dịch vụ nhận diện giọng nói hệ thống (Google Speech / Android System Intelligence)."
            )
            cachedStatus = status
            return status
        }

        var dedicatedSupport: RecognitionSupport? = null
        if (onDeviceAvail) {
            dedicatedSupport = querySupport(useDedicatedOnDevice = true, languageTag = languageTag)
        }

        val dedicatedMatch = dedicatedSupport?.let { sup ->
            evaluateSupport(
                requestedTag = languageTag,
                support = sup,
                usesDedicatedOnDevice = true
            )
        }

        if (dedicatedMatch != null && (dedicatedMatch.isInstalled || dedicatedMatch.isDownloadable)) {
            cachedStatus = dedicatedMatch
            return dedicatedMatch
        }

        var defaultSupport: RecognitionSupport? = null
        if (defaultAvail) {
            defaultSupport = querySupport(useDedicatedOnDevice = false, languageTag = languageTag)
        }

        val defaultMatch = defaultSupport?.let { sup ->
            evaluateSupport(
                requestedTag = languageTag,
                support = sup,
                usesDedicatedOnDevice = false
            )
        }

        val mergedInstalled = ((dedicatedSupport?.installedOnDeviceLanguages.orEmpty()) +
            (defaultSupport?.installedOnDeviceLanguages.orEmpty())).distinct()
        val mergedSupported = ((dedicatedSupport?.supportedOnDeviceLanguages.orEmpty()) +
            (defaultSupport?.supportedOnDeviceLanguages.orEmpty())).distinct()

        val chosen = when {
            defaultMatch != null && (defaultMatch.isInstalled || defaultMatch.isDownloadable) -> {
                defaultMatch.copy(
                    installedLanguages = mergedInstalled,
                    supportedLanguages = mergedSupported
                )
            }
            dedicatedMatch != null -> {
                dedicatedMatch.copy(
                    installedLanguages = mergedInstalled,
                    supportedLanguages = mergedSupported
                )
            }
            defaultMatch != null -> {
                defaultMatch.copy(
                    installedLanguages = mergedInstalled,
                    supportedLanguages = mergedSupported
                )
            }
            else -> {
                OfflineLanguageStatus(
                    requestedTag = languageTag,
                    resolvedTag = languageTag,
                    isServiceAvailable = true,
                    isInstalled = false,
                    isDownloadable = onDeviceAvail,
                    usesDedicatedOnDevice = onDeviceAvail,
                    installedLanguages = mergedInstalled,
                    supportedLanguages = mergedSupported,
                    diagnosticNote = if (onDeviceAvail) {
                        "Không truy vấn được danh sách gói Offline trước khi chạy; ứng dụng sẽ thử trực tiếp khi phát."
                    } else {
                        "Dịch vụ nhận diện mặc định có thể cần bật gói Offline trong Cài đặt Android."
                    }
                )
            }
        }

        cachedStatus = chosen
        return chosen
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun querySupport(
        useDedicatedOnDevice: Boolean,
        languageTag: String
    ): RecognitionSupport? = withContext(Dispatchers.Main) {
        withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { cont ->
                val recognizer = runCatching {
                    if (useDedicatedOnDevice) {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    } else {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    }
                }.getOrElse { err ->
                    Log.w(TAG, "createRecognizer($useDedicatedOnDevice) failed: ${err.message}")
                    cont.resume(null)
                    return@suspendCancellableCoroutine
                }

                var finished = false
                fun done(res: RecognitionSupport?) {
                    if (!finished) {
                        finished = true
                        destroyRecognizerOnMain(recognizer, cancelFirst = false)
                        if (cont.isActive) cont.resume(res)
                    }
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    if (!useDedicatedOnDevice) {
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }
                }

                runCatching {
                    recognizer.checkRecognitionSupport(
                        intent,
                        ContextCompat.getMainExecutor(context),
                        object : RecognitionSupportCallback {
                            override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                                done(recognitionSupport)
                            }

                            override fun onError(error: Int) {
                                Log.w(TAG, "checkRecognitionSupport($useDedicatedOnDevice) error: $error")
                                done(null)
                            }
                        }
                    )
                }.onFailure { err ->
                    Log.w(TAG, "checkRecognitionSupport threw: ${err.message}")
                    done(null)
                }

                cont.invokeOnCancellation {
                    finished = true
                    destroyRecognizerOnMain(recognizer, cancelFirst = false)
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun evaluateSupport(
        requestedTag: String,
        support: RecognitionSupport,
        usesDedicatedOnDevice: Boolean
    ): OfflineLanguageStatus {
        val installed = support.installedOnDeviceLanguages
        val pending = support.pendingOnDeviceLanguages
        val supported = support.supportedOnDeviceLanguages

        val installedTag = findBestMatchingTag(requestedTag, installed)
        val pendingTag = findBestMatchingTag(requestedTag, pending)
        val supportedTag = findBestMatchingTag(requestedTag, supported)

        val resolved = installedTag ?: pendingTag ?: supportedTag
        val isInstalled = installedTag != null
        val isPending = !isInstalled && pendingTag != null
        val isDownloadable = !isInstalled && supportedTag != null

        val note = when {
            isInstalled -> "Gói Offline ($resolved) đã được cài đặt trên máy và sẵn sàng."
            isPending -> "Gói Offline ($resolved) đang được hệ thống tải xuống..."
            isDownloadable -> "Thiết bị hỗ trợ tải gói Offline ($resolved). Nhấn 'Tải gói Offline' để cài."
            installed.isNotEmpty() ->
                "Ngôn ngữ '$requestedTag' chưa có gói Offline trên dịch vụ này. Ngôn ngữ đang sẵn sàng: ${installed.take(6).joinToString(", ")}"
            else ->
                "Chưa có gói ngôn ngữ Offline nào được cài đặt trên Android."
        }

        return OfflineLanguageStatus(
            requestedTag = requestedTag,
            resolvedTag = resolved ?: requestedTag,
            isServiceAvailable = true,
            isInstalled = isInstalled,
            isPending = isPending,
            isDownloadable = isDownloadable,
            usesDedicatedOnDevice = usesDedicatedOnDevice,
            installedLanguages = installed,
            supportedLanguages = supported,
            diagnosticNote = note
        )
    }

    fun downloadOfflineModel(
        languageTag: String,
        scope: CoroutineScope,
        onCompleted: () -> Unit = {}
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _downloadState.value = ModelDownloadState(
                errorMessage = "Tải gói Offline tự động yêu cầu Android 13 trở lên."
            )
            return
        }

        scope.launch {
            val status = inspectOfflineLanguageSupport(languageTag)
            val targetTag = status.resolvedTag ?: languageTag
            val useDedicated = status.usesDedicatedOnDevice &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

            withContext(Dispatchers.Main) {
                val recognizer = runCatching {
                    if (useDedicated) {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    } else {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    }
                }.getOrNull()

                if (recognizer == null) {
                    _downloadState.value = ModelDownloadState(
                        errorMessage = "Không thể khởi tạo trình tải gói giọng nói Offline."
                    )
                    return@withContext
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetTag)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    _downloadState.value = ModelDownloadState(
                        isDownloading = true,
                        progressPercent = 0,
                        statusMessage = "Đang yêu cầu tải gói Offline ($targetTag)..."
                    )
                    runCatching {
                        recognizer.triggerModelDownload(
                            intent,
                            ContextCompat.getMainExecutor(context),
                            object : ModelDownloadListener {
                                override fun onProgress(completedPercent: Int) {
                                    _downloadState.value = ModelDownloadState(
                                        isDownloading = true,
                                        progressPercent = completedPercent.coerceIn(0, 100),
                                        statusMessage = "Đang tải gói Offline ($targetTag): ${completedPercent.coerceIn(0, 100)}%"
                                    )
                                }

                                override fun onSuccess() {
                                    runCatching { recognizer.destroy() }
                                    _downloadState.value = ModelDownloadState(
                                        isDownloading = false,
                                        progressPercent = 100,
                                        statusMessage = "Đã cài đặt gói Offline ($targetTag) thành công!"
                                    )
                                    scope.launch {
                                        inspectOfflineLanguageSupport(languageTag)
                                        onCompleted()
                                    }
                                }

                                override fun onScheduled() {
                                    runCatching { recognizer.destroy() }
                                    _downloadState.value = ModelDownloadState(
                                        isDownloading = false,
                                        progressPercent = 0,
                                        statusMessage = "Hệ thống đã xếp lịch tải gói ($targetTag) trong nền."
                                    )
                                }

                                override fun onError(error: Int) {
                                    runCatching { recognizer.destroy() }
                                    _downloadState.value = ModelDownloadState(
                                        isDownloading = false,
                                        errorMessage = mapErrorMessage(error, targetTag)
                                    )
                                }
                            }
                        )
                    }.onFailure { err ->
                        runCatching { recognizer.destroy() }
                        _downloadState.value = ModelDownloadState(
                            isDownloading = false,
                            errorMessage = err.localizedMessage ?: "Không thể tải gói ngôn ngữ Offline."
                        )
                    }
                } else {
                    _downloadState.value = ModelDownloadState(
                        isDownloading = false,
                        statusMessage = "Đã gửi yêu cầu tải gói ($targetTag) tới hệ thống."
                    )
                    runCatching { recognizer.triggerModelDownload(intent) }
                    runCatching { recognizer.destroy() }
                }
            }
        }
    }

    fun openSystemOfflineSpeechSettings() {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved != null) {
                runCatching {
                    context.startActivity(intent)
                    return
                }
            }
        }
    }

    suspend fun transcribeOffline(
        chunk: DialogueAudioChunk,
        languageTag: String
    ): Result<SubtitleCue?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(
                OfflineSpeechException(
                    errorCode = -1,
                    message = "Nhận diện giọng nói offline trực tiếp từ luồng video yêu cầu Android 13 trở lên. Bạn vẫn có thể dùng phụ đề đã lưu hoặc tệp .SRT/.VTT offline."
                )
            )
        }

        if (chunk.wavBytes.size <= 44) return Result.success(null)
        val pcmBytes = chunk.wavBytes.copyOfRange(44, chunk.wavBytes.size)

        return recognitionMutex.withLock {
            val status = cachedStatus?.takeIf { it.requestedTag == languageTag }
                ?: inspectOfflineLanguageSupport(languageTag)

            if (!status.isServiceAvailable) {
                return@withLock Result.failure(
                    OfflineSpeechException(
                        errorCode = SpeechRecognizer.ERROR_CLIENT,
                        message = status.diagnosticNote
                    )
                )
            }

            val resolvedTag = status.resolvedTag ?: languageTag
            val primaryOnDevice = status.usesDedicatedOnDevice &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

            val firstAttempt = runRecognitionPass(
                pcmBytes = pcmBytes,
                languageTag = resolvedTag,
                useDedicatedOnDevice = primaryOnDevice
            )

            val finalAttempt = if (
                firstAttempt.isFailure &&
                primaryOnDevice &&
                runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
            ) {
                val errCode = (firstAttempt.exceptionOrNull() as? OfflineSpeechException)?.errorCode
                if (errCode == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    errCode == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                    errCode == SpeechRecognizer.ERROR_CLIENT ||
                    errCode == SpeechRecognizer.ERROR_AUDIO
                ) {
                    Log.i(TAG, "Dedicated on-device failed ($errCode), retrying with default RecognitionService offline mode")
                    runRecognitionPass(
                        pcmBytes = pcmBytes,
                        languageTag = languageTag,
                        useDedicatedOnDevice = false
                    )
                } else {
                    firstAttempt
                }
            } else {
                firstAttempt
            }

            // Small cooldown so Android's RecognitionService finishes releasing binder/audio state before next segment
            delay(80L)

            finalAttempt.map { text ->
                val clean = text?.trim().orEmpty()
                if (clean.isEmpty()) {
                    null
                } else {
                    SubtitleCue(
                        id = UUID.randomUUID().toString(),
                        startMs = chunk.startPositionMs,
                        endMs = chunk.endPositionMs,
                        text = clean,
                        isLiveAi = false
                    )
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun runRecognitionPass(
        pcmBytes: ByteArray,
        languageTag: String,
        useDedicatedOnDevice: Boolean
    ): Result<String?> = withContext(Dispatchers.Main) {
        val result = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<Result<String?>> { cont ->
                val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrElse { err ->
                    cont.resume(Result.failure(OfflineSpeechException(SpeechRecognizer.ERROR_AUDIO, err.message ?: "Pipe error")))
                    return@suspendCancellableCoroutine
                }
                val readFd = pipe[0]
                val writeFd = pipe[1]

                val recognizer = runCatching {
                    if (useDedicatedOnDevice) {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    } else {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    }
                }.getOrElse { err ->
                    runCatching { readFd.close() }
                    runCatching { writeFd.close() }
                    cont.resume(
                        Result.failure(
                            OfflineSpeechException(
                                SpeechRecognizer.ERROR_CLIENT,
                                err.localizedMessage ?: "Không khởi tạo được bộ nhận diện giọng nói."
                            )
                        )
                    )
                    return@suspendCancellableCoroutine
                }

                val readyDeferred = CompletableDeferred<Unit>()
                val pipesClosed = AtomicBoolean(false)
                var writerJob: Job? = null
                var latestPartial: String? = null
                var completed = false

                fun closePipesOnce() {
                    if (pipesClosed.compareAndSet(false, true)) {
                        runCatching { writeFd.close() }
                        runCatching { readFd.close() }
                    }
                }

                fun finish(res: Result<String?>) {
                    if (!completed) {
                        completed = true
                        if (!readyDeferred.isCompleted) readyDeferred.complete(Unit)
                        writerJob?.cancel()
                        closePipesOnce()
                        destroyRecognizerOnMain(recognizer, cancelFirst = false)
                        if (cont.isActive) cont.resume(res)
                    }
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (!readyDeferred.isCompleted) readyDeferred.complete(Unit)
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = runCatching {
                            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                        }.getOrNull()
                        if (!text.isNullOrEmpty()) {
                            latestPartial = text
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onError(error: Int) {
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            finish(Result.success(latestPartial))
                        } else {
                            Log.w(TAG, "SpeechRecognizer error=$error (dedicated=$useDedicatedOnDevice, lang=$languageTag)")
                            finish(
                                Result.failure(
                                    OfflineSpeechException(
                                        errorCode = error,
                                        message = mapErrorMessage(error, languageTag)
                                    )
                                )
                            )
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val best = runCatching {
                            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() }
                        }.getOrNull() ?: latestPartial
                        finish(Result.success(best))
                    }
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    if (!useDedicatedOnDevice) {
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
                }

                // Wait for onReadyForSpeech (or 650ms fallback) before streaming 100ms PCM frames + trailing silence
                writerJob = CoroutineScope(Dispatchers.IO).launch {
                    try {
                        withTimeoutOrNull(650L) {
                            readyDeferred.await()
                        }
                        // Small settle window after binder startListening
                        delay(40L)
                        if (!pipesClosed.get()) {
                            FileOutputStream(writeFd.fileDescriptor).let { os ->
                                val frameBytes = 3200 // 100ms of 16kHz 16-bit mono PCM
                                var offset = 0
                                while (isActive && !pipesClosed.get() && offset < pcmBytes.size) {
                                    val count = minOf(frameBytes, pcmBytes.size - offset)
                                    os.write(pcmBytes, offset, count)
                                    offset += count
                                    if (offset < pcmBytes.size) {
                                        delay(15L)
                                    }
                                }
                                // 450ms trailing silence helps on-device VAD trigger end-of-speech cleanly
                                if (isActive && !pipesClosed.get()) {
                                    val silence = ByteArray(14_400)
                                    os.write(silence)
                                    os.flush()
                                }
                            }
                            if (pipesClosed.compareAndSet(false, true)) {
                                runCatching { writeFd.close() }
                                runCatching { readFd.close() }
                            }
                        }
                    } catch (e: Exception) {
                        if (isActive) {
                            Log.w(TAG, "PCM pipe write closed/stopped: ${e.message}")
                        }
                    }
                }

                runCatching {
                    recognizer.startListening(intent)
                }.onFailure { err ->
                    finish(
                        Result.failure(
                            OfflineSpeechException(
                                SpeechRecognizer.ERROR_CLIENT,
                                err.localizedMessage ?: "Không thể bắt đầu nhận diện giọng nói Offline."
                            )
                        )
                    )
                }

                cont.invokeOnCancellation {
                    completed = true
                    if (!readyDeferred.isCompleted) readyDeferred.complete(Unit)
                    writerJob?.cancel()
                    closePipesOnce()
                    destroyRecognizerOnMain(recognizer, cancelFirst = true)
                }
            }
        }

        result ?: Result.success(null)
    }

    private fun findBestMatchingTag(requested: String, available: List<String>): String? {
        if (available.isEmpty()) return null
        val normReq = requested.replace('_', '-').lowercase(Locale.ROOT)
        // 1. Exact match
        available.firstOrNull { it.replace('_', '-').equals(normReq, ignoreCase = true) }?.let { return it }

        // 2. Chinese simplified / mandarin aliases on Android 13-16
        val reqLang = normReq.substringBefore('-')
        if (reqLang == "zh" || reqLang == "cmn") {
            val chineseCandidates = listOf("cmn-hans-cn", "zh-hans-cn", "zh-cn", "cmn-cn", "zh")
            for (cand in chineseCandidates) {
                available.firstOrNull { it.replace('_', '-').equals(cand, ignoreCase = true) }?.let { return it }
            }
            available.firstOrNull {
                val norm = it.replace('_', '-').lowercase(Locale.ROOT)
                norm.startsWith("zh-") || norm.startsWith("cmn-")
            }?.let { return it }
        }

        // 3. Same base language (e.g. "en-US" matches "en-GB", "vi-VN" matches "vi")
        return available.firstOrNull {
            it.replace('_', '-').lowercase(Locale.ROOT).substringBefore('-') == reqLang
        }
    }

    private fun mapErrorMessage(error: Int, languageTag: String): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO ->
                "Lỗi luồng âm thanh Offline (mã 3). Thử chọn lại ngôn ngữ hoặc dùng tệp .SRT."
            SpeechRecognizer.ERROR_CLIENT ->
                "Dịch vụ nhận diện giọng nói trên máy không hỗ trợ luồng âm thanh trực tiếp (mã 5). Kiểm tra Google Speech / Android System Intelligence."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Hệ thống Android 16 yêu cầu cấp quyền Micro để mở dịch vụ nhận diện giọng nói Offline (mã 9)."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Trình nhận diện mặc định đang cố kết nối mạng (mã $error). Hãy tải gói ngôn ngữ Offline ($languageTag)."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "Bộ nhận diện đang bận xử lý đoạn trước (mã 8), đang tự thử lại."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                "Ngôn ngữ '$languageTag' chưa được hỗ trợ Offline trên bộ máy hiện tại (mã 12). Hãy thử English (en-US) hoặc tải gói ngôn ngữ."
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "Chưa tải gói ngôn ngữ Offline cho '$languageTag' (mã 13). Mở mục Phụ đề -> Tải gói Offline để sử dụng không cần mạng."
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT ->
                "Không thể kiểm tra gói ngôn ngữ Offline trên máy (mã 14)."
            else ->
                "Nhận diện Offline gặp lỗi (mã $error). Hãy kiểm tra gói ngôn ngữ '$languageTag' hoặc dùng tệp .SRT."
        }
    }
}
