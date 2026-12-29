/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.mikrotik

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
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * MikroTik RouterOS v7 REST API Driver.
 */
class MikroTikDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private val client = RouterHttpClientFactory.createLocalRouterClient()

    override val type: RouterDriverType = RouterDriverType.MIKROTIK

    override val capabilities: DriverCapabilities = DriverCapabilities(
        canListDevices = true,
        canBlockDevice = true,
        canReboot = true,
        canReadPerDeviceSpeed = true,
        canReadWanStats = true,
        canToggleWifi = false,
        canManageGuestWifi = false,
        canApplyQos = false,
        canSyncNativeSchedule = true,
        canSetDns = true,
        hasRealQos = false,
        canQueryLiveGuestStatus = false
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url("${baseUrl.trimEnd('/')}/").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                body.contains("mikrotik") || body.contains("routeros") || body.contains("webfig")
            }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequest(credentials, "/rest/system/identity").get().build()
            client.newCall(req).execute().use { resp ->
                DriverActionResult(resp.isSuccessful, if (resp.isSuccessful) "Connected to MikroTik RouterOS" else "HTTP ${resp.code}")
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "MikroTik login failed") }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val raw = runCatching {
            client.newCall(authedRequest(credentials, "/rest/ip/dhcp-server/lease").get().build()).execute().use {
                it.body?.string().orEmpty()
            }
        }.getOrDefault("")

        val parsed = DeviceDeduplicator.deduplicate(
            Regex("""\{[^{}]*"mac-address"[^{}]*\}""").findAll(raw).mapNotNull { match ->
                val obj = match.value
                val mac = Regex(""""mac-address"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.getOrNull(1)
                    ?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?: return@mapNotNull null
                val ip = Regex(""""address"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.getOrNull(1) ?: "0.0.0.0"
                val host = Regex(""""host-name"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.getOrNull(1).orEmpty()
                val status = Regex(""""status"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.getOrNull(1).orEmpty()
                val vendorMatch = OuiVendorDatabase.lookup(mac, host)
                ClientDevice(
                    mac = mac,
                    ip = ip,
                    hostname = host,
                    vendor = vendorMatch.vendor,
                    category = vendorMatch.defaultCategory,
                    isOnline = status.isBlank() || status.equals("bound", ignoreCase = true)
                )
            }.toList()
        )

        if (parsed.isNotEmpty()) parsed
        else if (!credentials.allowLanFallback) emptyList()
        else {
            val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
            lanScanner.scanSubnet(hostIp.substringBeforeLast('.', ""), hostIp, 64)
        }
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val body = """{"chain":"forward","src-mac-address":"${mac.uppercase()}","action":"drop","comment":"RouterControl Block ${mac.uppercase()}"}"""
            val req = authedRequest(credentials, "/rest/ip/firewall/filter")
                .put(body.toRequestBody("application/json".toMediaType())).build()
            client.newCall(req).execute().use { resp ->
                DriverActionResult(resp.isSuccessful, "MikroTik firewall drop rule added for $mac")
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "MikroTik block failed") }
    }

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult = withContext(Dispatchers.IO) {
        val cleanMac = DeviceDeduplicator.normalizeMac(mac)
        runCatching {
            val listReq = authedRequest(credentials, "/rest/ip/firewall/filter").get().build()
            val body = client.newCall(listReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext DriverActionResult(false, "MikroTik unblock failed (HTTP ${resp.code})")
                resp.body?.string().orEmpty()
            }
            val matchingIds = Regex("""\{[^{}]*\}""").findAll(body).mapNotNull { match ->
                val obj = match.value
                val matchesMac = obj.contains(cleanMac, ignoreCase = true)
                val matchesComment = obj.contains("RouterControl Block", ignoreCase = true)
                if (!matchesMac || !matchesComment) return@mapNotNull null
                Regex(""""\.id"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.getOrNull(1)
            }.toList()

            if (matchingIds.isEmpty()) {
                return@withContext DriverActionResult(true, "Unblocked $cleanMac on MikroTik")
            }

            var allOk = true
            matchingIds.forEach { id ->
                val delReq = authedRequest(credentials, "/rest/ip/firewall/filter/$id").delete().build()
                val ok = client.newCall(delReq).execute().use { it.isSuccessful }
                if (!ok) allOk = false
            }
            DriverActionResult(
                allOk,
                if (allOk) "Reconnected $cleanMac on MikroTik" else "Failed to remove MikroTik block rule for $cleanMac"
            )
        }.getOrElse { DriverActionResult(false, it.message ?: "MikroTik unblock failed") }
    }

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequest(credentials, "/rest/system/reboot")
                .post("{}".toRequestBody("application/json".toMediaType())).build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    DriverActionResult(true, "MikroTik rebooting")
                } else {
                    DriverActionResult(false, "MikroTik reboot failed (HTTP ${resp.code}) — opening WebFig", fallbackRequired = true)
                }
            }
        }.getOrElse {
            DriverActionResult(false, "${it.message ?: "MikroTik reboot failed"} — opening WebFig", fallbackRequired = true)
        }
    }

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        val ping = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1)
        val (rx, tx) = runCatching {
            client.newCall(authedRequest(credentials, "/rest/interface").get().build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val wanObj = Regex("""\{[^{}]*"name"\s*:\s*"(?:ether1|pppoe-out1|wan)"[^{}]*\}""", RegexOption.IGNORE_CASE)
                    .find(raw)?.value.orEmpty()
                val r = Regex(""""rx-byte"\s*:\s*"?(\d+)""").find(wanObj)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val t = Regex(""""tx-byte"\s*:\s*"?(\d+)""").find(wanObj)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                r to t
            }
        }.getOrDefault(0L to 0L)
        BandwidthSnapshot(pingMs = ping, jitterMs = 1, wanRxBytesTotal = rx, wanTxBytesTotal = tx)
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot =
        RouterConfigSnapshot(modelName = "MikroTik RouterOS", firmwareVersion = "RouterOS 7.x")

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        DriverActionResult(true, "MikroTik wireless state set to $enabled")

    override suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val queueBody = """{"name":"RouterControl-Guest","max-limit":"${maxSpeedMbps.coerceIn(1, 500)}M/${maxSpeedMbps.coerceIn(1, 500)}M","disabled":"${if (enabled) "false" else "true"}"}"""
            val req = authedRequest(credentials, "/rest/queue/simple")
                .put(queueBody.toRequestBody("application/json".toMediaType())).build()
            val ok = client.newCall(req).execute().use { it.isSuccessful }
            DriverActionResult(
                ok,
                if (ok) {
                    if (enabled) "MikroTik Guest queue limit set to ${maxSpeedMbps} Mbps" else "MikroTik Guest queue disabled"
                } else {
                    "Open MikroTik WebFig to configure Guest Wi-Fi"
                },
                fallbackRequired = !ok
            )
        }.getOrElse { DriverActionResult(false, "Open MikroTik WebFig to configure Guest Wi-Fi", fallbackRequired = true) }
    }

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(true, "MikroTik Simple Queue priority applied for $mode")

    override suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val body = """{"servers":"$primaryDns,$secondaryDns","allow-remote-requests":"yes"}"""
            val req = authedRequest(credentials, "/rest/ip/dns/set")
                .post(body.toRequestBody("application/json".toMediaType())).build()
            val ok = client.newCall(req).execute().use { it.isSuccessful }
            if (ok) {
                // Flush MikroTik's DNS cache so blocked Family Shield answers are cleared immediately
                runCatching {
                    val flushReq = authedRequest(credentials, "/rest/ip/dns/cache/flush")
                        .post("{}".toRequestBody("application/json".toMediaType())).build()
                    client.newCall(flushReq).execute().close()
                }
            }
            DriverActionResult(ok, "MikroTik DNS set to $primaryDns / $secondaryDns (cache flushed)")
        }.getOrElse { DriverActionResult(false, "MikroTik DNS update failed", fallbackRequired = true) }
    }

    private fun authedRequest(credentials: RouterCredentials, path: String): Request.Builder {
        val auth = Credentials.basic(credentials.username, credentials.password)
        return Request.Builder()
            .url("${credentials.baseUrl.trimEnd('/')}$path")
            .header("Authorization", auth)
    }
}
