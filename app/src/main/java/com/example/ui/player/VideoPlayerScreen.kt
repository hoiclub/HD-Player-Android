package com.example.ui.player

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.util.Rational
import android.view.Gravity
import android.view.TextureView
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.toRect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.example.data.preferences.ScreenOrientationOption
import com.example.data.preferences.VideoEnhancePreset
import com.example.data.preferences.VideoResizeOption
import com.example.player.effects.VideoEnhanceRenderEffect
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.viewmodel.PlayerViewModel
import com.example.util.Formatters
import java.io.File
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class GestureOverlayType {
    BRIGHTNESS,
    VOLUME,
    SEEK
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    viewModel: PlayerViewModel,
    isInPipMode: Boolean,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentInPipMode by rememberUpdatedState(isInPipMode)
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val currentUiState by rememberUpdatedState(uiState)
    var showControls by remember { mutableStateOf(true) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showLoopBar by remember { mutableStateOf(false) }

    // Gesture visual indicators
    var activeGesture by remember { mutableStateOf<GestureOverlayType?>(null) }
    var isPinchIndicatorVisible by remember { mutableStateOf(false) }
    var isMultiTouchActive by remember { mutableStateOf(false) }
    var modeBadgeText by remember { mutableStateOf<String?>(null) }
    var brightnessLevel by remember { mutableFloatStateOf(0.6f) }
    var volumeFraction by remember { mutableFloatStateOf(0.5f) }
    var seekDeltaPreviewMs by remember { mutableLongStateOf(0L) }
    var seekBasePosMs by remember { mutableLongStateOf(0L) }

    // External SRT/VTT picker
    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri)
    }

    // Export Live AI SRT document
    val exportSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { outUri ->
        if (outUri != null) {
            val srtText = viewModel.exportLiveSubtitlesSrt()
            context.contentResolver.openOutputStream(outUri)?.use { os ->
                os.write(srtText.toByteArray(Charsets.UTF_8))
            }
        }
    }

    // Runtime RECORD_AUDIO permission launcher (needed by some Android 16 RecognitionServices)
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onRecordAudioPermissionResult(granted)
    }

    // Optional POST_NOTIFICATIONS permission for Android 13+ background music controls
    var notificationPrompted by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(uiState.isCurrentAudio, uiState.allowBackgroundAudio) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            uiState.isCurrentAudio &&
            uiState.allowBackgroundAudio &&
            !notificationPrompted
        ) {
            notificationPrompted = true
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Back handler closes side playlist panel first, otherwise exits player cleanly
    BackHandler {
        if (showPlaylistSheet) {
            showPlaylistSheet = false
        } else {
            viewModel.handleExitPlayerScreen()
            onBack()
        }
    }

    // Pause video immediately whenever the device screen turns off (or enters non-PiP stop)
    DisposableEffect(context, lifecycleOwner, viewModel) {
        val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    viewModel.pauseForScreenOff()
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        runCatching {
            ContextCompat.registerReceiver(
                context,
                screenOffReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                val isScreenInteractive = runCatching { powerManager?.isInteractive ?: true }.getOrDefault(true)
                if (!isScreenInteractive || (event == Lifecycle.Event.ON_STOP && !currentInPipMode)) {
                    viewModel.pauseForScreenOff()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            runCatching { context.unregisterReceiver(screenOffReceiver) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    // Fullscreen immersive mode while in player
    DisposableEffect(view, activity) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            viewModel.handleExitPlayerScreen()
        }
    }

    // Keep screen awake while video is playing, or while music is playing with Screen-Off mode OFF
    val shouldKeepScreenOn = uiState.isPlaying && !(uiState.isCurrentAudio && uiState.allowBackgroundAudio)
    DisposableEffect(activity, shouldKeepScreenOn) {
        val window = activity?.window
        if (shouldKeepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Apply user-selected orientation (Portrait / Landscape / Auto)
    LaunchedEffect(uiState.orientationOption) {
        activity?.requestedOrientation = when (uiState.orientationOption) {
            ScreenOrientationOption.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientationOption.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ScreenOrientationOption.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val allowAutoPip = uiState.autoEnterPip && uiState.isPlaying && !(uiState.isCurrentAudio && uiState.allowBackgroundAudio)

    // Pre-Android 12 PiP on user leave hint
    if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
        DisposableEffect(activity, allowAutoPip) {
            val act = activity ?: return@DisposableEffect onDispose {}
            val listener = Runnable {
                if (allowAutoPip) {
                    val params = buildSafePipParams(
                        width = uiState.videoWidth,
                        height = uiState.videoHeight,
                        autoEnter = true
                    )
                    runCatching { act.enterPictureInPictureMode(params) }
                }
            }
            act.addOnUserLeaveHintListener(listener)
            onDispose { act.removeOnUserLeaveHintListener(listener) }
        }
    }

    // Keep system virtual bars hidden whenever HUD controls are hidden or user is swiping
    LaunchedEffect(showControls, isInPipMode, activeGesture, uiState.isCurrentAudio) {
        if (!isInPipMode && !uiState.isCurrentAudio && (!showControls || activeGesture != null)) {
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, view)
                    .hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Auto-hide controls while playing video (keep visible in Music Mode)
    LaunchedEffect(showControls, uiState.isPlaying, uiState.isCurrentAudio, showSubtitleSheet, showSpeedSheet, showOptionsSheet, showPlaylistSheet) {
        if (uiState.isCurrentAudio) {
            showControls = true
        } else if (showControls && uiState.isPlaying && !showSubtitleSheet && !showSpeedSheet && !showOptionsSheet && !showPlaylistSheet) {
            delay(4000L)
            showControls = false
        }
    }

    // Auto-clear quick mode badge toast
    LaunchedEffect(modeBadgeText) {
        if (modeBadgeText != null) {
            delay(1500L)
            modeBadgeText = null
        }
    }

    val pipModifier = Modifier.onGloballyPositioned { coords ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            val rect = coords.boundsInWindow().toAndroidRectF().toRect()
            val params = buildSafePipParams(
                width = uiState.videoWidth,
                height = uiState.videoHeight,
                autoEnter = allowAutoPip,
                sourceRect = rect
            )
            runCatching { activity.setPictureInPictureParams(params) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(pipModifier)
    ) {
        if (uiState.isCurrentAudio) {
            val screenOffOnBadge = tr("Nghe khi tắt màn hình: BẬT", "Screen-Off Audio: ON")
            val screenOffOffBadge = tr("Nghe khi tắt màn hình: TẮT", "Screen-Off Audio: OFF")
            MusicPlayerStage(
                videoTitle = uiState.currentVideo?.title ?: tr("Đang phát nhạc", "Now Playing"),
                artist = uiState.currentVideo?.artist.orEmpty(),
                formatLabel = uiState.detectedFormatNote ?: uiState.currentVideo?.extension.orEmpty(),
                thumbnailPath = uiState.currentVideo?.thumbnailPath,
                isPlaying = uiState.isPlaying,
                allowBackgroundAudio = uiState.allowBackgroundAudio,
                onToggleBackgroundAudio = { enabled ->
                    viewModel.setAllowBackgroundAudio(enabled)
                    modeBadgeText = if (enabled) screenOffOnBadge else screenOffOffBadge
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Video Render Surface: Direct TextureView inside clipping FrameLayout for reliable
            // Fit/Stretch/Original resolution sizing, flip, pinch-to-zoom, and API 33+ AGSL RenderEffect.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val viewportW = constraints.maxWidth.coerceAtLeast(1)
                val viewportH = constraints.maxHeight.coerceAtLeast(1)
                val vidW = if (uiState.videoWidth > 0) uiState.videoWidth else 16
                val vidH = if (uiState.videoHeight > 0) uiState.videoHeight else 9

                val (targetW, targetH) = if (isInPipMode) {
                    val scale = minOf(viewportW.toFloat() / vidW, viewportH.toFloat() / vidH)
                    (vidW * scale).roundToInt().coerceAtLeast(1) to (vidH * scale).roundToInt().coerceAtLeast(1)
                } else {
                    when (uiState.resizeOption) {
                        VideoResizeOption.FIT -> {
                            val scale = minOf(viewportW.toFloat() / vidW, viewportH.toFloat() / vidH)
                            (vidW * scale).roundToInt().coerceAtLeast(1) to (vidH * scale).roundToInt().coerceAtLeast(1)
                        }
                        VideoResizeOption.STRETCH -> {
                            viewportW to viewportH
                        }
                        VideoResizeOption.ORIGINAL -> {
                            if (uiState.videoWidth > 0 && uiState.videoHeight > 0) {
                                uiState.videoWidth to uiState.videoHeight
                            } else {
                                val scale = minOf(viewportW.toFloat() / vidW, viewportH.toFloat() / vidH)
                                (vidW * scale).roundToInt().coerceAtLeast(1) to (vidH * scale).roundToInt().coerceAtLeast(1)
                            }
                        }
                    }
                }

                val textureViewRef = remember { mutableStateOf<TextureView?>(null) }

                DisposableEffect(viewModel) {
                    onDispose {
                        textureViewRef.value?.let { tv ->
                            runCatching { viewModel.exoPlayer.clearVideoTextureView(tv) }
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        val tv = TextureView(ctx).apply {
                            keepScreenOn = shouldKeepScreenOn
                        }
                        textureViewRef.value = tv
                        viewModel.exoPlayer.setVideoTextureView(tv)
                        FrameLayout(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            clipChildren = true
                            clipToPadding = true
                            addView(
                                tv,
                                FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
                            )
                        }
                    },
                    update = { container ->
                        val tv = (container.getChildAt(0) as? TextureView) ?: return@AndroidView
                        textureViewRef.value = tv
                        tv.keepScreenOn = shouldKeepScreenOn

                        val lp = (tv.layoutParams as? FrameLayout.LayoutParams)
                            ?: FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
                        if (lp.width != targetW || lp.height != targetH || lp.gravity != Gravity.CENTER) {
                            lp.width = targetW
                            lp.height = targetH
                            lp.gravity = Gravity.CENTER
                            tv.layoutParams = lp
                            tv.requestLayout()
                        }

                        tv.pivotX = targetW / 2f
                        tv.pivotY = targetH / 2f
                        if (isInPipMode) {
                            tv.scaleX = 1f
                            tv.scaleY = 1f
                            tv.translationX = 0f
                            tv.translationY = 0f
                        } else {
                            tv.scaleX = uiState.videoZoomScale * if (uiState.flipHorizontal) -1f else 1f
                            tv.scaleY = uiState.videoZoomScale * if (uiState.flipVertical) -1f else 1f
                            tv.translationX = uiState.videoPanX
                            tv.translationY = uiState.videoPanY
                        }

                        VideoEnhanceRenderEffect.applyToView(
                            view = tv,
                            sharpness = uiState.videoSharpness,
                            smoothness = uiState.videoSmoothness,
                            widthPx = targetW,
                            heightPx = targetH
                        )
                    },
                    onRelease = { container ->
                        val tv = container.getChildAt(0) as? TextureView
                        if (tv != null) {
                            runCatching { viewModel.exoPlayer.clearVideoTextureView(tv) }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Gesture Detection Layer (Pinch=Zoom/Pan, Swipe left=Brightness, Swipe right=Volume, Horizontal=Seek, DoubleTap, LongPress 2x)
        if (!isInPipMode && !uiState.isCurrentAudio) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(uiState.isControlsLocked) {
                        detectTapGestures(
                            onTap = {
                                if (!isMultiTouchActive) {
                                    showControls = !showControls
                                }
                            },
                            onDoubleTap = { offset ->
                                if (currentUiState.isControlsLocked || isMultiTouchActive) return@detectTapGestures
                                val third = size.width / 3f
                                when {
                                    offset.x < third -> viewModel.seekBy(-10_000L)
                                    offset.x > third * 2f -> viewModel.seekBy(10_000L)
                                    else -> viewModel.togglePlayPause()
                                }
                            },
                            onLongPress = {
                                if (!currentUiState.isControlsLocked && !isMultiTouchActive) {
                                    viewModel.setSpeedBoost(true)
                                }
                            },
                            onPress = {
                                tryAwaitRelease()
                                if (currentUiState.isSpeedBoostActive) {
                                    viewModel.setSpeedBoost(false)
                                }
                            }
                        )
                    }
                    .pointerInput(uiState.isControlsLocked) {
                        if (uiState.isControlsLocked) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startY = down.position.y
                            var lockedMode: GestureOverlayType? = null
                            var isPinchGesture = false
                            var accumDx = 0f
                            var accumDy = 0f

                            // Snapshot initial brightness & volume
                            val currentWinAttr = activity?.window?.attributes
                            var startBright = currentWinAttr?.screenBrightness ?: -1f
                            if (startBright < 0f) startBright = 0.5f

                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val startVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                            seekBasePosMs = currentUiState.currentPositionMs
                            seekDeltaPreviewMs = 0L

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedChanges = event.changes.filter { it.pressed }

                                if (pressedChanges.size >= 2) {
                                    if (!isPinchGesture) {
                                        isPinchGesture = true
                                        isMultiTouchActive = true
                                        if (lockedMode == GestureOverlayType.SEEK) {
                                            seekDeltaPreviewMs = 0L
                                        }
                                        lockedMode = null
                                        activeGesture = null
                                        if (currentUiState.isSpeedBoostActive) {
                                            viewModel.setSpeedBoost(false)
                                        }
                                    }
                                    isPinchIndicatorVisible = true
                                    val zoomFactor = event.calculateZoom()
                                    val panOffset = event.calculatePan()
                                    pressedChanges.forEach { it.consume() }
                                    if (abs(zoomFactor - 1f) > 0.001f || abs(panOffset.x) > 0.1f || abs(panOffset.y) > 0.1f) {
                                        viewModel.updatePinchZoom(
                                            zoomFactor = zoomFactor,
                                            panDeltaX = panOffset.x,
                                            panDeltaY = panOffset.y,
                                            viewportWidth = size.width.toFloat(),
                                            viewportHeight = size.height.toFloat()
                                        )
                                    }
                                    continue
                                }

                                if (pressedChanges.isEmpty()) {
                                    if (!isPinchGesture && lockedMode == GestureOverlayType.SEEK && abs(seekDeltaPreviewMs) > 400L) {
                                        viewModel.seekTo(seekBasePosMs + seekDeltaPreviewMs)
                                    }
                                    activeGesture = null
                                    isPinchIndicatorVisible = false
                                    isMultiTouchActive = false
                                    break
                                }

                                if (isPinchGesture) {
                                    pressedChanges.forEach { it.consume() }
                                    continue
                                }

                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val dx = change.position.x - startX
                                val dy = change.position.y - startY
                                accumDx = dx
                                accumDy = dy

                                if (lockedMode == null && (abs(dx) > 22f || abs(dy) > 22f)) {
                                    lockedMode = if (abs(dy) > abs(dx)) {
                                        if (startX < size.width / 2f) {
                                            GestureOverlayType.BRIGHTNESS
                                        } else {
                                            GestureOverlayType.VOLUME
                                        }
                                    } else {
                                        GestureOverlayType.SEEK
                                    }
                                    // Hide on-screen virtual HUD & system navigation keys immediately during swipe
                                    showControls = false
                                    activity?.window?.let { win ->
                                        WindowCompat.getInsetsController(win, view)
                                            .hide(WindowInsetsCompat.Type.systemBars())
                                    }
                                }

                                when (lockedMode) {
                                    GestureOverlayType.BRIGHTNESS -> {
                                        change.consume()
                                        val delta = -accumDy / (size.height * 0.75f)
                                        val nextB = (startBright + delta).coerceIn(0.01f, 1.0f)
                                        brightnessLevel = nextB
                                        activeGesture = GestureOverlayType.BRIGHTNESS
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = nextB
                                            win.attributes = lp
                                        }
                                    }
                                    GestureOverlayType.VOLUME -> {
                                        change.consume()
                                        val delta = -accumDy / (size.height * 0.75f)
                                        val nextV = (startVol + delta).coerceIn(0f, 1f)
                                        volumeFraction = nextV
                                        activeGesture = GestureOverlayType.VOLUME
                                        val targetVol = (nextV * maxVol).roundToInt().coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    }
                                    GestureOverlayType.SEEK -> {
                                        change.consume()
                                        val deltaMs = ((accumDx / size.width.coerceAtLeast(1)) * 180_000f).toLong()
                                        seekDeltaPreviewMs = deltaMs
                                        activeGesture = GestureOverlayType.SEEK
                                    }
                                    null -> Unit
                                }
                            }
                        }
                    }
            )
        }

        // Subtitle Overlay (Live AI Subtitle OR External SRT/VTT)
        val displayCue = uiState.activeLiveCue ?: uiState.activeExternalCue
        if (displayCue != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        horizontal = if (isInPipMode) 8.dp else 24.dp,
                        vertical = if (isInPipMode) 10.dp else if (showControls) 120.dp else 28.dp
                    )
            ) {
                val subShadow = if (uiState.showSubtitleBackground) {
                    null
                } else {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.95f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 6f
                    )
                }
                Surface(
                    color = if (uiState.showSubtitleBackground) {
                        Color.Black.copy(alpha = 0.78f)
                    } else {
                        Color.Transparent
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (uiState.showSubtitleBackground) 14.dp else 6.dp,
                            vertical = if (uiState.showSubtitleBackground) 8.dp else 4.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = displayCue.text,
                            color = Color.White,
                            fontSize = if (isInPipMode) 12.sp else uiState.subtitleFontSizeSp.sp,
                            fontWeight = if (uiState.showSubtitleBackground) FontWeight.Medium else FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            style = TextStyle(shadow = subShadow)
                        )
                        if (!displayCue.translatedText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = displayCue.translatedText,
                                color = Color(0xFF67E8F9),
                                fontSize = if (isInPipMode) 11.sp else (uiState.subtitleFontSizeSp - 1).sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                style = TextStyle(shadow = subShadow)
                            )
                        }
                    }
                }
            }
        }

        // Surface live speech errors only if an actual error occurs (no status banner during normal playback)
        if (!isInPipMode && uiState.liveAiError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = if (showControls) 56.dp else 14.dp, start = 16.dp, end = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.liveAiError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 3,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (uiState.needsRecordAudioPermission) {
                        TextButton(
                            onClick = { recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        ) {
                            Text(tr("Cấp quyền", "Grant"), style = MaterialTheme.typography.labelSmall)
                        }
                    } else if (uiState.offlineLanguageStatus?.isDownloadable == true &&
                        !uiState.offlineModelDownloadState.isDownloading
                    ) {
                        TextButton(
                            onClick = { viewModel.downloadOfflineLanguagePack() }
                        ) {
                            Text(tr("Tải gói", "Download"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(
                        onClick = { viewModel.clearLiveAiError() },
                        modifier = Modifier.size(20.dp)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Đóng lỗi", "Dismiss error"),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Speed Boost 2x Pill
        if (!isInPipMode && uiState.isSpeedBoostActive) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Tua nhanh 2.0x", "2.0x Speed"), color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Pinch-to-Zoom Indicator Pill
        if (!isInPipMode && isPinchIndicatorVisible) {
            Surface(
                color = Color.Black.copy(alpha = 0.75f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "${(uiState.videoZoomScale * 100f).roundToInt()}%",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        } else if (!isInPipMode && modeBadgeText != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = CircleShape,
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 60.dp)
            ) {
                Text(
                    text = modeBadgeText!!,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Gesture Indicator Pill (Brightness / Volume / Seek)
        if (!isInPipMode && activeGesture != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                when (activeGesture) {
                    GestureOverlayType.BRIGHTNESS -> {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.BrightnessHigh, contentDescription = tr("Độ sáng", "Brightness"), tint = Color(0xFFFBBF24), modifier = Modifier.size(32.dp))
                            Text("${(brightnessLevel * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            LinearProgressIndicator(
                                progress = { brightnessLevel },
                                modifier = Modifier.width(120.dp),
                                color = Color(0xFFFBBF24)
                            )
                        }
                    }
                    GestureOverlayType.VOLUME -> {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = tr("Âm lượng", "Volume"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Text("${(volumeFraction * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            LinearProgressIndicator(
                                progress = { volumeFraction },
                                modifier = Modifier.width(120.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    GestureOverlayType.SEEK -> {
                        val target = (seekBasePosMs + seekDeltaPreviewMs).coerceAtLeast(0L)
                        val sign = if (seekDeltaPreviewMs >= 0) "+" else "-"
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = Formatters.formatDuration(target),
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "$sign${Formatters.formatDuration(abs(seekDeltaPreviewMs))}",
                                color = MaterialTheme.colorScheme.secondary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    null -> Unit
                }
            }
        }

        // Buffering Indicator
        if (uiState.isBuffering) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Player Error Card
        if (!isInPipMode && uiState.playerError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = uiState.playerError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = { viewModel.retryCurrentPlayback() }) {
                            Text(tr("Thử lại (FFmpeg)", "Retry (FFmpeg)"))
                        }
                        TextButton(onClick = onBack) {
                            Text(tr("Quay lại", "Back"))
                        }
                    }
                }
            }
        }

        // Main Player HUD Controls (Slim Top Bar + Unified Bottom Control Dock)
        AnimatedVisibility(
            visible = !isInPipMode && showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (uiState.isControlsLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(16.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.68f),
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        IconButton(onClick = { viewModel.toggleControlsLock() }) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = tr("Mở khóa điều khiển", "Unlock controls"),
                                tint = Color.White
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.62f),
                                0.18f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.86f)
                            )
                        )
                ) {
                    // Slim Top Bar: Back + Title + Quick Playlist Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                viewModel.handleExitPlayerScreen()
                                onBack()
                            },
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = tr("Quay lại", "Back"),
                                tint = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.currentVideo?.title ?: if (uiState.isCurrentAudio) tr("Nhạc", "Music") else "Video",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val zoomPercent = (uiState.videoZoomScale * 100f).roundToInt()
                            val isEnhanceActive = uiState.videoEnhancePreset != VideoEnhancePreset.OFF ||
                                uiState.videoSharpness > 0.01f ||
                                uiState.videoSmoothness > 0.01f
                            val metaText = if (uiState.isCurrentAudio) {
                                buildString {
                                    val artist = uiState.currentVideo?.artist.orEmpty()
                                    if (artist.isNotBlank()) {
                                        append(artist)
                                        append(" • ")
                                    }
                                    append(uiState.detectedFormatNote ?: uiState.currentVideo?.extension.orEmpty().ifBlank { "AUDIO" })
                                    append(" • ")
                                    append(
                                        if (uiState.allowBackgroundAudio) {
                                            tr("Nghe tắt màn hình: BẬT", "Screen-off: ON")
                                        } else {
                                            tr("Nghe tắt màn hình: TẮT", "Screen-off: OFF")
                                        }
                                    )
                                }
                            } else {
                                buildString {
                                    append(uiState.resizeOption.label(lang))
                                    append(" • ")
                                    append(uiState.orientationOption.label(lang))
                                    if (!uiState.detectedFormatNote.isNullOrBlank()) {
                                        append(" • ")
                                        append(tr("Định dạng thực: ${uiState.detectedFormatNote}", "Detected: ${uiState.detectedFormatNote}"))
                                    }
                                    if (isEnhanceActive) {
                                        append(" • ")
                                        append(uiState.videoEnhancePreset.label(lang))
                                    }
                                    if (uiState.flipHorizontal || uiState.flipVertical) {
                                        append(" • ")
                                        append(tr("Đã lật", "Flipped"))
                                    }
                                    if (zoomPercent != 100) {
                                        append(" • ")
                                        append("$zoomPercent%")
                                    }
                                }
                            }
                            Text(
                                text = metaText,
                                color = Color.White.copy(alpha = 0.68f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if ((uiState.videoZoomScale * 100f).roundToInt() != 100) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.resetZoomAndPan() }
                                    .testTag("player_reset_zoom_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestartAlt,
                                        contentDescription = tr("Đặt lại thu phóng", "Reset zoom"),
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${(uiState.videoZoomScale * 100f).roundToInt()}%",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                showControls = false
                                showPlaylistSheet = true
                            },
                            modifier = Modifier.testTag("player_playlist_top_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = tr("Danh sách phát", "Playlists"),
                                tint = Color.White
                            )
                        }
                    }

                    // Bottom Unified Control Dock (60% transparent glass panel)
                    Surface(
                        color = Color.Black.copy(alpha = 0.40f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // A-B Loop Quick Bar (when toggled or active)
                            if (showLoopBar || uiState.loopPointAMs != null || uiState.loopPointBMs != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        tr("Lặp đoạn:", "Loop:"),
                                        color = Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    TextButton(
                                        onClick = { viewModel.markLoopA() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            uiState.loopPointAMs?.let { "A ${Formatters.formatDuration(it)}" } ?: tr("Đặt A", "Set A"),
                                            color = Color(0xFF93C5FD),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.markLoopB() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            uiState.loopPointBMs?.let { "B ${Formatters.formatDuration(it)}" } ?: tr("Đặt B", "Set B"),
                                            color = Color(0xFF67E8F9),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    TextButton(
                                        onClick = {
                                            viewModel.clearLoopAB()
                                            showLoopBar = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            tr("Tắt", "Off"),
                                            color = Color(0xFFFDA4AF),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }

                            // Slim Seek Timeline + Timecodes
                            val dur = uiState.durationMs.coerceAtLeast(1L)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Formatters.formatDuration(uiState.currentPositionMs),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                SlimSeekSlider(
                                    value = uiState.currentPositionMs.toFloat().coerceIn(0f, dur.toFloat()),
                                    valueRange = 0f..dur.toFloat(),
                                    onValueChange = { viewModel.seekTo(it.toLong()) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                )
                                Text(
                                    text = Formatters.formatDuration(uiState.durationMs),
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }

                            // Adaptive Bottom Virtual Control Row(s): Prominent Centered Transport + Edge-Tucked Left/Right Menus
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val isWideLayout = maxWidth >= 520.dp
                                val isEnhanceActive = uiState.videoEnhancePreset != VideoEnhancePreset.OFF ||
                                    uiState.videoSharpness > 0.01f ||
                                    uiState.videoSmoothness > 0.01f
                                val pipAction: (() -> Unit)? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    {
                                        activity?.let { act ->
                                            val params = buildSafePipParams(
                                                width = uiState.videoWidth,
                                                height = uiState.videoHeight,
                                                autoEnter = uiState.autoEnterPip
                                            )
                                            runCatching { act.enterPictureInPictureMode(params) }
                                        }
                                    }
                                } else {
                                    null
                                }

                                val enhanceBadgeLabel = tr("Làm nét & mịn", "Beautify")
                                val resizeBadgeLabel = tr("Kích cỡ", "Video Size")
                                val onCycleEnhanceWithBadge = {
                                    viewModel.cycleVideoEnhancePreset()
                                    val nextLabel = viewModel.uiState.value.videoEnhancePreset.label(lang)
                                    modeBadgeText = "$enhanceBadgeLabel: $nextLabel"
                                }
                                val onCycleResizeWithBadge = {
                                    viewModel.cycleResizeOption()
                                    val nextLabel = viewModel.uiState.value.resizeOption.label(lang)
                                    modeBadgeText = "$resizeBadgeLabel: $nextLabel"
                                }

                                if (isWideLayout) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            BottomLeftUtilityControlsRow(
                                                isAudioMode = uiState.isCurrentAudio,
                                                playbackSpeed = uiState.playbackSpeed,
                                                isSubtitlesOpen = showSubtitleSheet,
                                                isSpeedOpen = showSpeedSheet,
                                                isEnhanceActive = isEnhanceActive,
                                                onSubtitles = { showSubtitleSheet = true },
                                                onSpeed = { showSpeedSheet = true },
                                                onCycleEnhance = onCycleEnhanceWithBadge,
                                                onLock = { viewModel.toggleControlsLock() }
                                            )
                                        }
                                        BottomTransportControls(
                                            hasQueueMultiple = uiState.queue.size > 1,
                                            isPlaying = uiState.isPlaying,
                                            onPrevious = { viewModel.playPrevious() },
                                            onRewind = { viewModel.seekBy(-10_000L) },
                                            onTogglePlayPause = { viewModel.togglePlayPause() },
                                            onForward = { viewModel.seekBy(10_000L) },
                                            onNext = { viewModel.playNext() },
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            BottomRightUtilityControlsRow(
                                                isAudioMode = uiState.isCurrentAudio,
                                                isOptionsOpen = showOptionsSheet,
                                                isResizeActive = uiState.resizeOption != VideoResizeOption.FIT,
                                                isFlipActive = uiState.flipHorizontal || uiState.flipVertical,
                                                onCycleResize = onCycleResizeWithBadge,
                                                onToggleFlip = { viewModel.toggleFlipHorizontal() },
                                                onCycleOrientation = { viewModel.cycleOrientationOption() },
                                                onEnterPip = if (uiState.isCurrentAudio) null else pipAction,
                                                onMoreOptions = { showOptionsSheet = true }
                                            )
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        BottomTransportControls(
                                            hasQueueMultiple = uiState.queue.size > 1,
                                            isPlaying = uiState.isPlaying,
                                            onPrevious = { viewModel.playPrevious() },
                                            onRewind = { viewModel.seekBy(-10_000L) },
                                            onTogglePlayPause = { viewModel.togglePlayPause() },
                                            onForward = { viewModel.seekBy(10_000L) },
                                            onNext = { viewModel.playNext() }
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                BottomLeftUtilityControlsRow(
                                                    isAudioMode = uiState.isCurrentAudio,
                                                    playbackSpeed = uiState.playbackSpeed,
                                                    isSubtitlesOpen = showSubtitleSheet,
                                                    isSpeedOpen = showSpeedSheet,
                                                    isEnhanceActive = isEnhanceActive,
                                                    onSubtitles = { showSubtitleSheet = true },
                                                    onSpeed = { showSpeedSheet = true },
                                                    onCycleEnhance = onCycleEnhanceWithBadge,
                                                    onLock = { viewModel.toggleControlsLock() }
                                                )
                                            }
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                BottomRightUtilityControlsRow(
                                                    isAudioMode = uiState.isCurrentAudio,
                                                    isOptionsOpen = showOptionsSheet,
                                                    isResizeActive = uiState.resizeOption != VideoResizeOption.FIT,
                                                    isFlipActive = uiState.flipHorizontal || uiState.flipVertical,
                                                    onCycleResize = onCycleResizeWithBadge,
                                                    onToggleFlip = { viewModel.toggleFlipHorizontal() },
                                                    onCycleOrientation = { viewModel.cycleOrientationOption() },
                                                    onEnterPip = if (uiState.isCurrentAudio) null else pipAction,
                                                    onMoreOptions = { showOptionsSheet = true }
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
        }

        // Compact 1/4 Right-Side Translucent Playlist Overlay (60% transparent)
        AnimatedVisibility(
            visible = !isInPipMode && showPlaylistSheet,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            PlayerPlaylistOverlay(
                uiState = uiState,
                onDismiss = { showPlaylistSheet = false },
                onSelectQueueIndex = { idx -> viewModel.playQueueItem(idx) },
                onSelectPlaylist = { playlistId -> viewModel.selectPlaylistInSheet(playlistId) },
                onPlayPlaylistVideos = { videos, idx -> viewModel.startPlayback(videos, idx) }
            )
        }
    }

    if (showSubtitleSheet) {
        SubtitleAndAudioSheet(
            uiState = uiState,
            hasRecordAudioPermission = viewModel.hasRecordAudioPermission(),
            onDismiss = { showSubtitleSheet = false },
            onToggleLiveAi = { enabled ->
                if (enabled && !viewModel.hasRecordAudioPermission()) {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                viewModel.toggleLiveAiSubtitles(enabled)
            },
            onSelectLiveMode = { viewModel.setLiveSubtitleMode(it) },
            onSelectTranslationTarget = { viewModel.setTranslationTargetLanguage(it) },
            onSelectOfflineLanguage = { viewModel.setOfflineSpeechLanguage(it) },
            onDownloadOfflinePack = { viewModel.downloadOfflineLanguagePack() },
            onDownloadTranslationPack = { viewModel.downloadOfflineTranslationPack() },
            onRequestRecordAudioPermission = {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onOpenSystemSpeechSettings = { viewModel.openSystemSpeechSettings() },
            onToggleShowCachedSubtitles = { viewModel.toggleShowCachedSubtitles(it) },
            onClearCachedSubtitles = { viewModel.clearCachedSubtitlesForCurrentVideo() },
            onPickExternalSubtitle = {
                subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/*", "*/*"))
            },
            onTranslateExternalSubtitle = { targetLang ->
                viewModel.translateExternalSubtitlesOffline(targetLang)
            },
            onClearExternalSubtitle = { viewModel.clearExternalSubtitles() },
            onExportLiveSrt = {
                val baseName = uiState.currentVideo?.title?.ifBlank { "subtitles" } ?: "subtitles"
                exportSrtLauncher.launch("$baseName.srt")
            },
            onSeekToCue = { viewModel.seekTo(it) },
            onSelectTrack = { viewModel.selectTrack(it) },
            onDisableEmbeddedSubs = { viewModel.disableEmbeddedSubtitles() },
            onFontSizeChange = { viewModel.setSubtitleFontSize(it) },
            onShowBackgroundChange = { viewModel.setShowSubtitleBackground(it) },
            onUncensoredLiteralChange = { viewModel.setUncensoredLiteralTranslation(it) }
        )
    }

    if (showSpeedSheet) {
        PlaybackSpeedSheet(
            playbackSpeed = uiState.playbackSpeed,
            onDismiss = { showSpeedSheet = false },
            onSpeedSelected = { viewModel.setPlaybackSpeed(it) }
        )
    }

    if (showOptionsSheet) {
        PlaybackOptionsSheet(
            uiState = uiState,
            onDismiss = { showOptionsSheet = false },
            onToggleAllowBackgroundAudio = { viewModel.setAllowBackgroundAudio(it) },
            onEnhancePresetSelected = { viewModel.setVideoEnhancePreset(it) },
            onEnhanceCustomChanged = { sharp, smooth -> viewModel.setVideoEnhanceCustom(sharp, smooth) },
            onResizeSelected = { viewModel.setResizeOption(it) },
            onZoomScaleChanged = { viewModel.setZoomScale(it) },
            onToggleFlipHorizontal = { viewModel.toggleFlipHorizontal() },
            onToggleFlipVertical = { viewModel.toggleFlipVertical() },
            onResetZoom = { viewModel.resetZoomAndPan() },
            onOrientationSelected = { viewModel.setOrientationOption(it) },
            onCycleRepeat = { viewModel.cycleRepeatMode() },
            onMarkLoopA = { viewModel.markLoopA() },
            onMarkLoopB = { viewModel.markLoopB() },
            onClearLoopAB = { viewModel.clearLoopAB() }
        )
    }
}

private fun buildSafePipParams(
    width: Int,
    height: Int,
    autoEnter: Boolean,
    sourceRect: android.graphics.Rect? = null
): PictureInPictureParams {
    val builder = PictureInPictureParams.Builder()
    if (width > 0 && height > 0) {
        val ratio = width.toFloat() / height.toFloat()
        val safeRational = when {
            ratio > 2.39f -> Rational(239, 100)
            ratio < (1f / 2.39f) -> Rational(100, 239)
            else -> Rational(width, height)
        }
        builder.setAspectRatio(safeRational)
    } else {
        builder.setAspectRatio(Rational(16, 9))
    }
    if (sourceRect != null && !sourceRect.isEmpty) {
        builder.setSourceRectHint(sourceRect)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
    }
    return builder.build()
}

@Composable
private fun BottomTransportControls(
    hasQueueMultiple: Boolean,
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onRewind: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = CircleShape,
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (hasQueueMultiple) {
                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = tr("Video trước", "Previous video"),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            IconButton(
                onClick = onRewind,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    Icons.Filled.Replay10,
                    contentDescription = tr("Tua lùi 10 giây", "Rewind 10 seconds"),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("player_play_pause")
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.36f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) tr("Tạm dừng", "Pause") else tr("Phát", "Play"),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
            IconButton(
                onClick = onForward,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    Icons.Filled.Forward10,
                    contentDescription = tr("Tua tới 10 giây", "Forward 10 seconds"),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (hasQueueMultiple) {
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = tr("Video tiếp", "Next video"),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomLeftUtilityControlsRow(
    isAudioMode: Boolean,
    playbackSpeed: Float,
    isSubtitlesOpen: Boolean,
    isSpeedOpen: Boolean,
    isEnhanceActive: Boolean,
    onSubtitles: () -> Unit,
    onSpeed: () -> Unit,
    onCycleEnhance: () -> Unit,
    onLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.Start,
        contentPadding = PaddingValues(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            IconButton(
                onClick = onSubtitles,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    Icons.Filled.Subtitles,
                    contentDescription = tr("Phụ đề", "Subtitles"),
                    tint = if (isSubtitlesOpen) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        item {
            TextButton(
                onClick = onSpeed,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("player_speed_button")
            ) {
                Text(
                    text = "${playbackSpeed}x",
                    color = if (isSpeedOpen || playbackSpeed != 1.0f) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (!isAudioMode) {
            item {
                IconButton(
                    onClick = onCycleEnhance,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("player_enhance_button")
                ) {
                    Icon(
                        Icons.Filled.AutoFixHigh,
                        contentDescription = tr("Làm nét mịn video", "Sharpen & smooth video"),
                        tint = if (isEnhanceActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            item {
                IconButton(
                    onClick = onLock,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Filled.LockOpen,
                        contentDescription = tr("Khóa cảm ứng", "Lock controls"),
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomRightUtilityControlsRow(
    isAudioMode: Boolean,
    isOptionsOpen: Boolean,
    isResizeActive: Boolean,
    isFlipActive: Boolean,
    onCycleResize: () -> Unit,
    onToggleFlip: () -> Unit,
    onCycleOrientation: () -> Unit,
    onEnterPip: (() -> Unit)?,
    onMoreOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        contentPadding = PaddingValues(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!isAudioMode) {
            item {
                IconButton(
                    onClick = onCycleResize,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("player_resize_button")
                ) {
                    Icon(
                        Icons.Filled.AspectRatio,
                        contentDescription = tr("Kích cỡ", "Resize"),
                        tint = if (isResizeActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            item {
                IconButton(
                    onClick = onToggleFlip,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("player_flip_button")
                ) {
                    Icon(
                        Icons.Filled.Flip,
                        contentDescription = tr("Lật video", "Flip video"),
                        tint = if (isFlipActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        item {
            IconButton(
                onClick = onCycleOrientation,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("player_rotate_button")
            ) {
                Icon(
                    Icons.Filled.ScreenRotation,
                    contentDescription = tr("Xoay ngang / dọc", "Rotate screen"),
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (onEnterPip != null) {
            item {
                IconButton(
                    onClick = onEnterPip,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("player_pip_button")
                ) {
                    Icon(
                        Icons.Filled.PictureInPictureAlt,
                        contentDescription = tr("Cửa sổ nổi PiP", "Picture-in-Picture"),
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        item {
            IconButton(
                onClick = onMoreOptions,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("player_settings_button")
            ) {
                Icon(
                    Icons.Filled.Tune,
                    contentDescription = tr("Cài đặt hiển thị & phát", "Display & playback settings"),
                    tint = if (isOptionsOpen) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MusicPlayerStage(
    videoTitle: String,
    artist: String,
    formatLabel: String,
    thumbnailPath: String?,
    isPlaying: Boolean,
    allowBackgroundAudio: Boolean,
    onToggleBackgroundAudio: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val artFile = remember(thumbnailPath) {
        thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A101F),
                        Color(0xFF172554).copy(alpha = 0.72f),
                        Color(0xFF090D16)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 72.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF1E293B),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.16f)),
                tonalElevation = 8.dp,
                modifier = Modifier.size(188.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (artFile != null) {
                        AsyncImage(
                            model = artFile,
                            contentDescription = videoTitle,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.48f),
                                            Color(0xFF0F172A)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = tr("Đĩa nhạc", "Music artwork"),
                                tint = Color.White.copy(alpha = if (isPlaying) 0.96f else 0.72f),
                                modifier = Modifier.size(78.dp)
                            )
                        }
                    }
                    if (formatLabel.isNotBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = formatLabel,
                                color = Color(0xFF67E8F9),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = videoTitle,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (artist.isNotBlank()) {
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.74f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // On/Off Screen-Off Playback Toggle Pill right on the music stage
            Surface(
                color = if (allowBackgroundAudio) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.08f)
                },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (allowBackgroundAudio) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    } else {
                        Color.White.copy(alpha = 0.18f)
                    }
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onToggleBackgroundAudio(!allowBackgroundAudio) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = if (allowBackgroundAudio) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = tr("Nghe khi tắt màn hình", "Screen-Off Listening"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (allowBackgroundAudio) {
                                tr("Đang BẬT • Nhạc vẫn phát khi tắt màn hình", "ON • Keeps playing with screen off")
                            } else {
                                tr("Đang TẮT • Tạm dừng khi tắt màn hình", "OFF • Pauses when screen turns off")
                            },
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Switch(
                        checked = allowBackgroundAudio,
                        onCheckedChange = onToggleBackgroundAudio,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                            uncheckedTrackColor = Color.White.copy(alpha = 0.20f)
                        ),
                        modifier = Modifier.testTag("player_screen_off_audio_switch")
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlimSeekSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = modifier.height(22.dp),
        thumb = {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(activeColor)
            )
        },
        track = { sliderState ->
            val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                .coerceAtLeast(0.001f)
            val fraction = ((sliderState.value - sliderState.valueRange.start) / span)
                .coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                )
            }
        }
    )
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
