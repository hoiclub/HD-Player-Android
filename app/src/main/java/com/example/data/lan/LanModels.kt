package com.example.data.lan

import com.example.data.local.LanProtocol

data class DiscoveredLanDevice(
    val id: String,
    val name: String,
    val protocol: LanProtocol,
    val host: String,
    val port: Int,
    val basePath: String = "",
    val controlUrl: String = ""
)

data class LanRemoteEntry(
    val id: String,
    val name: String,
    val isDirectory: Boolean,
    val pathOrUrl: String,
    val sizeBytes: Long = 0L,
    val extension: String = "",
    val mimeType: String = "video/*",
    val objectId: String = "0",
    val isAudio: Boolean = false
)
