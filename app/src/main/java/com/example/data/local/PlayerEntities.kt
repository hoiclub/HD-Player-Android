package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class VideoSourceType {
    LOCAL,
    LAN_SMB,
    LAN_HTTP,
    LAN_DLNA
}

@Entity(
    tableName = "videos",
    indices = [Index(value = ["uri"], unique = true)]
)
data class VideoItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val title: String,
    val folderName: String,
    val folderTreeUri: String? = null,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "video/*",
    val extension: String = "MP4",
    val sourceType: VideoSourceType = VideoSourceType.LOCAL,
    val thumbnailPath: String? = null,
    val lastPositionMs: Long = 0L,
    val isFavorite: Boolean = false,
    val subtitleUri: String? = null,
    val isAudio: Boolean = false,
    val artist: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L
)

@Entity(tableName = "folder_sources")
data class FolderSourceEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = VideoItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["videoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("videoId")]
)
data class PlaylistEntryEntity(
    val playlistId: Long,
    val videoId: Long,
    val sortOrder: Int,
    val addedAt: Long = System.currentTimeMillis()
)

enum class LanProtocol {
    SMB,
    HTTP,
    WEBDAV,
    DLNA
}

@Entity(tableName = "lan_servers")
data class LanServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val protocol: LanProtocol,
    val host: String,
    val port: Int,
    val basePath: String = "",
    val username: String = "",
    val password: String = "",
    val controlUrl: String = "",
    val lastConnectedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val description: String,
    val createdAt: Long,
    val videoCount: Int
)

data class SubtitleCue(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String? = null,
    val isLiveAi: Boolean = false
)

@Entity(
    tableName = "cached_subtitles",
    indices = [Index("videoUri")]
)
data class CachedSubtitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoUri: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

