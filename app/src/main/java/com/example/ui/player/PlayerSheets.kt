package com.example.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.VideoItemEntity
import com.example.data.preferences.LiveSubtitleMode
import com.example.data.preferences.ScreenOrientationOption
import com.example.data.preferences.TranslationTargetLanguage
import com.example.data.preferences.VideoEnhancePreset
import com.example.data.preferences.VideoResizeOption
import com.example.data.preferences.formatSubtitleDelay
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.viewmodel.MediaTrackInfo
import com.example.ui.viewmodel.PlayerUiState
import com.example.ui.viewmodel.RepeatModeOption
import com.example.util.Formatters
import kotlin.math.roundToInt

private val OFFLINE_LANGUAGE_OPTIONS = listOf(
    "vi-VN" to "Vietnamese",
    "en-US" to "English",
    "ja-JP" to "Japanese",
    "ko-KR" to "Korean",
    "zh-CN" to "Chinese"
)

private val PLAYER_SHEET_BG = Color.Black.copy(alpha = 0.40f)
private val PLAYER_SHEET_CARD_BG = Color.Black.copy(alpha = 0.30f)
private val PLAYER_SHEET_BORDER = Color.White.copy(alpha = 0.16f)
private val PLAYER_SHEET_SECONDARY_TEXT = Color.White.copy(alpha = 0.74f)
private val PLAYER_SHEET_DIVIDER = Color.White.copy(alpha = 0.14f)

@Composable
private fun PlayerSheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 4.dp)
            .width(36.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.38f))
    )
}

@Composable
private fun playerGlassChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Color.White.copy(alpha = 0.10f),
    labelColor = Color.White,
    iconColor = Color.White,
    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
    selectedLabelColor = Color.White,
    selectedLeadingIconColor = Color.White
)

@Composable
private fun playerGlassChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = Color.White.copy(alpha = 0.22f),
    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
    borderWidth = 0.75.dp,
    selectedBorderWidth = 1.dp
)

@Composable
private fun playerGlassSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
    uncheckedTrackColor = Color.White.copy(alpha = 0.20f),
    uncheckedBorderColor = Color.White.copy(alpha = 0.35f)
)

@Composable
private fun playerGlassSliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primary,
    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
    activeTickColor = Color.White.copy(alpha = 0.45f),
    inactiveTickColor = Color.White.copy(alpha = 0.20f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleAndAudioSheet(
    uiState: PlayerUiState,
    hasRecordAudioPermission: Boolean,
    onDismiss: () -> Unit,
    onToggleLiveAi: (Boolean) -> Unit,
    onSelectLiveMode: (LiveSubtitleMode) -> Unit,
    onSelectTranslationTarget: (TranslationTargetLanguage) -> Unit,
    onSelectOfflineLanguage: (String) -> Unit,
    onDownloadOfflinePack: () -> Unit,
    onDownloadTranslationPack: () -> Unit,
    onRequestRecordAudioPermission: () -> Unit,
    onOpenSystemSpeechSettings: () -> Unit,
    onToggleShowCachedSubtitles: (Boolean) -> Unit,
    onClearCachedSubtitles: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onTranslateExternalSubtitle: (TranslationTargetLanguage) -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onExportLiveSrt: () -> Unit,
    onSeekToCue: (Long) -> Unit,
    onSelectTrack: (MediaTrackInfo) -> Unit,
    onDisableEmbeddedSubs: () -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onShowBackgroundChange: (Boolean) -> Unit,
    onSubtitleDelayChange: (Int) -> Unit
) {
    val lang = LocalAppLanguage.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PLAYER_SHEET_BG,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.20f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { PlayerSheetDragHandle() }
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Phụ đề & Âm thanh", "Subtitles & Audio"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Đóng", "Close"),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Offline Speech-to-Subtitle & Translation Card
                item {
                    val effectiveTarget = uiState.effectiveTargetLanguage()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PLAYER_SHEET_CARD_BG,
                        border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = tr("Phụ đề trực tiếp Offline", "Offline Live Subtitles"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = tr(
                                                "Nhận diện trên thiết bị & dịch Offline không cần mạng",
                                                "On-device speech recognition & offline translation"
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PLAYER_SHEET_SECONDARY_TEXT
                                        )
                                    }
                                }
                                Switch(
                                    checked = uiState.isLiveAiEnabled,
                                    onCheckedChange = onToggleLiveAi,
                                    colors = playerGlassSwitchColors()
                                )
                            }

                            Text(
                                text = tr("Hiển thị & Dịch Offline", "Display & Offline Translation"),
                                style = MaterialTheme.typography.labelMedium,
                                color = PLAYER_SHEET_SECONDARY_TEXT
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(LiveSubtitleMode.entries) { mode ->
                                    val selected = uiState.liveSubtitleMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectLiveMode(mode) },
                                        colors = playerGlassChipColors(),
                                        border = playerGlassChipBorder(selected),
                                        label = { Text(mode.label(lang)) }
                                    )
                                }
                            }

                            if (uiState.liveSubtitleMode == LiveSubtitleMode.BILINGUAL) {
                                Text(
                                    text = tr("Ngôn ngữ dịch song ngữ", "Bilingual Target Language"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PLAYER_SHEET_SECONDARY_TEXT
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(TranslationTargetLanguage.entries) { target ->
                                        val selected = effectiveTarget == target
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectTranslationTarget(target) },
                                            colors = playerGlassChipColors(),
                                            border = playerGlassChipBorder(selected),
                                            label = { Text(target.label) }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = tr("Ngôn ngữ nói trong video", "Spoken Video Language"),
                                style = MaterialTheme.typography.labelMedium,
                                color = PLAYER_SHEET_SECONDARY_TEXT
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(OFFLINE_LANGUAGE_OPTIONS) { (tag, label) ->
                                    val selected = uiState.offlineSpeechLanguage == tag
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectOfflineLanguage(tag) },
                                        colors = playerGlassChipColors(),
                                        border = playerGlassChipBorder(selected),
                                        label = { Text(label) }
                                    )
                                }
                            }

                            val status = uiState.offlineLanguageStatus
                            val dlState = uiState.offlineModelDownloadState
                            val statusText = when {
                                dlState.isDownloading -> dlState.statusMessage ?: tr("Đang tải gói Offline...", "Downloading Offline pack...")
                                dlState.errorMessage != null -> dlState.errorMessage
                                status != null && status.diagnosticNote.isNotBlank() -> status.diagnosticNote
                                uiState.isOfflineSpeechSupported -> tr(
                                    "Bộ máy nhận diện Offline trên máy đã sẵn sàng.",
                                    "On-device offline speech recognizer is ready."
                                )
                                else -> tr(
                                    "Thiết bị chưa có gói nhận diện Offline trực tiếp. Bạn vẫn xem được phụ đề đã lưu trước đó hoặc tệp .SRT/.VTT offline.",
                                    "No direct offline speech pack found. You can still view cached subtitles or offline .SRT/.VTT files."
                                )
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dlState.errorMessage != null) {
                                    Color(0xFFFCA5A5)
                                } else {
                                    PLAYER_SHEET_SECONDARY_TEXT
                                }
                            )

                            if (dlState.isDownloading) {
                                LinearProgressIndicator(
                                    progress = { (dlState.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (dlState.statusMessage != null && dlState.errorMessage == null) {
                                Text(
                                    text = dlState.statusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF93C5FD)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!hasRecordAudioPermission) {
                                    OutlinedButton(
                                        onClick = onRequestRecordAudioPermission,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(tr("Cấp quyền Micro", "Grant Mic Permission"))
                                    }
                                }
                                if (status?.isDownloadable == true && !dlState.isDownloading) {
                                    Button(
                                        onClick = onDownloadOfflinePack,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(tr("Tải gói giọng nói", "Download Voice Pack"))
                                    }
                                }
                                OutlinedButton(
                                    onClick = onOpenSystemSpeechSettings,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = if (hasRecordAudioPermission && status?.isDownloadable != true) Modifier.fillMaxWidth() else Modifier
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    if (hasRecordAudioPermission && status?.isDownloadable != true) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("Cài đặt giọng nói hệ thống", "System Speech Settings"))
                                    }
                                }
                            }

                            // Offline Translation Status & Download (Vietnamese / English)
                            val trStatus = uiState.offlineTranslationStatus
                            val trDl = uiState.translationDownloadState
                            if (uiState.liveSubtitleMode != LiveSubtitleMode.ORIGINAL &&
                                trStatus != null &&
                                !trStatus.isSameAsTarget
                            ) {
                                HorizontalDivider(
                                    color = PLAYER_SHEET_DIVIDER,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                                Text(
                                    text = when {
                                        trDl.isDownloading -> trDl.statusMessage ?: tr("Đang tải gói dịch Offline...", "Downloading Offline pack...")
                                        trDl.errorMessage != null -> trDl.errorMessage
                                        else -> trStatus.statusNote
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (trDl.errorMessage != null) {
                                        Color(0xFFFCA5A5)
                                    } else {
                                        PLAYER_SHEET_SECONDARY_TEXT
                                    }
                                )
                                if (trDl.isDownloading) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else if (trDl.statusMessage != null && trDl.errorMessage == null) {
                                    Text(
                                        text = trDl.statusMessage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF93C5FD)
                                    )
                                }
                                if (trStatus.isSupported && !trStatus.isModelDownloaded && !trDl.isDownloading) {
                                    Button(
                                        onClick = onDownloadTranslationPack,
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

                            if (uiState.liveTranscriptCues.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tr(
                                            "Hiển thị phụ đề đã lưu offline (${uiState.liveTranscriptCues.size} câu)",
                                            "Show cached offline subtitles (${uiState.liveTranscriptCues.size} lines)"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = uiState.showCachedSubtitles,
                                        onCheckedChange = onToggleShowCachedSubtitles,
                                        colors = playerGlassSwitchColors()
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onExportLiveSrt,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("Xuất .SRT (${uiState.liveTranscriptCues.size})", "Export .SRT (${uiState.liveTranscriptCues.size})"))
                                    }
                                    OutlinedButton(
                                        onClick = onClearCachedSubtitles,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f))
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = tr("Xóa bộ nhớ đệm", "Clear subtitle cache"),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live transcript preview
                if (uiState.liveTranscriptCues.isNotEmpty()) {
                    item {
                        Text(
                            text = tr("Hội thoại đã nhận diện gần đây", "Recent Recognized Dialogue"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                    items(uiState.liveTranscriptCues.takeLast(8).reversed(), key = { it.id }) { cue ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { onSeekToCue(cue.startMs) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = Formatters.formatDuration(cue.startMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF93C5FD),
                                modifier = Modifier.width(56.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cue.text, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                if (!cue.translatedText.isNullOrBlank()) {
                                    Text(
                                        cue.translatedText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF67E8F9)
                                    )
                                }
                            }
                        }
                    }
                }

                // External subtitle file picker (.SRT / .VTT)
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PLAYER_SHEET_CARD_BG,
                        border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    tr("Phụ đề rời (.SRT / .VTT)", "External Subtitles (.SRT / .VTT)"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (uiState.externalSubtitles.isNotEmpty()) {
                                        IconButton(onClick = onClearExternalSubtitle) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = tr("Tắt phụ đề rời", "Disable external subtitles"),
                                                tint = Color.White
                                            )
                                        }
                                    }
                                    Button(onClick = onPickExternalSubtitle) {
                                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (uiState.externalSubtitles.isEmpty()) tr("Chọn tệp", "Pick File") else tr("Đổi tệp", "Change File"))
                                    }
                                }
                            }

                            if (uiState.externalSubtitles.isNotEmpty()) {
                                val target = uiState.effectiveTargetLanguage()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TranslationTargetLanguage.entries.forEach { langTarget ->
                                        OutlinedButton(
                                            onClick = { onTranslateExternalSubtitle(langTarget) },
                                            enabled = !uiState.isTranslatingExternalSubtitles,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            border = BorderStroke(
                                                0.75.dp,
                                                if (target == langTarget) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    Color.White.copy(alpha = 0.35f)
                                                }
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (uiState.isTranslatingExternalSubtitles) {
                                                    tr("Đang dịch...", "Translating...")
                                                } else {
                                                    tr("Dịch sang ${langTarget.label}", "To ${langTarget.label}")
                                                },
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = PLAYER_SHEET_DIVIDER)
                            Text(
                                text = tr("Cỡ chữ phụ đề (${uiState.subtitleFontSizeSp}sp)", "Subtitle Font Size (${uiState.subtitleFontSizeSp}sp)"),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Slider(
                                value = uiState.subtitleFontSizeSp.toFloat(),
                                onValueChange = { onFontSizeChange(it.roundToInt()) },
                                valueRange = 12f..28f,
                                steps = 15,
                                colors = playerGlassSliderColors()
                            )
                            HorizontalDivider(color = PLAYER_SHEET_DIVIDER)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onShowBackgroundChange(!uiState.showSubtitleBackground) }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = tr("Nền hộp phụ đề", "Subtitle Background Box"),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Text(
                                        text = tr(
                                            "Tắt để bỏ nền đen, chữ nổi trong suốt có bóng",
                                            "Turn off for transparent text with drop shadow"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PLAYER_SHEET_SECONDARY_TEXT
                                    )
                                }
                                Switch(
                                    checked = uiState.showSubtitleBackground,
                                    onCheckedChange = onShowBackgroundChange,
                                    modifier = Modifier.testTag("subtitle_background_switch"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                            HorizontalDivider(color = PLAYER_SHEET_DIVIDER)
                            val delayText = formatSubtitleDelay(uiState.subtitleDelayMs)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr("Độ trễ phụ đề", "Subtitle Delay"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = delayText,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.subtitleDelayMs == 0) {
                                        PLAYER_SHEET_SECONDARY_TEXT
                                    } else {
                                        Color(0xFF67E8F9)
                                    }
                                )
                            }
                            Text(
                                text = tr(
                                    "Âm (-) để hiện sớm hơn, dương (+) để hiện trễ hơn",
                                    "Negative (-) shows earlier, positive (+) shows later"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = PLAYER_SHEET_SECONDARY_TEXT
                            )
                            Slider(
                                value = uiState.subtitleDelayMs.toFloat().coerceIn(-10_000f, 10_000f),
                                onValueChange = { onSubtitleDelayChange(((it / 100f).roundToInt()) * 100) },
                                valueRange = -10_000f..10_000f,
                                colors = playerGlassSliderColors()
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
                                            val next = if (delta == 0) 0 else uiState.subtitleDelayMs + delta
                                            onSubtitleDelayChange(next)
                                        },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = if (delta == 0 && uiState.subtitleDelayMs == 0) {
                                                Color(0xFF67E8F9)
                                            } else {
                                                Color.White
                                            }
                                        ),
                                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.3f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("sub_delay_btn_${delta}")
                                    ) {
                                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Embedded subtitle tracks
                if (uiState.embeddedSubtitleTracks.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tr("Phụ đề nhúng trong video", "Embedded Subtitles"),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            TextButton(onClick = onDisableEmbeddedSubs) {
                                Text(tr("Tắt", "Off"), color = Color(0xFF93C5FD))
                            }
                        }
                    }
                    items(uiState.embeddedSubtitleTracks, key = { "sub_${it.groupIndex}_${it.trackIndex}" }) { track ->
                        TrackRow(
                            track = track,
                            icon = { Icon(Icons.Filled.Subtitles, contentDescription = null, tint = Color.White.copy(alpha = 0.85f)) }
                        ) {
                            onSelectTrack(track)
                        }
                    }
                }

                // Embedded audio tracks
                if (uiState.embeddedAudioTracks.isNotEmpty()) {
                    item {
                        HorizontalDivider(color = PLAYER_SHEET_DIVIDER)
                        Text(
                            tr("Kênh âm thanh (${uiState.embeddedAudioTracks.size})", "Audio Tracks (${uiState.embeddedAudioTracks.size})"),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(uiState.embeddedAudioTracks, key = { "aud_${it.groupIndex}_${it.trackIndex}" }) { track ->
                        TrackRow(
                            track = track,
                            icon = { Icon(Icons.Filled.Audiotrack, contentDescription = null, tint = Color.White.copy(alpha = 0.85f)) }
                        ) {
                            onSelectTrack(track)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: MediaTrackInfo,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (track.isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                } else {
                    Color.White.copy(alpha = 0.08f)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = track.label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        if (track.isSelected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = tr("Đang chọn", "Selected"),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedSheet(
    playbackSpeed: Float,
    onDismiss: () -> Unit,
    onSpeedSelected: (Float) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PLAYER_SHEET_BG,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.20f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { PlayerSheetDragHandle() }
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = tr(
                                "Tốc độ phát: ${String.format("%.2fx", playbackSpeed)}",
                                "Playback Speed: ${String.format("%.2fx", playbackSpeed)}"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f) {
                            TextButton(onClick = { onSpeedSelected(1.0f) }) {
                                Text("1.0x", color = Color(0xFF93C5FD))
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_speed_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Đóng", "Close"),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PLAYER_SHEET_CARD_BG,
                    border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)) { spd ->
                                val selected = kotlin.math.abs(playbackSpeed - spd) < 0.05f
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSpeedSelected(spd) },
                                    colors = playerGlassChipColors(),
                                    border = playerGlassChipBorder(selected),
                                    label = { Text("${spd}x") }
                                )
                            }
                        }
                        Slider(
                            value = playbackSpeed,
                            onValueChange = onSpeedSelected,
                            valueRange = 0.25f..3.0f,
                            colors = playerGlassSliderColors()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackOptionsSheet(
    uiState: PlayerUiState,
    onDismiss: () -> Unit,
    onToggleAllowBackgroundAudio: (Boolean) -> Unit,
    onEnhancePresetSelected: (VideoEnhancePreset) -> Unit,
    onEnhanceCustomChanged: (Float, Float) -> Unit,
    onResizeSelected: (VideoResizeOption) -> Unit,
    onZoomScaleChanged: (Float) -> Unit,
    onToggleFlipHorizontal: () -> Unit,
    onToggleFlipVertical: () -> Unit,
    onResetZoom: () -> Unit,
    onOrientationSelected: (ScreenOrientationOption) -> Unit,
    onCycleRepeat: () -> Unit,
    onMarkLoopA: () -> Unit,
    onMarkLoopB: () -> Unit,
    onClearLoopAB: () -> Unit
) {
    val lang = LocalAppLanguage.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PLAYER_SHEET_BG,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.20f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { PlayerSheetDragHandle() }
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Cài đặt hiển thị & phát", "Display & Playback Settings"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Đóng", "Close"),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (uiState.isCurrentAudio) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PLAYER_SHEET_CARD_BG,
                            border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleAllowBackgroundAudio(!uiState.allowBackgroundAudio) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MusicNote,
                                        contentDescription = null,
                                        tint = if (uiState.allowBackgroundAudio) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.White.copy(alpha = 0.7f)
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = tr("Nghe nhạc khi tắt màn hình", "Screen-Off Music Playback"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = tr(
                                                "Bật để tiếp tục phát nhạc khi tắt màn hình hoặc thu nhỏ",
                                                "Enable to keep music playing when screen is off or minimized"
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PLAYER_SHEET_SECONDARY_TEXT
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = uiState.allowBackgroundAudio,
                                    onCheckedChange = onToggleAllowBackgroundAudio,
                                    colors = playerGlassSwitchColors(),
                                    modifier = Modifier.testTag("sheet_screen_off_audio_switch")
                                )
                            }
                        }
                    }
                }

                // Real-time GPU Video Sharpen & Smooth Card (video only)
                if (!uiState.isCurrentAudio) {
                    item {
                        val isEnhanceActive = uiState.videoEnhancePreset != VideoEnhancePreset.OFF ||
                            uiState.videoSharpness > 0.01f ||
                            uiState.videoSmoothness > 0.01f
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PLAYER_SHEET_CARD_BG,
                        border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        tint = if (isEnhanceActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        tr("Làm nét & Mịn video", "Sharpen & Smooth Video"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                                if (isEnhanceActive) {
                                    TextButton(
                                        onClick = { onEnhancePresetSelected(VideoEnhancePreset.OFF) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("player_enhance_reset_button")
                                    ) {
                                        Text(
                                            tr("Tắt", "Off"),
                                            color = Color(0xFF93C5FD),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(VideoEnhancePreset.entries) { preset ->
                                    val selected = uiState.videoEnhancePreset == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onEnhancePresetSelected(preset) },
                                        colors = playerGlassChipColors(),
                                        border = playerGlassChipBorder(selected),
                                        label = { Text(preset.label(lang)) },
                                        modifier = Modifier.testTag("enhance_preset_${preset.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = tr(
                                    "Độ nét: ${(uiState.videoSharpness * 100f).roundToInt()}%",
                                    "Sharpness: ${(uiState.videoSharpness * 100f).roundToInt()}%"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = PLAYER_SHEET_SECONDARY_TEXT
                            )
                            Slider(
                                value = uiState.videoSharpness,
                                onValueChange = { newSharp ->
                                    onEnhanceCustomChanged(newSharp, uiState.videoSmoothness)
                                },
                                valueRange = 0f..1f,
                                colors = playerGlassSliderColors(),
                                modifier = Modifier.testTag("player_sharpness_slider")
                            )
                            Text(
                                text = tr(
                                    "Độ mịn / Khử nhiễu: ${(uiState.videoSmoothness * 100f).roundToInt()}%",
                                    "Smoothing / Denoise: ${(uiState.videoSmoothness * 100f).roundToInt()}%"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = PLAYER_SHEET_SECONDARY_TEXT
                            )
                            Slider(
                                value = uiState.videoSmoothness,
                                onValueChange = { newSmooth ->
                                    onEnhanceCustomChanged(uiState.videoSharpness, newSmooth)
                                },
                                valueRange = 0f..1f,
                                colors = playerGlassSliderColors(),
                                modifier = Modifier.testTag("player_smoothness_slider")
                            )
                        }
                    }
                }
                }

                // Frame Fit, Pinch Zoom, Flip (video only) & Orientation
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PLAYER_SHEET_CARD_BG,
                        border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!uiState.isCurrentAudio) {
                                val zoomPercent = (uiState.videoZoomScale * 100f).roundToInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        tr("Kích cỡ video", "Video Size"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                if (zoomPercent != 100) {
                                    TextButton(
                                        onClick = onResetZoom,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.RestartAlt,
                                            contentDescription = null,
                                            tint = Color(0xFF93C5FD),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            tr("Thu phóng $zoomPercent% • Đặt lại", "Zoom $zoomPercent% • Reset"),
                                            color = Color(0xFF93C5FD),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                } else {
                                    Text(
                                        tr("Chụm 2 ngón để thu phóng", "Pinch to zoom"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PLAYER_SHEET_SECONDARY_TEXT
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(VideoResizeOption.entries) { opt ->
                                    val selected = uiState.resizeOption == opt
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onResizeSelected(opt) },
                                        colors = playerGlassChipColors(),
                                        border = playerGlassChipBorder(selected),
                                        label = { Text(opt.label(lang)) },
                                        modifier = Modifier.testTag("resize_option_${opt.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = tr(
                                    "Thu phóng khung hình: $zoomPercent%",
                                    "Frame Zoom: $zoomPercent%"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = PLAYER_SHEET_SECONDARY_TEXT
                            )
                            Slider(
                                value = uiState.videoZoomScale,
                                onValueChange = onZoomScaleChanged,
                                valueRange = 0.5f..3.0f,
                                colors = playerGlassSliderColors(),
                                modifier = Modifier.testTag("player_zoom_slider")
                            )

                            HorizontalDivider(color = PLAYER_SHEET_DIVIDER)

                            Text(
                                tr("Lật video", "Flip Video"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = uiState.flipHorizontal,
                                    onClick = onToggleFlipHorizontal,
                                    colors = playerGlassChipColors(),
                                    border = playerGlassChipBorder(uiState.flipHorizontal),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Flip,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(tr("Lật ngang", "Flip Horizontal")) },
                                    modifier = Modifier.testTag("player_flip_horizontal_chip")
                                )
                                FilterChip(
                                    selected = uiState.flipVertical,
                                    onClick = onToggleFlipVertical,
                                    colors = playerGlassChipColors(),
                                    border = playerGlassChipBorder(uiState.flipVertical),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.SwapVert,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(tr("Lật dọc", "Flip Vertical")) },
                                    modifier = Modifier.testTag("player_flip_vertical_chip")
                                )
                            }

                            HorizontalDivider(color = PLAYER_SHEET_DIVIDER)
                            }

                            Text(
                                tr("Xoay màn hình", "Screen Orientation"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ScreenOrientationOption.entries) { orient ->
                                    val selected = uiState.orientationOption == orient
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onOrientationSelected(orient) },
                                        colors = playerGlassChipColors(),
                                        border = playerGlassChipBorder(selected),
                                        label = { Text(orient.label(lang)) }
                                    )
                                }
                            }
                        }
                    }
                }

                // A-B Loop & Repeat Mode Section
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PLAYER_SHEET_CARD_BG,
                        border = BorderStroke(0.5.dp, PLAYER_SHEET_BORDER),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                tr("Lặp lại đoạn video (A-B) & Chế độ lặp", "A-B Loop & Repeat Mode"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onMarkLoopA,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        uiState.loopPointAMs?.let { "A: ${Formatters.formatDuration(it)}" } ?: tr("Đặt điểm A", "Set Point A"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onMarkLoopB,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        uiState.loopPointBMs?.let { "B: ${Formatters.formatDuration(it)}" } ?: tr("Đặt điểm B", "Set Point B"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (uiState.loopPointAMs != null || uiState.loopPointBMs != null) {
                                    TextButton(onClick = onClearLoopAB) {
                                        Text(tr("Tắt A-B", "Clear A-B"), color = Color(0xFFFDA4AF))
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    tr("Chế độ lặp toàn bài / danh sách", "Repeat Track / Playlist"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PLAYER_SHEET_SECONDARY_TEXT,
                                    modifier = Modifier.weight(1f)
                                )
                                val repeatSelected = uiState.repeatMode != RepeatModeOption.OFF
                                FilterChip(
                                    selected = repeatSelected,
                                    onClick = onCycleRepeat,
                                    colors = playerGlassChipColors(),
                                    border = playerGlassChipBorder(repeatSelected),
                                    label = { Text(uiState.repeatMode.label(lang)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerPlaylistOverlay(
    uiState: PlayerUiState,
    onDismiss: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onPlayPlaylistVideos: (List<VideoItemEntity>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val endCutoutPadding = WindowInsets.displayCutout
        .only(WindowInsetsSides.End + WindowInsetsSides.Vertical)
        .asPaddingValues()

    Box(modifier = modifier.fillMaxSize()) {
        // Tap outside the right-side panel to close cleanly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
        )

        // Compact translucent right-side playlist panel (60% transparent dark background)
        Surface(
            color = PLAYER_SHEET_BG,
            shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.32f)
                .widthIn(min = 240.dp, max = 340.dp)
                .clickable(enabled = false) {}
                .testTag("player_playlist_side_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(endCutoutPadding)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr("Danh sách", "Playlist"),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_playlist_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = tr("Đóng danh sách", "Close playlist"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Compact Queue / Playlists switcher pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactTabPill(
                        label = tr("Hàng đợi", "Queue"),
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("player_sheet_tab_queue")
                    )
                    CompactTabPill(
                        label = tr("Đã lưu", "Saved"),
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("player_sheet_tab_playlists")
                    )
                }

                if (selectedTab == 0) {
                    if (uiState.queue.isEmpty()) {
                        Text(
                            text = tr("Trống", "Empty"),
                            color = PLAYER_SHEET_SECONDARY_TEXT,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(uiState.queue, key = { idx, v -> "q_${idx}_${v.uri}" }) { index, video ->
                                PlayerPlaylistCompactRow(
                                    video = video,
                                    index = index,
                                    isPlayingCurrent = index == uiState.currentIndex,
                                    onClick = {
                                        onSelectQueueIndex(index)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                } else {
                    if (uiState.playlists.isEmpty()) {
                        Text(
                            text = tr("Chưa có danh sách phát.", "No playlists yet."),
                            color = PLAYER_SHEET_SECONDARY_TEXT,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(uiState.playlists, key = { "pl_${it.id}" }) { playlist ->
                                val isSel = uiState.selectedSheetPlaylistId == playlist.id
                                Surface(
                                    onClick = { onSelectPlaylist(playlist.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                    } else {
                                        Color.Black.copy(alpha = 0.35f)
                                    },
                                    border = BorderStroke(
                                        0.5.dp,
                                        if (isSel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f)
                                    )
                                ) {
                                    Text(
                                        text = playlist.name,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        val playlistVideos = uiState.selectedSheetPlaylistVideos
                        if (playlistVideos.isEmpty()) {
                            Text(
                                text = tr("Danh sách trống.", "Playlist is empty."),
                                color = PLAYER_SHEET_SECONDARY_TEXT,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(playlistVideos, key = { idx, v -> "plv_${idx}_${v.id}" }) { index, video ->
                                    PlayerPlaylistCompactRow(
                                        video = video,
                                        index = index,
                                        isPlayingCurrent = uiState.currentVideo?.uri == video.uri,
                                        onClick = {
                                            onPlayPlaylistVideos(playlistVideos, index)
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        } else {
            Color.White.copy(alpha = 0.12f)
        },
        modifier = modifier
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun PlayerPlaylistCompactRow(
    video: VideoItemEntity,
    index: Int,
    isPlayingCurrent: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (isPlayingCurrent) 1.dp else 0.5.dp,
            color = if (isPlayingCurrent) {
                MaterialTheme.colorScheme.primary
            } else {
                Color.White.copy(alpha = 0.18f)
            }
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isPlayingCurrent) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
            } else {
                Color.Black.copy(alpha = 0.32f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("player_playlist_item_${index}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VideoThumbnailBox(
                video = video,
                compact = true,
                modifier = Modifier.width(84.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = video.title,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isPlayingCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isPlayingCurrent) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = tr("Đang phát", "Now playing"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            append("#${index + 1}")
                            if (video.durationMs > 0L) append(" • ${Formatters.formatDuration(video.durationMs)}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPlayingCurrent) {
                            Color(0xFF93C5FD)
                        } else {
                            Color.White.copy(alpha = 0.72f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
