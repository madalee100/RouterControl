/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.tplink

import com.routercontrol.app.core.network.OfflineLanScanner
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
        canSyncNativeSchedule = true
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url("${baseUrl.trimEnd('/')}/").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                body.contains("tp-link") || body.contains("tplink") || body.contains("mercusys") ||
                    body.contains("archer")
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
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        val subnet = hostIp.substringBeforeLast('.', "192.168.0")
        lanScanner.scanSubnet(subnet, hostIp, maxHosts = 64)
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult =
        postDs(credentials, """{"hosts_info":{"set_block_flag":{"mac":"${mac.uppercase()}","is_blocked":"1"}},"method":"do"}""", "Blocked $mac")

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult =
        postDs(credentials, """{"hosts_info":{"set_block_flag":{"mac":"${mac.uppercase()}","is_blocked":"0"}},"method":"do"}""", "Unblocked $mac")

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult =
        postDs(credentials, """{"system":{"reboot":null},"method":"do"}""", "TP-Link rebooting")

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
    ): DriverActionResult = postDs(
        credentials,
        """{"guest_network":{"guest_2g":{"enable":"${if (enabled) 1 else 0}","ssid":"$ssid","key":"$password","access_intranet":"${if (clientIsolation) 0 else 1}"}},"method":"set"}""",
        "TP-Link Guest Wi-Fi updated"
    )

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
                val base = credentials.baseUrl.trimEnd('/')
                val endpoint = if (stok.isNotBlank()) "$base/stok=$stok/ds" else "$base/ds"
                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    DriverActionResult(resp.isSuccessful, if (resp.isSuccessful) okMsg else "HTTP ${resp.code}")
                }
            }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link command failed", fallbackRequired = true) }
        }
}
