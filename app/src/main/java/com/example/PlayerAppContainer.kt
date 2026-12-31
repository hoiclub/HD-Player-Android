package com.example

import android.content.Context
import com.example.data.lan.LanBrowserRepository
import com.example.data.lan.LanDiscoveryManager
import com.example.data.local.PlayerDatabase
import com.example.data.preferences.PlayerPreferences
import com.example.data.repository.MediaLibraryRepository
import com.example.player.subtitle.OfflineSpeechSubtitleEngine
import com.example.player.subtitle.OfflineVietnameseTranslator

class PlayerAppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: PlayerDatabase by lazy { PlayerDatabase.getInstance(appContext) }
    val preferences: PlayerPreferences by lazy { PlayerPreferences(appContext) }

    val mediaRepository: MediaLibraryRepository by lazy {
        MediaLibraryRepository(
            context = appContext,
            videoDao = database.videoDao(),
            folderSourceDao = database.folderSourceDao(),
            playlistDao = database.playlistDao(),
            cachedSubtitleDao = database.cachedSubtitleDao()
        )
    }

    val lanDiscoveryManager: LanDiscoveryManager by lazy { LanDiscoveryManager(appContext) }
    val lanBrowserRepository: LanBrowserRepository by lazy { LanBrowserRepository() }
    val offlineSubtitleEngine: OfflineSpeechSubtitleEngine by lazy { OfflineSpeechSubtitleEngine(appContext) }
    val offlineVietnameseTranslator: OfflineVietnameseTranslator by lazy { OfflineVietnameseTranslator() }
}
