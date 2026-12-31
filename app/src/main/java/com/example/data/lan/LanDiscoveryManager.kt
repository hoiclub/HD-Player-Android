package com.example.data.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import com.example.data.local.LanProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.TimeUnit

private const val TAG = "LanDiscovery"

class LanDiscoveryManager(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    fun discoverLanDevices(durationMs: Long = 6000L): Flow<DiscoveredLanDevice> {
        return merge(
            discoverSsdpDlna(durationMs),
            discoverNsdService("_smb._tcp.", LanProtocol.SMB, 445, durationMs),
            discoverNsdService("_http._tcp.", LanProtocol.HTTP, 80, durationMs),
            discoverNsdService("_webdav._tcp.", LanProtocol.WEBDAV, 80, durationMs)
        )
    }

    private fun discoverSsdpDlna(durationMs: Long): Flow<DiscoveredLanDevice> = flow {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("player_ssdp_lock")?.apply {
            setReferenceCounted(true)
            runCatching { acquire() }
        }
        val seenLocations = mutableSetOf<String>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = 1000
                broadcast = true
            }
            val searchPayload = buildString {
                append("M-SEARCH * HTTP/1.1\r\n")
                append("HOST: 239.255.255.250:1900\r\n")
                append("MAN: \"ssdp:discover\"\r\n")
                append("MX: 3\r\n")
                append("ST: urn:schemas-upnp-org:device:MediaServer:1\r\n")
                append("\r\n")
            }.toByteArray()

            val group = InetAddress.getByName("239.255.255.250")
            val packet = DatagramPacket(searchPayload, searchPayload.size, group, 1900)
            socket.send(packet)

            val buffer = ByteArray(4096)
            val deadline = System.currentTimeMillis() + durationMs
            while (System.currentTimeMillis() < deadline) {
                val receivePacket = DatagramPacket(buffer, buffer.size)
                val received = runCatching {
                    socket.receive(receivePacket)
                    true
                }.getOrDefault(false)
                if (!received) continue

                val response = String(receivePacket.data, 0, receivePacket.length)
                val location = parseHeader(response, "LOCATION") ?: continue
                if (!seenLocations.add(location)) continue

                val device = fetchDlnaDeviceDescriptor(location)
                if (device != null) {
                    emit(device)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "SSDP discovery ended: ${e.message}")
        } finally {
            runCatching { socket?.close() }
            runCatching { multicastLock?.release() }
        }
    }.flowOn(Dispatchers.IO)

    private fun parseHeader(raw: String, headerName: String): String? {
        return raw.lineSequence()
            .firstOrNull { it.startsWith("$headerName:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
    }

    private fun fetchDlnaDeviceDescriptor(locationUrl: String): DiscoveredLanDevice? {
        return try {
            val req = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val xml = res.body?.string() ?: return null
                val parsedUrl = URL(locationUrl)
                val host = parsedUrl.host
                val port = if (parsedUrl.port > 0) parsedUrl.port else 80

                var friendlyName: String? = null
                var controlUrl: String? = null
                var inContentDirectory = false
                var currentTag = ""

                val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
                val parser = factory.newPullParser()
                parser.setInput(StringReader(xml))
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> currentTag = parser.name
                        XmlPullParser.TEXT -> {
                            val text = parser.text.trim()
                            if (text.isNotEmpty()) {
                                when (currentTag) {
                                    "friendlyName" -> if (friendlyName == null) friendlyName = text
                                    "serviceType" -> if (text.contains("ContentDirectory", ignoreCase = true)) {
                                        inContentDirectory = true
                                    }
                                    "controlURL" -> if (inContentDirectory && controlUrl == null) {
                                        controlUrl = resolveUrl(locationUrl, text)
                                        inContentDirectory = false
                                    }
                                }
                            }
                        }
                    }
                    event = parser.next()
                }

                if (controlUrl == null) return null
                DiscoveredLanDevice(
                    id = "dlna_$locationUrl",
                    name = friendlyName ?: "DLNA ($host)",
                    protocol = LanProtocol.DLNA,
                    host = host,
                    port = port,
                    basePath = "0",
                    controlUrl = controlUrl
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed DLNA descriptor $locationUrl: ${e.message}")
            null
        }
    }

    private fun resolveUrl(baseUrl: String, path: String): String {
        return if (path.startsWith("http://") || path.startsWith("https://")) {
            path
        } else {
            val base = URL(baseUrl)
            URL(base.protocol, base.host, base.port, if (path.startsWith("/")) path else "/$path").toString()
        }
    }

    @Suppress("DEPRECATION")
    private fun discoverNsdService(
        serviceType: String,
        protocol: LanProtocol,
        defaultPort: Int,
        durationMs: Long
    ): Flow<DiscoveredLanDevice> = callbackFlow {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsdManager == null) {
            close()
            return@callbackFlow
        }

        val seenServices = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val key = "${serviceInfo.serviceType}|${serviceInfo.serviceName}"
                if (!seenServices.add(key)) return
                runCatching {
                    nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress ?: return
                            val port = if (resolved.port > 0) resolved.port else defaultPort
                            trySend(
                                DiscoveredLanDevice(
                                    id = "${protocol.name}_${host}_$port",
                                    name = resolved.serviceName ?: "$protocol ($host)",
                                    protocol = protocol,
                                    host = host,
                                    port = port
                                )
                            )
                        }
                    })
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }
        }

        runCatching {
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }

        delay(durationMs)
        runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
        close()

        awaitClose {
            runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
        }
    }
}
