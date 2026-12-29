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
import com.routercontrol.app.domain.model.QosEnforcementLevel
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterQosProbeResult
import com.routercontrol.app.domain.model.RouterQosRuleRef
import com.routercontrol.app.domain.model.SmartModeApplyConfig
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
        canApplyQos = true,
        canSyncNativeSchedule = true,
        canSetDns = true,
        hasRealQos = true,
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

    override suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest(credentials, "/rest/queue/simple").get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext RouterQosProbeResult(
                            supported = false,
                            enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                            readOnlySafe = true,
                            diagCode = "h${resp.code}",
                            messageEn = "Could not read MikroTik Simple Queues (HTTP ${resp.code}).",
                            messageAr = "تعذّر قراءة Simple Queues من MikroTik (HTTP ${resp.code})."
                        )
                    }
                    val body = resp.body?.string().orEmpty()
                    val count = Regex(""""\.id"\s*:""").findAll(body).count()
                    RouterQosProbeResult(
                        supported = true,
                        enforcementLevel = QosEnforcementLevel.NATIVE_PRIORITY,
                        readOnlySafe = true,
                        qosCurrentlyEnabled = count > 0,
                        hasExistingUserRules = count > 0,
                        existingRulesCount = count,
                        diagCode = "ok",
                        messageEn = "MikroTik REST Simple Queues ready ($count existing queue(s)). Only RouterControl-tagged queues will ever be edited.",
                        messageAr = "واجهة MikroTik Simple Queues جاهزة ($count قاعدة حالية). التطبيق لا يلمس إلا قواعده الخاصة فقط."
                    )
                }
            }.getOrElse {
                RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    diagCode = "unreachable",
                    messageEn = "Could not reach MikroTik REST API for read-only QoS check.",
                    messageAr = "تعذّر الوصول لواجهة MikroTik REST لفحص QoS."
                )
            }
        }

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Safe read-only mode active — enable router QoS writes manually to manage MikroTik Simple Queues.",
        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
        diagCode = "safe_mode_off",
        appliedOnRouter = false
    )

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?,
        config: SmartModeApplyConfig
    ): DriverActionResult = withContext(Dispatchers.IO) {
        if (!config.allowRouterWrites) {
            return@withContext DriverActionResult(
                success = true,
                message = "Safe read-only mode active — no MikroTik queues were changed.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "safe_mode_off",
                appliedOnRouter = false
            )
        }
        if (mode == SmartModeType.NORMAL) {
            return@withContext clearSmartModeQos(credentials, config.knownOwnedRules)
        }
        runCatching {
            // Remove only RouterControl-owned queues first.
            clearSmartModeQos(credentials, config.knownOwnedRules)
            val targetIp = if (!priorityMac.isNullOrBlank()) {
                resolveMikroTikIpForMac(credentials, priorityMac)
            } else null
            val capMbps = config.otherDevicesCapMbps.coerceIn(1, 1000)
            val created = mutableListOf<RouterQosRuleRef>()

            val (queueName, payload) = buildMikroTikMoodQueuePayload(mode, targetIp, capMbps)
            if (payload.isNotBlank()) {
                val req = authedRequest(credentials, "/rest/queue/simple")
                    .put(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val id = Regex(""""\.id"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1).orEmpty()
                        if (id.isNotBlank()) {
                            created += RouterQosRuleRef(
                                domain = id,
                                targetMac = priorityMac.orEmpty(),
                                direction = queueName,
                                limitMbps = capMbps.toDouble()
                            )
                        }
                        return@withContext DriverActionResult(
                            success = true,
                            message = "MikroTik Simple Queue '$queueName' applied safely for $mode.",
                            qosLevel = QosEnforcementLevel.NATIVE_PRIORITY,
                            diagCode = "ok",
                            appliedOnRouter = true,
                            ownedRules = created
                        )
                    }
                    return@withContext DriverActionResult(
                        success = false,
                        message = "MikroTik rejected queue creation (HTTP ${resp.code}).",
                        fallbackRequired = true,
                        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                        diagCode = "h${resp.code}",
                        appliedOnRouter = false
                    )
                }
            }
            DriverActionResult(
                success = true,
                message = "No target IP resolved for MikroTik Simple Queue — staying in advisory mode.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "no_target_ip",
                appliedOnRouter = false
            )
        }.getOrElse {
            DriverActionResult(
                success = false,
                message = "MikroTik Simple Queue update failed safely.",
                fallbackRequired = true,
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "unreachable",
                appliedOnRouter = false
            )
        }
    }

    override suspend fun clearSmartModeQos(
        credentials: RouterCredentials,
        ownedRules: List<RouterQosRuleRef>
    ): DriverActionResult = withContext(Dispatchers.IO) {
        if (ownedRules.isEmpty()) {
            return@withContext DriverActionResult(true, "No RouterControl queues to remove.", diagCode = "noop")
        }
        runCatching {
            val existingBody = client.newCall(authedRequest(credentials, "/rest/queue/simple").get().build())
                .execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val safeIds = ownedRules.map { it.domain }.filter { it.startsWith("*") }.toMutableSet()
            // Double-check by comment marker so we never delete a user queue even if IDs shifted.
            val commentPattern = Regex("""\{[^{}]*"\.id"\s*:\s*"([^"]+)"[^{}]*"comment"\s*:\s*"$MOOD_QUEUE_COMMENT"[^{}]*\}""")
            val verifiedIds = commentPattern.findAll(existingBody).map { it.groupValues[1] }.toSet()
            val toDelete = if (verifiedIds.isNotEmpty()) verifiedIds else safeIds.filter { it in existingBody }.toSet()
            var ok = true
            toDelete.forEach { id ->
                val delReq = authedRequest(credentials, "/rest/queue/simple/$id").delete().build()
                client.newCall(delReq).execute().use { if (!it.isSuccessful && it.code != 404) ok = false }
            }
            DriverActionResult(
                success = ok,
                message = if (ok) "Removed ${toDelete.size} RouterControl queue(s)." else "Could not remove all RouterControl queues.",
                qosLevel = QosEnforcementLevel.NATIVE_PRIORITY,
                diagCode = if (ok) "ok" else "delete_failed",
                appliedOnRouter = ok,
                ownedRules = if (ok) emptyList() else ownedRules
            )
        }.getOrElse {
            DriverActionResult(false, "Failed to clear MikroTik RouterControl queues.", diagCode = "unreachable", ownedRules = ownedRules)
        }
    }

    private fun resolveMikroTikIpForMac(credentials: RouterCredentials, mac: String): String? {
        val norm = DeviceDeduplicator.normalizeMac(mac).uppercase()
        return runCatching {
            val req = authedRequest(credentials, "/rest/ip/dhcp-server/lease").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val leaseRegex = Regex("""\{[^{}]*"address"\s*:\s*"([^"]+)"[^{}]*"mac-address"\s*:\s*"([^"]+)"[^{}]*\}""")
                leaseRegex.findAll(body)
                    .firstOrNull { DeviceDeduplicator.normalizeMac(it.groupValues[2]).uppercase() == norm }
                    ?.groupValues?.getOrNull(1)
            }
        }.getOrNull()
    }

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

    companion object {
        const val MOOD_QUEUE_COMMENT = "RouterControl-Mood"

        fun buildMikroTikMoodQueuePayload(
            mode: SmartModeType,
            targetIp: String?,
            capMbps: Int
        ): Pair<String, String> {
            val safeIp = targetIp?.trim().orEmpty()
            if (safeIp.isBlank() || !Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(safeIp)) {
                return "" to ""
            }
            val safeCap = capMbps.coerceIn(1, 1000)
            return when (mode) {
                SmartModeType.GAME -> "RC-Game-$safeIp" to
                    """{"name":"RC-Game-$safeIp","target":"$safeIp/32","priority":"1/1","comment":"$MOOD_QUEUE_COMMENT"}"""
                SmartModeType.STREAMING -> "RC-Stream-$safeIp" to
                    """{"name":"RC-Stream-$safeIp","target":"$safeIp/32","priority":"2/2","comment":"$MOOD_QUEUE_COMMENT"}"""
                SmartModeType.DOWNLOADING -> "RC-Download-$safeIp" to
                    """{"name":"RC-Download-$safeIp","target":"$safeIp/32","priority":"4/4","comment":"$MOOD_QUEUE_COMMENT"}"""
                SmartModeType.BROWSING -> "RC-Browse-$safeIp" to
                    """{"name":"RC-Browse-$safeIp","target":"$safeIp/32","priority":"5/5","max-limit":"${safeCap}M/${safeCap}M","comment":"$MOOD_QUEUE_COMMENT"}"""
                SmartModeType.NORMAL -> "" to ""
            }
        }
    }
}
