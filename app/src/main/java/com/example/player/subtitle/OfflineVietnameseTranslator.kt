package com.example.player.subtitle

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "OfflineViTranslator"

data class OfflineTranslationStatus(
    val sourceLanguageTag: String,
    val targetLanguageCode: String = TranslateLanguage.VIETNAMESE,
    val mlKitSourceCode: String? = null,
    val isSameAsTarget: Boolean = false,
    val isSupported: Boolean = false,
    val isModelDownloaded: Boolean = false,
    val statusNote: String = ""
) {
    val isSameAsVietnamese: Boolean get() = isSameAsTarget
}

data class TranslationDownloadState(
    val isDownloading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Pure on-device offline translator into Vietnamese or English powered by Google ML Kit Translation.
 * Works completely without internet once the language pair models are downloaded on-device.
 */
class OfflineVietnameseTranslator {

    private val mutex = Mutex()
    private var cachedPairKey: String? = null
    private var cachedTranslator: Translator? = null

    @Volatile
    private var sessionFirstPerson: String? = null
    @Volatile
    private var sessionSecondPerson: String? = null

    private val _downloadState = MutableStateFlow(TranslationDownloadState())
    val downloadState: StateFlow<TranslationDownloadState> = _downloadState.asStateFlow()

    fun resetContext() {
        sessionFirstPerson = null
        sessionSecondPerson = null
    }

    fun resolveMlKitLanguage(languageTag: String): String? {
        val norm = languageTag.replace('_', '-').lowercase(Locale.ROOT)
        val base = norm.substringBefore('-')
        return when {
            base == "vi" -> TranslateLanguage.VIETNAMESE
            base == "en" -> TranslateLanguage.ENGLISH
            base == "ja" -> TranslateLanguage.JAPANESE
            base == "ko" -> TranslateLanguage.KOREAN
            base == "zh" || base == "cmn" -> TranslateLanguage.CHINESE
            else -> TranslateLanguage.fromLanguageTag(base)
        }
    }

    suspend fun inspectTranslationStatus(
        sourceLanguageTag: String,
        targetLanguageCode: String = TranslateLanguage.VIETNAMESE
    ): OfflineTranslationStatus {
        val mlKitSrc = resolveMlKitLanguage(sourceLanguageTag)
        val targetLabel = languageLabelEn(targetLanguageCode)
        if (mlKitSrc == targetLanguageCode) {
            return OfflineTranslationStatus(
                sourceLanguageTag = sourceLanguageTag,
                targetLanguageCode = targetLanguageCode,
                mlKitSourceCode = mlKitSrc,
                isSameAsTarget = true,
                isSupported = true,
                isModelDownloaded = true,
                statusNote = "Ngôn ngữ nhận diện đã là $targetLabel."
            )
        }
        if (mlKitSrc == null) {
            return OfflineTranslationStatus(
                sourceLanguageTag = sourceLanguageTag,
                targetLanguageCode = targetLanguageCode,
                mlKitSourceCode = null,
                isSupported = false,
                isModelDownloaded = false,
                statusNote = "Ngôn ngữ '$sourceLanguageTag' chưa hỗ trợ dịch Offline sang $targetLabel."
            )
        }

        val ready = isLanguagePairDownloaded(mlKitSrc, targetLanguageCode)
        val srcLabel = languageLabelEn(mlKitSrc)
        return OfflineTranslationStatus(
            sourceLanguageTag = sourceLanguageTag,
            targetLanguageCode = targetLanguageCode,
            mlKitSourceCode = mlKitSrc,
            isSameAsTarget = false,
            isSupported = true,
            isModelDownloaded = ready,
            statusNote = if (ready) {
                "Gói dịch Offline ($srcLabel → $targetLabel) đã tải sẵn trên máy."
            } else {
                "Chưa tải gói dịch Offline ($srcLabel → $targetLabel). Nhấn tải gói khi có mạng."
            }
        )
    }

    suspend fun isLanguagePairDownloaded(
        mlKitSourceCode: String,
        mlKitTargetCode: String = TranslateLanguage.VIETNAMESE
    ): Boolean {
        if (mlKitSourceCode == mlKitTargetCode) return true
        return withContext(Dispatchers.IO) {
            runCatching {
                val manager = RemoteModelManager.getInstance()
                val srcModel = TranslateRemoteModel.Builder(mlKitSourceCode).build()
                val targetModel = TranslateRemoteModel.Builder(mlKitTargetCode).build()
                val srcOk = manager.isModelDownloaded(srcModel).awaitResult()
                val targetOk = manager.isModelDownloaded(targetModel).awaitResult()
                srcOk && targetOk
            }.getOrElse { err ->
                Log.w(TAG, "Failed checking downloaded translation models: ${err.message}")
                false
            }
        }
    }

    fun downloadVietnameseTranslationModel(
        sourceLanguageTag: String,
        scope: CoroutineScope,
        onCompleted: () -> Unit = {}
    ) {
        downloadTranslationModel(
            sourceLanguageTag = sourceLanguageTag,
            targetLanguageCode = TranslateLanguage.VIETNAMESE,
            scope = scope,
            onCompleted = onCompleted
        )
    }

    fun downloadTranslationModel(
        sourceLanguageTag: String,
        targetLanguageCode: String,
        scope: CoroutineScope,
        onCompleted: () -> Unit = {}
    ) {
        val mlKitSrc = resolveMlKitLanguage(sourceLanguageTag)
        val targetLabel = languageLabelEn(targetLanguageCode)
        if (mlKitSrc == null || mlKitSrc == targetLanguageCode) {
            _downloadState.value = TranslationDownloadState(
                statusMessage = if (mlKitSrc == targetLanguageCode) {
                    "Ngôn ngữ nguồn đã là $targetLabel."
                } else {
                    "Ngôn ngữ '$sourceLanguageTag' chưa hỗ trợ gói dịch Offline."
                }
            )
            return
        }

        scope.launch {
            val srcLabel = languageLabelEn(mlKitSrc)
            _downloadState.value = TranslationDownloadState(
                isDownloading = true,
                statusMessage = "Đang tải gói dịch Offline ($srcLabel → $targetLabel)..."
            )

            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val translator = getOrCreateTranslator(mlKitSrc, targetLanguageCode)
                    val conditions = DownloadConditions.Builder().build()
                    translator.downloadModelIfNeeded(conditions).awaitResult()
                }
            }

            result.onSuccess {
                _downloadState.value = TranslationDownloadState(
                    isDownloading = false,
                    statusMessage = "Đã cài xong gói dịch Offline ($srcLabel → $targetLabel)!"
                )
                onCompleted()
            }.onFailure { err ->
                Log.w(TAG, "Translation model download failed", err)
                _downloadState.value = TranslationDownloadState(
                    isDownloading = false,
                    errorMessage = "Không tải được gói dịch Offline ($srcLabel → $targetLabel). Hãy kiểm tra kết nối mạng rồi thử lại."
                )
            }
        }
    }

    suspend fun translateToVietnamese(
        text: String,
        sourceLanguageTag: String,
        allowDownloadIfOnline: Boolean,
        uncensoredLiteral: Boolean = true
    ): Result<String> = translate(
        text = text,
        sourceLanguageTag = sourceLanguageTag,
        targetLanguageCode = TranslateLanguage.VIETNAMESE,
        allowDownloadIfOnline = allowDownloadIfOnline,
        uncensoredLiteral = uncensoredLiteral
    )

    suspend fun translate(
        text: String,
        sourceLanguageTag: String,
        targetLanguageCode: String,
        allowDownloadIfOnline: Boolean,
        uncensoredLiteral: Boolean = true
    ): Result<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return Result.success(clean)

        val mlKitSrc = resolveMlKitLanguage(sourceLanguageTag)
            ?: return Result.failure(IllegalStateException("Chưa hỗ trợ dịch Offline từ $sourceLanguageTag"))

        if (mlKitSrc == targetLanguageCode) {
            return Result.success(formatMobileSubtitle(clean))
        }

        // Fast-path exact idiom / slang match for crisp conversational Vietnamese
        if (targetLanguageCode == TranslateLanguage.VIETNAMESE) {
            matchExactIdiomOrSlang(clean, uncensoredLiteral)?.let { idiomVi ->
                return Result.success(formatMobileSubtitle(unifyPronouns(idiomVi)))
            }
        }

        val targetLabel = languageLabelEn(targetLanguageCode)
        return mutex.withLock {
            runCatching {
                val downloaded = isLanguagePairDownloaded(mlKitSrc, targetLanguageCode)
                if (!downloaded && !allowDownloadIfOnline) {
                    throw IllegalStateException(
                        "Chưa có gói dịch $targetLabel Offline trên máy. Vui lòng tải gói dịch khi có mạng."
                    )
                }
                val translator = getOrCreateTranslator(mlKitSrc, targetLanguageCode)
                if (!downloaded) {
                    translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitResult()
                }
                val rawTranslated = translator.translate(clean).awaitResult().trim().ifEmpty { clean }
                if (targetLanguageCode == TranslateLanguage.VIETNAMESE) {
                    naturalizeForMobile(rawTranslated, clean, uncensoredLiteral)
                } else {
                    formatMobileSubtitle(rawTranslated)
                }
            }
        }
    }

    fun naturalizeForMobile(
        rawTranslated: String,
        sourceOriginal: String = "",
        uncensoredLiteral: Boolean = true
    ): String {
        val exactIdiom = if (sourceOriginal.isNotBlank()) {
            matchExactIdiomOrSlang(sourceOriginal, uncensoredLiteral)
        } else {
            null
        }
        if (exactIdiom != null) {
            return formatMobileSubtitle(unifyPronouns(exactIdiom))
        }

        var text = rawTranslated.replace(Regex("\\s+"), " ").trim()
        if (text.isEmpty()) return text

        // Replace literal ML Kit idiom artifacts & stiff phrasing with natural spoken Vietnamese
        for ((pattern, replacement) in LITERAL_CLEANUP_RULES) {
            text = pattern.replace(text, replacement)
        }

        if (uncensoredLiteral) {
            for ((pattern, replacement) in UNCENSORED_LITERAL_CLEANUP_RULES) {
                text = pattern.replace(text, replacement)
            }
            if (sourceOriginal.isNotBlank()) {
                for ((sourceRegex, viSoftRegex, replacement) in UNCENSORED_INLINE_ALIGN_RULES) {
                    if (sourceRegex.containsMatchIn(sourceOriginal)) {
                        text = viSoftRegex.replace(text, replacement)
                    }
                }
            }
        }

        // Unify pronouns across the video session so subtitles don't jump between tôi/mình/ta or bạn/ngài
        text = unifyPronouns(text)

        return formatMobileSubtitle(text)
    }

    private fun matchExactIdiomOrSlang(source: String, uncensoredLiteral: Boolean): String? {
        val normalized = source.lowercase(Locale.ROOT)
            .replace(Regex("[.!?~\"']+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (uncensoredLiteral) {
            UNCENSORED_EXACT_EQUIVALENTS[normalized]?.let { return it }
        }
        return EXACT_IDIOM_EQUIVALENTS[normalized]
    }

    private fun unifyPronouns(input: String): String {
        var text = input
        // Establish session defaults from initial lines or use natural tôi / bạn
        if (sessionFirstPerson == null) {
            sessionFirstPerson = when {
                Regex("\\b(tao|tớ|em|anh|con)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    Regex("\\b(tao|tớ|em|anh|con)\\b", RegexOption.IGNORE_CASE)
                        .find(text)?.value?.lowercase(Locale.ROOT)
                }
                else -> "tôi"
            }
        }
        if (sessionSecondPerson == null) {
            sessionSecondPerson = when {
                Regex("\\b(mày|cậu|anh|em|chú|bác)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> {
                    Regex("\\b(mày|cậu|anh|em|chú|bác)\\b", RegexOption.IGNORE_CASE)
                        .find(text)?.value?.lowercase(Locale.ROOT)
                }
                else -> "bạn"
            }
        }

        // Smooth awkward ML Kit pronoun shifts ("ngài", "quý vị", "bản thân tôi")
        val targetSecond = sessionSecondPerson ?: "bạn"
        val targetFirst = sessionFirstPerson ?: "tôi"

        text = replacePreservingLeadingCap(text, Regex("\\b(ngài|quý vị|đối phương)\\b", RegexOption.IGNORE_CASE), targetSecond)
        if (targetFirst == "tôi") {
            text = replacePreservingLeadingCap(text, Regex("\\b(bản thân tôi|tôi đây)\\b", RegexOption.IGNORE_CASE), "tôi")
        }
        return text
    }

    private fun replacePreservingLeadingCap(text: String, regex: Regex, replacement: String): String {
        return regex.replace(text) { match ->
            val firstChar = match.value.firstOrNull()
            if (firstChar != null && firstChar.isUpperCase()) {
                replacement.replaceFirstChar { it.titlecase(Locale.ROOT) }
            } else {
                replacement
            }
        }
    }

    private fun formatMobileSubtitle(input: String): String {
        var cleaned = input.replace(Regex("\\s+"), " ").trim()
        // Strip single trailing period on short dialogue cues for cleaner mobile subtitle look
        if (cleaned.endsWith(".") && !cleaned.endsWith("...") && cleaned.length <= 58) {
            cleaned = cleaned.dropLast(1).trimEnd()
        }
        if (cleaned.length <= 42 || cleaned.contains('\n')) return cleaned
        val mid = cleaned.length / 2
        val splitIndex = cleaned.indices
            .filter { cleaned[it] == ' ' }
            .minByOrNull { kotlin.math.abs(it - mid) }
            ?: return cleaned
        if (splitIndex <= 8 || splitIndex >= cleaned.length - 8) return cleaned
        return cleaned.substring(0, splitIndex).trimEnd() + "\n" + cleaned.substring(splitIndex + 1).trimStart()
    }

    private fun getOrCreateTranslator(mlKitSourceCode: String, mlKitTargetCode: String): Translator {
        val pairKey = "$mlKitSourceCode->$mlKitTargetCode"
        if (cachedPairKey == pairKey && cachedTranslator != null) {
            return cachedTranslator!!
        }
        runCatching { cachedTranslator?.close() }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(mlKitSourceCode)
            .setTargetLanguage(mlKitTargetCode)
            .build()
        return Translation.getClient(options).also {
            cachedPairKey = pairKey
            cachedTranslator = it
        }
    }

    fun close() {
        runCatching { cachedTranslator?.close() }
        cachedTranslator = null
        cachedPairKey = null
    }

    fun languageLabelEn(mlKitCode: String): String {
        return when (mlKitCode) {
            TranslateLanguage.VIETNAMESE -> "Vietnamese"
            TranslateLanguage.ENGLISH -> "English"
            TranslateLanguage.JAPANESE -> "Japanese"
            TranslateLanguage.KOREAN -> "Korean"
            TranslateLanguage.CHINESE -> "Chinese"
            TranslateLanguage.FRENCH -> "French"
            TranslateLanguage.SPANISH -> "Spanish"
            TranslateLanguage.GERMAN -> "German"
            TranslateLanguage.THAI -> "Thai"
            else -> Locale(mlKitCode).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
                ?: mlKitCode.uppercase(Locale.ROOT)
        }
    }

    companion object {
        private val EXACT_IDIOM_EQUIVALENTS = mapOf(
            "no way" to "Đùa à!",
            "piece of cake" to "Dễ như ăn bánh",
            "a piece of cake" to "Dễ như ăn bánh",
            "break a leg" to "Chúc may mắn nhé!",
            "you bet" to "Chắc chắn rồi",
            "hang in there" to "Cố lên nhé",
            "cut it out" to "Thôi ngay đi",
            "cut me some slack" to "Tha cho tôi đi",
            "give me a break" to "Đừng đùa nữa",
            "my bad" to "Lỗi của tôi",
            "big deal" to "Có gì to tát đâu",
            "no big deal" to "Chuyện nhỏ thôi",
            "fair enough" to "Cũng có lý đấy",
            "calm down" to "Bình tĩnh nào",
            "chill out" to "Bình tĩnh lại đi",
            "spill the beans" to "Khai thật ra đi",
            "out of the blue" to "Tự dưng bất ngờ",
            "long story short" to "Nói ngắn gọn là",
            "whats up" to "Sao rồi?",
            "what is up" to "Có chuyện gì thế?",
            "you nailed it" to "Làm chuẩn lắm!",
            "nailed it" to "Chuẩn không cần chỉnh!",
            "beats me" to "Tôi chịu đấy",
            "never mind" to "Thôi bỏ qua đi",
            "nevermind" to "Thôi bỏ qua đi",
            "figure it out" to "Tự tìm cách đi",
            "lets call it a day" to "Hôm nay nghỉ ở đây thôi",
            "call it a day" to "Hôm nay dừng ở đây thôi",
            "on the same page" to "Hiểu ý nhau rồi nhé",
            "make sense" to "Nghe hợp lý đấy",
            "makes sense" to "Nghe hợp lý đấy",
            "take it easy" to "Cứ từ từ thôi",
            "get out of here" to "Thật không đấy!",
            "are you kidding me" to "Đùa tôi à?",
            "what the hell" to "Cái quái gì vậy?",
            "damn it" to "Chết tiệt!",
            "goddamn it" to "Khốn kiếp thật!",
            "shut the hell up" to "Câm mồm ngay!",
            "screw this" to "Kệ xác nó đi"
        )

        private val UNCENSORED_EXACT_EQUIVALENTS = mapOf(
            "what the fuck" to "Cái đéo gì vậy?",
            "what the fuck is going on" to "Chuyện đéo gì đang xảy ra thế?",
            "what the fuck are you doing" to "Mày đang làm cái đéo gì thế?",
            "holy fuck" to "Đéo thể tin nổi!",
            "holy shit" to "Vãi chưởng!",
            "oh shit" to "Chết mẹ rồi!",
            "oh fuck" to "Đệt mẹ!",
            "fuck" to "Đéo!",
            "fuck you" to "Địt mẹ mày!",
            "fuck off" to "Cút mẹ mày đi!",
            "fuck me" to "Địt em đi!",
            "fuck that" to "Kệ mẹ nó đi!",
            "fuck this" to "Mẹ kiếp cái này!",
            "shut the fuck up" to "Câm mẹ mồm đi!",
            "are you fucking kidding me" to "Mày đang đùa bố mày à?",
            "no fucking way" to "Đéo có chuyện đó đâu!",
            "i dont give a fuck" to "Tao đéo quan tâm!",
            "i do not give a fuck" to "Tao đéo quan tâm!",
            "dont fuck with me" to "Đừng có giỡn mặt với tao!",
            "do not fuck with me" to "Đừng có giỡn mặt với tao!",
            "get the fuck out" to "Cút mẹ ra ngoài đi!",
            "get the fuck out of here" to "Cút mẹ khỏi đây ngay!",
            "bullshit" to "Nhảm nhí vãi!",
            "no shit" to "Nói thừa vãi!",
            "piece of shit" to "Đồ rác rưởi!",
            "motherfucker" to "Thằng chó đẻ!",
            "son of a bitch" to "Thằng khốn nạn!",
            "asshole" to "Thằng khốn!",
            "bastard" to "Thằng khốn!",
            "bitch please" to "Thôi đi con khốn!",
            "im so horny" to "Tôi nứng quá rồi",
            "im horny" to "Tôi đang nứng lắm",
            "turn me on" to "Làm tôi kích thích quá",
            "take off your clothes" to "Cởi đồ ra đi",
            "take your clothes off" to "Cởi quần áo ra đi",
            "make love to me" to "Làm tình với em đi",
            "harder" to "Mạnh nữa đi",
            "dont stop" to "Đừng dừng lại",
            "do not stop" to "Đừng dừng lại",
            "im coming" to "Tôi ra đây!",
            "oh god yes" to "Trời ơi, sướng quá!"
        )

        private val LITERAL_CLEANUP_RULES = listOf(
            Regex("\\bTôi nghĩ rằng\\b", RegexOption.IGNORE_CASE) to "Tôi nghĩ",
            Regex("\\bBạn biết đấy\\b", RegexOption.IGNORE_CASE) to "Biết không",
            Regex("\\bĐiều đó có nghĩa là\\b", RegexOption.IGNORE_CASE) to "Nghĩa là",
            Regex("\\bMột miếng bánh\\b", RegexOption.IGNORE_CASE) to "Dễ như ăn bánh",
            Regex("\\bKhông có cách nào\\b", RegexOption.IGNORE_CASE) to "Không đời nào",
            Regex("\\bGãy một chân\\b", RegexOption.IGNORE_CASE) to "Chúc may mắn",
            Regex("\\bCảm ơn bạn rất nhiều\\b", RegexOption.IGNORE_CASE) to "Cảm ơn nhiều nhé",
            Regex("\\bXin vui lòng\\b", RegexOption.IGNORE_CASE) to "Hãy",
            Regex("\\s+([,.!?])") to "$1"
        )

        private fun viPhraseRegex(phrasePattern: String): Regex =
            Regex("(?<![\\p{L}\\p{N}])(?:$phrasePattern)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

        private val UNCENSORED_LITERAL_CLEANUP_RULES = listOf(
            viPhraseRegex("con trai của (?:một )?con chó cái") to "thằng chó đẻ",
            viPhraseRegex("một miếng phân") to "đồ rác rưởi",
            viPhraseRegex("miếng phân") to "đồ rác rưởi",
            viPhraseRegex("phân bò") to "nhảm nhí vãi",
            viPhraseRegex("đồ chết tiệt của mẹ") to "thằng chó đẻ",
            viPhraseRegex("cái lỗ lừa") to "thằng khốn",
            viPhraseRegex("lỗ đít") to "thằng khốn"
        )

        private val UNCENSORED_INLINE_ALIGN_RULES = listOf(
            Triple(
                Regex("\\bwhat the fuck\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("cái quái gì"),
                "cái đéo gì"
            ),
            Triple(
                Regex("\\bshut the fuck up\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("im lặng|câm miệng|câm mồm"),
                "câm mẹ mồm"
            ),
            Triple(
                Regex("\\bfuck off\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("biến đi|cút đi|đi chỗ khác"),
                "cút mẹ đi"
            ),
            Triple(
                Regex("\\bfuck you\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("chết tiệt|đồ khốn|khốn kiếp"),
                "địt mẹ mày"
            ),
            Triple(
                Regex("\\bbullshit\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("vớ vẩn|nhảm nhí|bịa đặt"),
                "nhảm nhí vãi"
            ),
            Triple(
                Regex("\\bmotherfucker\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("đồ khốn|tên khốn|thằng khốn|chết tiệt"),
                "thằng chó đẻ"
            ),
            Triple(
                Regex("\\bhorny\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("hứng thú|kích thích|sừng sững|thèm muốn"),
                "nứng"
            ),
            Triple(
                Regex("\\bfucking\\b", RegexOption.IGNORE_CASE),
                viPhraseRegex("chết tiệt|quái quỷ|đáng nguyền rủa"),
                "đéo"
            )
        )
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }
}
