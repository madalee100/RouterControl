/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.tplink

import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.network.OuiVendorDatabase
import com.routercontrol.app.data.drivers.DriverActionResult
import com.routercontrol.app.data.drivers.RouterCredentials
import com.routercontrol.app.data.drivers.RouterDriver
import com.routercontrol.app.data.drivers.RouterHttpClientFactory
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DriverCapabilities
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.SmartModeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Driver for TP-Link Archer / WR / Deco / Mercusys routers and Access Points.
 */
class TpLinkDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private val client = RouterHttpClientFactory.createLocalRouterClient()
    private var stok: String = ""

    override val type: RouterDriverType = RouterDriverType.TP_LINK

    override val capabilities: DriverCapabilities = DriverCapabilities(
        canListDevices = true,
        canBlockDevice = true,
        canReboot = true,
        canReadPerDeviceSpeed = true,
        canReadWanStats = true,
        canToggleWifi = true,
        canManageGuestWifi = true,
        canApplyQos = true,
        canSyncNativeSchedule = true,
        canSetDns = false,
        hasRealQos = true,
        canQueryLiveGuestStatus = false
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url("${baseUrl.trimEnd('/')}/").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                val server = resp.header("Server").orEmpty().lowercase()
                body.contains("tp-link") || body.contains("tplink") || body.contains("mercusys") ||
                    body.contains("archer") || body.contains("tl-wr") || body.contains("tl-wa") ||
                    body.contains("webpages/login.html") || body.contains("su.min.js") ||
                    server.contains("tp-link") || server.contains("router webserver")
            }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val payload = """{"method":"do","login":{"password":"${credentials.password}"}}"""
            val req = Request.Builder()
                .url("$base/")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                stok = Regex(""""stok"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1).orEmpty()
                if (resp.isSuccessful && (stok.isNotBlank() || body.contains("\"error_code\":0"))) {
                    DriverActionResult(true, "Logged in to TP-Link / Mercusys")
                } else {
                    DriverActionResult(false, "TP-Link auth rejected (HTTP ${resp.code})")
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link login failed") }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        if (stok.isBlank() && credentials.password.isNotBlank()) {
            login(credentials)
        }
        val apiDevices = runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val endpoint = if (stok.isNotBlank()) "$base/stok=$stok/ds" else "$base/ds"
            val payload = """{"hosts_info":{"table":"online_host"},"method":"get"}"""
            val req = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                parseTpLinkOnlineHosts(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())

        if (apiDevices.isNotEmpty()) return@withContext apiDevices

        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        val subnet = hostIp.substringBeforeLast('.', "192.168.0")
        lanScanner.scanSubnet(subnet, hostIp, maxHosts = 254)
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        return postDs(
            credentials,
            """{"hosts_info":{"set_block_flag":{"mac":"$normMac","is_blocked":"1"}},"method":"do"}""",
            "Blocked $normMac"
        )
    }

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        return postDs(
            credentials,
            """{"hosts_info":{"set_block_flag":{"mac":"$normMac","is_blocked":"0"}},"method":"do"}""",
            "Unblocked $normMac"
        )
    }

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult {
        if (stok.isBlank() && credentials.password.isNotBlank()) {
            login(credentials)
        }
        return postDs(credentials, """{"system":{"reboot":null},"method":"do"}""", "TP-Link rebooting")
    }

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        BandwidthSnapshot(pingMs = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1), jitterMs = 2)
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot =
        RouterConfigSnapshot(modelName = "TP-Link / Mercusys Node", firmwareVersion = "Archer OS")

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        postDs(credentials, """{"wireless":{"wlan_host_2g":{"enable":"${if (enabled) 1 else 0}"}},"method":"set"}""", "Wi-Fi updated")

    override suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult {
        val limitKbps = (maxSpeedMbps.coerceIn(1, 500)) * 1024
        return postDs(
            credentials,
            """{"guest_network":{"guest_2g":{"enable":"${if (enabled) 1 else 0}","ssid":"$ssid","key":"$password","access_intranet":"${if (clientIsolation) 0 else 1}","speed_limit_enable":"${if (maxSpeedMbps in 1..499) 1 else 0}","up_band":"$limitKbps","down_band":"$limitKbps"}},"method":"set"}""",
            if (enabled) "TP-Link Guest Wi-Fi '$ssid' ON (${maxSpeedMbps} Mbps)" else "TP-Link Guest Wi-Fi OFF"
        )
    }

    override suspend fun setWpsEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        postDs(credentials, """{"wireless":{"wlan_wps_2g":{"enable":"${if (enabled) 1 else 0}"}},"method":"set"}""", "WPS ${if (enabled) "enabled" else "disabled"} on TP-Link")

    override suspend fun setWifiChannel(credentials: RouterCredentials, channel24: Int): DriverActionResult =
        postDs(credentials, """{"wireless":{"wlan_host_2g":{"channel":"$channel24"}},"method":"set"}""", "TP-Link 2.4 GHz channel set to $channel24")

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = postDs(
        credentials,
        """{"qos":{"set_priority":{"mac":"${priorityMac.orEmpty()}","mode":"${mode.name}"}},"method":"set"}""",
        "TP-Link QoS set to $mode"
    )

    private suspend fun postDs(credentials: RouterCredentials, payload: String, okMsg: String): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                if (stok.isBlank() && credentials.password.isNotBlank()) {
                    login(credentials)
                }
                val base = credentials.baseUrl.trimEnd('/')
                val endpoint = if (stok.isNotBlank()) "$base/stok=$stok/ds" else "$base/ds"
                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val errorCode = Regex(""""error_code"\s*:\s*(-?\d+)""").find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val rejected = !resp.isSuccessful || (errorCode != null && errorCode != 0)
                    if (!rejected) {
                        DriverActionResult(true, okMsg)
                    } else {
                        DriverActionResult(
                            success = false,
                            message = "TP-Link rejected command (HTTP ${resp.code}${if (errorCode != null) ", code $errorCode" else ""}) — opening router admin WebView",
                            fallbackRequired = true
                        )
                    }
                }
            }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link command failed", fallbackRequired = true) }
        }

    companion object {
        fun parseTpLinkOnlineHosts(rawJson: String): List<ClientDevice> {
            if (rawJson.isBlank()) return emptyList()
            val hostBlocks = Regex("""\{[^{}]*"mac"[^{}]*\}""", RegexOption.IGNORE_CASE).findAll(rawJson)
            val parsed = hostBlocks.mapNotNull { match ->
                val obj = match.value
                val mac = Regex(""""mac"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                    .find(obj)?.groupValues?.getOrNull(1)?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?: return@mapNotNull null
                val ip = Regex(""""ip"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                    .find(obj)?.groupValues?.getOrNull(1) ?: "0.0.0.0"
                val name = Regex(""""hostname"\s*:\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
                    .find(obj)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val vendorMatch = OuiVendorDatabase.lookup(mac, name)
                ClientDevice(
                    mac = mac,
                    ip = ip,
                    hostname = name,
                    vendor = vendorMatch.vendor,
                    category = vendorMatch.defaultCategory,
                    isOnline = true
                )
            }.toList()
            return DeviceDeduplicator.deduplicate(parsed)
        }
    }
}
