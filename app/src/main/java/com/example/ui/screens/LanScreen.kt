package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.LanProtocol
import com.example.data.local.VideoItemEntity
import com.example.ui.i18n.tr
import com.example.ui.viewmodel.LanViewModel
import com.example.util.Formatters
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanScreen(
    viewModel: LanViewModel,
    onPlayVideos: (List<VideoItemEntity>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showAddServerDialog by remember { mutableStateOf(false) }
    var showDirectUrlDialog by remember { mutableStateOf(false) }

    if (uiState.activeServer != null) {
        BackHandler { viewModel.navigateUp() }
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
                        text = uiState.activeServer?.name ?: tr("Mạng LAN & Stream", "LAN & Stream"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (uiState.activeServer != null) {
                        IconButton(onClick = { viewModel.navigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Quay lại", "Back"))
                        }
                    }
                },
                actions = {
                    if (uiState.activeServer == null) {
                        IconButton(
                            onClick = { showDirectUrlDialog = true },
                            modifier = Modifier.testTag("lan_direct_url_button")
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = tr("Mở URL trực tiếp", "Open direct URL"))
                        }
                        IconButton(
                            onClick = { showAddServerDialog = true },
                            modifier = Modifier.testTag("lan_add_server_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = tr("Thêm máy chủ LAN", "Add LAN server"))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.isDiscovering || uiState.isBrowsing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (uiState.errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uiState.errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearError() }) {
                            Text(tr("Đóng", "Close"))
                        }
                    }
                }
            }

            val copyState = uiState.copyState
            if (copyState.isCopying || copyState.completedMessage != null || copyState.errorMessage != null) {
                Surface(
                    color = when {
                        copyState.errorMessage != null -> MaterialTheme.colorScheme.errorContainer
                        copyState.completedMessage != null -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("lan_copy_status_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    imageVector = if (copyState.completedMessage != null) {
                                        Icons.Filled.CheckCircle
                                    } else {
                                        Icons.Filled.Download
                                    },
                                    contentDescription = null,
                                    tint = if (copyState.errorMessage != null) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        copyState.isCopying -> tr(
                                            "Đang sao chép: ${copyState.fileName}",
                                            "Copying to phone: ${copyState.fileName}"
                                        )
                                        copyState.errorMessage != null -> copyState.errorMessage
                                        else -> copyState.completedMessage.orEmpty()
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (copyState.isCopying) {
                                TextButton(
                                    onClick = { viewModel.cancelCopyToMobile() },
                                    modifier = Modifier.testTag("lan_copy_cancel_button")
                                ) {
                                    Text(tr("Hủy", "Cancel"))
                                }
                            } else {
                                IconButton(
                                    onClick = { viewModel.dismissCopyStatus() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("lan_copy_dismiss_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = tr("Đóng", "Dismiss"),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        if (copyState.isCopying) {
                            if (copyState.totalBytes > 0L) {
                                val fraction = (copyState.bytesCopied.toFloat() / copyState.totalBytes.toFloat())
                                    .coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "${Formatters.formatFileSize(copyState.bytesCopied)} / ${Formatters.formatFileSize(copyState.totalBytes)} (${(fraction * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = Formatters.formatFileSize(copyState.bytesCopied),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            val activeServer = uiState.activeServer
            if (activeServer != null) {
                // Remote Directory Browser
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(uiState.breadcrumbs) { idx, crumb ->
                        FilterChip(
                            selected = idx == uiState.breadcrumbs.lastIndex,
                            onClick = { viewModel.navigateToBreadcrumb(idx) },
                            label = { Text(crumb.label) }
                        )
                    }
                }

                if (uiState.entries.isEmpty() && !uiState.isBrowsing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr(
                                "Không có thư mục con, video hoặc tệp nhạc nào trong đường dẫn này.",
                                "No subfolders, videos, or music files found in this path."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.entries, key = { it.id }) { entry ->
                            Card(
                                onClick = {
                                    if (entry.isDirectory) {
                                        viewModel.openDirectory(entry)
                                    } else {
                                        scope.launch {
                                            val playable = viewModel.prepareVideoForPlayback(
                                                entry = entry,
                                                protocol = activeServer.protocol,
                                                serverName = activeServer.name
                                            )
                                            onPlayVideos(listOf(playable), 0)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when {
                                            entry.isDirectory -> Icons.Filled.Folder
                                            entry.isAudio -> Icons.Filled.MusicNote
                                            else -> Icons.Filled.Movie
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            entry.isDirectory -> MaterialTheme.colorScheme.secondary
                                            entry.isAudio -> MaterialTheme.colorScheme.tertiary
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!entry.isDirectory) {
                                            Text(
                                                text = "${entry.extension} • ${Formatters.formatFileSize(entry.sizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (!entry.isDirectory) {
                                        IconButton(
                                            onClick = { viewModel.copyEntryToMobile(entry) },
                                            enabled = !uiState.copyState.isCopying,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("lan_copy_${entry.name}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Download,
                                                contentDescription = tr("Sao chép về điện thoại", "Copy to phone"),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // LAN Discovery & Saved Servers Home
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(20.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_lan_cinema_banner_1795303303532),
                                contentDescription = tr("Mạng LAN Cinema", "LAN Cinema"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.25f),
                                                Color.Black.copy(alpha = 0.85f)
                                            )
                                        )
                                    )
                                    .padding(18.dp),
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = tr(
                                            "Phát video & nhạc từ SMB, DLNA, WebDAV & HTTP",
                                            "Stream video & music from SMB, DLNA, WebDAV & HTTP"
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { viewModel.startDiscovery() },
                                            enabled = !uiState.isDiscovering,
                                            modifier = Modifier.testTag("lan_scan_button")
                                        ) {
                                            Icon(Icons.Filled.Radar, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (uiState.isDiscovering) {
                                                    tr("Đang quét...", "Scanning...")
                                                } else {
                                                    tr("Quét mạng LAN", "Scan LAN")
                                                }
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showDirectUrlDialog = true }
                                        ) {
                                            Text(tr("Mở URL", "Open URL"), color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.discoveredDevices.isNotEmpty()) {
                        item {
                            Text(
                                text = tr(
                                    "Thiết bị tìm thấy trên Wi-Fi (${uiState.discoveredDevices.size})",
                                    "Devices Found on Wi-Fi (${uiState.discoveredDevices.size})"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(uiState.discoveredDevices, key = { it.id }) { dev ->
                            Card(
                                onClick = { viewModel.saveAndOpenDiscovered(dev) },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Lan,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${dev.protocol.name} • ${dev.host}:${dev.port}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(tr("Kết nối", "Connect"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr(
                                    "Máy chủ đã lưu (${uiState.savedServers.size})",
                                    "Saved Servers (${uiState.savedServers.size})"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { showAddServerDialog = true }) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("Thêm thủ công", "Add Manually"))
                            }
                        }
                    }

                    if (uiState.savedServers.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = tr(
                                        "Chưa lưu máy chủ nào. Nhấn \"Quét mạng LAN\" để tự động tìm PC/NAS chia sẻ DLNA, SMB, HTTP hoặc nhấn \"Thêm thủ công\" để nhập IP máy chủ.",
                                        "No saved servers yet. Tap \"Scan LAN\" to find shared PC/NAS servers (DLNA, SMB, HTTP) or tap \"Add Manually\" to enter a server IP."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(uiState.savedServers, key = { it.id }) { server ->
                            Card(
                                onClick = { viewModel.openServer(server) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Lan,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(server.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${server.protocol.name} • ${server.host}:${server.port}/${server.basePath.trimStart('/')}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteServer(server.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = tr("Xóa máy chủ", "Delete server"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddServerDialog) {
        var name by remember { mutableStateOf("") }
        var protocol by remember { mutableStateOf(LanProtocol.SMB) }
        var host by remember { mutableStateOf("") }
        var portText by remember { mutableStateOf("445") }
        var basePath by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddServerDialog = false },
            title = { Text(tr("Thêm máy chủ LAN", "Add LAN Server")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(LanProtocol.SMB, LanProtocol.HTTP, LanProtocol.WEBDAV)) { proto ->
                            FilterChip(
                                selected = protocol == proto,
                                onClick = {
                                    protocol = proto
                                    portText = when (proto) {
                                        LanProtocol.SMB -> "445"
                                        LanProtocol.HTTP -> "8080"
                                        LanProtocol.WEBDAV -> "5005"
                                        LanProtocol.DLNA -> "8200"
                                    }
                                },
                                label = { Text(proto.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(tr("Tên gợi nhớ", "Display Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("IP / Host (192.168.1.x)") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                            label = { Text(tr("Cổng", "Port")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = basePath,
                        onValueChange = { basePath = it },
                        label = {
                            Text(
                                if (protocol == LanProtocol.SMB) {
                                    tr("Tên Share (vd: Movies)", "Share name (e.g. Movies)")
                                } else {
                                    tr("Đường dẫn gốc (vd: /videos)", "Base path (e.g. /videos)")
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(tr("Tài khoản (để trống nếu Guest)", "Username (blank for Guest)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(tr("Mật khẩu", "Password")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = host.isNotBlank(),
                    onClick = {
                        viewModel.addManualServer(
                            name = name,
                            protocol = protocol,
                            host = host,
                            port = portText.toIntOrNull() ?: 445,
                            basePath = basePath,
                            username = username,
                            password = password
                        )
                        showAddServerDialog = false
                    }
                ) { Text(tr("Kết nối", "Connect")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddServerDialog = false }) { Text(tr("Hủy", "Cancel")) }
            }
        )
    }

    if (showDirectUrlDialog) {
        var url by remember { mutableStateOf("") }
        var title by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDirectUrlDialog = false },
            title = { Text(tr("Phát từ URL mạng LAN / Stream", "Play from LAN / Stream URL")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL (http://, rtsp://, smb://, .m3u8)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(tr("Tiêu đề (tùy chọn)", "Title (optional)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = url.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val playable = viewModel.prepareDirectUrlForPlayback(url, title)
                            showDirectUrlDialog = false
                            onPlayVideos(listOf(playable), 0)
                        }
                    }
                ) { Text(tr("Phát ngay", "Play Now")) }
            },
            dismissButton = {
                TextButton(onClick = { showDirectUrlDialog = false }) { Text(tr("Hủy", "Cancel")) }
            }
        )
    }
}
