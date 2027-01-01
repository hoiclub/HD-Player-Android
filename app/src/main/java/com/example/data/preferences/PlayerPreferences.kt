package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playerDataStore: DataStore<Preferences> by preferencesDataStore(name = "player_settings")

enum class AppLanguage(val code: String, val labelVi: String, val labelEn: String) {
    VI("vi", "Tiếng Việt", "Vietnamese (Tiếng Việt)"),
    EN("en", "Tiếng Anh (English)", "English");

    fun label(lang: AppLanguage): String = if (lang == EN) labelEn else labelVi
}

enum class ThemeMode(val labelVi: String, val labelEn: String) {
    DARK("Giao diện Tối (AMOLED)", "Dark Theme (AMOLED)"),
    LIGHT("Giao diện Sáng", "Light Theme"),
    SYSTEM("Theo hệ thống", "System Default");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

enum class TranslationTargetLanguage(
    val mlKitCode: String,
    val label: String
) {
    VIETNAMESE("vi", "Vietnamese"),
    ENGLISH("en", "English")
}

enum class LiveSubtitleMode(
    val labelVi: String,
    val labelEn: String,
    val descVi: String,
    val descEn: String
) {
    ORIGINAL(
        labelVi = "Nguyên gốc",
        labelEn = "Original",
        descVi = "Phụ đề đúng ngôn ngữ đang nói trong video",
        descEn = "Subtitles in the spoken language of the video"
    ),
    TRANSLATE_VI(
        labelVi = "Dịch sang Vietnamese",
        labelEn = "Translate to Vietnamese",
        descVi = "Dịch phụ đề offline sang Vietnamese",
        descEn = "Translate dialogue segments offline into Vietnamese"
    ),
    TRANSLATE_EN(
        labelVi = "Dịch sang English",
        labelEn = "Translate to English",
        descVi = "Dịch phụ đề offline sang English",
        descEn = "Translate dialogue segments offline into English"
    ),
    BILINGUAL(
        labelVi = "Song ngữ",
        labelEn = "Bilingual",
        descVi = "Hiển thị cả câu gốc và bản dịch đã chọn",
        descEn = "Show both original dialogue and selected translation"
    );

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
    fun desc(lang: AppLanguage): String = if (lang == AppLanguage.EN) descEn else descVi
}

enum class VideoResizeOption(val labelVi: String, val labelEn: String) {
    FIT("Vừa màn hình", "Fit Screen"),
    STRETCH("Kéo dãn", "Stretch"),
    ORIGINAL("Nguyên gốc", "Original");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

fun formatSubtitleDelay(delayMs: Int): String {
    val seconds = delayMs / 1000f
    return when {
        delayMs > 0 -> String.format(java.util.Locale.US, "+%.1fs", seconds)
        delayMs < 0 -> String.format(java.util.Locale.US, "%.1fs", seconds)
        else -> "0.0s"
    }
}

enum class ScreenOrientationOption(val labelVi: String, val labelEn: String) {
    LANDSCAPE("Xoay ngang", "Landscape"),
    PORTRAIT("Xoay dọc", "Portrait"),
    AUTO("Tự động", "Auto");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

enum class VideoEnhancePreset(
    val labelVi: String,
    val labelEn: String,
    val defaultSharpness: Float,
    val defaultSmoothness: Float
) {
    OFF("Tắt", "Off", 0f, 0f),
    BALANCED("Nét mịn", "Crisp & Smooth", 0.45f, 0.35f),
    SHARP("Siêu nét", "Ultra Sharp", 0.78f, 0.18f),
    SMOOTH("Mịn da / Khử nhiễu", "Soft Denoise", 0.22f, 0.68f),
    CUSTOM("Tùy chỉnh", "Custom", 0.50f, 0.35f);

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

data class PlayerSettings(
    val appLanguage: AppLanguage = AppLanguage.VI,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultSpeed: Float = 1.0f,
    val defaultResize: VideoResizeOption = VideoResizeOption.STRETCH,
    val defaultOrientation: ScreenOrientationOption = ScreenOrientationOption.LANDSCAPE,
    val videoEnhancePreset: VideoEnhancePreset = VideoEnhancePreset.OFF,
    val videoSharpness: Float = 0f,
    val videoSmoothness: Float = 0f,
    val liveSubtitleMode: LiveSubtitleMode = LiveSubtitleMode.TRANSLATE_VI,
    val translationTargetLanguage: TranslationTargetLanguage = TranslationTargetLanguage.VIETNAMESE,
    val offlineSpeechLanguage: String = "en-US",
    val subtitleFontSizeSp: Int = 18,
    val showSubtitleBackground: Boolean = true,
    val subtitleDelayMs: Int = 0,
    val autoEnterPip: Boolean = true,
    val allowBackgroundAudio: Boolean = true,
    val rememberPlaybackPosition: Boolean = true
) {
    fun effectiveTargetLanguage(): TranslationTargetLanguage = when (liveSubtitleMode) {
        LiveSubtitleMode.TRANSLATE_VI -> TranslationTargetLanguage.VIETNAMESE
        LiveSubtitleMode.TRANSLATE_EN -> TranslationTargetLanguage.ENGLISH
        else -> translationTargetLanguage
    }
}

class PlayerPreferences(private val context: Context) {
    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val DEFAULT_RESIZE = stringPreferencesKey("default_resize")
        val DEFAULT_ORIENTATION = stringPreferencesKey("default_orientation")
        val VIDEO_ENHANCE_PRESET = stringPreferencesKey("video_enhance_preset")
        val VIDEO_SHARPNESS = floatPreferencesKey("video_sharpness")
        val VIDEO_SMOOTHNESS = floatPreferencesKey("video_smoothness")
        val LIVE_SUB_MODE = stringPreferencesKey("live_sub_mode")
        val TRANSLATION_TARGET = stringPreferencesKey("translation_target_lang")
        val OFFLINE_LANG = stringPreferencesKey("offline_speech_lang")
        val SUB_FONT_SIZE = intPreferencesKey("sub_font_size")
        val SUB_SHOW_BACKGROUND = booleanPreferencesKey("sub_show_background")
        val SUB_DELAY_MS = intPreferencesKey("sub_delay_ms")
        val AUTO_PIP = booleanPreferencesKey("auto_pip")
        val ALLOW_BACKGROUND_AUDIO = booleanPreferencesKey("allow_background_audio")
        val REMEMBER_POS = booleanPreferencesKey("remember_pos")
    }

    val settingsFlow: Flow<PlayerSettings> = context.playerDataStore.data.map { prefs ->
        val enhancePreset = prefs[Keys.VIDEO_ENHANCE_PRESET]?.let {
            runCatching { VideoEnhancePreset.valueOf(it) }.getOrNull()
        } ?: VideoEnhancePreset.OFF
        val liveMode = prefs[Keys.LIVE_SUB_MODE]?.let {
            runCatching { LiveSubtitleMode.valueOf(it) }.getOrNull()
        } ?: LiveSubtitleMode.TRANSLATE_VI
        val targetLang = prefs[Keys.TRANSLATION_TARGET]?.let {
            runCatching { TranslationTargetLanguage.valueOf(it) }.getOrNull()
        } ?: when (liveMode) {
            LiveSubtitleMode.TRANSLATE_EN -> TranslationTargetLanguage.ENGLISH
            else -> TranslationTargetLanguage.VIETNAMESE
        }
        PlayerSettings(
            appLanguage = prefs[Keys.APP_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.VI,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            defaultResize = when (prefs[Keys.DEFAULT_RESIZE]) {
                "FIT" -> VideoResizeOption.FIT
                "STRETCH", "FILL" -> VideoResizeOption.STRETCH
                "ORIGINAL" -> VideoResizeOption.ORIGINAL
                else -> VideoResizeOption.STRETCH
            },
            defaultOrientation = prefs[Keys.DEFAULT_ORIENTATION]?.let {
                runCatching { ScreenOrientationOption.valueOf(it) }.getOrNull()
            } ?: ScreenOrientationOption.LANDSCAPE,
            videoEnhancePreset = enhancePreset,
            videoSharpness = (prefs[Keys.VIDEO_SHARPNESS] ?: enhancePreset.defaultSharpness).coerceIn(0f, 1f),
            videoSmoothness = (prefs[Keys.VIDEO_SMOOTHNESS] ?: enhancePreset.defaultSmoothness).coerceIn(0f, 1f),
            liveSubtitleMode = liveMode,
            translationTargetLanguage = targetLang,
            offlineSpeechLanguage = prefs[Keys.OFFLINE_LANG] ?: "en-US",
            subtitleFontSizeSp = prefs[Keys.SUB_FONT_SIZE] ?: 18,
            showSubtitleBackground = prefs[Keys.SUB_SHOW_BACKGROUND] ?: true,
            subtitleDelayMs = (prefs[Keys.SUB_DELAY_MS] ?: 0).coerceIn(-15_000, 15_000),
            autoEnterPip = prefs[Keys.AUTO_PIP] ?: true,
            allowBackgroundAudio = prefs[Keys.ALLOW_BACKGROUND_AUDIO] ?: true,
            rememberPlaybackPosition = prefs[Keys.REMEMBER_POS] ?: true
        )
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.playerDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.playerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.playerDataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setDefaultResize(option: VideoResizeOption) {
        context.playerDataStore.edit { it[Keys.DEFAULT_RESIZE] = option.name }
    }

    suspend fun setDefaultOrientation(option: ScreenOrientationOption) {
        context.playerDataStore.edit { it[Keys.DEFAULT_ORIENTATION] = option.name }
    }

    suspend fun setVideoEnhance(
        preset: VideoEnhancePreset,
        sharpness: Float = preset.defaultSharpness,
        smoothness: Float = preset.defaultSmoothness
    ) {
        context.playerDataStore.edit {
            it[Keys.VIDEO_ENHANCE_PRESET] = preset.name
            it[Keys.VIDEO_SHARPNESS] = sharpness.coerceIn(0f, 1f)
            it[Keys.VIDEO_SMOOTHNESS] = smoothness.coerceIn(0f, 1f)
        }
    }

    suspend fun setLiveSubtitleMode(mode: LiveSubtitleMode) {
        context.playerDataStore.edit {
            it[Keys.LIVE_SUB_MODE] = mode.name
            when (mode) {
                LiveSubtitleMode.TRANSLATE_VI ->
                    it[Keys.TRANSLATION_TARGET] = TranslationTargetLanguage.VIETNAMESE.name
                LiveSubtitleMode.TRANSLATE_EN ->
                    it[Keys.TRANSLATION_TARGET] = TranslationTargetLanguage.ENGLISH.name
                else -> Unit
            }
        }
    }

    suspend fun setTranslationTargetLanguage(target: TranslationTargetLanguage) {
        context.playerDataStore.edit { it[Keys.TRANSLATION_TARGET] = target.name }
    }

    suspend fun setOfflineSpeechLanguage(langTag: String) {
        context.playerDataStore.edit { it[Keys.OFFLINE_LANG] = langTag }
    }

    suspend fun setSubtitleFontSize(sp: Int) {
        context.playerDataStore.edit { it[Keys.SUB_FONT_SIZE] = sp.coerceIn(12, 30) }
    }

    suspend fun setShowSubtitleBackground(show: Boolean) {
        context.playerDataStore.edit { it[Keys.SUB_SHOW_BACKGROUND] = show }
    }

    suspend fun setSubtitleDelayMs(delayMs: Int) {
        context.playerDataStore.edit { it[Keys.SUB_DELAY_MS] = delayMs.coerceIn(-15_000, 15_000) }
    }

    suspend fun setAutoEnterPip(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.AUTO_PIP] = enabled }
    }

    suspend fun setAllowBackgroundAudio(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.ALLOW_BACKGROUND_AUDIO] = enabled }
    }

    suspend fun setRememberPosition(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.REMEMBER_POS] = enabled }
    }
}
