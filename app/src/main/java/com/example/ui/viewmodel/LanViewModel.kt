package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.lan.DiscoveredLanDevice
import com.example.data.lan.LanBrowserRepository
import com.example.data.lan.LanDiscoveryManager
import com.example.data.lan.LanRemoteEntry
import com.example.data.local.LanProtocol
import com.example.data.local.LanServerDao
import com.example.data.local.LanServerEntity
import com.example.data.local.VideoItemEntity
import com.example.data.local.VideoSourceType
import com.example.data.repository.MediaLibraryRepository
import com.example.player.format.MediaFormatDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LanBreadcrumb(
    val label: String,
    val pathOrObjectId: String
)

data class LanCopyState(
    val isCopying: Boolean = false,
    val fileName: String = "",
    val bytesCopied: Long = 0L,
    val totalBytes: Long = 0L,
    val completedMessage: String? = null,
    val errorMessage: String? = null
)

data class LanUiState(
    val savedServers: List<LanServerEntity> = emptyList(),
    val discoveredDevices: List<DiscoveredLanDevice> = emptyList(),
    val isDiscovering: Boolean = false,
    val activeServer: LanServerEntity? = null,
    val breadcrumbs: List<LanBreadcrumb> = emptyList(),
    val entries: List<LanRemoteEntry> = emptyList(),
    val isBrowsing: Boolean = false,
    val errorMessage: String? = null,
    val copyState: LanCopyState = LanCopyState()
)

class LanViewModel(
    private val appContext: Context,
    private val lanServerDao: LanServerDao,
    private val discoveryManager: LanDiscoveryManager,
    private val browserRepository: LanBrowserRepository,
    private val mediaRepository: MediaLibraryRepository
) : ViewModel() {

    private val discoveredDevices = MutableStateFlow<List<DiscoveredLanDevice>>(emptyList())
    private val isDiscovering = MutableStateFlow(false)
    private val activeServer = MutableStateFlow<LanServerEntity?>(null)
    private val breadcrumbs = MutableStateFlow<List<LanBreadcrumb>>(emptyList())
    private val entries = MutableStateFlow<List<LanRemoteEntry>>(emptyList())
    private val isBrowsing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val copyState = MutableStateFlow(LanCopyState())

    private var scanJob: Job? = null
    private var copyJob: Job? = null

    private val browserState = combine(
        activeServer,
        breadcrumbs,
        entries,
        isBrowsing,
        errorMessage
    ) { server, crumbs, list, loading, err ->
        BrowserInternalState(server, crumbs, list, loading, err)
    }

    val uiState: StateFlow<LanUiState> = combine(
        lanServerDao.observeServers(),
        discoveredDevices,
        isDiscovering,
        browserState,
        copyState
    ) { saved, discovered, scanning, browser, copy ->
        LanUiState(
            savedServers = saved,
            discoveredDevices = discovered,
            isDiscovering = scanning,
            activeServer = browser.server,
            breadcrumbs = browser.crumbs,
            entries = browser.entries,
            isBrowsing = browser.isBrowsing,
            errorMessage = browser.errorMessage,
            copyState = copy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LanUiState()
    )

    private data class BrowserInternalState(
        val server: LanServerEntity?,
        val crumbs: List<LanBreadcrumb>,
        val entries: List<LanRemoteEntry>,
        val isBrowsing: Boolean,
        val errorMessage: String?
    )

    fun startDiscovery() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            isDiscovering.value = true
            discoveredDevices.value = emptyList()
            errorMessage.value = null
            try {
                discoveryManager.discoverLanDevices(6000L).collect { device ->
                    val current = discoveredDevices.value
                    if (current.none { it.host == device.host && it.port == device.port && it.protocol == device.protocol }) {
                        discoveredDevices.value = current + device
                    }
                }
            } catch (e: Exception) {
                errorMessage.value = e.localizedMessage ?: "Không thể quét mạng LAN"
            } finally {
                isDiscovering.value = false
            }
        }
    }

    fun saveAndOpenDiscovered(device: DiscoveredLanDevice) {
        viewModelScope.launch {
            val entity = LanServerEntity(
                name = device.name,
                protocol = device.protocol,
                host = device.host,
                port = device.port,
                basePath = device.basePath,
                controlUrl = device.controlUrl
            )
            val id = lanServerDao.insert(entity)
            openServer(entity.copy(id = id))
        }
    }

    fun addManualServer(
        name: String,
        protocol: LanProtocol,
        host: String,
        port: Int,
        basePath: String,
        username: String,
        password: String
    ) {
        if (host.isBlank()) return
        viewModelScope.launch {
            val server = LanServerEntity(
                name = name.ifBlank { "${protocol.name} (${host.trim()})" },
                protocol = protocol,
                host = host.trim(),
                port = port,
                basePath = basePath.trim(),
                username = username.trim(),
                password = password
            )
            val id = lanServerDao.insert(server)
            openServer(server.copy(id = id))
        }
    }

    fun deleteServer(serverId: Long) {
        viewModelScope.launch {
            if (activeServer.value?.id == serverId) {
                closeServerBrowser()
            }
            lanServerDao.deleteById(serverId)
        }
    }

    fun openServer(server: LanServerEntity) {
        activeServer.value = server
        val rootPath = if (server.protocol == LanProtocol.DLNA) "0" else ""
        breadcrumbs.value = listOf(LanBreadcrumb(server.name, rootPath))
        loadPath(server, rootPath)
        if (server.id > 0) {
            viewModelScope.launch {
                lanServerDao.touchServer(server.id, System.currentTimeMillis())
            }
        }
    }

    fun openDirectory(entry: LanRemoteEntry) {
        val server = activeServer.value ?: return
        val nextKey = if (server.protocol == LanProtocol.DLNA) entry.objectId else entry.pathOrUrl
        breadcrumbs.value = breadcrumbs.value + LanBreadcrumb(entry.name, nextKey)
        loadPath(server, nextKey)
    }

    fun navigateToBreadcrumb(index: Int) {
        val server = activeServer.value ?: return
        val current = breadcrumbs.value
        if (index !in current.indices) return
        val trimmed = current.take(index + 1)
        breadcrumbs.value = trimmed
        loadPath(server, trimmed.last().pathOrObjectId)
    }

    fun navigateUp(): Boolean {
        val current = breadcrumbs.value
        return if (current.size > 1) {
            navigateToBreadcrumb(current.size - 2)
            true
        } else if (activeServer.value != null) {
            closeServerBrowser()
            true
        } else {
            false
        }
    }

    fun closeServerBrowser() {
        activeServer.value = null
        breadcrumbs.value = emptyList()
        entries.value = emptyList()
        errorMessage.value = null
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun copyEntryToMobile(entry: LanRemoteEntry) {
        if (entry.isDirectory || copyState.value.isCopying) return
        copyJob?.cancel()
        copyJob = viewModelScope.launch {
            copyState.value = LanCopyState(
                isCopying = true,
                fileName = entry.name,
                bytesCopied = 0L,
                totalBytes = entry.sizeBytes
            )
            try {
                val result = browserRepository.copyFileToMobile(
                    context = appContext,
                    entry = entry
                ) { copied, total ->
                    copyState.value = copyState.value.copy(
                        isCopying = true,
                        bytesCopied = copied,
                        totalBytes = if (total > 0L) total else copyState.value.totalBytes
                    )
                }

                val isAudioItem = result.isAudio || entry.isAudio
                val importedCount = mediaRepository.importPickedVideos(listOf(result.savedUri))
                if (importedCount == 0) {
                    mediaRepository.importOrSaveExternalVideo(
                        uri = result.savedUri.toString(),
                        title = result.displayName.substringBeforeLast('.').ifBlank { result.displayName },
                        sourceType = VideoSourceType.LOCAL,
                        folderName = "HD Player",
                        extension = entry.extension.ifBlank { if (isAudioItem) "MP3" else "MP4" },
                        isAudio = isAudioItem
                    )
                }

                val targetFolderLabel = if (isAudioItem) "Music/HD Player" else "Movies/HD Player"
                copyState.value = LanCopyState(
                    isCopying = false,
                    fileName = result.displayName,
                    bytesCopied = result.bytesCopied,
                    totalBytes = result.bytesCopied,
                    completedMessage = "Đã sao chép '${result.displayName}' về $targetFolderLabel"
                )
            } catch (_: CancellationException) {
                copyState.value = LanCopyState()
            } catch (e: Exception) {
                copyState.value = LanCopyState(
                    isCopying = false,
                    fileName = entry.name,
                    errorMessage = e.localizedMessage ?: "Không thể sao chép tệp từ mạng LAN"
                )
            }
        }
    }

    fun cancelCopyToMobile() {
        copyJob?.cancel()
        copyJob = null
        copyState.value = LanCopyState()
    }

    fun dismissCopyStatus() {
        if (!copyState.value.isCopying) {
            copyState.value = LanCopyState()
        }
    }

    private fun loadPath(server: LanServerEntity, pathOrObjectId: String) {
        viewModelScope.launch {
            isBrowsing.value = true
            errorMessage.value = null
            try {
                entries.value = browserRepository.browse(server, pathOrObjectId)
            } catch (e: Exception) {
                entries.value = emptyList()
                errorMessage.value = e.localizedMessage ?: "Không thể kết nối tới máy chủ LAN"
            } finally {
                isBrowsing.value = false
            }
        }
    }

    suspend fun prepareVideoForPlayback(entry: LanRemoteEntry, protocol: LanProtocol, serverName: String): VideoItemEntity {
        val sourceType = when (protocol) {
            LanProtocol.SMB -> VideoSourceType.LAN_SMB
            LanProtocol.DLNA -> VideoSourceType.LAN_DLNA
            LanProtocol.HTTP, LanProtocol.WEBDAV -> VideoSourceType.LAN_HTTP
        }
        return mediaRepository.importOrSaveExternalVideo(
            uri = entry.pathOrUrl,
            title = entry.name.substringBeforeLast('.').ifBlank { entry.name },
            sourceType = sourceType,
            folderName = serverName,
            extension = entry.extension.ifBlank { "STREAM" },
            isAudio = entry.isAudio
        )
    }

    suspend fun prepareDirectUrlForPlayback(url: String, title: String): VideoItemEntity {
        val cleanUrl = url.trim()
        val sourceType = if (cleanUrl.startsWith("smb://", ignoreCase = true)) {
            VideoSourceType.LAN_SMB
        } else {
            VideoSourceType.LAN_HTTP
        }
        val ext = cleanUrl.substringAfterLast('.', "")
            .substringBefore('?')
            .takeIf { it.length in 2..5 }
            ?.uppercase() ?: "STREAM"

        return mediaRepository.importOrSaveExternalVideo(
            uri = cleanUrl,
            title = title.ifBlank { cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Luồng mạng LAN" } },
            sourceType = sourceType,
            folderName = "Luồng trực tiếp",
            extension = ext,
            isAudio = MediaFormatDetector.isAudioMedia(extension = ext)
        )
    }

    class Factory(
        private val context: Context,
        private val lanServerDao: LanServerDao,
        private val discoveryManager: LanDiscoveryManager,
        private val browserRepository: LanBrowserRepository,
        private val mediaRepository: MediaLibraryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LanViewModel(
                context.applicationContext,
                lanServerDao,
                discoveryManager,
                browserRepository,
                mediaRepository
            ) as T
        }
    }
}
