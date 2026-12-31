package com.example.data.lan

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import java.io.EOFException
import java.io.IOException
import java.util.EnumSet

@UnstableApi
class SmbDataSource : BaseDataSource(true) {

    class Factory : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource()
    }

    private var uri: Uri? = null
    private var smbClient: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var diskShare: DiskShare? = null
    private var smbFile: File? = null
    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        val targetUri = dataSpec.uri
        this.uri = targetUri
        transferInitializing(dataSpec)

        val host = targetUri.host ?: throw IOException("SMB URI missing host: $targetUri")
        val port = if (targetUri.port > 0) targetUri.port else 445
        val pathSegments = targetUri.pathSegments
        if (pathSegments.isEmpty()) throw IOException("SMB URI missing share name: $targetUri")
        val shareName = pathSegments.first()
        val filePath = pathSegments.drop(1).joinToString("\\")

        val userInfo = targetUri.userInfo
        val auth = if (!userInfo.isNullOrBlank()) {
            val parts = userInfo.split(":", limit = 2)
            AuthenticationContext(
                Uri.decode(parts[0]),
                Uri.decode(parts.getOrElse(1) { "" }).toCharArray(),
                ""
            )
        } else {
            AuthenticationContext.anonymous()
        }

        try {
            val client = SMBClient()
            smbClient = client
            val conn = client.connect(host, port)
            connection = conn
            val sess = conn.authenticate(auth)
            session = sess
            val share = sess.connectShare(shareName) as? DiskShare
                ?: throw IOException("Share '$shareName' is not a disk share")
            diskShare = share

            val file = share.openFile(
                filePath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            smbFile = file

            val totalLength = file.fileInformation.standardInformation.endOfFile
            if (totalLength > 0L && dataSpec.position > totalLength) {
                throw EOFException("Position ${dataSpec.position} beyond EOF $totalLength")
            }

            currentPosition = dataSpec.position
            bytesRemaining = when {
                dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                totalLength > 0L -> (totalLength - dataSpec.position).coerceAtLeast(0L)
                else -> C.LENGTH_UNSET.toLong()
            }

            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            close()
            if (e is IOException) throw e
            throw IOException("Failed opening SMB stream: ${e.message}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val file = smbFile ?: throw IOException("SMB file not opened")
        val maxAvailable = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        val toRead = minOf(maxAvailable, 65_536)
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        val readCount = file.read(buffer, currentPosition, offset, toRead)
        if (readCount <= 0) {
            return C.RESULT_END_OF_INPUT
        }
        currentPosition += readCount
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= readCount
        }
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        runCatching { smbFile?.close() }
        runCatching { diskShare?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        runCatching { smbClient?.close() }
        smbFile = null
        diskShare = null
        session = null
        connection = null
        smbClient = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
