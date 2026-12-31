package com.example.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.CachedSubtitleDao
import com.example.data.local.CachedSubtitleEntity
import com.example.data.local.FolderSourceDao
import com.example.data.local.FolderSourceEntity
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistEntryEntity
import com.example.data.local.PlaylistWithCount
import com.example.data.local.SubtitleCue
import com.example.data.local.VideoDao
import com.example.data.local.VideoItemEntity
import com.example.data.local.VideoSourceType
import com.example.player.format.EXPANDED_MEDIA_EXTENSIONS
import com.example.player.format.MediaFormatDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

private const val TAG = "MediaLibraryRepo"

val SUPPORTED_MEDIA_EXTENSIONS = EXPANDED_MEDIA_EXTENSIONS
val SUPPORTED_VIDEO_EXTENSIONS = EXPANDED_MEDIA_EXTENSIONS

class MediaLibraryRepository(
    private val context: Context,
    private val videoDao: VideoDao,
    private val folderSourceDao: FolderSourceDao,
    private val playlistDao: PlaylistDao,
    private val cachedSubtitleDao: CachedSubtitleDao
) {
    val allVideos: Flow<List<VideoItemEntity>> = videoDao.observeAllVideos()
    val favoriteVideos: Flow<List<VideoItemEntity>> = videoDao.observeFavoriteVideos()
    val recentVideos: Flow<List<VideoItemEntity>> = videoDao.observeRecentVideos()
    val folders: Flow<List<FolderSourceEntity>> = folderSourceDao.observeFolders()
    val playlists: Flow<List<PlaylistWithCount>> = playlistDao.observePlaylistsWithCount()

    fun observePlaylistVideos(playlistId: Long): Flow<List<VideoItemEntity>> =
        playlistDao.observeVideosInPlaylist(playlistId)

    suspend fun getVideoById(id: Long): VideoItemEntity? = videoDao.getVideoById(id)

    suspend fun getVideoByUri(uri: String): VideoItemEntity? = videoDao.getVideoByUri(uri)

    suspend fun importPickedVideos(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (uri in uris) {
            tryPersistPermission(uri)
            val realFolder = resolveDeviceFolderName(uri)
            val entity = extractVideoMetadata(
                uri = uri,
                folderName = realFolder,
                treeUri = null,
                requirePlayableCheck = true
            )
            if (entity != null) {
                val existing = videoDao.getVideoByUri(entity.uri)
                if (existing == null) {
                    videoDao.insertIgnore(entity)
                } else {
                    videoDao.update(
                        existing.copy(
                            title = entity.title,
                            mimeType = if (entity.mimeType != "video/*" && entity.mimeType != "audio/*") entity.mimeType else existing.mimeType,
                            extension = entity.extension,
                            durationMs = if (entity.durationMs > 0) entity.durationMs else existing.durationMs,
                            sizeBytes = if (entity.sizeBytes > 0) entity.sizeBytes else existing.sizeBytes,
                            width = if (entity.width > 0) entity.width else existing.width,
                            height = if (entity.height > 0) entity.height else existing.height,
                            isAudio = entity.isAudio || existing.isAudio,
                            artist = entity.artist.ifBlank { existing.artist },
                            thumbnailPath = entity.thumbnailPath ?: existing.thumbnailPath
                        )
                    )
                }
                count++
            }
        }
        count
    }

    suspend fun importOrSaveExternalVideo(
        uri: String,
        title: String,
        sourceType: VideoSourceType,
        folderName: String,
        extension: String,
        isAudio: Boolean = false,
        artist: String = ""
    ): VideoItemEntity = withContext(Dispatchers.IO) {
        val existing = videoDao.getVideoByUri(uri)
        if (existing != null) {
            return@withContext existing
        }
        val detectedAudio = isAudio || MediaFormatDetector.isAudioMedia(extension = extension)
        val entity = VideoItemEntity(
            uri = uri,
            title = title,
            folderName = folderName,
            extension = extension.uppercase(Locale.ROOT),
            mimeType = if (detectedAudio) "audio/*" else "video/*",
            sourceType = sourceType,
            isAudio = detectedAudio,
            artist = artist
        )
        val newId = videoDao.upsert(entity)
        videoDao.getVideoById(newId) ?: entity.copy(id = newId)
    }

    suspend fun addAndScanFolder(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to persist tree permission for $treeUri", e)
            }
        }

        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return@withContext 0
        val folderDisplayName = runCatching { rootDoc.name }.getOrNull() ?: "Thư mục máy"
        folderSourceDao.insert(FolderSourceEntity(treeUri = treeUri.toString(), displayName = folderDisplayName))
        scanDocumentTree(rootDoc, treeUri.toString(), folderDisplayName)
    }

    suspend fun rescanAllFolders(): Int = withContext(Dispatchers.IO) {
        var total = 0
        val sources = runCatching { folderSourceDao.getAllFolders() }.getOrElse { emptyList() }
        for (source in sources) {
            runCatching {
                val treeUri = Uri.parse(source.treeUri)
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (rootDoc != null && rootDoc.exists()) {
                    total += scanDocumentTree(rootDoc, source.treeUri, source.displayName)
                }
            }.onFailure { err ->
                Log.w(TAG, "Skipping inaccessible folder source ${source.treeUri}: ${err.message}")
            }
        }
        total
    }

    suspend fun removeFolderSource(treeUri: String) = withContext(Dispatchers.IO) {
        folderSourceDao.delete(treeUri)
        videoDao.deleteMissingInFolder(treeUri, emptyList())
    }

    private suspend fun scanDocumentTree(
        rootDoc: DocumentFile,
        treeUriString: String,
        rootFolderName: String
    ): Int {
        val foundUris = mutableListOf<String>()
        var imported = 0

        suspend fun walk(dir: DocumentFile, currentFolderName: String) {
            val children = runCatching { dir.listFiles() }.getOrElse { emptyArray() }
            val subtitleDocs = children.filter { it.isFile && isSubtitleDocument(it) }
            for (child in children) {
                if (child.isDirectory) {
                    walk(child, child.name ?: currentFolderName)
                } else if (child.isFile && isVideoDocument(child)) {
                    val uriStr = child.uri.toString()
                    foundUris.add(uriStr)
                    val matchedSubUri = findMatchingSubtitleUri(child.name, subtitleDocs)
                    val existing = videoDao.getVideoByUri(uriStr)
                    if (existing == null) {
                        val entity = extractVideoMetadata(
                            uri = child.uri,
                            folderName = currentFolderName,
                            treeUri = treeUriString,
                            fallbackName = child.name,
                            fallbackSize = child.length(),
                            fallbackMime = child.type
                        )?.let { base ->
                            if (matchedSubUri != null) base.copy(subtitleUri = matchedSubUri) else base
                        }
                        if (entity != null) {
                            videoDao.insertIgnore(entity)
                            imported++
                        }
                    } else {
                        var updated = existing
                        var changed = false
                        if (existing.thumbnailPath == null) {
                            val thumb = generateThumbnail(child.uri, uriStr.hashCode().toString())
                            if (thumb != null) {
                                updated = updated.copy(thumbnailPath = thumb)
                                changed = true
                            }
                        }
                        if (existing.subtitleUri.isNullOrBlank() && matchedSubUri != null) {
                            updated = updated.copy(subtitleUri = matchedSubUri)
                            changed = true
                        }
                        if (changed) {
                            videoDao.update(updated)
                        }
                    }
                }
            }
        }

        walk(rootDoc, rootFolderName)
        if (foundUris.isNotEmpty()) {
            videoDao.deleteMissingInFolder(treeUriString, foundUris)
        }
        return imported
    }

    private fun isVideoDocument(doc: DocumentFile): Boolean {
        if (MediaFormatDetector.isKnownMediaMime(doc.type)) return true
        val name = doc.name.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (MediaFormatDetector.isSupportedExtension(ext)) return true
        if (MediaFormatDetector.isKnownNonMediaDocumentExtension(ext)) return false
        val isGenericCandidate = doc.type.isNullOrBlank() ||
            doc.type.equals("application/octet-stream", ignoreCase = true) ||
            ext.isBlank() ||
            ext in setOf("bin", "dat", "tmp", "raw", "file", "stream")
        if (isGenericCandidate && doc.length() > 512L) {
            return MediaFormatDetector.sniffUri(context, doc.uri.toString()).isDetected
        }
        return false
    }

    private fun isSubtitleDocument(doc: DocumentFile): Boolean {
        val name = doc.name.orEmpty().lowercase(Locale.ROOT)
        return name.endsWith(".srt") || name.endsWith(".vtt")
    }

    private fun findMatchingSubtitleUri(
        videoFileName: String?,
        subtitleDocs: List<DocumentFile>
    ): String? {
        if (videoFileName.isNullOrBlank() || subtitleDocs.isEmpty()) return null
        val videoBase = videoFileName.substringBeforeLast('.').lowercase(Locale.ROOT)
        if (videoBase.isBlank()) return null
        val exactOrLangMatch = subtitleDocs.firstOrNull { sub ->
            val subName = sub.name.orEmpty().lowercase(Locale.ROOT)
            val subBase = subName.substringBeforeLast('.')
            subBase == videoBase || subBase.startsWith("$videoBase.")
        }
        return exactOrLangMatch?.uri?.toString()
    }

    private fun tryPersistPermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Photo Picker URIs may not need or allow persistable permissions.
        }
    }

    private fun extractVideoMetadata(
        uri: Uri,
        folderName: String,
        treeUri: String?,
        fallbackName: String? = null,
        fallbackSize: Long = 0L,
        fallbackMime: String? = null,
        requirePlayableCheck: Boolean = false
    ): VideoItemEntity? {
        val cr: ContentResolver = context.contentResolver
        var displayName = fallbackName
        var sizeBytes = fallbackSize

        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && displayName.isNullOrBlank()) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && sizeBytes <= 0L) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val cleanName = displayName?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "Media"
        val rawExt = cleanName.substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
            .takeIf { cleanName.contains('.') && it.length in 1..8 }
            .orEmpty()
        val rawMime = fallbackMime ?: runCatching { cr.getType(uri) }.getOrNull() ?: ""
        val detected = MediaFormatDetector.sniffUri(context, uri.toString())

        var durationMs = 0L
        var width = 0
        var height = 0
        var artist = ""
        var hasVideoTrack = false
        var hasAudioTrack = false
        var embeddedArtBytes: ByteArray? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?.ifBlank { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim().orEmpty() }
                .orEmpty()
            hasVideoTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                ?.equals("yes", ignoreCase = true) == true
            hasAudioTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) == true
            embeddedArtBytes = runCatching { retriever.embeddedPicture }.getOrNull()
        } catch (e: Exception) {
            Log.w(TAG, "Metadata extraction partial/failed for $uri: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }

        val isAudio = MediaFormatDetector.isAudioMedia(rawExt, rawMime, detected) ||
            (!hasVideoTrack && width == 0 && height == 0 && (hasAudioTrack || embeddedArtBytes != null))

        val mime = when {
            detected.isDetected && (rawMime.isBlank() || rawMime == "video/*" || rawMime == "audio/*" || rawMime == "application/octet-stream") ->
                detected.format.mimeType
            rawMime.isNotBlank() -> rawMime
            isAudio -> "audio/*"
            else -> "video/*"
        }

        val ext = when {
            rawExt.isBlank() || rawExt in setOf("bin", "dat", "tmp", "raw", "file") ->
                if (detected.isDetected) detected.format.extensionLabel else if (isAudio) "AUDIO" else "VIDEO"
            else -> rawExt.uppercase(Locale.ROOT)
        }
        val title = if (cleanName.contains('.')) {
            cleanName.substringBeforeLast('.').ifBlank { cleanName }
        } else {
            cleanName
        }

        if (requirePlayableCheck) {
            val isExplicitlyNonMedia = MediaFormatDetector.isKnownNonMediaDocumentExtension(rawExt) &&
                !MediaFormatDetector.isKnownMediaMime(rawMime) &&
                !detected.isDetected
            if (isExplicitlyNonMedia) {
                return null
            }
        }

        val thumbPath = if (isAudio) {
            saveEmbeddedAlbumArt(embeddedArtBytes, uri.toString().hashCode().toString())
        } else {
            generateThumbnail(uri, uri.toString().hashCode().toString())
        }

        return VideoItemEntity(
            uri = uri.toString(),
            title = title,
            folderName = folderName,
            folderTreeUri = treeUri,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            mimeType = mime,
            extension = ext,
            sourceType = VideoSourceType.LOCAL,
            thumbnailPath = thumbPath,
            isAudio = isAudio,
            artist = artist
        )
    }

    private fun saveEmbeddedAlbumArt(artBytes: ByteArray?, key: String): String? {
        if (artBytes == null || artBytes.isEmpty()) return null
        val thumbDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
        val outFile = File(thumbDir, "art_$key.jpg")
        if (outFile.exists() && outFile.length() > 0L) return outFile.absolutePath
        return runCatching {
            val decoded = android.graphics.BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)
                ?: return null
            val scaled = scaleBitmap(decoded, 480)
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    private fun generateThumbnail(uri: Uri, key: String): String? {
        val thumbDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
        val outFile = File(thumbDir, "thumb_$key.jpg")
        if (outFile.exists() && outFile.length() > 0L) return outFile.absolutePath

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bitmap = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (bitmap != null) {
                val scaled = scaleBitmap(bitmap, 480)
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                }
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()
                outFile.absolutePath
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail generation skipped for $uri: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleBitmap(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
    }

    suspend fun toggleFavorite(video: VideoItemEntity) {
        videoDao.setFavorite(video.id, !video.isFavorite)
    }

    suspend fun renameVideo(video: VideoItemEntity, newTitle: String): Boolean = withContext(Dispatchers.IO) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return@withContext false
        if (video.sourceType == VideoSourceType.LOCAL) {
            runCatching {
                val uri = Uri.parse(video.uri)
                val ext = video.extension.lowercase(Locale.ROOT)
                val fileName = if (trimmed.contains('.')) trimmed else "$trimmed.$ext"
                DocumentsContract.renameDocument(context.contentResolver, uri, fileName)
            }
        }
        videoDao.updateTitle(video.id, trimmed)
        true
    }

    suspend fun deleteVideo(video: VideoItemEntity, deleteFromStorage: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (deleteFromStorage && video.sourceType == VideoSourceType.LOCAL) {
            runCatching {
                val uri = Uri.parse(video.uri)
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            }
        }
        video.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        cachedSubtitleDao.deleteCuesForVideo(video.uri)
        videoDao.deleteById(video.id)
        true
    }

    suspend fun deleteVideos(videos: List<VideoItemEntity>, deleteFromStorage: Boolean): Int =
        withContext(Dispatchers.IO) {
            var deletedCount = 0
            for (video in videos) {
                if (deleteVideo(video, deleteFromStorage)) {
                    deletedCount++
                }
            }
            deletedCount
        }

    private fun resolveDeviceFolderName(uri: Uri): String {
        // 1. Try MediaStore BUCKET_DISPLAY_NAME / RELATIVE_PATH
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf("bucket_display_name", "relative_path"),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val bucketIdx = cursor.getColumnIndex("bucket_display_name")
                    if (bucketIdx >= 0) {
                        val bucket = cursor.getString(bucketIdx)?.trim()
                        if (!bucket.isNullOrBlank()) return bucket
                    }
                    val relIdx = cursor.getColumnIndex("relative_path")
                    if (relIdx >= 0) {
                        val rel = cursor.getString(relIdx)?.trim('/')?.substringAfterLast('/')
                        if (!rel.isNullOrBlank()) return rel
                    }
                }
            }
        }

        // 2. Try DocumentsContract documentId (e.g., "primary:Movies/Trailers/video.mp4" -> "Trailers")
        runCatching {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                val docId = DocumentsContract.getDocumentId(uri)
                val afterColon = docId.substringAfter(':', "")
                if (afterColon.contains('/')) {
                    val parent = afterColon.substringBeforeLast('/').substringAfterLast('/')
                    if (parent.isNotBlank()) return parent
                }
            }
        }

        return "Bộ nhớ máy"
    }

    suspend fun savePlaybackProgress(videoId: Long, positionMs: Long) {
        if (videoId > 0) {
            videoDao.updateProgress(videoId, positionMs.coerceAtLeast(0L), System.currentTimeMillis())
        }
    }

    suspend fun saveExternalSubtitleUri(videoId: Long, subtitleUri: String?) {
        if (videoId > 0) {
            videoDao.updateSubtitleUri(videoId, subtitleUri)
        }
    }

    suspend fun getCachedSubtitles(videoUri: String): List<SubtitleCue> = withContext(Dispatchers.IO) {
        cachedSubtitleDao.getCuesForVideo(videoUri).map { entity ->
            SubtitleCue(
                id = "cached_${entity.id}",
                startMs = entity.startMs,
                endMs = entity.endMs,
                text = entity.text,
                translatedText = entity.translatedText,
                isLiveAi = false
            )
        }
    }

    suspend fun saveCachedSubtitle(videoUri: String, cue: SubtitleCue) = withContext(Dispatchers.IO) {
        if (cue.text.isBlank()) return@withContext
        cachedSubtitleDao.insertCue(
            CachedSubtitleEntity(
                videoUri = videoUri,
                startMs = cue.startMs,
                endMs = cue.endMs,
                text = cue.text,
                translatedText = cue.translatedText
            )
        )
    }

    suspend fun clearCachedSubtitles(videoUri: String) = withContext(Dispatchers.IO) {
        cachedSubtitleDao.deleteCuesForVideo(videoUri)
    }

    suspend fun createPlaylist(name: String, description: String = ""): Long {
        return playlistDao.insertPlaylist(
            PlaylistEntity(name = name.trim(), description = description.trim())
        )
    }

    suspend fun renamePlaylist(playlistId: Long, name: String, description: String) {
        playlistDao.updatePlaylist(playlistId, name.trim(), description.trim())
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addVideoToPlaylist(playlistId: Long, videoId: Long) {
        val nextOrder = playlistDao.nextSortOrder(playlistId)
        playlistDao.addVideoToPlaylist(
            PlaylistEntryEntity(playlistId = playlistId, videoId = videoId, sortOrder = nextOrder)
        )
    }

    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long) {
        playlistDao.removeVideoFromPlaylist(playlistId, videoId)
    }
}
