package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.LiveSubtitleMode
import com.example.data.preferences.PlayerPreferences
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.ScreenOrientationOption
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TranslationTargetLanguage
import com.example.data.preferences.VideoEnhancePreset
import com.example.data.preferences.VideoResizeOption
import com.example.data.preferences.formatSubtitleDelay
import com.example.player.subtitle.ModelDownloadState
import com.example.player.subtitle.OfflineLanguageStatus
import com.example.player.subtitle.OfflineSpeechSubtitleEngine
import com.example.player.subtitle.OfflineTranslationStatus
import com.example.player.subtitle.OfflineVietnameseTranslator
import com.example.player.subtitle.TranslationDownloadState
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SETTINGS_OFFLINE_LANGUAGES = listOf(
    "vi-VN" to "Vietnamese",
    "en-US" to "English",
    "ja-JP" to "Japanese",
    "ko-KR" to "Korean",
    "zh-CN" to "Chinese"
)

private enum class ActiveSettingsDialog {
    LANGUAGE,
    THEME,
    SPEED,
    RESIZE,
    ORIENTATION,
    ENHANCE,
    SUBTITLE_MODE,
    SUBTITLE_FONT_SIZE,
    SUBTITLE_DELAY,
    OFFLINE_PACKS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: PlayerPreferences,
    offlineSubtitleEngine: OfflineSpeechSubtitleEngine,
    offlineTranslator: OfflineVietnameseTranslator,
    modifier: Modifier = Modifier
) {
    val settings by preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var offlineStatus by remember { mutableStateOf<OfflineLanguageStatus?>(null) }
    var translationStatus by remember { mutableStateOf<OfflineTranslationStatus?>(null) }
    val downloadState by offlineSubtitleEngine.downloadState.collectAsStateWithLifecycle(initialValue = ModelDownloadState())
    val translationDownloadState by offlineTranslator.downloadState.collectAsStateWithLifecycle(initialValue = TranslationDownloadState())
    var activeDialog by remember { mutableStateOf<ActiveSettingsDialog?>(null) }

    LaunchedEffect(settings.offlineSpeechLanguage, settings.liveSubtitleMode, settings.translationTargetLanguage) {
        offlineStatus = offlineSubtitleEngine.inspectOfflineLanguageSupport(settings.offlineSpeechLanguage)
        translationStatus = offlineTranslator.inspectTranslationStatus(
            sourceLanguageTag = settings.offlineSpeechLanguage,
            targetLanguageCode = settings.effectiveTargetLanguage().mlKitCode
        )
    }

    val currentOfflineLangLabel = remember(settings.offlineSpeechLanguage) {
        SETTINGS_OFFLINE_LANGUAGES.firstOrNull { it.first == settings.offlineSpeechLanguage }?.second
            ?: settings.offlineSpeechLanguage
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = tr("Cài đặt", "Settings"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .testTag("settings_list")
            ) {
                // 1. General
                item {
                    SettingsGroup(title = tr("Chung", "General")) {
                        SettingsActionRow(
                            icon = Icons.Filled.Language,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = tr("Ngôn ngữ ứng dụng", "App Language"),
                            subtitle = settings.appLanguage.label(lang),
                            testTag = "settings_row_language",
                            onClick = { activeDialog = ActiveSettingsDialog.LANGUAGE }
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.DarkMode,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = tr("Giao diện", "Appearance"),
                            subtitle = settings.themeMode.label(lang),
                            testTag = "settings_row_theme",
                            onClick = { activeDialog = ActiveSettingsDialog.THEME }
                        )
                    }
                }

                // 2. Playback & Video / Music
                item {
                    SettingsGroup(title = tr("Trình phát Video & Nhạc", "Video & Music Player")) {
                        SettingsActionRow(
                            icon = Icons.Filled.Speed,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Tốc độ phát mặc định", "Default Playback Speed"),
                            subtitle = "${settings.defaultSpeed}x",
                            testTag = "settings_row_speed",
                            onClick = { activeDialog = ActiveSettingsDialog.SPEED }
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.AspectRatio,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Tỷ lệ khung hình mặc định", "Default Aspect Ratio"),
                            subtitle = settings.defaultResize.label(lang),
                            testTag = "settings_row_resize",
                            onClick = { activeDialog = ActiveSettingsDialog.RESIZE }
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.ScreenRotation,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Hướng màn hình khi mở video", "Default Screen Orientation"),
                            subtitle = settings.defaultOrientation.label(lang),
                            testTag = "settings_row_orientation",
                            onClick = { activeDialog = ActiveSettingsDialog.ORIENTATION }
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.AutoFixHigh,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Làm nét & mịn video mặc định", "Default Video Enhancement"),
                            subtitle = settings.videoEnhancePreset.label(lang),
                            testTag = "settings_row_enhance",
                            onClick = { activeDialog = ActiveSettingsDialog.ENHANCE }
                        )
                        SettingsRowDivider()
                        SettingsSwitchRow(
                            icon = Icons.Filled.MusicNote,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Nghe nhạc khi tắt màn hình", "Screen-Off Music Playback"),
                            subtitle = tr(
                                "Tiếp tục phát tệp nhạc khi tắt màn hình hoặc thu nhỏ ứng dụng",
                                "Keep playing music files when screen turns off or app is minimized"
                            ),
                            checked = settings.allowBackgroundAudio,
                            testTag = "settings_switch_background_audio",
                            onCheckedChange = { scope.launch { preferences.setAllowBackgroundAudio(it) } }
                        )
                        SettingsRowDivider()
                        SettingsSwitchRow(
                            icon = Icons.Filled.History,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Ghi nhớ vị trí đang xem", "Resume Playback Position"),
                            subtitle = tr("Phát tiếp từ đoạn đã dừng lần trước", "Continue from where you left off"),
                            checked = settings.rememberPlaybackPosition,
                            onCheckedChange = { scope.launch { preferences.setRememberPosition(it) } }
                        )
                        SettingsRowDivider()
                        SettingsSwitchRow(
                            icon = Icons.Filled.PictureInPictureAlt,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = tr("Tự động thu nhỏ PiP", "Auto Picture-in-Picture"),
                            subtitle = tr("Thu nhỏ cửa sổ nổi khi rời ứng dụng", "Float video when leaving the app"),
                            checked = settings.autoEnterPip,
                            onCheckedChange = { scope.launch { preferences.setAutoEnterPip(it) } }
                        )
                    }
                }

                // 3. Offline Subtitles & Translation
                item {
                    SettingsGroup(title = tr("Phụ đề & Dịch Offline", "Offline Subtitles & Translation")) {
                        SettingsActionRow(
                            icon = Icons.Filled.Translate,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            title = tr("Chế độ hiển thị & dịch", "Subtitle Display & Translation"),
                            subtitle = if (settings.liveSubtitleMode == LiveSubtitleMode.BILINGUAL) {
                                "${settings.liveSubtitleMode.label(lang)} (${settings.effectiveTargetLanguage().label})"
                            } else {
                                settings.liveSubtitleMode.label(lang)
                            },
                            testTag = "settings_row_sub_mode",
                            onClick = { activeDialog = ActiveSettingsDialog.SUBTITLE_MODE }
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.FormatSize,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            title = tr("Cỡ chữ phụ đề", "Subtitle Font Size"),
                            subtitle = "${settings.subtitleFontSizeSp}sp",
                            testTag = "settings_row_sub_size",
                            onClick = { activeDialog = ActiveSettingsDialog.SUBTITLE_FONT_SIZE }
                        )
                        SettingsRowDivider()
                        SettingsSwitchRow(
                            icon = Icons.Filled.LayersClear,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            title = tr("Nền hộp phụ đề", "Subtitle Background Box"),
                            subtitle = tr(
                                "Tắt để bỏ nền đen, chữ nổi trong suốt có bóng",
                                "Turn off for transparent text with drop shadow"
                            ),
                            checked = settings.showSubtitleBackground,
                            onCheckedChange = { scope.launch { preferences.setShowSubtitleBackground(it) } }
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.Timer,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            title = tr("Độ trễ phụ đề", "Subtitle Delay"),
                            subtitle = formatSubtitleDelay(settings.subtitleDelayMs),
                            testTag = "settings_row_sub_delay",
                            onClick = { activeDialog = ActiveSettingsDialog.SUBTITLE_DELAY }
                        )
                        SettingsRowDivider()
                        val offlineBadge = when {
                            downloadState.isDownloading || translationDownloadState.isDownloading ->
                                tr("Đang tải...", "Downloading...")
                            offlineStatus?.isInstalled == true ->
                                tr("$currentOfflineLangLabel • Sẵn sàng", "$currentOfflineLangLabel • Ready")
                            else -> currentOfflineLangLabel
                        }
                        SettingsActionRow(
                            icon = Icons.Filled.RecordVoiceOver,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            title = tr("Gói ngôn ngữ & dịch Offline", "Offline Speech & Translation Packs"),
                            subtitle = offlineBadge,
                            testTag = "settings_row_offline_packs",
                            onClick = { activeDialog = ActiveSettingsDialog.OFFLINE_PACKS }
                        )
                    }
                }

                // 4. About & Support
                item {
                    SettingsGroup(title = tr("Thông tin ứng dụng", "About")) {
                        SettingsInfoRow(
                            icon = Icons.Filled.Info,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "HD Player",
                            subtitle = tr(
                                "Phiên bản 1.0 • Media3 + FFmpeg Codec • hoiclub",
                                "Version 1.0 • Media3 + FFmpeg Codec • hoiclub"
                            )
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.Email,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = tr("Liên hệ hỗ trợ", "Contact Support"),
                            subtitle = "hoiclub@gmail.com",
                            testTag = "settings_contact_email",
                            onClick = {
                                val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:hoiclub@gmail.com")
                                }
                                runCatching { context.startActivity(mailIntent) }
                            }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Drill-down modal bottom sheets for clean single-tap selection
    when (activeDialog) {
        ActiveSettingsDialog.LANGUAGE -> {
            SettingsOptionSheet(
                title = tr("Ngôn ngữ ứng dụng", "App Language"),
                onDismiss = { activeDialog = null }
            ) {
                AppLanguage.entries.forEach { option ->
                    SheetOptionItem(
                        title = option.label(lang),
                        selected = settings.appLanguage == option,
                        testTag = "app_lang_${option.code}",
                        onClick = {
                            scope.launch { preferences.setAppLanguage(option) }
                            activeDialog = null
                        }
                    )
                }
            }
        }

        ActiveSettingsDialog.THEME -> {
            SettingsOptionSheet(
                title = tr("Giao diện", "Appearance"),
                onDismiss = { activeDialog = null }
            ) {
                ThemeMode.entries.forEach { mode ->
                    SheetOptionItem(
                        title = mode.label(lang),
                        selected = settings.themeMode == mode,
                        testTag = "theme_${mode.name.lowercase()}",
                        onClick = {
                            scope.launch { preferences.setThemeMode(mode) }
                            activeDialog = null
                        }
                    )
                }
            }
        }

        ActiveSettingsDialog.SPEED -> {
            SettingsOptionSheet(
                title = tr("Tốc độ phát mặc định", "Default Playback Speed"),
                onDismiss = { activeDialog = null }
            ) {
                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                    SheetOptionItem(
                        title = if (spd == 1.0f) tr("1.0x (Bình thường)", "1.0x (Normal)") else "${spd}x",
                        selected = settings.defaultSpeed == spd,
                        onClick = {
                            scope.launch { preferences.setDefaultSpeed(spd) }
                            activeDialog = null
                        }
                    )
                }
            }
        }

        ActiveSettingsDialog.RESIZE -> {
            SettingsOptionSheet(
                title = tr("Tỷ lệ khung hình mặc định", "Default Aspect Ratio"),
                onDismiss = { activeDialog = null }
            ) {
                VideoResizeOption.entries.forEach { resize ->
                    SheetOptionItem(
                        title = resize.label(lang),
                        selected = settings.defaultResize == resize,
                        onClick = {
                            scope.launch { preferences.setDefaultResize(resize) }
                            activeDialog = null
                        }
                    )
                }
            }
        }

        ActiveSettingsDialog.ORIENTATION -> {
            SettingsOptionSheet(
                title = tr("Hướng màn hình khi mở video", "Default Screen Orientation"),
                onDismiss = { activeDialog = null }
            ) {
                ScreenOrientationOption.entries.forEach { orient ->
                    SheetOptionItem(
                        title = orient.label(lang),
                        selected = settings.defaultOrientation == orient,
                        testTag = "default_orientation_${orient.name.lowercase()}",
                        onClick = {
                            scope.launch { preferences.setOrientationOptionOrDefault(orient) }
                            activeDialog = null
                        }
                    )
                }
            }
        }

        ActiveSettingsDialog.ENHANCE -> {
            SettingsOptionSheet(
                title = tr("Làm nét & mịn video mặc định", "Default Video Enhancement"),
                onDismiss = { activeDialog = null }
            ) {
                listOf(
                    VideoEnhancePreset.OFF,
                    VideoEnhancePreset.BALANCED,
                    VideoEnhancePreset.SHARP,
                    VideoEnhancePreset.SMOOTH
                ).forEach { preset ->
                    SheetOptionItem(
                        title = preset.label(lang),
                        selected = settings.videoEnhancePreset == preset,
                        testTag = "default_enhance_${preset.name.lowercase()}",
                        onClick = {
                            scope.launch { preferences.setVideoEnhance(preset) }
                            activeDialog = null
                        }
                    )
                }
            }
        }

        ActiveSettingsDialog.SUBTITLE_MODE -> {
            SettingsOptionSheet(
                title = tr("Chế độ hiển thị & dịch Offline", "Offline Subtitle & Translation Mode"),
                onDismiss = { activeDialog = null }
            ) {
                LiveSubtitleMode.entries.forEach { mode ->
                    SheetOptionItem(
                        title = mode.label(lang),
                        subtitle = mode.desc(lang),
                        selected = settings.liveSubtitleMode == mode,
                        testTag = "subtitle_mode_${mode.name.lowercase()}",
                        onClick = {
                            scope.launch { preferences.setLiveSubtitleMode(mode) }
                            if (mode != LiveSubtitleMode.BILINGUAL) {
                                activeDialog = null
                            }
                        }
                    )
                }
                if (settings.liveSubtitleMode == LiveSubtitleMode.BILINGUAL) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = tr("Ngôn ngữ dịch song ngữ", "Bilingual Target Language"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TranslationTargetLanguage.entries.forEach { target ->
                            FilterChip(
                                selected = settings.translationTargetLanguage == target,
                                onClick = {
                                    scope.launch { preferences.setTranslationTargetLanguage(target) }
                                    activeDialog = null
                                },
                                label = { Text(target.label) }
                            )
                        }
                    }
                }
            }
        }

        ActiveSettingsDialog.SUBTITLE_FONT_SIZE -> {
            SettingsOptionSheet(
                title = tr("Cỡ chữ phụ đề (${settings.subtitleFontSizeSp}sp)", "Subtitle Font Size (${settings.subtitleFontSizeSp}sp)"),
                onDismiss = { activeDialog = null }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF334155))
                        .padding(vertical = 18.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val previewShadow = if (settings.showSubtitleBackground) {
                        null
                    } else {
                        Shadow(
                            color = Color.Black.copy(alpha = 0.95f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (settings.showSubtitleBackground) {
                            Color.Black.copy(alpha = 0.78f)
                        } else {
                            Color.Transparent
                        }
                    ) {
                        Text(
                            text = tr("Mẫu hiển thị phụ đề trên trình phát", "Sample player subtitle preview"),
                            color = Color.White,
                            fontSize = settings.subtitleFontSizeSp.sp,
                            fontWeight = if (settings.showSubtitleBackground) FontWeight.Medium else FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            style = TextStyle(shadow = previewShadow),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                Slider(
                    value = settings.subtitleFontSizeSp.toFloat(),
                    onValueChange = { value ->
                        scope.launch { preferences.setSubtitleFontSize(value.roundToInt()) }
                    },
                    valueRange = 12f..28f,
                    steps = 15
                )
            }
        }

        ActiveSettingsDialog.SUBTITLE_DELAY -> {
            val delayFormatted = formatSubtitleDelay(settings.subtitleDelayMs)
            SettingsOptionSheet(
                title = tr("Độ trễ phụ đề ($delayFormatted)", "Subtitle Delay ($delayFormatted)"),
                onDismiss = { activeDialog = null }
            ) {
                Text(
                    text = tr(
                        "Chỉnh âm (-) để phụ đề hiện sớm hơn, dương (+) để hiện trễ hơn.",
                        "Use negative (-) to show subtitles earlier, positive (+) to show later."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = settings.subtitleDelayMs.toFloat().coerceIn(-10_000f, 10_000f),
                    onValueChange = { value ->
                        val snapped = ((value / 100f).roundToInt()) * 100
                        scope.launch { preferences.setSubtitleDelayMs(snapped) }
                    },
                    valueRange = -10_000f..10_000f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        -500 to "-0.5s",
                        -100 to "-0.1s",
                        0 to "0s",
                        100 to "+0.1s",
                        500 to "+0.5s"
                    ).forEach { (delta, label) ->
                        OutlinedButton(
                            onClick = {
                                val next = if (delta == 0) 0 else settings.subtitleDelayMs + delta
                                scope.launch { preferences.setSubtitleDelayMs(next) }
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }

        ActiveSettingsDialog.OFFLINE_PACKS -> {
            SettingsOptionSheet(
                title = tr("Gói ngôn ngữ & dịch Offline", "Offline Speech & Translation Packs"),
                onDismiss = { activeDialog = null }
            ) {
                Text(
                    text = tr("Ngôn ngữ nhận diện giọng nói", "Offline Speech Recognition Language"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SETTINGS_OFFLINE_LANGUAGES) { (tag, label) ->
                        FilterChip(
                            selected = settings.offlineSpeechLanguage == tag,
                            onClick = { scope.launch { preferences.setOfflineSpeechLanguage(tag) } },
                            label = { Text(label) }
                        )
                    }
                }
                val status = offlineStatus
                if (status != null && status.diagnosticNote.isNotBlank()) {
                    Text(
                        text = status.diagnosticNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (downloadState.isDownloading) {
                    LinearProgressIndicator(
                        progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    downloadState.statusMessage?.let {
                        Text(text = it, style = MaterialTheme.typography.labelSmall)
                    }
                } else if (downloadState.errorMessage != null) {
                    Text(
                        text = downloadState.errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (downloadState.statusMessage != null) {
                    Text(
                        text = downloadState.statusMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status?.isDownloadable == true && !downloadState.isDownloading) {
                        Button(
                            onClick = {
                                offlineSubtitleEngine.downloadOfflineModel(settings.offlineSpeechLanguage, scope) {
                                    scope.launch {
                                        offlineStatus = offlineSubtitleEngine.inspectOfflineLanguageSupport(settings.offlineSpeechLanguage)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Tải gói giọng nói", "Download Voice"))
                        }
                    }
                    OutlinedButton(
                        onClick = { offlineSubtitleEngine.openSystemOfflineSpeechSettings() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Cài đặt giọng nói", "Speech Settings"))
                    }
                }

                val effectiveTarget = settings.effectiveTargetLanguage()
                val trStatus = translationStatus
                if (settings.liveSubtitleMode != LiveSubtitleMode.ORIGINAL) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = tr("Ngôn ngữ đích để dịch Offline", "Offline Translation Target Language"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TranslationTargetLanguage.entries) { target ->
                            FilterChip(
                                selected = effectiveTarget == target,
                                onClick = {
                                    scope.launch {
                                        if (settings.liveSubtitleMode == LiveSubtitleMode.TRANSLATE_VI ||
                                            settings.liveSubtitleMode == LiveSubtitleMode.TRANSLATE_EN
                                        ) {
                                            val nextMode = if (target == TranslationTargetLanguage.ENGLISH) {
                                                LiveSubtitleMode.TRANSLATE_EN
                                            } else {
                                                LiveSubtitleMode.TRANSLATE_VI
                                            }
                                            preferences.setLiveSubtitleMode(nextMode)
                                        } else {
                                            preferences.setTranslationTargetLanguage(target)
                                        }
                                    }
                                },
                                label = { Text(target.label) }
                            )
                        }
                    }
                }
                if (settings.liveSubtitleMode != LiveSubtitleMode.ORIGINAL &&
                    trStatus != null &&
                    !trStatus.isSameAsTarget
                ) {
                    Text(
                        text = when {
                            translationDownloadState.isDownloading -> translationDownloadState.statusMessage
                                ?: tr("Đang tải gói dịch Offline...", "Downloading Offline translation pack...")
                            translationDownloadState.errorMessage != null -> translationDownloadState.errorMessage!!
                            else -> trStatus.statusNote
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (translationDownloadState.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (translationDownloadState.isDownloading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (translationDownloadState.statusMessage != null && translationDownloadState.errorMessage == null) {
                        Text(
                            text = translationDownloadState.statusMessage!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (trStatus.isSupported && !trStatus.isModelDownloaded && !translationDownloadState.isDownloading) {
                        Button(
                            onClick = {
                                offlineTranslator.downloadTranslationModel(
                                    sourceLanguageTag = settings.offlineSpeechLanguage,
                                    targetLanguageCode = effectiveTarget.mlKitCode,
                                    scope = scope
                                ) {
                                    scope.launch {
                                        translationStatus = offlineTranslator.inspectTranslationStatus(
                                            sourceLanguageTag = settings.offlineSpeechLanguage,
                                            targetLanguageCode = effectiveTarget.mlKitCode
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                tr(
                                    "Tải gói dịch Offline (${effectiveTarget.label})",
                                    "Download Offline ${effectiveTarget.label} Pack"
                                )
                            )
                        }
                    }
                }
            }
        }

        null -> Unit
    }
}

private suspend fun PlayerPreferences.setOrientationOptionOrDefault(option: ScreenOrientationOption) {
    setDefaultOrientation(option)
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 64.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsLeadingIcon(icon = icon, tint = iconTint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsLeadingIcon(icon = icon, tint = iconTint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsLeadingIcon(icon = icon, tint = iconTint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsLeadingIcon(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsOptionSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun SheetOptionItem(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
