package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.VideoItemEntity
import com.example.data.local.VideoSourceType
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.PlayerBrandMark
import com.example.ui.components.VideoActionSheet
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibrarySort
import com.example.ui.viewmodel.LibraryViewModel
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onPlayVideos: (List<VideoItemEntity>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showImportMenu by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var selectedVideoForSheet by remember { mutableStateOf<VideoItemEntity?>(null) }
    var videoForPlaylistDialog by remember { mutableStateOf<VideoItemEntity?>(null) }

    if (uiState.isSelectionMode) {
        BackHandler { viewModel.exitSelectionMode() }
    }

    // Zero-permission Android Photo Picker for videos
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importPickedVideos(uris)
    }

    // SAF OpenDocument for multi-format video/audio files (.mkv, .avi, .mp3, .flac, etc.)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importPickedVideos(uris)
    }

    val musicPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importPickedVideos(uris)
    }

    // SAF OpenDocumentTree to manage & auto-scan real device folders
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.addFolderTree(treeUri)
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val groupedFolders = remember(uiState.videos) {
        uiState.videos.groupBy { it.folderName }
            .entries
            .sortedBy { it.key.lowercase() }
            .toList()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (uiState.isSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { viewModel.exitSelectionMode() },
                            modifier = Modifier.testTag("selection_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = tr("Thoát chế độ chọn", "Exit selection mode"))
                        }
                    },
                    title = {
                        Text(
                            text = tr("Đã chọn ${uiState.selectedVideoIds.size}", "${uiState.selectedVideoIds.size} selected"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        val allSelected = uiState.videos.isNotEmpty() &&
                            uiState.selectedVideoIds.size == uiState.videos.size
                        IconButton(
                            onClick = {
                                if (allSelected) {
                                    viewModel.clearAllSelections()
                                } else {
                                    viewModel.selectAllVisible()
                                }
                            },
                            modifier = Modifier.testTag("selection_toggle_all_button")
                        ) {
                            Icon(
                                imageVector = if (allSelected) {
                                    Icons.Filled.CheckBox
                                } else {
                                    Icons.Filled.SelectAll
                                },
                                contentDescription = if (allSelected) tr("Bỏ chọn tất cả", "Deselect all") else tr("Chọn tất cả", "Select all")
                            )
                        }
                        IconButton(
                            enabled = uiState.selectedVideoIds.isNotEmpty(),
                            onClick = { showBatchDeleteDialog = true },
                            modifier = Modifier.testTag("selection_delete_button")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = tr("Xóa các video đã chọn", "Delete selected videos"),
                                tint = if (uiState.selectedVideoIds.isNotEmpty()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        if (showSearch) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::updateSearch,
                                placeholder = { Text(tr("Tìm video, bài nhạc, nghệ sĩ, định dạng...", "Search videos, music, artist, format...")) },
                                singleLine = true,
                                trailingIcon = {
                                    IconButton(onClick = {
                                        viewModel.updateSearch("")
                                        showSearch = false
                                    }) {
                                        Icon(Icons.Filled.Close, contentDescription = tr("Đóng tìm kiếm", "Close search"))
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("library_search_input")
                            )
                        } else {
                            PlayerBrandMark()
                        }
                    },
                    actions = {
                        if (!showSearch) {
                            IconButton(
                                onClick = { showSearch = true },
                                modifier = Modifier.testTag("library_search_button")
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = tr("Tìm kiếm", "Search"))
                            }
                        }

                        if (uiState.videos.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.enterSelectionMode() },
                                modifier = Modifier.testTag("library_select_mode_button")
                            ) {
                                Icon(
                                    Icons.Filled.Checklist,
                                    contentDescription = tr("Tích chọn nhiều video để xóa", "Select videos to delete")
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("library_sort_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = tr("Sắp xếp", "Sort"))
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                LibrarySort.entries.forEach { sort ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = sort.label(lang),
                                                fontWeight = if (sort == uiState.selectedSort) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sort == uiState.selectedSort) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        },
                                        onClick = {
                                            viewModel.selectSort(sort)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        if (uiState.folders.isNotEmpty()) {
                            IconButton(onClick = { viewModel.rescanFolders() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = tr("Quét lại thư mục", "Rescan folders"))
                            }
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                Box {
                    FloatingActionButton(
                        onClick = { showImportMenu = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("library_add_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = tr("Thêm video hoặc thư mục", "Add videos or folder"))
                    }
                    DropdownMenu(
                        expanded = showImportMenu,
                        onDismissRequest = { showImportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(tr("Chọn thư mục thực trên máy", "Pick Device Folder")) },
                            leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                            onClick = {
                                showImportMenu = false
                                folderPickerLauncher.launch(null)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Chọn tệp video & media đa định dạng", "Pick Multi-Format Media Files")) },
                            leadingIcon = { Icon(Icons.Filled.VideoFile, contentDescription = null) },
                            onClick = {
                                showImportMenu = false
                                filePickerLauncher.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Chọn tệp nhạc (MP3, FLAC, WAV...)", "Pick Music Files (MP3, FLAC, WAV...)")) },
                            leadingIcon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                            onClick = {
                                showImportMenu = false
                                musicPickerLauncher.launch(
                                    arrayOf("audio/*", "application/ogg", "application/flac", "application/x-flac")
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Chọn từ Thư viện ảnh/video", "Pick from Photo/Video Library")) },
                            leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
                            onClick = {
                                showImportMenu = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (uiState.isSelectionMode) {
                Surface(
                    tonalElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val allSelected = uiState.videos.isNotEmpty() &&
                                    uiState.selectedVideoIds.size == uiState.videos.size
                                if (allSelected) viewModel.clearAllSelections() else viewModel.selectAllVisible()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            val allSelected = uiState.videos.isNotEmpty() &&
                                uiState.selectedVideoIds.size == uiState.videos.size
                            Icon(
                                if (allSelected) Icons.Filled.CheckBoxOutlineBlank else Icons.Filled.CheckBox,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (allSelected) tr("Bỏ chọn hết", "Deselect All") else tr("Chọn tất cả", "Select All"))
                        }
                        Button(
                            enabled = uiState.selectedVideoIds.isNotEmpty(),
                            onClick = { showBatchDeleteDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bottom_batch_delete_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Xóa (${uiState.selectedVideoIds.size})", "Delete (${uiState.selectedVideoIds.size})"))
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 310.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Filter & Folder-View chips row
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = uiState.groupByFolder,
                                onClick = { viewModel.toggleGroupByFolder() },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(tr("Theo thư mục", "By Folder")) },
                                modifier = Modifier.testTag("toggle_group_by_folder")
                            )
                        }
                        items(LibraryFilter.entries) { filter ->
                            FilterChip(
                                selected = uiState.selectedFilter == filter,
                                onClick = { viewModel.selectFilter(filter) },
                                label = { Text(filter.label(lang)) },
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                // Granted device folder sources strip
                if (uiState.folders.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(uiState.folders, key = { it.treeUri }) { folder ->
                                AssistChip(
                                    onClick = { viewModel.rescanFolders() },
                                    label = { Text(folder.displayName) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = tr("Gỡ thư mục", "Remove folder"),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { viewModel.removeFolder(folder.treeUri) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Empty State OR Folder-Grouped Video List OR Flat Video List
                if (uiState.videos.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyLibraryCard(
                            onAddFolder = { folderPickerLauncher.launch(null) },
                            onPickMultiFormat = {
                                filePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onPickMusic = {
                                musicPickerLauncher.launch(
                                    arrayOf("audio/*", "application/ogg", "application/flac", "application/x-flac")
                                )
                            },
                            onPickPhotoPicker = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                    }
                } else if (uiState.groupByFolder) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr(
                                    "Thư mục trên thiết bị (${groupedFolders.size})",
                                    "Device Folders (${groupedFolders.size})"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr("${uiState.videos.size} mục", "${uiState.videos.size} items"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    groupedFolders.forEach { (folderName, folderVideos) ->
                        val isCollapsed = folderName in uiState.collapsedFolders
                        val totalSizeBytes = folderVideos.sumOf { it.sizeBytes }
                        val selectedInFolderCount = folderVideos.count { it.id in uiState.selectedVideoIds }
                        val folderTriState = when {
                            selectedInFolderCount == 0 -> ToggleableState.Off
                            selectedInFolderCount == folderVideos.size -> ToggleableState.On
                            else -> ToggleableState.Indeterminate
                        }

                        item(
                            key = "folder_header_$folderName",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { viewModel.toggleFolderExpanded(folderName) }
                                    .testTag("folder_header_$folderName")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (uiState.isSelectionMode) {
                                        TriStateCheckbox(
                                            state = folderTriState,
                                            onClick = { viewModel.toggleFolderSelection(folderName) },
                                            modifier = Modifier.testTag("folder_checkbox_$folderName")
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folderName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = tr(
                                                "${folderVideos.size} video • ${Formatters.formatFileSize(totalSizeBytes)}",
                                                "${folderVideos.size} videos • ${Formatters.formatFileSize(totalSizeBytes)}"
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Icon(
                                        imageVector = if (isCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                        contentDescription = if (isCollapsed) tr("Mở rộng thư mục", "Expand folder") else tr("Thu gọn thư mục", "Collapse folder"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (!isCollapsed) {
                            itemsIndexed(
                                items = folderVideos,
                                key = { _, v -> "folder_${folderName}_${v.id}" }
                            ) { indexInFolder, video ->
                                VideoLibraryCard(
                                    video = video,
                                    isSelectionMode = uiState.isSelectionMode,
                                    isSelected = video.id in uiState.selectedVideoIds,
                                    onClick = {
                                        if (uiState.isSelectionMode) {
                                            viewModel.toggleVideoSelection(video.id)
                                        } else {
                                            onPlayVideos(folderVideos, indexInFolder)
                                        }
                                    },
                                    onLongClick = {
                                        viewModel.enterSelectionMode(video.id)
                                    },
                                    onCheckedChange = {
                                        viewModel.toggleVideoSelection(video.id)
                                    },
                                    onMoreClick = { selectedVideoForSheet = video },
                                    onFavoriteClick = { viewModel.toggleFavorite(video) }
                                )
                            }
                        }
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr("Tất cả tệp (${uiState.videos.size})", "Media Files (${uiState.videos.size})"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = uiState.selectedSort.label(lang),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    itemsIndexed(uiState.videos, key = { _, v -> v.id }) { index, video ->
                        VideoLibraryCard(
                            video = video,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = video.id in uiState.selectedVideoIds,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleVideoSelection(video.id)
                                } else {
                                    onPlayVideos(uiState.videos, index)
                                }
                            },
                            onLongClick = { viewModel.enterSelectionMode(video.id) },
                            onCheckedChange = { viewModel.toggleVideoSelection(video.id) },
                            onMoreClick = { selectedVideoForSheet = video },
                            onFavoriteClick = { viewModel.toggleFavorite(video) }
                        )
                    }
                }
            }
        }
    }

    selectedVideoForSheet?.let { video ->
        VideoActionSheet(
            video = video,
            onDismiss = { selectedVideoForSheet = null },
            onPlay = {
                val idx = uiState.videos.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
                onPlayVideos(uiState.videos, idx)
            },
            onToggleFavorite = { viewModel.toggleFavorite(video) },
            onAddToPlaylist = { videoForPlaylistDialog = video },
            onRename = { newTitle -> viewModel.renameVideo(video, newTitle) },
            onDelete = { deleteStorage -> viewModel.deleteVideo(video, deleteStorage) }
        )
    }

    videoForPlaylistDialog?.let { video ->
        AddToPlaylistDialog(
            playlists = uiState.playlists,
            onDismiss = { videoForPlaylistDialog = null },
            onSelectPlaylist = { playlistId ->
                viewModel.addVideoToPlaylist(playlistId, video.id)
            },
            onCreateAndAdd = { name ->
                viewModel.createPlaylist(name, initialVideoId = video.id)
            }
        )
    }

    if (showBatchDeleteDialog) {
        var deleteFromDisk by remember { mutableStateOf(false) }
        val selectedCount = uiState.selectedVideoIds.size
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text(tr("Xóa $selectedCount video đã chọn?", "Delete $selectedCount selected videos?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "Các video được tích chọn sẽ bị gỡ khỏi thư viện Player.",
                            "The selected videos will be removed from Player library."
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteFromDisk = !deleteFromDisk }
                    ) {
                        Checkbox(checked = deleteFromDisk, onCheckedChange = { deleteFromDisk = it })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            tr(
                                "Xóa luôn tệp gốc trên bộ nhớ thiết bị (nếu được cấp quyền)",
                                "Also delete original files from device storage (if permitted)"
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        viewModel.deleteSelectedVideos(deleteFromDisk)
                        showBatchDeleteDialog = false
                    }
                ) { Text(tr("Xóa ($selectedCount)", "Delete ($selectedCount)")) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) { Text(tr("Hủy", "Cancel")) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoLibraryCard(
    video: VideoItemEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCheckedChange: () -> Unit,
    onMoreClick: () -> Unit,
    onFavoriteClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 0.75.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("video_card_${video.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onCheckedChange() },
                    modifier = Modifier.testTag("video_checkbox_${video.id}")
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            VideoThumbnailBox(
                video = video,
                modifier = Modifier.width(128.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (video.isAudio && video.artist.isNotBlank()) {
                        "${video.artist} • ${video.folderName}"
                    } else {
                        video.folderName
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Formatters.formatFileSize(video.sizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (video.isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = tr("Yêu thích", "Favorite"),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onFavoriteClick() }
                        )
                    }
                }
            }
            if (!isSelectionMode) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_more_${video.id}")
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = tr("Tùy chọn video", "Video options"))
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    onAddFolder: () -> Unit,
    onPickMultiFormat: () -> Unit,
    onPickMusic: () -> Unit,
    onPickPhotoPicker: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }

            Text(
                text = tr("Thư viện Video & Nhạc", "Video & Music Library"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tr(
                    "Chọn thư mục trên thiết bị hoặc mở tệp video, nhạc mọi định dạng để phát và quản lý.",
                    "Pick a device folder or open video and music files in any format to play and manage."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onAddFolder,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_scan_folder_button")
            ) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(tr("Chọn thư mục thực trên máy", "Pick Device Folder"))
            }

            OutlinedButton(
                onClick = onPickMusic,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_pick_music_button")
            ) {
                Icon(Icons.Filled.LibraryMusic, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(tr("Chọn tệp nhạc (MP3, FLAC, WAV, AAC...)", "Pick Music Files (MP3, FLAC, WAV, AAC...)"))
            }

            OutlinedButton(
                onClick = onPickMultiFormat,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_pick_file_button")
            ) {
                Icon(Icons.Filled.VideoFile, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(tr("Chọn tệp video & media (MKV, MP4, AVI...)", "Pick Media Files (MKV, MP4, AVI...)"))
            }

            OutlinedButton(
                onClick = onPickPhotoPicker,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_photo_picker_button")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(tr("Chọn nhanh từ Bộ sưu tập", "Quick Pick from Gallery"))
            }
        }
    }
}
