package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.FolderSourceEntity
import com.example.data.local.PlaylistWithCount
import com.example.data.local.VideoItemEntity
import com.example.data.local.VideoSourceType
import com.example.data.repository.MediaLibraryRepository
import com.example.data.preferences.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryFilter(val labelVi: String, val labelEn: String) {
    ALL("Tất cả", "All"),
    VIDEO("Video", "Videos"),
    MUSIC("Nhạc", "Music"),
    FAVORITES("Yêu thích", "Favorites"),
    LAN("Mạng LAN", "LAN"),
    MP4("MP4", "MP4"),
    MKV("MKV / Khác", "MKV / Other");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

enum class LibrarySort(val labelVi: String, val labelEn: String) {
    ADDED_DESC("Mới thêm", "Recently Added"),
    NAME_ASC("Tên A → Z", "Name A → Z"),
    DURATION_DESC("Thời lượng dài", "Longest Duration"),
    SIZE_DESC("Dung lượng lớn", "Largest Size");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelVi
}

data class LibraryUiState(
    val videos: List<VideoItemEntity> = emptyList(),
    val folders: List<FolderSourceEntity> = emptyList(),
    val playlists: List<PlaylistWithCount> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedSort: LibrarySort = LibrarySort.NAME_ASC,
    val groupByFolder: Boolean = true,
    val collapsedFolders: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false,
    val selectedVideoIds: Set<Long> = emptySet(),
    val isScanning: Boolean = false,
    val statusMessage: String? = null
)

class LibraryViewModel(
    private val repository: MediaLibraryRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    private val selectedSort = MutableStateFlow(LibrarySort.NAME_ASC)
    private val groupByFolder = MutableStateFlow(true)
    private val collapsedFolders = MutableStateFlow<Set<String>>(emptySet())
    private val isSelectionMode = MutableStateFlow(false)
    private val selectedVideoIds = MutableStateFlow<Set<Long>>(emptySet())
    private val isScanning = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val queryParams = combine(
        searchQuery,
        selectedFilter,
        selectedSort,
        isScanning,
        statusMessage
    ) { q, filter, sort, scanning, msg ->
        QueryState(q, filter, sort, scanning, msg)
    }

    private val folderAndSelectionParams = combine(
        groupByFolder,
        collapsedFolders,
        isSelectionMode,
        selectedVideoIds
    ) { grouped, collapsed, selecting, selectedIds ->
        FolderSelectionState(grouped, collapsed, selecting, selectedIds)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allVideos,
        repository.folders,
        repository.playlists,
        queryParams,
        folderAndSelectionParams
    ) { allVideos, folders, playlists, params, folderSel ->
        val filtered = allVideos.filter { video ->
            val matchesQuery = params.query.isBlank() ||
                video.title.contains(params.query, ignoreCase = true) ||
                video.artist.contains(params.query, ignoreCase = true) ||
                video.folderName.contains(params.query, ignoreCase = true) ||
                video.extension.contains(params.query, ignoreCase = true)

            val matchesFilter = when (params.filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.VIDEO -> !video.isAudio
                LibraryFilter.MUSIC -> video.isAudio
                LibraryFilter.FAVORITES -> video.isFavorite
                LibraryFilter.LAN -> video.sourceType != VideoSourceType.LOCAL
                LibraryFilter.MP4 -> !video.isAudio && video.extension.equals("MP4", ignoreCase = true)
                LibraryFilter.MKV -> !video.isAudio &&
                    !video.extension.equals("MP4", ignoreCase = true) &&
                    video.sourceType == VideoSourceType.LOCAL
            }
            matchesQuery && matchesFilter
        }

        val sorted = when (params.sort) {
            LibrarySort.ADDED_DESC -> filtered.sortedByDescending { it.addedAt }
            LibrarySort.NAME_ASC -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            LibrarySort.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
            LibrarySort.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
        }

        val validIds = sorted.map { it.id }.toSet()

        LibraryUiState(
            videos = sorted,
            folders = folders,
            playlists = playlists,
            searchQuery = params.query,
            selectedFilter = params.filter,
            selectedSort = params.sort,
            groupByFolder = folderSel.groupByFolder,
            collapsedFolders = folderSel.collapsedFolders,
            isSelectionMode = folderSel.isSelectionMode,
            selectedVideoIds = folderSel.selectedVideoIds.intersect(validIds),
            isScanning = params.isScanning,
            statusMessage = params.statusMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    private data class QueryState(
        val query: String,
        val filter: LibraryFilter,
        val sort: LibrarySort,
        val isScanning: Boolean,
        val statusMessage: String?
    )

    private data class FolderSelectionState(
        val groupByFolder: Boolean,
        val collapsedFolders: Set<String>,
        val isSelectionMode: Boolean,
        val selectedVideoIds: Set<Long>
    )

    init {
        rescanFolders()
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun selectFilter(filter: LibraryFilter) {
        selectedFilter.value = filter
    }

    fun selectSort(sort: LibrarySort) {
        selectedSort.value = sort
    }

    fun toggleGroupByFolder() {
        groupByFolder.value = !groupByFolder.value
    }

    fun toggleFolderExpanded(folderName: String) {
        collapsedFolders.update { current ->
            if (folderName in current) current - folderName else current + folderName
        }
    }

    fun enterSelectionMode(initialVideoId: Long? = null) {
        isSelectionMode.value = true
        if (initialVideoId != null) {
            selectedVideoIds.update { it + initialVideoId }
        }
    }

    fun exitSelectionMode() {
        isSelectionMode.value = false
        selectedVideoIds.value = emptySet()
    }

    fun toggleVideoSelection(videoId: Long) {
        selectedVideoIds.update { current ->
            if (videoId in current) current - videoId else current + videoId
        }
    }

    fun toggleFolderSelection(folderName: String) {
        val folderIds = uiState.value.videos
            .filter { it.folderName == folderName }
            .map { it.id }
            .toSet()
        if (folderIds.isEmpty()) return
        selectedVideoIds.update { current ->
            val allSelected = folderIds.all { it in current }
            if (allSelected) current - folderIds else current + folderIds
        }
    }

    fun selectAllVisible() {
        isSelectionMode.value = true
        selectedVideoIds.value = uiState.value.videos.map { it.id }.toSet()
    }

    fun clearAllSelections() {
        selectedVideoIds.value = emptySet()
    }

    fun deleteSelectedVideos(deleteFromStorage: Boolean) {
        val ids = selectedVideoIds.value
        if (ids.isEmpty()) return
        val targets = uiState.value.videos.filter { it.id in ids }
        viewModelScope.launch {
            val count = repository.deleteVideos(targets, deleteFromStorage)
            selectedVideoIds.value = emptySet()
            isSelectionMode.value = false
            statusMessage.value = if (deleteFromStorage) {
                "Đã xóa $count tệp khỏi thiết bị"
            } else {
                "Đã gỡ $count mục khỏi thư viện"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun importPickedVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isScanning.value = true
            try {
                val count = repository.importPickedVideos(uris)
                statusMessage.value = "Đã thêm $count tệp media vào thư viện"
            } catch (_: Exception) {
                statusMessage.value = "Không thể đọc một số tệp đã chọn"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun addFolderTree(treeUri: Uri) {
        viewModelScope.launch {
            isScanning.value = true
            try {
                val count = repository.addAndScanFolder(treeUri)
                statusMessage.value = if (count > 0) {
                    "Đã quét và thêm $count tệp mới"
                } else {
                    "Đã đồng bộ thư mục"
                }
            } catch (_: Exception) {
                statusMessage.value = "Không thể truy cập thư mục đã chọn"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun rescanFolders() {
        viewModelScope.launch {
            isScanning.value = true
            try {
                repository.rescanAllFolders()
            } catch (_: Exception) {
                // Keep UI responsive even if folder URI permissions were revoked.
            } finally {
                isScanning.value = false
            }
        }
    }

    fun removeFolder(treeUri: String) {
        viewModelScope.launch {
            repository.removeFolderSource(treeUri)
            statusMessage.value = "Đã gỡ thư mục khỏi thư viện"
        }
    }

    fun toggleFavorite(video: VideoItemEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(video)
        }
    }

    fun renameVideo(video: VideoItemEntity, newTitle: String) {
        viewModelScope.launch {
            if (repository.renameVideo(video, newTitle)) {
                statusMessage.value = "Đã đổi tên thành \"$newTitle\""
            }
        }
    }

    fun deleteVideo(video: VideoItemEntity, deleteFromStorage: Boolean) {
        viewModelScope.launch {
            repository.deleteVideo(video, deleteFromStorage)
            statusMessage.value = if (deleteFromStorage) {
                "Đã xóa tệp video khỏi thiết bị"
            } else {
                "Đã gỡ video khỏi thư viện"
            }
        }
    }

    fun observePlaylistVideos(playlistId: Long): Flow<List<VideoItemEntity>> =
        repository.observePlaylistVideos(playlistId)

    fun createPlaylist(name: String, description: String = "", initialVideoId: Long? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val playlistId = repository.createPlaylist(name, description)
            if (initialVideoId != null && initialVideoId > 0) {
                repository.addVideoToPlaylist(playlistId, initialVideoId)
            }
            statusMessage.value = "Đã tạo danh sách phát \"$name\""
        }
    }

    fun renamePlaylist(playlistId: Long, name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, name, description)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            statusMessage.value = "Đã xóa danh sách phát"
        }
    }

    fun addVideoToPlaylist(playlistId: Long, videoId: Long) {
        viewModelScope.launch {
            repository.addVideoToPlaylist(playlistId, videoId)
            statusMessage.value = "Đã thêm vào danh sách phát"
        }
    }

    fun removeVideoFromPlaylist(playlistId: Long, videoId: Long) {
        viewModelScope.launch {
            repository.removeVideoFromPlaylist(playlistId, videoId)
        }
    }

    class Factory(private val repository: MediaLibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository) as T
        }
    }
}
