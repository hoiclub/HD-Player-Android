package com.example.data.lan

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.example.data.local.LanProtocol
import com.example.data.local.LanServerEntity
import com.example.data.repository.SUPPORTED_MEDIA_EXTENSIONS
import com.example.player.format.MediaFormatDetector
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.StringReader
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LanCopyResult(
    val savedUri: Uri,
    val displayName: String,
    val bytesCopied: Long,
    val isAudio: Boolean = false
)

class LanBrowserRepository {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun browse(server: LanServerEntity, pathOrObjectId: String): List<LanRemoteEntry> =
        withContext(Dispatchers.IO) {
            when (server.protocol) {
                LanProtocol.SMB -> browseSmb(server, pathOrObjectId)
                LanProtocol.DLNA -> browseDlna(server, pathOrObjectId.ifBlank { "0" })
                LanProtocol.WEBDAV -> browseWebDav(server, pathOrObjectId)
                LanProtocol.HTTP -> browseHttp(server, pathOrObjectId)
            }
        }

    private fun browseSmb(server: LanServerEntity, relativePath: String): List<LanRemoteEntry> {
        val cleanBase = server.basePath.trim('/')
        if (cleanBase.isEmpty()) {
            throw IllegalArgumentException(
                "Vui lòng nhập tên thư mục chia sẻ (Share Name) trong đường dẫn gốc, ví dụ: Movies hoặc Shared"
            )
        }
        val shareName = cleanBase.substringBefore('/')
        val baseSubPath = cleanBase.substringAfter('/', "")
        val combinedSubPath = listOf(baseSubPath, relativePath.trim('/'))
            .filter { it.isNotEmpty() }
            .joinToString("\\")

        val client = SMBClient()
        return client.use { c ->
            c.connect(server.host, server.port).use { conn ->
                val auth = if (server.username.isNotBlank()) {
                    AuthenticationContext(server.username, server.password.toCharArray(), "")
                } else {
                    AuthenticationContext.anonymous()
                }
                conn.authenticate(auth).use { session ->
                    val share = session.connectShare(shareName) as DiskShare
                    share.use { disk ->
                        val items = disk.list(combinedSubPath)
                        items.mapNotNull { info ->
                            val name = info.fileName
                            if (name == "." || name == "..") return@mapNotNull null
                            val isDir = EnumWithValue.EnumUtils.isSet(
                                info.fileAttributes,
                                FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                            )
                            val nextRelative = listOf(relativePath.trim('/'), name)
                                .filter { it.isNotEmpty() }
                                .joinToString("/")

                            if (isDir) {
                                LanRemoteEntry(
                                    id = "smb_dir_$nextRelative",
                                    name = name,
                                    isDirectory = true,
                                    pathOrUrl = nextRelative
                                )
                            } else {
                                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                                if (ext !in SUPPORTED_MEDIA_EXTENSIONS && ext !in setOf("bin", "dat", "strm")) return@mapNotNull null
                                val isAudio = MediaFormatDetector.isAudioMedia(extension = ext)
                                val userInfo = if (server.username.isNotBlank()) {
                                    "${Uri.encode(server.username)}:${Uri.encode(server.password)}@"
                                } else ""
                                val encodedSegments = listOf(shareName, baseSubPath, nextRelative)
                                    .filter { it.isNotEmpty() }
                                    .flatMap { it.split('/', '\\') }
                                    .filter { it.isNotEmpty() }
                                    .joinToString("/") { Uri.encode(it) }
                                val smbUri = "smb://$userInfo${server.host}:${server.port}/$encodedSegments"

                                LanRemoteEntry(
                                    id = "smb_file_$smbUri",
                                    name = name,
                                    isDirectory = false,
                                    pathOrUrl = smbUri,
                                    sizeBytes = info.endOfFile,
                                    extension = ext.uppercase(Locale.ROOT),
                                    mimeType = if (isAudio) "audio/*" else "video/*",
                                    isAudio = isAudio
                                )
                            }
                        }.distinctBy { it.id }
                            .sortedWith(compareByDescending<LanRemoteEntry> { it.isDirectory }.thenBy { it.name })
                    }
                }
            }
        }
    }

    private fun browseDlna(server: LanServerEntity, objectId: String): List<LanRemoteEntry> {
        val controlUrl = server.controlUrl.ifBlank {
            "http://${server.host}:${server.port}/ctl/ContentDir"
        }
        val soapBody = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                  <ObjectID>$objectId</ObjectID>
                  <BrowseFlag>BrowseDirectChildren</BrowseFlag>
                  <Filter>*</Filter>
                  <StartingIndex>0</StartingIndex>
                  <RequestedCount>200</RequestedCount>
                  <SortCriteria></SortCriteria>
                </u:Browse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        val request = Request.Builder()
            .url(controlUrl)
            .addHeader("SOAPACTION", "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"")
            .post(soapBody.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
            .build()

        val xmlResponse = httpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("DLNA HTTP ${res.code}")
            res.body?.string().orEmpty()
        }

        val didlXml = extractSoapResult(xmlResponse) ?: return emptyList()
        return parseDidlLite(didlXml)
    }

    private fun extractSoapResult(soapXml: String): String? {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(soapXml))
        var event = parser.eventType
        var currentTag = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> currentTag = parser.name
                XmlPullParser.TEXT -> {
                    if (currentTag == "Result") {
                        return parser.text
                    }
                }
            }
            event = parser.next()
        }
        return null
    }

    private fun parseDidlLite(didlXml: String): List<LanRemoteEntry> {
        val results = mutableListOf<LanRemoteEntry>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(didlXml))

        var event = parser.eventType
        var inContainer = false
        var inItem = false
        var id = ""
        var title = ""
        var resUrl = ""
        var resSize = 0L
        var resMime = "video/*"
        var currentTag = ""

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    when (currentTag) {
                        "container" -> {
                            inContainer = true
                            id = parser.getAttributeValue(null, "id").orEmpty()
                            title = ""
                        }
                        "item" -> {
                            inItem = true
                            id = parser.getAttributeValue(null, "id").orEmpty()
                            title = ""
                            resUrl = ""
                            resSize = 0L
                            resMime = "video/*"
                        }
                        "res" -> if (inItem) {
                            resSize = parser.getAttributeValue(null, "size")?.toLongOrNull() ?: 0L
                            val protocolInfo = parser.getAttributeValue(null, "protocolInfo").orEmpty()
                            if (protocolInfo.contains("video/") || protocolInfo.contains("audio/")) {
                                resMime = protocolInfo.substringAfter("http-get:*:").substringBefore(":")
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.trim()
                    if (text.isNotEmpty()) {
                        if (currentTag == "title") title = text
                        if (currentTag == "res" && inItem && resUrl.isEmpty()) resUrl = text
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "container" -> {
                            if (inContainer && title.isNotEmpty()) {
                                results.add(
                                    LanRemoteEntry(
                                        id = "dlna_dir_$id",
                                        name = title,
                                        isDirectory = true,
                                        pathOrUrl = id,
                                        objectId = id
                                    )
                                )
                            }
                            inContainer = false
                        }
                        "item" -> {
                            if (inItem && resUrl.isNotEmpty()) {
                                val ext = resUrl.substringAfterLast('.', "")
                                    .substringBefore('?')
                                    .uppercase(Locale.ROOT)
                                    .ifBlank { "STREAM" }
                                val isAudio = MediaFormatDetector.isAudioMedia(extension = ext, mimeType = resMime)
                                results.add(
                                    LanRemoteEntry(
                                        id = "dlna_item_$id",
                                        name = title.ifBlank { if (isAudio) "Audio" else "Video" },
                                        isDirectory = false,
                                        pathOrUrl = resUrl,
                                        sizeBytes = resSize,
                                        extension = ext,
                                        mimeType = resMime,
                                        isAudio = isAudio
                                    )
                                )
                            }
                            inItem = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return results.distinctBy { it.id }
    }

    private fun browseWebDav(server: LanServerEntity, path: String): List<LanRemoteEntry> {
        val url = buildHttpUrl(server, path)
        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", "".toRequestBody("application/xml".toMediaType()))
            .addHeader("Depth", "1")
        if (server.username.isNotBlank()) {
            reqBuilder.addHeader("Authorization", Credentials.basic(server.username, server.password))
        }
        val xml = httpClient.newCall(reqBuilder.build()).execute().use { res ->
            if (!res.isSuccessful && res.code != 207) {
                return browseHttp(server, path)
            }
            res.body?.string().orEmpty()
        }
        val entries = mutableListOf<LanRemoteEntry>()
        val hrefRegex = Regex("<(?:[a-zA-Z0-9]+:)?href>([^<]+)</(?:[a-zA-Z0-9]+:)?href>", RegexOption.IGNORE_CASE)
        val baseUri = Uri.parse(url)
        hrefRegex.findAll(xml).forEach { match ->
            val rawHref = match.groupValues[1].trim()
            val resolved = if (rawHref.startsWith("http")) rawHref else {
                "http://${server.host}:${server.port}$rawHref"
            }
            val normalizedHref = resolved.trimEnd('/')
            val normalizedUrl = url.trimEnd('/')
            if (normalizedHref == normalizedUrl) return@forEach

            val isDir = rawHref.endsWith("/")
            val decodedName = runCatching {
                URLDecoder.decode(normalizedHref.substringAfterLast('/'), "UTF-8")
            }.getOrDefault(normalizedHref.substringAfterLast('/'))

            if (isDir) {
                entries.add(
                    LanRemoteEntry(
                        id = "dav_dir_$resolved",
                        name = decodedName,
                        isDirectory = true,
                        pathOrUrl = Uri.parse(resolved).path.orEmpty()
                    )
                )
            } else {
                val ext = decodedName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext in SUPPORTED_MEDIA_EXTENSIONS || ext in setOf("bin", "dat", "strm")) {
                    val isAudio = MediaFormatDetector.isAudioMedia(extension = ext)
                    val authedUrl = if (server.username.isNotBlank()) {
                        "${baseUri.scheme}://${Uri.encode(server.username)}:${Uri.encode(server.password)}@${server.host}:${server.port}${Uri.parse(resolved).path}"
                    } else resolved
                    entries.add(
                        LanRemoteEntry(
                            id = "dav_file_$resolved",
                            name = decodedName,
                            isDirectory = false,
                            pathOrUrl = authedUrl,
                            extension = ext.uppercase(Locale.ROOT),
                            mimeType = if (isAudio) "audio/*" else "video/*",
                            isAudio = isAudio
                        )
                    )
                }
            }
        }
        return entries.distinctBy { it.id }
            .sortedWith(compareByDescending<LanRemoteEntry> { it.isDirectory }.thenBy { it.name })
    }

    private fun browseHttp(server: LanServerEntity, path: String): List<LanRemoteEntry> {
        val url = buildHttpUrl(server, path)
        val reqBuilder = Request.Builder().url(url).get()
        if (server.username.isNotBlank()) {
            reqBuilder.addHeader("Authorization", Credentials.basic(server.username, server.password))
        }
        val html = httpClient.newCall(reqBuilder.build()).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
            res.body?.string().orEmpty()
        }

        val entries = mutableListOf<LanRemoteEntry>()
        val linkRegex = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val basePath = Uri.parse(url).path.orEmpty().trimEnd('/')
        linkRegex.findAll(html).forEach { match ->
            val href = match.groupValues[1].trim()
            if (href.startsWith("?") || href.startsWith("#") || href == "../" || href == "/") return@forEach

            val isDir = href.endsWith("/")
            val resolved = when {
                href.startsWith("http://") || href.startsWith("https://") -> href
                href.startsWith("/") -> "http://${server.host}:${server.port}$href"
                else -> "${url.trimEnd('/')}/$href"
            }
            val cleanName = runCatching {
                URLDecoder.decode(href.trimEnd('/').substringAfterLast('/'), "UTF-8")
            }.getOrDefault(href.trimEnd('/').substringAfterLast('/'))

            if (cleanName.isBlank() || cleanName == "..") return@forEach

            if (isDir) {
                val nextPath = Uri.parse(resolved).path.orEmpty()
                if (nextPath.trimEnd('/') == basePath) return@forEach
                entries.add(
                    LanRemoteEntry(
                        id = "http_dir_$resolved",
                        name = cleanName,
                        isDirectory = true,
                        pathOrUrl = nextPath
                    )
                )
            } else {
                val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext in SUPPORTED_MEDIA_EXTENSIONS || ext in setOf("bin", "dat", "strm")) {
                    val isAudio = MediaFormatDetector.isAudioMedia(extension = ext)
                    entries.add(
                        LanRemoteEntry(
                            id = "http_file_$resolved",
                            name = cleanName,
                            isDirectory = false,
                            pathOrUrl = resolved,
                            extension = ext.uppercase(Locale.ROOT),
                            mimeType = if (isAudio) "audio/*" else "video/*",
                            isAudio = isAudio
                        )
                    )
                }
            }
        }
        return entries.distinctBy { it.pathOrUrl }
            .sortedWith(compareByDescending<LanRemoteEntry> { it.isDirectory }.thenBy { it.name })
    }

    private fun buildHttpUrl(server: LanServerEntity, path: String): String {
        val targetPath = if (path.isNotBlank()) path else server.basePath
        val normalized = if (targetPath.startsWith("/")) targetPath else "/$targetPath"
        return "http://${server.host}:${server.port}${normalized.replace("//", "/")}"
    }

    @OptIn(UnstableApi::class)
    suspend fun copyFileToMobile(
        context: Context,
        entry: LanRemoteEntry,
        onProgress: (bytesCopied: Long, totalBytes: Long) -> Unit
    ): LanCopyResult = withContext(Dispatchers.IO) {
        val safeName = sanitizeDisplayFileName(entry.name, entry.extension)
        val isAudio = entry.isAudio || MediaFormatDetector.isAudioMedia(entry.extension, entry.mimeType)
        val mimeType = resolveMediaMimeType(safeName, entry.mimeType, isAudio)
        val streamClient = httpClient.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        var pendingMediaUri: Uri? = null
        var legacyFile: File? = null
        var outputStream: OutputStream? = null

        try {
            val destinationUri: Uri
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val inserted = if (isAudio) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, safeName)
                        put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/HD Player")
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("Không thể tạo tệp lưu trong Music/HD Player")
                } else {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                        put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/HD Player")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                    resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("Không thể tạo tệp lưu trong Movies/HD Player")
                }
                pendingMediaUri = inserted
                destinationUri = inserted
                outputStream = resolver.openOutputStream(inserted)
                    ?: throw IOException("Không thể mở luồng ghi vào bộ nhớ máy")
            } else {
                val baseEnv = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
                val targetDir = context.getExternalFilesDir(baseEnv)
                    ?: File(context.filesDir, if (isAudio) "Music" else "Movies")
                if (!targetDir.exists()) targetDir.mkdirs()
                val outFile = createUniqueFile(targetDir, safeName)
                legacyFile = outFile
                destinationUri = Uri.fromFile(outFile)
                outputStream = FileOutputStream(outFile)
            }

            val totalCopied = if (entry.pathOrUrl.startsWith("smb://", ignoreCase = true)) {
                copyFromSmb(
                    smbUrl = entry.pathOrUrl,
                    fallbackSize = entry.sizeBytes,
                    output = outputStream,
                    onProgress = onProgress
                )
            } else {
                copyFromHttp(
                    client = streamClient,
                    rawUrl = entry.pathOrUrl,
                    fallbackSize = entry.sizeBytes,
                    output = outputStream,
                    onProgress = onProgress
                )
            }

            outputStream.flush()
            outputStream.close()
            outputStream = null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pendingMediaUri != null) {
                val doneValues = ContentValues().apply {
                    put(
                        if (isAudio) MediaStore.Audio.Media.IS_PENDING else MediaStore.Video.Media.IS_PENDING,
                        0
                    )
                }
                context.contentResolver.update(pendingMediaUri, doneValues, null, null)
                pendingMediaUri = null
            }
            legacyFile = null

            LanCopyResult(
                savedUri = destinationUri,
                displayName = safeName,
                bytesCopied = totalCopied,
                isAudio = isAudio
            )
        } catch (t: Throwable) {
            runCatching { outputStream?.close() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pendingMediaUri != null) {
                runCatching { context.contentResolver.delete(pendingMediaUri, null, null) }
            }
            legacyFile?.let { file ->
                runCatching { if (file.exists()) file.delete() }
            }
            throw t
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun copyFromSmb(
        smbUrl: String,
        fallbackSize: Long,
        output: OutputStream,
        onProgress: (bytesCopied: Long, totalBytes: Long) -> Unit
    ): Long {
        val smbSource = SmbDataSource()
        return try {
            val openedLength = smbSource.open(DataSpec(Uri.parse(smbUrl)))
            val totalBytes = when {
                openedLength > 0L && openedLength != C.LENGTH_UNSET.toLong() -> openedLength
                fallbackSize > 0L -> fallbackSize
                else -> -1L
            }
            onProgress(0L, totalBytes)
            val buffer = ByteArray(64 * 1024)
            var copied = 0L
            var lastReported = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = smbSource.read(buffer, 0, buffer.size)
                if (read == C.RESULT_END_OF_INPUT || read < 0) break
                if (read == 0) continue
                output.write(buffer, 0, read)
                copied += read
                if (copied - lastReported >= 128 * 1024L) {
                    lastReported = copied
                    onProgress(copied, totalBytes)
                }
            }
            onProgress(copied, totalBytes)
            copied
        } finally {
            runCatching { smbSource.close() }
        }
    }

    private suspend fun copyFromHttp(
        client: OkHttpClient,
        rawUrl: String,
        fallbackSize: Long,
        output: OutputStream,
        onProgress: (bytesCopied: Long, totalBytes: Long) -> Unit
    ): Long {
        val parsed = Uri.parse(rawUrl)
        val userInfo = parsed.userInfo
        val cleanUrl = if (!userInfo.isNullOrBlank()) {
            parsed.buildUpon().encodedAuthority(
                "${parsed.host}${if (parsed.port > 0) ":${parsed.port}" else ""}"
            ).build().toString()
        } else {
            rawUrl
        }
        val reqBuilder = Request.Builder().url(cleanUrl).get()
        if (!userInfo.isNullOrBlank()) {
            val parts = userInfo.split(":", limit = 2)
            val user = Uri.decode(parts[0])
            val pass = Uri.decode(parts.getOrElse(1) { "" })
            reqBuilder.addHeader("Authorization", Credentials.basic(user, pass))
        }

        return client.newCall(reqBuilder.build()).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("HTTP ${res.code} khi tải tệp từ mạng LAN")
            }
            val body = res.body ?: throw IOException("Máy chủ không trả về dữ liệu tệp")
            val contentLen = body.contentLength()
            val totalBytes = when {
                contentLen > 0L -> contentLen
                fallbackSize > 0L -> fallbackSize
                else -> -1L
            }
            onProgress(0L, totalBytes)
            val buffer = ByteArray(64 * 1024)
            var copied = 0L
            var lastReported = 0L
            body.byteStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    copied += read
                    if (copied - lastReported >= 128 * 1024L) {
                        lastReported = copied
                        onProgress(copied, totalBytes)
                    }
                }
            }
            onProgress(copied, totalBytes)
            copied
        }
    }

    private fun sanitizeDisplayFileName(rawName: String, fallbackExt: String): String {
        val cleaned = rawName.trim()
            .replace('/', '_')
            .replace('\\', '_')
            .ifBlank { "lan_video_${System.currentTimeMillis()}" }
        return if (cleaned.contains('.')) {
            cleaned
        } else {
            val ext = fallbackExt.trim().lowercase(Locale.ROOT).takeIf { it.isNotBlank() && it != "stream" } ?: "mp4"
            "$cleaned.$ext"
        }
    }

    private fun resolveMediaMimeType(fileName: String, fallbackMime: String, isAudio: Boolean): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "mp4", "m4v", "mp4v", "f4v", "m4s" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi", "divx", "xvid" -> "video/x-msvideo"
            "mov", "qt" -> "video/quicktime"
            "ts", "m2ts", "mts", "m2t", "trp", "tp" -> "video/mp2t"
            "mpg", "mpeg", "vob", "vro", "evo" -> "video/mpeg"
            "flv" -> "video/x-flv"
            "wmv", "asf" -> "video/x-ms-wmv"
            "rm", "rmvb" -> "application/vnd.rn-realmedia-vbr"
            "ogv", "ogm", "ogx" -> "video/ogg"
            "mxf" -> "application/mxf"
            "dv", "dif" -> "video/dv"
            "3gp", "3g2", "3gpp", "3gpp2" -> "video/3gpp"
            "mp3", "mp2", "mpa" -> "audio/mpeg"
            "m4a", "m4b", "m4p", "f4a", "f4b", "alac" -> "audio/mp4"
            "aac", "adts" -> "audio/aac"
            "flac" -> "audio/flac"
            "wav", "wave", "w64", "rf64" -> "audio/wav"
            "ogg", "oga", "spx" -> "audio/ogg"
            "opus" -> "audio/opus"
            "wma" -> "audio/x-ms-wma"
            "amr", "awb", "3ga" -> "audio/amr"
            "aiff", "aif", "aifc" -> "audio/aiff"
            "mka" -> "audio/x-matroska"
            "ac3", "ec3", "eac3", "ac4" -> "audio/ac3"
            "ape" -> "audio/x-ape"
            "wv" -> "audio/x-wavpack"
            "dsf", "dff" -> "audio/x-dsf"
            "caf" -> "audio/x-caf"
            "mid", "midi" -> "audio/midi"
            else -> when {
                fallbackMime.startsWith("audio/") -> fallbackMime
                fallbackMime.startsWith("video/") -> fallbackMime
                isAudio -> "audio/mpeg"
                else -> "video/mp4"
            }
        }
    }

    private fun createUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty() && fileName.contains('.')) {
                "${base}_$idx.$ext"
            } else {
                "${base}_$idx"
            }
            candidate = File(dir, nextName)
            idx++
        }
        return candidate
    }
}
