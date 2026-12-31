package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.PlaylistWithCount
import com.example.data.local.VideoItemEntity
import com.example.data.local.VideoSourceType
import com.example.ui.i18n.tr
import com.example.util.Formatters
import java.io.File

@Composable
fun PlayerBrandMark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = tr("Biểu tượng HD Player", "HD Player logo"),
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = "HD Player",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun VideoThumbnailBox(
    video: VideoItemEntity,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(if (compact) 8.dp else 14.dp))
            .background(
                if (video.isAudio) {
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        )
                    )
                }
            )
    ) {
        val thumbFile = video.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
        if (thumbFile != null) {
            AsyncImage(
                model = thumbFile,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        video.isAudio -> Icons.Filled.MusicNote
                        video.sourceType == VideoSourceType.LOCAL -> Icons.Filled.Movie
                        else -> Icons.Filled.Lan
                    },
                    contentDescription = null,
                    tint = if (video.isAudio) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.size(if (compact) 20.dp else 36.dp)
                )
            }
        }

        if (!compact) {
            // Format badge (top-left)
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = when {
                        video.sourceType != VideoSourceType.LOCAL && video.isAudio -> "LAN ♫ • ${video.extension}"
                        video.sourceType != VideoSourceType.LOCAL -> "LAN • ${video.extension}"
                        video.isAudio -> "♫ ${video.extension}"
                        else -> video.extension
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        video.sourceType != VideoSourceType.LOCAL -> MaterialTheme.colorScheme.secondary
                        video.isAudio -> Color(0xFF67E8F9)
                        else -> Color.White
                    },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            // Resolution badge (top-right, video only)
            val res = if (video.isAudio) "" else Formatters.formatResolution(video.width, video.height)
            if (res.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = res,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Duration pill (bottom-right)
            if (video.durationMs > 0L) {
                Surface(
                    color = Color.Black.copy(alpha = 0.76f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = Formatters.formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Resume progress bar
        if (video.durationMs > 0L && video.lastPositionMs > 1000L) {
            val progress = (video.lastPositionMs.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(if (compact) 2.dp else 3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.25f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoActionSheet(
    video: VideoItemEntity,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: (Boolean) -> Unit
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            Text(
                text = "${video.extension} • ${Formatters.formatFileSize(video.sizeBytes)} • ${video.folderName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()

            ListItem(
                headlineContent = { Text(tr("Phát ngay", "Play now")) },
                leadingContent = {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onPlay()
                    }
                    .testTag("sheet_play_video")
            )

            ListItem(
                headlineContent = { Text(tr("Thêm vào danh sách phát", "Add to playlist")) },
                leadingContent = {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onAddToPlaylist()
                    }
                    .testTag("sheet_add_to_playlist")
            )

            ListItem(
                headlineContent = {
                    Text(
                        if (video.isFavorite) {
                            tr("Bỏ khỏi Yêu thích", "Remove from Favorites")
                        } else {
                            tr("Thêm vào Yêu thích", "Add to Favorites")
                        }
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = if (video.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = null,
                        tint = if (video.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                },
                modifier = Modifier.clickable {
                    onToggleFavorite()
                    onDismiss()
                }
            )

            ListItem(
                headlineContent = {
                    Text(
                        if (video.isAudio) tr("Đổi tên bài nhạc", "Rename track") else tr("Đổi tên video", "Rename video")
                    )
                },
                leadingContent = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                modifier = Modifier.clickable { showRenameDialog = true }
            )

            ListItem(
                headlineContent = { Text(tr("Thông tin tệp", "File details")) },
                leadingContent = { Icon(Icons.Filled.Info, contentDescription = null) },
                modifier = Modifier.clickable { showInfoDialog = true }
            )

            ListItem(
                headlineContent = {
                    Text(
                        if (video.isAudio) tr("Xóa bài nhạc", "Delete track") else tr("Xóa video", "Delete video"),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingContent = {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { showDeleteDialog = true }
            )
        }
    }

    if (showRenameDialog) {
        var newName by remember { mutableStateOf(video.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = {
                Text(
                    if (video.isAudio) tr("Đổi tên bài nhạc", "Rename track") else tr("Đổi tên video", "Rename video")
                )
            },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(tr("Tên mới", "New name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRename(newName)
                        showRenameDialog = false
                        onDismiss()
                    }
                ) { Text(tr("Lưu", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(tr("Hủy", "Cancel")) }
            }
        )
    }

    if (showDeleteDialog) {
        var deleteFromDisk by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(tr("Xóa video?", "Delete video?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "Bạn muốn gỡ \"${video.title}\" khỏi thư viện Player?",
                            "Remove \"${video.title}\" from Player library?"
                        )
                    )
                    if (video.sourceType == VideoSourceType.LOCAL) {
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
                                    "Xóa luôn tệp gốc trên bộ nhớ máy (nếu được cấp quyền)",
                                    "Also delete original file from device storage (if permitted)"
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(deleteFromDisk)
                        showDeleteDialog = false
                        onDismiss()
                    }
                ) { Text(tr("Xóa", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(tr("Hủy", "Cancel")) }
            }
        )
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = {
                Text(
                    if (video.isAudio) tr("Chi tiết tệp nhạc", "Audio File Details") else tr("Chi tiết tệp video", "Video File Details")
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow(tr("Tên:", "Name:"), video.title)
                    if (video.artist.isNotBlank()) {
                        InfoRow(tr("Nghệ sĩ:", "Artist:"), video.artist)
                    }
                    InfoRow(tr("Định dạng:", "Format:"), "${video.extension} (${video.mimeType})")
                    if (!video.isAudio) {
                        InfoRow(
                            tr("Độ phân giải:", "Resolution:"),
                            if (video.width > 0 && video.height > 0) "${video.width} × ${video.height}" else tr("Không rõ", "Unknown")
                        )
                    }
                    InfoRow(tr("Thời lượng:", "Duration:"), Formatters.formatDuration(video.durationMs))
                    InfoRow(tr("Dung lượng:", "Size:"), Formatters.formatFileSize(video.sizeBytes))
                    InfoRow(tr("Nguồn:", "Source:"), video.folderName)
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text(tr("Đóng", "Close")) }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(100.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistWithCount>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var newPlaylistName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Thêm vào danh sách phát", "Add to Playlist")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (playlists.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectPlaylist(pl.id)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(pl.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    tr("${pl.videoCount} video", "${pl.videoCount} videos"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text(tr("Hoặc tạo danh sách mới", "Or create a new playlist")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = newPlaylistName.isNotBlank(),
                onClick = {
                    onCreateAndAdd(newPlaylistName)
                    onDismiss()
                }
            ) {
                Text(tr("Tạo & Thêm", "Create & Add"))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(tr("Đóng", "Close"))
            }
        }
    )
}
