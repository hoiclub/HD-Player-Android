package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FolderSourceEntity
import com.example.data.local.PlayerDatabase
import com.example.data.local.VideoItemEntity
import com.example.data.local.VideoSourceType
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.LiveSubtitleMode
import com.example.data.preferences.TranslationTargetLanguage
import com.example.player.subtitle.DialogueAudioChunk
import com.example.player.subtitle.OfflineSpeechSubtitleEngine
import com.google.mlkit.nl.translate.TranslateLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("HD Player", appName)
  }

  @Test
  fun `launch MainActivity and navigate all tabs on Android 16`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_library").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_playlists").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_lan").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_library").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `offline speech engine handles Android 16 safely without crashing`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = OfflineSpeechSubtitleEngine(context)
    val status = engine.inspectOfflineLanguageSupport("vi-VN")
    assertNotNull(status)
    assertEquals("vi-VN", status.requestedTag)

    val emptyChunkResult = engine.transcribeOffline(
      DialogueAudioChunk(ByteArray(44), 0L, 1000L),
      "vi-VN"
    )
    assertTrue(emptyChunkResult.isSuccess)
  }

  @Test
  fun `app language menu toggles between Vietnamese and English cleanly`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = PlayerAppContainer(context)
    container.preferences.setAppLanguage(AppLanguage.EN)
    assertEquals("en", AppLanguage.EN.code)
    assertEquals("English", AppLanguage.EN.label(AppLanguage.EN))
    assertEquals("Tiếng Việt", AppLanguage.VI.label(AppLanguage.VI))
    container.preferences.setAppLanguage(AppLanguage.VI)
  }

  @Test
  fun `rescanAllFolders skips revoked SAF folder URI without crashing on Android 16`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = PlayerAppContainer(context)
    val db = PlayerDatabase.getInstance(context)
    db.folderSourceDao().insert(
      FolderSourceEntity(
        treeUri = "content://com.android.externalstorage.documents/tree/primary%3ARevokedFolder",
        displayName = "RevokedFolder"
      )
    )
    val scanned = container.mediaRepository.rescanAllFolders()
    assertEquals(0, scanned)
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `player controls and offline speech toggle work safely on Android 16`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = PlayerAppContainer(context)
    val vm = com.example.ui.viewmodel.PlayerViewModel(
      appContext = context,
      mediaRepository = container.mediaRepository,
      preferences = container.preferences,
      offlineSubtitleEngine = container.offlineSubtitleEngine,
      offlineTranslator = container.offlineVietnameseTranslator
    )
    val sampleVideo = VideoItemEntity(
      id = 1L,
      uri = "file:///nonexistent_sample.mp4",
      title = "Sample Video",
      folderName = "Movies",
      extension = "MP4",
      mimeType = "video/mp4",
      sourceType = VideoSourceType.LOCAL
    )
    composeRule.runOnIdle {
      vm.startPlayback(listOf(sampleVideo), 0)
      vm.setLiveSubtitleMode(LiveSubtitleMode.TRANSLATE_EN)
      assertEquals(TranslationTargetLanguage.ENGLISH, vm.uiState.value.effectiveTargetLanguage())
      vm.toggleLiveAiSubtitles(true)
      vm.cycleVideoEnhancePreset()
      vm.setVideoEnhanceCustom(0.8f, 0.4f)
      vm.setVideoEnhancePreset(com.example.data.preferences.VideoEnhancePreset.BALANCED)
      vm.cycleResizeOption()
      vm.toggleFlipHorizontal()
      vm.toggleFlipVertical()
      vm.updatePinchZoom(1.5f, 12f, -8f, 1920f, 1080f)
      assertEquals(1.5f, vm.uiState.value.videoZoomScale, 0.01f)
      vm.setZoomScale(2.0f)
      assertEquals(2.0f, vm.uiState.value.videoZoomScale, 0.01f)
      vm.resetZoomAndPan()
      assertEquals(1.0f, vm.uiState.value.videoZoomScale, 0.01f)
      vm.cycleOrientationOption()
      vm.cycleRepeatMode()
      vm.pauseForScreenOff()
      vm.saveProgressAndPause()
    }
    val textureView = android.view.TextureView(context)
    com.example.player.effects.VideoEnhanceRenderEffect.applyToView(textureView, 0.78f, 0.35f, 1280, 720)
    com.example.player.effects.VideoEnhanceRenderEffect.applyToView(textureView, 0f, 0f, 1280, 720)
    composeRule.waitForIdle()
    assertEquals(3, com.example.data.preferences.VideoResizeOption.entries.size)
    assertEquals(
      com.example.data.preferences.VideoEnhancePreset.BALANCED,
      vm.uiState.value.videoEnhancePreset
    )
    assertEquals(false, vm.uiState.value.isPlaying)
  }

  @Test
  fun `offline translator naturalizes idioms and preserves uncensored profanity`() {
    val translator = com.example.player.subtitle.OfflineVietnameseTranslator()
    assertEquals("Dễ như ăn bánh", translator.naturalizeForMobile("Một miếng bánh.", "Piece of cake!"))
    assertEquals("Đùa à!", translator.naturalizeForMobile("Không có cách nào", "No way!"))
    val uncensored = translator.naturalizeForMobile("Cái quái gì thế", "What the fuck!")
    assertEquals("Cái đéo gì vậy?", uncensored)
    assertTrue(!uncensored.contains("*"))
    val smoothed = translator.naturalizeForMobile("Tôi nghĩ rằng ngài nên dừng lại.")
    assertTrue(smoothed.contains("Tôi nghĩ"))
    assertTrue(smoothed.contains("bạn"))
    val inlineUncensored = translator.naturalizeForMobile(
      "Này, cái quái gì đang xảy ra thế?",
      "Hey, what the fuck is happening?",
      uncensoredLiteral = true
    )
    assertTrue(inlineUncensored.contains("cái đéo gì", ignoreCase = true))
    val tonedDown = translator.naturalizeForMobile(
      "Cái quái gì thế",
      "What the fuck!",
      uncensoredLiteral = false
    )
    assertEquals("Cái quái gì thế", tonedDown)
  }

  @Test
  fun `library default sort order is name ascending`() {
    val defaultState = com.example.ui.viewmodel.LibraryUiState()
    assertEquals(com.example.ui.viewmodel.LibrarySort.NAME_ASC, defaultState.selectedSort)
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `media format detector identifies misnamed containers and streaming manifests`() {
    val mkvBytes = byteArrayOf(
      0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x82.toByte(), 0x88.toByte()
    ) + "matroska".toByteArray(Charsets.US_ASCII)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.MKV,
      com.example.player.format.MediaFormatDetector.sniffBytes(mkvBytes).format
    )

    val webmBytes = byteArrayOf(
      0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x82.toByte(), 0x84.toByte()
    ) + "webm".toByteArray(Charsets.US_ASCII)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.WEBM,
      com.example.player.format.MediaFormatDetector.sniffBytes(webmBytes).format
    )

    val mp4Bytes = byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypisom".toByteArray(Charsets.US_ASCII)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.MP4,
      com.example.player.format.MediaFormatDetector.sniffBytes(mp4Bytes).format
    )

    val movBytes = byteArrayOf(0x00, 0x00, 0x00, 0x14) + "ftypqt  ".toByteArray(Charsets.US_ASCII)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.MOV,
      com.example.player.format.MediaFormatDetector.sniffBytes(movBytes).format
    )

    val aviBytes = "RIFF\u0000\u0000\u0000\u0000AVI ".toByteArray(Charsets.ISO_8859_1)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.AVI,
      com.example.player.format.MediaFormatDetector.sniffBytes(aviBytes).format
    )

    val flvBytes = byteArrayOf('F'.code.toByte(), 'L'.code.toByte(), 'V'.code.toByte(), 0x01)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.FLV,
      com.example.player.format.MediaFormatDetector.sniffBytes(flvBytes).format
    )

    val tsBytes = ByteArray(188 * 3)
    tsBytes[0] = 0x47
    tsBytes[188] = 0x47
    tsBytes[376] = 0x47
    assertEquals(
      com.example.player.format.DetectedContainerFormat.MPEG_TS,
      com.example.player.format.MediaFormatDetector.sniffBytes(tsBytes).format
    )

    val m2tsBytes = ByteArray(192 * 3)
    m2tsBytes[4] = 0x47
    m2tsBytes[196] = 0x47
    m2tsBytes[388] = 0x47
    val m2tsResult = com.example.player.format.MediaFormatDetector.sniffBytes(m2tsBytes)
    assertEquals(com.example.player.format.DetectedContainerFormat.M2TS_BDAV, m2tsResult.format)
    assertTrue(m2tsResult.format.isM2ts192Byte)

    val hlsBytes = "\uFEFF  \n#EXTM3U\n#EXT-X-VERSION:3".toByteArray(Charsets.UTF_8)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.HLS,
      com.example.player.format.MediaFormatDetector.sniffBytes(hlsBytes).format
    )

    val dashBytes = "<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\"></MPD>"
      .toByteArray(Charsets.UTF_8)
    assertEquals(
      com.example.player.format.DetectedContainerFormat.DASH,
      com.example.player.format.MediaFormatDetector.sniffBytes(dashBytes).format
    )

    val leadingJunkMkv = ByteArray(12) { 0x00 } + mkvBytes
    val junkRes = com.example.player.format.MediaFormatDetector.sniffBytes(leadingJunkMkv)
    assertEquals(com.example.player.format.DetectedContainerFormat.MKV, junkRes.format)
    assertEquals(12, junkRes.leadingSkipBytes)
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `smart extractors factory overrides misleading file extension and content type`() {
    val defaultFactory = androidx.media3.extractor.DefaultExtractorsFactory()
    val smartFactory = com.example.player.format.SmartExtractorsFactory(
      delegateFactory = defaultFactory,
      preferredFormat = com.example.player.format.DetectedContainerFormat.MKV
    )
    val extractors = smartFactory.createExtractors(
      android.net.Uri.parse("file:///movies/wrong_extension.mp4"),
      mutableMapOf("Content-Type" to mutableListOf("video/mp4"))
    )
    assertTrue(extractors.isNotEmpty())
    assertTrue(extractors[0] is androidx.media3.extractor.mkv.MatroskaExtractor)
    assertTrue(com.example.player.format.MediaFormatDetector.isSupportedExtension("m2ts"))
    assertTrue(com.example.player.format.MediaFormatDetector.isSupportedExtension("rmvb"))
    assertTrue(com.example.player.format.MediaFormatDetector.isSupportedExtension("mxf"))
    assertTrue(com.example.player.format.MediaFormatDetector.isSupportedExtension("m3u8"))
  }

  @Test
  fun `settings screen shows grouped offline subtitle options and translate to English`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_row_language").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_row_sub_mode"))
    composeRule.onNodeWithTag("settings_row_sub_mode").performScrollTo()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_row_sub_mode").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_row_sub_mode").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("subtitle_mode_translate_vi").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("subtitle_mode_translate_en").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("subtitle_mode_translate_en").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `offline translator inspects Vietnamese and English targets with English language labels`() = runBlocking {
    val translator = com.example.player.subtitle.OfflineVietnameseTranslator()
    assertEquals("Vietnamese", translator.languageLabelEn(TranslateLanguage.VIETNAMESE))
    assertEquals("English", translator.languageLabelEn(TranslateLanguage.ENGLISH))
    assertEquals("Japanese", translator.languageLabelEn(TranslateLanguage.JAPANESE))
    assertEquals("Korean", translator.languageLabelEn(TranslateLanguage.KOREAN))
    assertEquals("Chinese", translator.languageLabelEn(TranslateLanguage.CHINESE))

    val toEn = translator.inspectTranslationStatus("vi-VN", TranslateLanguage.ENGLISH)
    assertTrue(toEn.isSupported)
    assertTrue(!toEn.isSameAsTarget)
    assertTrue(toEn.statusNote.contains("Vietnamese"))
    assertTrue(toEn.statusNote.contains("English"))

    val sameEn = translator.inspectTranslationStatus("en-US", TranslateLanguage.ENGLISH)
    assertTrue(sameEn.isSameAsTarget)
  }

  @Test
  fun `lan viewmodel initializes copy state cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = PlayerAppContainer(context)
    val lanVm = com.example.ui.viewmodel.LanViewModel(
      appContext = context,
      lanServerDao = container.database.lanServerDao(),
      discoveryManager = container.lanDiscoveryManager,
      browserRepository = container.lanBrowserRepository,
      mediaRepository = container.mediaRepository
    )
    assertEquals(false, lanVm.uiState.value.copyState.isCopying)
    lanVm.dismissCopyStatus()
    assertEquals(null, lanVm.uiState.value.copyState.completedMessage)
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `live dialogue audio sink captures 16bit and 24bit pcm into wav chunks`() = runBlocking {
    val sink = com.example.player.subtitle.LiveDialogueAudioSink()
    sink.isEnabled = true
    sink.flush(16000, 1, androidx.media3.common.C.ENCODING_PCM_16BIT)

    // 1 second of 16kHz PCM16 speech-amplitude tone
    val pcmBuffer = java.nio.ByteBuffer.allocateDirect(16000 * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until 16000) {
      val sample = (kotlin.math.sin(i * 0.1) * 4000.0).toInt().toShort()
      pcmBuffer.putShort(sample)
    }
    pcmBuffer.flip()
    sink.handleBuffer(pcmBuffer)
    sink.forceFlushIfPending()

    val chunk = kotlinx.coroutines.withTimeoutOrNull(1000L) {
      sink.dialogueChunks.first()
    }
    assertNotNull(chunk)
    assertTrue(chunk!!.wavBytes.size > 44)
    assertEquals('R'.code.toByte(), chunk.wavBytes[0])
    assertEquals('I'.code.toByte(), chunk.wavBytes[1])
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `media format detector identifies all audio formats and extensions`() {
    val detector = com.example.player.format.MediaFormatDetector
    assertTrue(detector.isSupportedExtension("mp3"))
    assertTrue(detector.isSupportedExtension("flac"))
    assertTrue(detector.isSupportedExtension("m4a"))
    assertTrue(detector.isSupportedExtension("aac"))
    assertTrue(detector.isSupportedExtension("wav"))
    assertTrue(detector.isSupportedExtension("ogg"))
    assertTrue(detector.isSupportedExtension("opus"))
    assertTrue(detector.isSupportedExtension("wma"))
    assertTrue(detector.isSupportedExtension("amr"))
    assertTrue(detector.isSupportedExtension("alac"))
    assertTrue(detector.isSupportedExtension("aiff"))
    assertTrue(detector.isSupportedExtension("mka"))
    assertTrue(detector.isSupportedExtension("ac3"))
    assertTrue(detector.isSupportedExtension("dts"))
    assertTrue(detector.isSupportedExtension("ape"))
    assertTrue(detector.isSupportedExtension("dsf"))
    assertTrue(detector.isSupportedExtension("mid"))

    val flacBytes = "fLaC\u0000\u0000\u0000\u0022".toByteArray(Charsets.ISO_8859_1)
    val flacRes = detector.sniffBytes(flacBytes, uriHint = "file:///music/track.bin")
    assertEquals(com.example.player.format.DetectedContainerFormat.FLAC, flacRes.format)
    assertTrue(flacRes.format.isAudioOnly)

    val id3Mp3Bytes = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 0x04, 0x00)
    val mp3Res = detector.sniffBytes(id3Mp3Bytes, uriHint = "file:///music/song.dat")
    assertEquals(com.example.player.format.DetectedContainerFormat.MP3, mp3Res.format)
    assertTrue(mp3Res.format.isAudioOnly)

    val opusOggBytes = "OggS\u0000\u0002\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000OpusHead".toByteArray(Charsets.ISO_8859_1)
    val opusRes = detector.sniffBytes(opusOggBytes)
    assertEquals(com.example.player.format.DetectedContainerFormat.OPUS, opusRes.format)
    assertTrue(opusRes.format.isAudioOnly)

    assertTrue(detector.isAudioMedia(extension = "flac", mimeType = null))
    assertTrue(detector.isAudioMedia(extension = null, mimeType = "audio/mpeg"))
    assertTrue(!detector.isAudioMedia(extension = "mp4", mimeType = "video/mp4"))
  }

  @Test
  fun `allowBackgroundAudio preference persists on and off states`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = PlayerAppContainer(context)
    container.preferences.setAllowBackgroundAudio(false)
    assertEquals(false, container.preferences.settingsFlow.first().allowBackgroundAudio)
    container.preferences.setAllowBackgroundAudio(true)
    assertEquals(true, container.preferences.settingsFlow.first().allowBackgroundAudio)
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `player viewmodel tracks music mode and screen off playback toggle`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = PlayerAppContainer(context)
    val vm = com.example.ui.viewmodel.PlayerViewModel(
      appContext = context,
      mediaRepository = container.mediaRepository,
      preferences = container.preferences,
      offlineSubtitleEngine = container.offlineSubtitleEngine,
      offlineTranslator = container.offlineVietnameseTranslator
    )
    val sampleMusic = VideoItemEntity(
      id = 99L,
      uri = "file:///nonexistent_song.flac",
      title = "Lossless Track",
      artist = "Test Artist",
      folderName = "Music",
      extension = "FLAC",
      mimeType = "audio/flac",
      sourceType = VideoSourceType.LOCAL,
      isAudio = true
    )

    composeRule.runOnIdle {
      vm.startPlayback(listOf(sampleMusic), 0)
      assertTrue(vm.uiState.value.isCurrentAudio)
      vm.setAllowBackgroundAudio(true)
      assertTrue(vm.uiState.value.allowBackgroundAudio)
      vm.pauseForScreenOff()
      assertTrue(vm.uiState.value.allowBackgroundAudio)

      vm.toggleAllowBackgroundAudio()
      assertEquals(false, vm.uiState.value.allowBackgroundAudio)
      vm.pauseForScreenOff()
      assertEquals(false, vm.uiState.value.isPlaying)
      vm.stopAndClearSession()
    }
    composeRule.waitForIdle()
  }

  @Test
  fun `settings screen shows and toggles screen off music playback switch`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_switch_background_audio"))
    composeRule.onNodeWithTag("settings_switch_background_audio").performScrollTo()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_switch_background_audio").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_switch_background_audio").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_switch_background_audio").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `library filter includes music and lan entry supports audio flag`() {
    assertTrue(com.example.ui.viewmodel.LibraryFilter.MUSIC in com.example.ui.viewmodel.LibraryFilter.entries)
    val lanAudio = com.example.data.lan.LanRemoteEntry(
      id = "lan_1",
      name = "track.mp3",
      isDirectory = false,
      pathOrUrl = "http://192.168.1.10/track.mp3",
      extension = "MP3",
      mimeType = "audio/mpeg",
      isAudio = true
    )
    assertTrue(lanAudio.isAudio)
  }

  @OptIn(UnstableApi::class)
  @Test
  fun `expanded format detector flags legacy containers for FFmpeg demuxer and filters docs`() {
    val detector = com.example.player.format.MediaFormatDetector
    assertTrue(detector.isSupportedExtension("wmv"))
    assertTrue(detector.isSupportedExtension("rmvb"))
    assertTrue(detector.isSupportedExtension("mxf"))
    assertTrue(detector.isSupportedExtension("dv"))
    assertTrue(detector.isSupportedExtension("wtv"))
    assertTrue(detector.isSupportedExtension("bik"))
    assertTrue(detector.isSupportedExtension("ape"))
    assertTrue(detector.isSupportedExtension("wv"))
    assertTrue(detector.isSupportedExtension("dsf"))
    assertTrue(detector.isSupportedExtension("truehd"))

    assertTrue(detector.extensionRequiresFfmpegDemuxer("wmv"))
    assertTrue(detector.extensionRequiresFfmpegDemuxer("rmvb"))
    assertTrue(detector.extensionRequiresFfmpegDemuxer("mxf"))
    assertTrue(detector.extensionRequiresFfmpegDemuxer("divx"))
    assertTrue(detector.extensionRequiresFfmpegDemuxer("ape"))
    assertTrue(!detector.extensionRequiresFfmpegDemuxer("mp4"))

    assertTrue(detector.isKnownNonMediaDocumentExtension("pdf"))
    assertTrue(detector.isKnownNonMediaDocumentExtension("zip"))
    assertTrue(!detector.isKnownNonMediaDocumentExtension("rmvb"))
    assertTrue(!detector.isKnownNonMediaDocumentExtension("mkv"))

    val mxfBytes = byteArrayOf(0x06, 0x0E, 0x2B, 0x34, 0x02, 0x05, 0x01, 0x01)
    val mxfRes = detector.sniffBytes(mxfBytes)
    assertEquals(com.example.player.format.DetectedContainerFormat.MXF, mxfRes.format)
    assertTrue(mxfRes.format.requiresFfmpegDemuxer)

    val swfBytes = "FWS\u0009\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
    assertEquals(com.example.player.format.DetectedContainerFormat.SWF, detector.sniffBytes(swfBytes).format)

    val apeBytes = "MAC \u0001\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
    assertEquals(com.example.player.format.DetectedContainerFormat.APE, detector.sniffBytes(apeBytes).format)

    val wvBytes = "wvpk\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
    assertEquals(com.example.player.format.DetectedContainerFormat.WAVPACK, detector.sniffBytes(wvBytes).format)

    val dsfBytes = "DSD \u001C\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
    assertEquals(com.example.player.format.DetectedContainerFormat.DSF, detector.sniffBytes(dsfBytes).format)

    val cafBytes = "caff\u0000\u0001\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
    assertEquals(com.example.player.format.DetectedContainerFormat.CAF, detector.sniffBytes(cafBytes).format)
  }
}

