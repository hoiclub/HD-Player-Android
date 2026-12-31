package com.example.player.format

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.avi.AviExtractor
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.flv.FlvExtractor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ogg.OggExtractor
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.ts.PsExtractor
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.wav.WavExtractor
import com.example.data.lan.SmbDataSource
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

val EXPANDED_VIDEO_EXTENSIONS = setOf(
    // Modern & common containers
    "mp4", "m4v", "mp4v", "m4s", "f4v", "f4p", "mov", "qt", "3gp", "3g2", "3gpp", "3gpp2",
    "mkv", "webm", "avi", "divx", "xvid", "flv", "k3g", "skm",
    // Broadcast / Camcorder / Transport / Program streams
    "ts", "m2ts", "mts", "m2t", "trp", "tp", "tts", "rec",
    "mpg", "mpeg", "mpe", "mpv", "mpv2", "mp2v", "m1v", "m2v",
    "mpeg1", "mpeg2", "mpeg4", "vob", "vro", "evo", "dat", "mod", "tod",
    // Open / Legacy / Professional / Raw containers (handled via FFmpeg demuxer & decoders)
    "ogv", "ogm", "ogx", "wmv", "asf", "rm", "rmvb", "mxf", "dv", "dif", "ivf",
    "amv", "bik", "smk", "swf", "wtv", "dvr-ms", "nsv", "nut", "gxf", "lxf",
    "roq", "str", "drc", "xesc", "cavs", "vc1", "vp8", "vp9", "av1",
    "h264", "264", "h265", "265", "hevc", "mjpg", "mjpeg", "yuv",
    // Adaptive streaming manifests
    "m3u8", "m3u", "mpd", "ism", "ismc"
)

val EXPANDED_AUDIO_EXTENSIONS = setOf(
    "mp3", "mp2", "mpa", "m4a", "m4b", "m4p", "f4a", "f4b", "aac", "adts",
    "flac", "wav", "wave", "w64", "rf64", "pcm", "au", "snd", "voc",
    "ogg", "oga", "opus", "spx", "wma", "amr", "awb", "3ga", "alac",
    "aiff", "aif", "aifc", "mka", "ac3", "ec3", "eac3", "ac4", "dts",
    "dtsma", "dtshd", "thd", "truehd", "mlp", "caf", "wv", "ape",
    "tta", "tak", "ofr", "ofs", "mpc", "mp+", "mpp",
    "dsf", "dff", "mid", "midi", "ra", "ram", "xm", "it", "s3m", "669"
)

val EXPANDED_MEDIA_EXTENSIONS = EXPANDED_VIDEO_EXTENSIONS + EXPANDED_AUDIO_EXTENSIONS

private val NON_MEDIA_DOCUMENT_EXTENSIONS = setOf(
    "txt", "md", "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv",
    "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "c", "cpp",
    "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apk", "aab", "exe", "dmg", "iso",
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "ico",
    "srt", "vtt", "ass", "ssa", "sub", "idx", "lrc", "db", "nomedia"
)

enum class DetectedContainerFormat(
    val extensionLabel: String,
    val mimeType: String,
    val isStreamingManifest: Boolean = false,
    val isM2ts192Byte: Boolean = false,
    val isAudioOnly: Boolean = false,
    val requiresFfmpegDemuxer: Boolean = false
) {
    MP4("MP4", MimeTypes.VIDEO_MP4),
    FMP4("FMP4", MimeTypes.VIDEO_MP4),
    MOV("MOV", MimeTypes.VIDEO_MP4),
    THREE_GP("3GP", MimeTypes.VIDEO_H263),
    MKV("MKV", MimeTypes.VIDEO_MATROSKA),
    WEBM("WEBM", MimeTypes.VIDEO_WEBM),
    AVI("AVI", MimeTypes.VIDEO_AVI),
    FLV("FLV", MimeTypes.VIDEO_FLV),
    MPEG_TS("TS", MimeTypes.VIDEO_MP2T),
    M2TS_BDAV("M2TS", MimeTypes.VIDEO_MP2T, isM2ts192Byte = true),
    MPEG_PS("MPG", MimeTypes.VIDEO_MPEG),
    OGG("OGV", MimeTypes.VIDEO_OGG),
    ASF_WMV("WMV", "video/x-ms-wmv", requiresFfmpegDemuxer = true),
    REALMEDIA("RMVB", "application/vnd.rn-realmedia-vbr", requiresFfmpegDemuxer = true),
    MXF("MXF", "application/mxf", requiresFfmpegDemuxer = true),
    DV("DV", "video/dv", requiresFfmpegDemuxer = true),
    SWF("SWF", "application/x-shockwave-flash", requiresFfmpegDemuxer = true),
    BIK("BIK", "video/x-bink", requiresFfmpegDemuxer = true),
    WTV("WTV", "video/x-wtv", requiresFfmpegDemuxer = true),
    WAV("WAV", MimeTypes.AUDIO_WAV, isAudioOnly = true),
    MP3("MP3", MimeTypes.AUDIO_MPEG, isAudioOnly = true),
    ADTS_AAC("AAC", MimeTypes.AUDIO_AAC, isAudioOnly = true),
    FLAC("FLAC", MimeTypes.AUDIO_FLAC, isAudioOnly = true),
    M4A("M4A", MimeTypes.AUDIO_MP4, isAudioOnly = true),
    MKA("MKA", MimeTypes.AUDIO_MATROSKA, isAudioOnly = true),
    OGG_AUDIO("OGG", MimeTypes.AUDIO_OGG, isAudioOnly = true),
    OPUS("OPUS", MimeTypes.AUDIO_OPUS, isAudioOnly = true),
    AMR("AMR", MimeTypes.AUDIO_AMR, isAudioOnly = true),
    AC3("AC3", MimeTypes.AUDIO_AC3, isAudioOnly = true),
    MIDI("MIDI", MimeTypes.AUDIO_MIDI, isAudioOnly = true),
    AIFF("AIFF", "audio/aiff", isAudioOnly = true, requiresFfmpegDemuxer = true),
    WMA("WMA", "audio/x-ms-wma", isAudioOnly = true, requiresFfmpegDemuxer = true),
    APE("APE", "audio/x-ape", isAudioOnly = true, requiresFfmpegDemuxer = true),
    WAVPACK("WV", "audio/x-wavpack", isAudioOnly = true, requiresFfmpegDemuxer = true),
    DSF("DSF", "audio/x-dsf", isAudioOnly = true, requiresFfmpegDemuxer = true),
    CAF("CAF", "audio/x-caf", isAudioOnly = true, requiresFfmpegDemuxer = true),
    HLS("M3U8", MimeTypes.APPLICATION_M3U8, isStreamingManifest = true),
    DASH("MPD", MimeTypes.APPLICATION_MPD, isStreamingManifest = true),
    SMOOTH_STREAMING("ISM", MimeTypes.APPLICATION_SS, isStreamingManifest = true),
    RTSP("RTSP", MimeTypes.APPLICATION_RTSP, isStreamingManifest = true),
    UNKNOWN("", "");

    val isPlayableMedia: Boolean
        get() = this != UNKNOWN
}

data class DetectedFormatResult(
    val format: DetectedContainerFormat = DetectedContainerFormat.UNKNOWN,
    val leadingSkipBytes: Int = 0
) {
    val isDetected: Boolean get() = format != DetectedContainerFormat.UNKNOWN
}

@OptIn(UnstableApi::class)
object MediaFormatDetector {

    private const val SNIFF_BUFFER_SIZE = 8192

    fun isKnownVideoMime(mimeType: String?): Boolean {
        val lower = mimeType.orEmpty().lowercase(Locale.ROOT)
        return lower.startsWith("video/") ||
            lower == "application/x-matroska" ||
            lower == "application/vnd.rn-realmedia" ||
            lower == "application/vnd.rn-realmedia-vbr" ||
            lower == "application/x-mpegurl" ||
            lower == "application/vnd.apple.mpegurl" ||
            lower == "application/dash+xml"
    }

    fun isKnownAudioMime(mimeType: String?): Boolean {
        val lower = mimeType.orEmpty().lowercase(Locale.ROOT)
        return lower.startsWith("audio/") ||
            lower == "application/ogg" ||
            lower == "application/x-ogg" ||
            lower == "application/flac" ||
            lower == "application/x-flac"
    }

    fun isKnownMediaMime(mimeType: String?): Boolean =
        isKnownVideoMime(mimeType) || isKnownAudioMime(mimeType)

    fun isSupportedAudioExtension(ext: String?): Boolean {
        val clean = ext.orEmpty().trim().trimStart('.').lowercase(Locale.ROOT)
        return clean in EXPANDED_AUDIO_EXTENSIONS
    }

    fun isSupportedVideoExtension(ext: String?): Boolean {
        val clean = ext.orEmpty().trim().trimStart('.').lowercase(Locale.ROOT)
        return clean in EXPANDED_VIDEO_EXTENSIONS
    }

    fun isSupportedExtension(ext: String?): Boolean {
        val clean = ext.orEmpty().trim().trimStart('.').lowercase(Locale.ROOT)
        return clean in EXPANDED_MEDIA_EXTENSIONS
    }

    fun isKnownNonMediaDocumentExtension(ext: String?): Boolean {
        val clean = ext.orEmpty().trim().trimStart('.').lowercase(Locale.ROOT)
        return clean in NON_MEDIA_DOCUMENT_EXTENSIONS
    }

    fun extensionRequiresFfmpegDemuxer(ext: String?): Boolean {
        val clean = ext.orEmpty().trim().trimStart('.').lowercase(Locale.ROOT)
        return clean in setOf(
            "wmv", "asf", "rm", "rmvb", "mxf", "dv", "dif", "amv", "bik", "smk",
            "swf", "wtv", "dvr-ms", "nsv", "nut", "gxf", "lxf", "roq", "str",
            "drc", "xesc", "cavs", "vc1", "mjpg", "mjpeg", "yuv", "ogm", "ogx",
            "divx", "xvid", "vro", "evo", "vob", "mod", "tod", "h264", "264",
            "h265", "265", "hevc", "wma", "ape", "wv", "dsf", "dff", "caf",
            "tta", "tak", "mpc", "mp+", "mpp", "ra", "ram", "aiff", "aif",
            "aifc", "dts", "dtsma", "dtshd", "thd", "truehd", "mlp", "ac4",
            "xm", "it", "s3m", "669", "voc", "w64", "rf64"
        )
    }

    fun isAudioMedia(
        extension: String? = null,
        mimeType: String? = null,
        detected: DetectedFormatResult? = null
    ): Boolean {
        if (detected?.isDetected == true) {
            if (detected.format.isAudioOnly) return true
        }
        val lowerMime = mimeType.orEmpty().lowercase(Locale.ROOT)
        if (lowerMime.startsWith("audio/")) return true
        val cleanExt = extension.orEmpty().trim().trimStart('.').lowercase(Locale.ROOT)
        if (cleanExt in EXPANDED_AUDIO_EXTENSIONS && !lowerMime.startsWith("video/")) {
            return true
        }
        return false
    }

    /**
     * Inspects magic bytes / container headers / playlist signatures to determine the real
     * media format regardless of misleading file extensions or HTTP Content-Type headers.
     */
    fun sniffBytes(data: ByteArray, length: Int = data.size, uriHint: String? = null): DetectedFormatResult {
        val len = length.coerceAtMost(data.size)
        if (uriHint?.startsWith("rtsp://", ignoreCase = true) == true) {
            return DetectedFormatResult(DetectedContainerFormat.RTSP)
        }
        if (len < 4) return DetectedFormatResult()

        // 1. Text-based adaptive streaming manifests (#EXTM3U, <MPD, <SmoothStreamingMedia)
        sniffTextManifest(data, len)?.let { return DetectedFormatResult(it) }

        // 1b. AMR / AMR-WB header
        if (matchesAt(data, len, 0, "#!AMR")) {
            return DetectedFormatResult(DetectedContainerFormat.AMR)
        }

        // 2. EBML header: Matroska (.mkv/.mka) or WebM (.webm)
        val ebmlOffset = findSequence(data, len, byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()), maxSearch = 64)
        if (ebmlOffset >= 0) {
            val headerAscii = String(data, ebmlOffset, (len - ebmlOffset).coerceAtMost(256), Charsets.ISO_8859_1)
                .lowercase(Locale.ROOT)
            val isMkaHint = uriHint?.substringBefore('?')?.lowercase(Locale.ROOT)?.endsWith(".mka") == true
            val fmt = when {
                headerAscii.contains("webm") -> DetectedContainerFormat.WEBM
                isMkaHint -> DetectedContainerFormat.MKA
                else -> DetectedContainerFormat.MKV
            }
            return DetectedFormatResult(fmt, leadingSkipBytes = ebmlOffset)
        }

        // 3. ISO Base Media File Format (MP4, M4A, M4V, MOV, 3GP, fMP4)
        sniffIsoBmff(data, len, uriHint)?.let { return it }

        // 4. RIFF / IFF containers: AVI, WAV, AIFF
        if (matchesAt(data, len, 0, "RIFF") && len >= 12) {
            return when {
                matchesAt(data, len, 8, "AVI ") -> DetectedFormatResult(DetectedContainerFormat.AVI)
                matchesAt(data, len, 8, "WAVE") -> DetectedFormatResult(DetectedContainerFormat.WAV)
                else -> DetectedFormatResult()
            }
        }
        if (matchesAt(data, len, 0, "FORM") && len >= 12 &&
            (matchesAt(data, len, 8, "AIFF") || matchesAt(data, len, 8, "AIFC"))
        ) {
            return DetectedFormatResult(DetectedContainerFormat.AIFF)
        }

        // 5. Flash Video (FLV)
        if (data[0] == 'F'.code.toByte() && data[1] == 'L'.code.toByte() && data[2] == 'V'.code.toByte() && data[3] == 0x01.toByte()) {
            return DetectedFormatResult(DetectedContainerFormat.FLV)
        }

        // 6. Windows Media ASF / WMV / WMA (GUID 30 26 B2 75 8E 66 CF 11 A6 D9 00 AA 00 62 CE 6C)
        val asfMagic = byteArrayOf(
            0x30, 0x26, 0xB2.toByte(), 0x75,
            0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11
        )
        if (findSequence(data, len, asfMagic, maxSearch = 16) == 0) {
            val isWmaHint = uriHint?.substringBefore('?')?.lowercase(Locale.ROOT)?.endsWith(".wma") == true
            return DetectedFormatResult(if (isWmaHint) DetectedContainerFormat.WMA else DetectedContainerFormat.ASF_WMV)
        }

        // 7. RealMedia (.RMF)
        if (matchesAt(data, len, 0, ".RMF")) {
            return DetectedFormatResult(DetectedContainerFormat.REALMEDIA)
        }

        // 8. Ogg container (.ogv, .ogm, .ogg, .oga, .opus)
        val oggOffset = findSequence(data, len, "OggS".toByteArray(Charsets.US_ASCII), maxSearch = 64)
        if (oggOffset >= 0) {
            val preview = String(data, oggOffset, (len - oggOffset).coerceAtMost(256), Charsets.ISO_8859_1)
            val lowerUri = uriHint?.substringBefore('?')?.lowercase(Locale.ROOT).orEmpty()
            val fmt = when {
                preview.contains("OpusHead") -> DetectedContainerFormat.OPUS
                preview.contains("theora", ignoreCase = true) || lowerUri.endsWith(".ogv") || lowerUri.endsWith(".ogm") ->
                    DetectedContainerFormat.OGG
                preview.contains("vorbis", ignoreCase = true) || preview.contains("fLaC") ||
                    lowerUri.endsWith(".ogg") || lowerUri.endsWith(".oga") || lowerUri.endsWith(".spx") ->
                    DetectedContainerFormat.OGG_AUDIO
                else -> DetectedContainerFormat.OGG
            }
            return DetectedFormatResult(fmt, leadingSkipBytes = oggOffset)
        }

        // 9. FLAC, MIDI, MXF, SWF, BIK, APE, WavPack, DSF, CAF
        if (matchesAt(data, len, 0, "fLaC")) {
            return DetectedFormatResult(DetectedContainerFormat.FLAC)
        }
        if (matchesAt(data, len, 0, "MThd")) {
            return DetectedFormatResult(DetectedContainerFormat.MIDI)
        }
        val mxfMagic = byteArrayOf(0x06, 0x0E, 0x2B, 0x34)
        if (findSequence(data, len, mxfMagic, maxSearch = 64) >= 0) {
            return DetectedFormatResult(DetectedContainerFormat.MXF)
        }
        if (matchesAt(data, len, 0, "FWS") || matchesAt(data, len, 0, "CWS") || matchesAt(data, len, 0, "ZWS")) {
            return DetectedFormatResult(DetectedContainerFormat.SWF)
        }
        if (matchesAt(data, len, 0, "BIK")) {
            return DetectedFormatResult(DetectedContainerFormat.BIK)
        }
        if (matchesAt(data, len, 0, "MAC ")) {
            return DetectedFormatResult(DetectedContainerFormat.APE)
        }
        if (matchesAt(data, len, 0, "wvpk")) {
            return DetectedFormatResult(DetectedContainerFormat.WAVPACK)
        }
        if (matchesAt(data, len, 0, "DSD ")) {
            return DetectedFormatResult(DetectedContainerFormat.DSF)
        }
        if (matchesAt(data, len, 0, "caff")) {
            return DetectedFormatResult(DetectedContainerFormat.CAF)
        }

        // 10. MPEG-TS (188-byte stride) and M2TS / AVCHD BDAV (192-byte stride with 4-byte timestamp)
        sniffTransportStream(data, len)?.let { return it }

        // 11. MPEG-PS (.mpg, .mpeg, .vob, .dat, .mod, .tod)
        val psPack = findSequence(data, len, byteArrayOf(0x00, 0x00, 0x01, 0xBA.toByte()), maxSearch = 2048)
        if (psPack >= 0) {
            return DetectedFormatResult(DetectedContainerFormat.MPEG_PS, leadingSkipBytes = psPack)
        }
        val psSeq = findSequence(data, len, byteArrayOf(0x00, 0x00, 0x01, 0xB3.toByte()), maxSearch = 2048)
        if (psSeq >= 0) {
            return DetectedFormatResult(DetectedContainerFormat.MPEG_PS, leadingSkipBytes = psSeq)
        }

        // 12. MP3 (ID3 tag or MPEG audio frame sync), ADTS AAC, AC-3
        if (matchesAt(data, len, 0, "ID3")) {
            return DetectedFormatResult(DetectedContainerFormat.MP3)
        }
        if (len >= 2) {
            val b0 = data[0].toInt() and 0xFF
            val b1 = data[1].toInt() and 0xFF
            if (b0 == 0x0B && b1 == 0x77) {
                return DetectedFormatResult(DetectedContainerFormat.AC3)
            }
            if (b0 == 0xFF && (b1 == 0xF1 || b1 == 0xF9)) {
                return DetectedFormatResult(DetectedContainerFormat.ADTS_AAC)
            }
            if (b0 == 0xFF && (b1 and 0xE0) == 0xE0 && (b1 and 0x06) != 0x00) {
                return DetectedFormatResult(DetectedContainerFormat.MP3)
            }
        }

        return DetectedFormatResult()
    }

    private fun sniffTextManifest(data: ByteArray, len: Int): DetectedContainerFormat? {
        var offset = 0
        if (len >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()) {
            offset = 3
        }
        while (offset < len && (data[offset] == ' '.code.toByte() || data[offset] == '\t'.code.toByte() ||
                data[offset] == '\r'.code.toByte() || data[offset] == '\n'.code.toByte())
        ) {
            offset++
        }
        if (offset >= len) return null
        val preview = String(data, offset, (len - offset).coerceAtMost(1024), Charsets.UTF_8)
        val upper = preview.uppercase(Locale.ROOT)
        return when {
            upper.startsWith("#EXTM3U") -> DetectedContainerFormat.HLS
            upper.contains("<MPD") && (upper.contains("URN:MPEG:DASH") || upper.contains("MEDIA") || upper.contains("MINBUFFERTIME")) ->
                DetectedContainerFormat.DASH
            upper.contains("<SMOOTHSTREAMINGMEDIA") -> DetectedContainerFormat.SMOOTH_STREAMING
            else -> null
        }
    }

    private fun sniffIsoBmff(data: ByteArray, len: Int, uriHint: String? = null): DetectedFormatResult? {
        // Check standard box at offset 4 (`ftyp`, `moov`, `mdat`, `styp`, `sidx`, `free`, `wide`)
        val boxOffsets = listOf(4, findSequence(data, len, "ftyp".toByteArray(Charsets.US_ASCII), maxSearch = 64))
        for (pos in boxOffsets) {
            if (pos < 4 || pos + 4 > len) continue
            val tag = String(data, pos, 4, Charsets.US_ASCII)
            if (tag == "ftyp" || tag == "styp") {
                val brand = if (pos + 8 <= len) String(data, pos + 4, 4, Charsets.US_ASCII) else ""
                val lowerUri = uriHint?.substringBefore('?')?.lowercase(Locale.ROOT).orEmpty()
                val fmt = when {
                    brand == "M4A " || brand == "M4B " || brand == "M4P " ||
                        lowerUri.endsWith(".m4a") || lowerUri.endsWith(".m4b") || lowerUri.endsWith(".alac") ->
                        DetectedContainerFormat.M4A
                    brand == "qt  " -> DetectedContainerFormat.MOV
                    brand.startsWith("3gp") || brand.startsWith("3g2") -> DetectedContainerFormat.THREE_GP
                    brand == "dash" || brand == "msdh" || brand == "cmfc" || brand == "iso5" || brand == "iso6" ->
                        DetectedContainerFormat.FMP4
                    else -> DetectedContainerFormat.MP4
                }
                return DetectedFormatResult(fmt, leadingSkipBytes = (pos - 4).coerceAtLeast(0))
            }
            if (pos == 4 && (tag == "moov" || tag == "mdat" || tag == "free" || tag == "wide" || tag == "skip")) {
                return DetectedFormatResult(DetectedContainerFormat.MP4)
            }
        }
        return null
    }

    private fun sniffTransportStream(data: ByteArray, len: Int): DetectedFormatResult? {
        // Standard 188-byte MPEG-TS: requires >= 2 sync bytes 188 bytes apart (prefer 3 if buffer allows)
        val maxStart188 = minOf(4096, len - 189)
        if (maxStart188 >= 0) {
            for (start in 0..maxStart188) {
                if (data[start] == 0x47.toByte() && data[start + 188] == 0x47.toByte()) {
                    val thirdOk = start + 376 >= len || data[start + 376] == 0x47.toByte()
                    if (thirdOk) {
                        return DetectedFormatResult(DetectedContainerFormat.MPEG_TS, leadingSkipBytes = start)
                    }
                }
            }
        }

        // 192-byte BDAV M2TS (.m2ts / .mts): 4-byte timestamp followed by 0x47 at stride 192
        val maxStart192 = minOf(4096, len - 197)
        if (maxStart192 >= 0) {
            for (start in 0..maxStart192) {
                val syncOffset = start + 4
                if (syncOffset + 192 < len &&
                    data[syncOffset] == 0x47.toByte() &&
                    data[syncOffset + 192] == 0x47.toByte()
                ) {
                    val thirdOk = syncOffset + 384 >= len || data[syncOffset + 384] == 0x47.toByte()
                    if (thirdOk) {
                        return DetectedFormatResult(DetectedContainerFormat.M2TS_BDAV, leadingSkipBytes = start)
                    }
                }
            }
        }
        return null
    }

    fun sniffUri(
        context: Context,
        uriString: String,
        okHttpClient: OkHttpClient? = null
    ): DetectedFormatResult {
        if (uriString.startsWith("rtsp://", ignoreCase = true)) {
            return DetectedFormatResult(DetectedContainerFormat.RTSP)
        }
        val uri = Uri.parse(uriString)
        val scheme = uri.scheme.orEmpty().lowercase(Locale.ROOT)
        return runCatching {
            when (scheme) {
                "content" -> {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buf = ByteArray(SNIFF_BUFFER_SIZE)
                        val read = readUpTo(stream, buf)
                        sniffBytes(buf, read, uriString)
                    } ?: DetectedFormatResult()
                }
                "file", "" -> {
                    val path = uri.path ?: uriString
                    FileInputStream(File(path)).use { stream ->
                        val buf = ByteArray(SNIFF_BUFFER_SIZE)
                        val read = readUpTo(stream, buf)
                        sniffBytes(buf, read, uriString)
                    }
                }
                "smb" -> {
                    val smb = SmbDataSource()
                    try {
                        smb.open(DataSpec.Builder().setUri(uri).setPosition(0).setLength(SNIFF_BUFFER_SIZE.toLong()).build())
                        val buf = ByteArray(SNIFF_BUFFER_SIZE)
                        var total = 0
                        while (total < buf.size) {
                            val r = smb.read(buf, total, buf.size - total)
                            if (r <= 0) break
                            total += r
                        }
                        sniffBytes(buf, total, uriString)
                    } finally {
                        runCatching { smb.close() }
                    }
                }
                "http", "https" -> {
                    val client = okHttpClient ?: OkHttpClient()
                    val reqBuilder = Request.Builder()
                        .url(uriString)
                        .header("Range", "bytes=0-${SNIFF_BUFFER_SIZE - 1}")
                        .header("User-Agent", "HDPlayerAndroid/1.0")
                    val userInfo = uri.userInfo
                    if (!userInfo.isNullOrBlank()) {
                        val parts = userInfo.split(":", limit = 2)
                        reqBuilder.header(
                            "Authorization",
                            Credentials.basic(Uri.decode(parts[0]), Uri.decode(parts.getOrElse(1) { "" }))
                        )
                    }
                    client.newCall(reqBuilder.build()).execute().use { res ->
                        if (!res.isSuccessful) return DetectedFormatResult()
                        val bodyStream = res.body?.byteStream() ?: return DetectedFormatResult()
                        val buf = ByteArray(SNIFF_BUFFER_SIZE)
                        val read = readUpTo(bodyStream, buf)
                        sniffBytes(buf, read, uriString)
                    }
                }
                else -> DetectedFormatResult()
            }
        }.getOrDefault(DetectedFormatResult())
    }

    private fun readUpTo(stream: java.io.InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val r = stream.read(dest, total, dest.size - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private fun matchesAt(data: ByteArray, len: Int, offset: Int, ascii: String): Boolean {
        if (offset < 0 || offset + ascii.length > len) return false
        for (i in ascii.indices) {
            if (data[offset + i] != ascii[i].code.toByte()) return false
        }
        return true
    }

    private fun findSequence(data: ByteArray, len: Int, pattern: ByteArray, maxSearch: Int): Int {
        val limit = minOf(len - pattern.size, maxSearch)
        if (limit < 0) return -1
        for (i in 0..limit) {
            var matched = true
            for (j in pattern.indices) {
                if (data[i + j] != pattern[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return i
        }
        return -1
    }
}

/**
 * Reorders Media3's [ExtractorsFactory] list so the extractor matching the magic-byte-sniffed
 * [preferredFormat] is tried FIRST regardless of file extension or HTTP Content-Type header,
 * while keeping all remaining Media3 extractors as automatic fallbacks.
 */
@OptIn(UnstableApi::class)
class SmartExtractorsFactory(
    private val delegateFactory: ExtractorsFactory,
    private val preferredFormat: DetectedContainerFormat
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> {
        val all = delegateFactory.createExtractors()
        if (preferredFormat == DetectedContainerFormat.UNKNOWN || all.size <= 1) {
            return all
        }
        val prioritized = mutableListOf<Extractor>()
        val others = mutableListOf<Extractor>()
        for (ext in all) {
            if (matchesPreferred(ext, preferredFormat)) {
                prioritized.add(ext)
            } else {
                others.add(ext)
            }
        }
        return (prioritized + others).toTypedArray()
    }

    override fun createExtractors(
        uri: Uri,
        responseHeaders: MutableMap<String, MutableList<String>>
    ): Array<Extractor> {
        // Deliberately bypass URI extension & HTTP Content-Type ordering so misnamed files
        // prioritize the magic-byte-detected container extractor first.
        return createExtractors()
    }

    private fun matchesPreferred(ext: Extractor, format: DetectedContainerFormat): Boolean {
        return when (format) {
            DetectedContainerFormat.MP4,
            DetectedContainerFormat.M4A,
            DetectedContainerFormat.MOV,
            DetectedContainerFormat.THREE_GP -> ext is Mp4Extractor || ext is FragmentedMp4Extractor
            DetectedContainerFormat.FMP4 -> ext is FragmentedMp4Extractor || ext is Mp4Extractor
            DetectedContainerFormat.MKV,
            DetectedContainerFormat.MKA,
            DetectedContainerFormat.WEBM -> ext is MatroskaExtractor
            DetectedContainerFormat.AVI -> ext is AviExtractor
            DetectedContainerFormat.FLV -> ext is FlvExtractor
            DetectedContainerFormat.MPEG_TS,
            DetectedContainerFormat.M2TS_BDAV -> ext is TsExtractor
            DetectedContainerFormat.MPEG_PS -> ext is PsExtractor
            DetectedContainerFormat.OGG,
            DetectedContainerFormat.OGG_AUDIO,
            DetectedContainerFormat.OPUS -> ext is OggExtractor
            DetectedContainerFormat.MP3 -> ext is Mp3Extractor
            DetectedContainerFormat.ADTS_AAC -> ext is AdtsExtractor
            DetectedContainerFormat.FLAC -> ext is FlacExtractor
            DetectedContainerFormat.WAV -> ext is WavExtractor
            DetectedContainerFormat.AMR -> ext.javaClass.simpleName == "AmrExtractor"
            DetectedContainerFormat.AC3 -> ext.javaClass.simpleName == "Ac3Extractor"
            DetectedContainerFormat.MIDI -> ext.javaClass.simpleName == "MidiExtractor"
            else -> false
        }
    }
}

/**
 * Translates 192-byte BDAV M2TS streams (.m2ts / .mts, 4-byte arrival timestamp + 188-byte TS packet)
 * into a standard 188-byte MPEG-TS stream so Media3 [TsExtractor] can parse and seek them directly.
 */
@OptIn(UnstableApi::class)
class M2ts192DataSource(
    private val upstream: DataSource,
    private val initialOffsetBytes: Long = 0L
) : BaseDataSource(true) {

    private var logicalPosition: Long = 0L
    private var logicalRemaining: Long = C.LENGTH_UNSET.toLong()
    private val packetScratch = ByteArray(192 * 64)

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val requestedLogicalPos = dataSpec.position.coerceAtLeast(0L)
        logicalPosition = requestedLogicalPos

        val packetIndex = requestedLogicalPos / 188L
        val inPacketOffset = requestedLogicalPos % 188L
        val physicalStart = initialOffsetBytes + packetIndex * 192L + 4L + inPacketOffset

        val upstreamLength = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            // Map requested logical byte range generously to physical range
            val packetsNeeded = ((inPacketOffset + dataSpec.length + 187L) / 188L).coerceAtLeast(1L)
            packetsNeeded * 192L
        } else {
            C.LENGTH_UNSET.toLong()
        }

        val upstreamSpec = dataSpec.buildUpon()
            .setPosition(physicalStart)
            .setLength(upstreamLength)
            .build()

        val physicalTotalRemaining = upstream.open(upstreamSpec)
        logicalRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            physicalTotalRemaining != C.LENGTH_UNSET.toLong() -> {
                val fullPackets = (physicalTotalRemaining + 4L) / 192L
                (fullPackets * 188L - inPacketOffset).coerceAtLeast(0L)
            }
            else -> C.LENGTH_UNSET.toLong()
        }
        transferStarted(dataSpec)
        return logicalRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (logicalRemaining == 0L) return C.RESULT_END_OF_INPUT

        val maxToDeliver = if (logicalRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), logicalRemaining).toInt()
        } else {
            length
        }
        if (maxToDeliver <= 0) return C.RESULT_END_OF_INPUT

        var delivered = 0
        val out = ByteArrayOutputStream(maxToDeliver)
        while (delivered < maxToDeliver) {
            val inPacketPos = (logicalPosition % 188L).toInt()
            val bytesLeftInPacket = 188 - inPacketPos
            val want = minOf(bytesLeftInPacket, maxToDeliver - delivered)
            val r = upstream.read(packetScratch, 0, want)
            if (r == C.RESULT_END_OF_INPUT) break
            out.write(packetScratch, 0, r)
            delivered += r
            logicalPosition += r
            if (logicalRemaining != C.LENGTH_UNSET.toLong()) {
                logicalRemaining = (logicalRemaining - r).coerceAtLeast(0L)
            }
            // If we just completed a 188-byte payload, skip the next 4-byte BDAV arrival timestamp
            if (logicalPosition % 188L == 0L) {
                var skipped = 0
                while (skipped < 4) {
                    val s = upstream.read(packetScratch, 0, 4 - skipped)
                    if (s == C.RESULT_END_OF_INPUT) break
                    skipped += s
                }
                if (skipped < 4) break
            }
        }
        if (delivered == 0) return C.RESULT_END_OF_INPUT
        val bytes = out.toByteArray()
        System.arraycopy(bytes, 0, buffer, offset, delivered)
        bytesTransferred(delivered)
        return delivered
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        try {
            upstream.close()
        } finally {
            transferEnded()
        }
    }
}

/**
 * Skips [skipBytes] leading junk bytes at the start of a misnamed/corrupted stream so
 * extractors find the true container sync header at position 0.
 */
@OptIn(UnstableApi::class)
class OffsetSkippingDataSource(
    private val upstream: DataSource,
    private val skipBytes: Long
) : BaseDataSource(true) {

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val adjusted = dataSpec.buildUpon()
            .setPosition(dataSpec.position + skipBytes)
            .build()
        val len = upstream.open(adjusted)
        transferStarted(dataSpec)
        return len
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = upstream.read(buffer, offset, length)
        if (read > 0) bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        try {
            upstream.close()
        } finally {
            transferEnded()
        }
    }
}
