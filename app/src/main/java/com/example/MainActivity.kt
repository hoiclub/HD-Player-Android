package com.example

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.example.data.local.VideoItemEntity
import com.example.data.preferences.PlayerSettings
import com.example.player.AudioPlaybackService
import com.example.player.format.MediaFormatDetector
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.screens.LanScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PlayerTheme
import com.example.ui.viewmodel.LanViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.PlayerUiState
import com.example.ui.viewmodel.PlayerViewModel
import java.io.File
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable data object Library : AppRoute
    @Serializable data object Playlists : AppRoute
    @Serializable data object Lan : AppRoute
    @Serializable data object Settings : AppRoute
    @Serializable data object Player : AppRoute
}

private data class TopLevelTab(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {

    private val isInPipState = mutableStateOf(false)
    private val launchUriState = mutableStateOf<Uri?>(null)
    private val openActivePlayerTick = mutableIntStateOf(0)
    private lateinit var appContainer: PlayerAppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appContainer = PlayerAppContainer(applicationContext)
        handleIncomingIntent(intent)
        enableEdgeToEdge()

        setContent {
            val settings by appContainer.preferences.settingsFlow
                .collectAsStateWithLifecycle(initialValue = PlayerSettings())

            PlayerTheme(themeMode = settings.themeMode) {
                CompositionLocalProvider(LocalAppLanguage provides settings.appLanguage) {
                    PlayerRootApp(
                        container = appContainer,
                        isInPipMode = isInPipState.value,
                        launchUri = launchUriState.value,
                        openActivePlayerTick = openActivePlayerTick.intValue
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            launchUriState.value = intent.data
        }
        if (intent.getBooleanExtra(AudioPlaybackService.EXTRA_OPEN_ACTIVE_PLAYER, false)) {
            openActivePlayerTick.intValue++
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerRootApp(
    container: PlayerAppContainer,
    isInPipMode: Boolean,
    launchUri: Uri?,
    openActivePlayerTick: Int
) {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(container.mediaRepository)
    )
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val lanViewModel: LanViewModel = viewModel(
        factory = LanViewModel.Factory(
            context = appContext,
            lanServerDao = container.database.lanServerDao(),
            discoveryManager = container.lanDiscoveryManager,
            browserRepository = container.lanBrowserRepository,
            mediaRepository = container.mediaRepository
        )
    )
    val playerViewModel: PlayerViewModel = viewModel(
        factory = PlayerViewModel.Factory(
            context = appContext,
            mediaRepository = container.mediaRepository,
            preferences = container.preferences,
            offlineSubtitleEngine = container.offlineSubtitleEngine,
            offlineTranslator = container.offlineVietnameseTranslator
        )
    )

    val playerUiState by playerViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(openActivePlayerTick) {
        if (openActivePlayerTick > 0 && playerUiState.currentVideo != null) {
            navController.navigate(AppRoute.Player) {
                launchSingleTop = true
            }
        }
    }

    var handledLaunchUri by remember { mutableStateOf<Uri?>(null) }
    if (launchUri != null && handledLaunchUri != launchUri) {
        handledLaunchUri = launchUri
        LaunchedEffect(launchUri) {
            runCatching {
                container.mediaRepository.importPickedVideos(listOf(launchUri))
                val resolvedMime = runCatching { appContext.contentResolver.getType(launchUri) }.getOrNull().orEmpty()
                val ext = launchUri.lastPathSegment
                    ?.substringAfterLast('.', "")
                    ?.uppercase(java.util.Locale.ROOT)
                    .orEmpty()
                val target = container.mediaRepository.getVideoByUri(launchUri.toString())
                    ?: VideoItemEntity(
                        uri = launchUri.toString(),
                        title = launchUri.lastPathSegment?.ifBlank { null } ?: "Media",
                        folderName = "Mở từ ngoài",
                        mimeType = resolvedMime,
                        extension = ext,
                        isAudio = MediaFormatDetector.isAudioMedia(mimeType = resolvedMime, extension = ext)
                    )
                playerViewModel.startPlayback(listOf(target), 0)
                navController.navigate(AppRoute.Player) {
                    launchSingleTop = true
                }
            }
        }
    }

    val openPlayer: (List<VideoItemEntity>, Int) -> Unit = { queue, startIndex ->
        playerViewModel.startPlayback(queue, startIndex)
        navController.navigate(AppRoute.Player) {
            launchSingleTop = true
        }
    }

    val libraryLabel = tr("Thư viện", "Library")
    val playlistsLabel = tr("Danh sách", "Playlists")
    val lanLabel = tr("Mạng LAN", "LAN")
    val settingsLabel = tr("Cài đặt", "Settings")

    val tabs = remember(libraryLabel, playlistsLabel, lanLabel, settingsLabel) {
        listOf(
            TopLevelTab(
                route = AppRoute.Library,
                label = libraryLabel,
                selectedIcon = Icons.Filled.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                tag = "tab_library"
            ),
            TopLevelTab(
                route = AppRoute.Playlists,
                label = playlistsLabel,
                selectedIcon = Icons.AutoMirrored.Filled.QueueMusic,
                unselectedIcon = Icons.AutoMirrored.Outlined.QueueMusic,
                tag = "tab_playlists"
            ),
            TopLevelTab(
                route = AppRoute.Lan,
                label = lanLabel,
                selectedIcon = Icons.Filled.Lan,
                unselectedIcon = Icons.Outlined.Lan,
                tag = "tab_lan"
            ),
            TopLevelTab(
                route = AppRoute.Settings,
                label = settingsLabel,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                tag = "tab_settings"
            )
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = backStackEntry?.destination?.route.orEmpty()
    val isPlayerRoute = currentRouteName.contains("Player")

    val showMiniPlayer = !isPlayerRoute &&
        !isInPipMode &&
        playerUiState.currentVideo != null &&
        playerUiState.isCurrentAudio

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp && !isPlayerRoute && !isInPipMode

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useNavRail && !isPlayerRoute && !isInPipMode) {
                    Column {
                        if (showMiniPlayer) {
                            MiniAudioPlayerBar(
                                uiState = playerUiState,
                                onOpenPlayer = {
                                    navController.navigate(AppRoute.Player) {
                                        launchSingleTop = true
                                    }
                                },
                                onTogglePlayPause = { playerViewModel.togglePlayPause() },
                                onNext = { playerViewModel.playNext() },
                                onClose = { playerViewModel.stopAndClearSession() }
                            )
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRouteName.contains(tab.route::class.simpleName ?: "")
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(AppRoute.Library) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRouteName.contains(tab.route::class.simpleName ?: "")
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(AppRoute.Library) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Library,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<AppRoute.Library> {
                            LibraryScreen(
                                viewModel = libraryViewModel,
                                onPlayVideos = openPlayer
                            )
                        }
                        composable<AppRoute.Playlists> {
                            PlaylistsScreen(
                                viewModel = libraryViewModel,
                                onPlayVideos = openPlayer
                            )
                        }
                        composable<AppRoute.Lan> {
                            LanScreen(
                                viewModel = lanViewModel,
                                onPlayVideos = openPlayer
                            )
                        }
                        composable<AppRoute.Settings> {
                            SettingsScreen(
                                preferences = container.preferences,
                                offlineSubtitleEngine = container.offlineSubtitleEngine,
                                offlineTranslator = container.offlineVietnameseTranslator
                            )
                        }
                        composable<AppRoute.Player> {
                            VideoPlayerScreen(
                                viewModel = playerViewModel,
                                isInPipMode = isInPipMode,
                                onBack = {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }
                    }

                    if (useNavRail && showMiniPlayer) {
                        MiniAudioPlayerBar(
                            uiState = playerUiState,
                            onOpenPlayer = {
                                navController.navigate(AppRoute.Player) {
                                    launchSingleTop = true
                                }
                            },
                            onTogglePlayPause = { playerViewModel.togglePlayPause() },
                            onNext = { playerViewModel.playNext() },
                            onClose = { playerViewModel.stopAndClearSession() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAudioPlayerBar(
    uiState: PlayerUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val track = uiState.currentVideo ?: return
    val progress = if (uiState.durationMs > 0L) {
        (uiState.currentPositionMs.toFloat() / uiState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val artFile = remember(track.thumbnailPath) {
        track.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }

    Surface(
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlayer)
            .testTag("mini_player_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    if (artFile != null) {
                        AsyncImage(
                            model = artFile,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            track.artist.takeIf { it.isNotBlank() },
                            track.extension.takeIf { it.isNotBlank() },
                            if (uiState.allowBackgroundAudio) tr("Nghe tắt màn hình: BẬT", "Screen-off: ON") else null
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mini_player_play_pause")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (uiState.isPlaying) tr("Tạm dừng", "Pause") else tr("Phát", "Play"),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (uiState.queue.size > 1) {
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("mini_player_next")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = tr("Bài tiếp", "Next track")
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mini_player_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("Đóng trình phát nhạc", "Stop music player")
                    )
                }
            }
        }
    }
}
