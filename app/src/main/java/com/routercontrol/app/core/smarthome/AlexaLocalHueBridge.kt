/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.smarthome

import android.content.Context
import android.net.wifi.WifiManager
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.SmartModeType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.ServerSocket
import java.net.Socket

data class VirtualSmartSwitch(
    val id: String,
    val friendlyName: String,
    val isOn: Boolean = false,
    val actionType: String,
    val targetId: String? = null
)

/**
 * 100% Offline Local Smart Home Bridge for Amazon Alexa (Echo devices on LAN).
 * Emulates a local Philips Hue v1 Bridge over SSDP (UDP 1900) + Local HTTP API so
 * Amazon Echo discovers virtual switches for:
 *  - Main Router Restart & Home Wi-Fi Toggle
 *  - Timed Guest Wi-Fi
 *  - All 4 Smart Modes (Game, Streaming, Downloading, Browsing)
 *  - Every discovered Access Point (Restart <AP Name>, <AP Name> Wi-Fi)
 * Zero cloud servers, zero router credentials leaving your local network.
 */
class AlexaLocalHueBridge(
    private val context: Context,
    private val localIpProvider: () -> String,
    private val switchesProvider: () -> List<VirtualSmartSwitch>,
    private val onSwitchCommand: suspend (VirtualSmartSwitch, Boolean) -> Unit,
    val httpPort: Int = 8765
) {
    private var ssdpJob: Job? = null
    private var httpJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var multicastSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    val isRunning: Boolean
        get() = httpJob?.isActive == true

    fun start(scope: CoroutineScope) {
        if (isRunning) return
        acquireMulticastLock()
        startSsdpResponder(scope)
        startHttpServer(scope)
    }

    fun stop() {
        ssdpJob?.cancel()
        httpJob?.cancel()
        runCatching { serverSocket?.close() }
        runCatching { multicastSocket?.close() }
        releaseMulticastLock()
        serverSocket = null
        multicastSocket = null
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wm.createMulticastLock("RouterControlSSDP").apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun startSsdpResponder(scope: CoroutineScope) {
        ssdpJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val group = InetAddress.getByName("239.255.255.250")
                val socket = MulticastSocket(1900).apply {
                    reuseAddress = true
                    joinGroup(group)
                }
                multicastSocket = socket
                val buffer = ByteArray(2048)
                while (isActive) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val msg = String(packet.data, 0, packet.length)
                    if (msg.contains("M-SEARCH", ignoreCase = true) &&
                        (msg.contains("ssdp:all") || msg.contains("upnp:rootdevice") || msg.contains("basic:1"))
                    ) {
                        val ip = localIpProvider()
                        val response = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("CACHE-CONTROL: max-age=100\r\n")
                            append("EXT:\r\n")
                            append("LOCATION: http://$ip:$httpPort/description.xml\r\n")
                            append("SERVER: Linux/3.14.0 UPnP/1.0 IpBridge/1.24.0\r\n")
                            append("hue-bridgeid: 001788FFFE241027\r\n")
                            append("ST: upnp:rootdevice\r\n")
                            append("USN: uuid:2f402f80-da50-11e1-9b23-001788241027::upnp:rootdevice\r\n\r\n")
                        }.toByteArray()
                        val reply = DatagramPacket(response, response.size, packet.address, packet.port)
                        socket.send(reply)
                    }
                }
            }
        }
    }

    private fun startHttpServer(scope: CoroutineScope) {
        httpJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val srv = ServerSocket(httpPort)
                serverSocket = srv
                while (isActive) {
                    val client = srv.accept()
                    launch { handleClient(client) }
                }
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val path = parts.getOrNull(1) ?: "/"

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val body = if (contentLength > 0) {
                val chars = CharArray(contentLength)
                reader.read(chars, 0, contentLength)
                String(chars)
            } else {
                ""
            }

            val (contentType, responseBody) = when {
                path == "/description.xml" -> "application/xml" to buildDescriptionXml(localIpProvider())
                method == "POST" && path.startsWith("/api") -> {
                    "application/json" to """[{"success":{"username":"routercontrol-local-alexa"}}]"""
                }
                method == "PUT" && path.contains("/lights/") && path.endsWith("/state") -> {
                    val lightId = path.substringAfter("/lights/").substringBefore("/state")
                    val turnOn = body.contains("\"on\":true", ignoreCase = true) ||
                        body.contains("\"on\": true", ignoreCase = true)
                    val sw = switchesProvider().firstOrNull { it.id == lightId }
                    if (sw != null) {
                        onSwitchCommand(sw, turnOn)
                    }
                    "application/json" to """[{"success":{"/lights/$lightId/state/on":$turnOn}}]"""
                }
                path.contains("/lights/") -> {
                    val lightId = path.substringAfter("/lights/").substringBefore("/")
                    val sw = switchesProvider().firstOrNull { it.id == lightId }
                    "application/json" to if (sw != null) buildSingleLightJson(sw) else "{}"
                }
                path.endsWith("/lights") || path.startsWith("/api/") -> {
                    "application/json" to buildAllLightsJson(switchesProvider())
                }
                else -> "application/json" to """{"name":"Router Control Local Bridge","offline":true}"""
            }

            val httpResponse = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${responseBody.toByteArray().size}\r\n")
                append("Connection: close\r\n\r\n")
                append(responseBody)
            }
            client.getOutputStream().write(httpResponse.toByteArray())
            client.getOutputStream().flush()
        }
    }

    private fun buildDescriptionXml(ip: String): String = """
        <?xml version="1.0" encoding="UTF-8" ?>
        <root xmlns="urn:schemas-upnp-org:device-1-0">
          <specVersion><major>1</major><minor>0</minor></specVersion>
          <URLBase>http://$ip:$httpPort/</URLBase>
          <device>
            <deviceType>urn:schemas-upnp-org:device:Basic:1</deviceType>
            <friendlyName>Router Control Bridge ($ip)</friendlyName>
            <manufacturer>Mohamed Mahfouz</manufacturer>
            <modelName>Philips hue bridge 2015</modelName>
            <modelNumber>BSB002</modelNumber>
            <UDN>uuid:2f402f80-da50-11e1-9b23-001788241027</UDN>
          </device>
        </root>
    """.trimIndent()

    private fun buildAllLightsJson(switches: List<VirtualSmartSwitch>): String {
        val entries = switches.joinToString(",") { sw ->
            """"${sw.id}":${buildSingleLightJson(sw)}"""
        }
        return "{$entries}"
    }

    private fun buildSingleLightJson(sw: VirtualSmartSwitch): String {
        val safeName = sw.friendlyName.replace("\"", "")
        return """{"state":{"on":${sw.isOn},"bri":254,"reachable":true},"type":"Dimmable light","name":"$safeName","modelid":"LWB010","manufacturername":"RouterControl","uniqueid":"00:17:88:01:00:00:00:${sw.id.padStart(2, '0')}-0b","swversion":"1.0.0"}"""
    }

    companion object {
        fun buildDefaultSwitches(
            activeMode: SmartModeType,
            guestWifiEnabled: Boolean,
            mainWifiEnabled: Boolean,
            accessPoints: List<AccessPointNode>
        ): List<VirtualSmartSwitch> {
            val list = mutableListOf(
                VirtualSmartSwitch("1", "Router Restart", false, "REBOOT_ROUTER"),
                VirtualSmartSwitch("2", "Home Wi-Fi", mainWifiEnabled, "TOGGLE_WIFI"),
                VirtualSmartSwitch("3", "Guest Wi-Fi", guestWifiEnabled, "TOGGLE_GUEST_WIFI"),
                VirtualSmartSwitch("4", "Game Mode", activeMode == SmartModeType.GAME, "SMART_MODE", SmartModeType.GAME.name),
                VirtualSmartSwitch("5", "Streaming Mode", activeMode == SmartModeType.STREAMING, "SMART_MODE", SmartModeType.STREAMING.name),
                VirtualSmartSwitch("6", "Downloading Mode", activeMode == SmartModeType.DOWNLOADING, "SMART_MODE", SmartModeType.DOWNLOADING.name),
                VirtualSmartSwitch("7", "Browsing Mode", activeMode == SmartModeType.BROWSING, "SMART_MODE", SmartModeType.BROWSING.name),
                VirtualSmartSwitch("8", "Family Shield", false, "TOGGLE_ADULT_SHIELD")
            )
            var nextId = 10
            accessPoints.forEach { ap ->
                list.add(
                    VirtualSmartSwitch(
                        id = (nextId++).toString(),
                        friendlyName = "Restart ${ap.name}",
                        isOn = false,
                        actionType = "REBOOT_AP",
                        targetId = ap.bssid
                    )
                )
                list.add(
                    VirtualSmartSwitch(
                        id = (nextId++).toString(),
                        friendlyName = "${ap.name} Wi-Fi",
                        isOn = ap.isOnline,
                        actionType = "TOGGLE_AP_WIFI",
                        targetId = ap.bssid
                    )
                )
            }
            return list
        }
    }
}
