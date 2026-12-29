/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.zte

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
import okhttp3.FormBody
import okhttp3.Request
import java.security.MessageDigest

/**
 * Driver for WE / Telecom Egypt & ISP ZTE VDSL Gateways:
 * ZXHN H168N (V3.1 / V3.5), ZXHN H188A, ZXHN H108N.
 */
class WeZteDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private val client = RouterHttpClientFactory.createLocalRouterClient()
    private var sessionToken: String = ""

    override val type: RouterDriverType = RouterDriverType.WE_ZTE

    override val capabilities: DriverCapabilities = DriverCapabilities(
        canListDevices = true,
        canBlockDevice = true,
        canReboot = true,
        canReadPerDeviceSpeed = false,
        canReadWanStats = true,
        canReadVdslLine = true,
        canToggleWifi = true,
        canManageGuestWifi = true,
        canApplyQos = true,
        canSyncNativeSchedule = true,
        canSetDns = true,
        hasRealQos = false,
        canQueryLiveGuestStatus = false
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val rootMatched = runCatching {
            val req = Request.Builder().url("$base/").build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                val server = resp.header("Server").orEmpty().lowercase()
                body.contains("zxhn") || body.contains("h168n") || body.contains("h188a") ||
                    body.contains("h108n") || body.contains("h288a") || body.contains("h3600") ||
                    body.contains("f660") || body.contains("f670") || body.contains("zte") ||
                    body.contains("login_entry") || body.contains("getpage.gch") ||
                    body.contains("template.gch") || body.contains("frm_username") ||
                    body.contains("_sessiontoken") || body.contains("common_page/login") ||
                    server.contains("mini web server") || server.contains("zte")
            }
        }.getOrDefault(false)
        if (rootMatched) return@withContext true

        // Secondary definitive ZTE Lua firmware probe (WE H168N V3.5 / H188A / H288A)
        runCatching {
            client.newCall(Request.Builder().url("$base/?_type=loginData&_tag=login_token").build())
                .execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    resp.isSuccessful && body.contains("<ajax_response_xml_root>", ignoreCase = true)
                }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val tokenResp = client.newCall(
                Request.Builder().url("$base/?_type=loginData&_tag=login_token").build()
            ).execute().use { it.body?.string().orEmpty() }

            val loginToken = Regex("""<ajax_response_xml_root>([^<]+)</ajax_response_xml_root>""")
                .find(tokenResp)?.groupValues?.getOrNull(1).orEmpty()

            val passDigest = sha256Hex(credentials.password + loginToken)
            val form = FormBody.Builder()
                .add("action", "login")
                .add("Username", credentials.username)
                .add("Password", passDigest)
                .build()

            val req = Request.Builder()
                .url("$base/?_type=loginData&_tag=login_entry")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(form)
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                extractSessionToken(body)?.let { sessionToken = it }
                val loginFailed = body.contains("login_error", ignoreCase = true) ||
                    body.contains("\"login_need_refresh\":1") ||
                    body.contains("\"loginErrMsg\"") && !body.contains("\"loginErrMsg\":\"\"")
                if (resp.isSuccessful && !loginFailed) {
                    refreshSessionToken(base, "devmgr_restartmgr_lua.lua")
                    DriverActionResult(true, "Logged in to ZTE ZXHN router")
                } else {
                    DriverActionResult(false, "ZTE authentication failed (HTTP ${resp.code})")
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "ZTE login failed") }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        // Query Wi-Fi clients, wired LAN clients, and DHCP lease table on ZTE Lua firmware
        val tags = listOf(
            "accessdev_wlandev_lua.lua",
            "accessdev_landev_lua.lua",
            "localnet_lan_dhcps_lua.lua"
        )
        val collected = mutableListOf<ClientDevice>()
        for (tag in tags) {
            val parsed = runCatching {
                val req = Request.Builder()
                    .url("$base/?_type=menuData&_tag=$tag")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()
                client.newCall(req).execute().use { parseZteLanDevicesXml(it.body?.string().orEmpty(), isWifi = tag.contains("wlan")) }
            }.getOrDefault(emptyList())
            collected.addAll(parsed)
        }

        val deduped = DeviceDeduplicator.deduplicate(collected)
        if (deduped.isNotEmpty()) return@withContext deduped

        if (!credentials.allowLanFallback) return@withContext emptyList()
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val subnet = hostIp.substringBeforeLast('.', "")
        lanScanner.scanSubnet(subnet, hostIp, maxHosts = 254)
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult =
        sendZteMacFilter(credentials, mac, block = true)

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult =
        sendZteMacFilter(credentials, mac, block = false)

    private suspend fun sendZteMacFilter(
        credentials: RouterCredentials,
        mac: String,
        block: Boolean
    ): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val normalizedMac = DeviceDeduplicator.normalizeMac(mac)
            if (sessionToken.isBlank() && credentials.password.isNotBlank()) {
                val auth = login(credentials)
                if (!auth.success) {
                    return@runCatching DriverActionResult(
                        success = false,
                        message = "${auth.message} — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
            }
            refreshSessionToken(base, "wlan_macfilter_lua.lua")

            val formBuilder = FormBody.Builder()
                .add("IF_ACTION", if (block) "Apply" else "Delete")
                .add("MACAddress", normalizedMac)
                .add("MacAddr", normalizedMac)
                .add("_sessionTOKEN", sessionToken)
            if (block) {
                formBuilder
                    .add("_InstID", "-1")
                    .add("Enable", "1")
                    .add("Policy", "Discard")
                    .add("FilterMode", "Discard")
                    .add("Name", "RC_${normalizedMac.replace(":", "").takeLast(6)}")
            }

            val req = Request.Builder()
                .url("$base/?_type=menuData&_tag=wlan_macfilter_lua.lua")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(formBuilder.build())
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val rejected = !resp.isSuccessful ||
                    body.contains("login_entry", ignoreCase = true) ||
                    body.contains("login_error", ignoreCase = true) ||
                    (body.contains("IF_ERRORSTR", ignoreCase = true) &&
                        !body.contains("IF_ERRORSTR>SUCC", ignoreCase = true))
                if (!rejected) {
                    DriverActionResult(true, if (block) "Blocked $normalizedMac on ZTE" else "Reconnected $normalizedMac on ZTE")
                } else {
                    DriverActionResult(
                        success = false,
                        message = "ZTE MAC filter rejected (HTTP ${resp.code}) — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "ZTE MAC filter failed", fallbackRequired = true) }
    }

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            if (credentials.password.isNotBlank()) {
                val auth = login(credentials)
                if (!auth.success) {
                    return@runCatching DriverActionResult(
                        success = false,
                        message = "${auth.message} — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
            }
            refreshSessionToken(base, "devmgr_restartmgr_lua.lua")
            val form = FormBody.Builder()
                .add("IF_ACTION", "devrestart")
                .add("_sessionTOKEN", sessionToken)
                .build()
            val req = Request.Builder()
                .url("$base/?_type=menuData&_tag=devmgr_restartmgr_lua.lua")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(form)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val rejected = !resp.isSuccessful ||
                    body.contains("login_entry", ignoreCase = true) ||
                    body.contains("IF_ERRORSTR>SUCC", ignoreCase = true).not() &&
                    body.contains("IF_ERRORSTR", ignoreCase = true)
                if (!rejected) {
                    DriverActionResult(true, "ZTE reboot command sent")
                } else {
                    DriverActionResult(
                        success = false,
                        message = "ZTE reboot rejected (HTTP ${resp.code}) — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
            }
        }.getOrElse {
            DriverActionResult(
                success = false,
                message = "${it.message ?: "ZTE reboot failed"} — opening router admin WebView",
                fallbackRequired = true
            )
        }
    }

    private fun refreshSessionToken(base: String, tag: String) {
        runCatching {
            client.newCall(Request.Builder().url("$base/?_type=menuView&_tag=$tag").build())
                .execute().use { resp ->
                    extractSessionToken(resp.body?.string().orEmpty())?.let { sessionToken = it }
                }
        }
    }

    private fun extractSessionToken(body: String): String? {
        val patterns = listOf(
            Regex("""_sessionTOKEN\s*=\s*["']([^"']+)"""),
            Regex("""_sessionTmpToken\s*=\s*["']([^"']+)"""),
            Regex("""name=["']_sessionTOKEN["']\s+value=["']([^"']+)""")
        )
        for (regex in patterns) {
            val match = regex.find(body)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val ping = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1)
        val (rx, tx) = runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/?_type=menuData&_tag=ethwan_status_lua.lua")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()
            ).execute().use { resp ->
                val xml = resp.body?.string().orEmpty()
                val r = (extractPara(xml, "BytesReceived") ?: extractPara(xml, "RxBytes"))?.toLongOrNull() ?: 0L
                val t = (extractPara(xml, "BytesSent") ?: extractPara(xml, "TxBytes"))?.toLongOrNull() ?: 0L
                r to t
            }
        }.getOrDefault(0L to 0L)
        BandwidthSnapshot(pingMs = ping, jitterMs = 2, wanRxBytesTotal = rx, wanTxBytesTotal = tx)
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val statusXml = runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/?_type=menuData&_tag=devmgr_statusmgr_lua.lua")
                    .header("Referer", "$base/")
                    .build()
            ).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")

        val model = extractPara(statusXml, "ModelName")?.takeIf { it.isNotBlank() } ?: "ZTE ZXHN WE Gateway"
        val fw = extractPara(statusXml, "SoftwareVer")?.takeIf { it.isNotBlank() } ?: "V3.5"
        RouterConfigSnapshot(modelName = model, firmwareVersion = fw)
    }

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("RadioStatus", if (enabled) "1" else "0")
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                client.newCall(
                    Request.Builder().url("$base/?_type=menuData&_tag=wlan_basic_lua.lua").post(form).build()
                ).execute().use { resp ->
                    DriverActionResult(resp.isSuccessful, "ZTE Wi-Fi updated")
                }
            }.getOrElse { DriverActionResult(false, it.message ?: "ZTE Wi-Fi error", fallbackRequired = true) }
        }

    override suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            if (sessionToken.isBlank() && credentials.password.isNotBlank()) {
                val auth = login(credentials)
                if (!auth.success) {
                    return@runCatching DriverActionResult(false, "${auth.message} — opening WebView", fallbackRequired = true)
                }
            }
            refreshSessionToken(base, "wlan_guest_lua.lua")
            val limitKbps = (maxSpeedMbps.coerceIn(1, 500)) * 1024
            val form = FormBody.Builder()
                .add("IF_ACTION", "Apply")
                .add("Enable", if (enabled) "1" else "0")
                .add("ESSID", ssid)
                .add("KeyPassphrase", password)
                .add("VapIsolationEnable", if (clientIsolation) "1" else "0")
                .add("DownRateLimit", limitKbps.toString())
                .add("UpRateLimit", limitKbps.toString())
                .add("_sessionTOKEN", sessionToken)
                .build()
            client.newCall(
                Request.Builder()
                    .url("$base/?_type=menuData&_tag=wlan_guest_lua.lua")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(form)
                    .build()
            ).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val rejected = !resp.isSuccessful ||
                    body.contains("login_entry", ignoreCase = true) ||
                    (body.contains("IF_ERRORSTR", ignoreCase = true) && !body.contains("IF_ERRORSTR>SUCC", ignoreCase = true))
                if (!rejected) {
                    DriverActionResult(true, if (enabled) "ZTE Guest Wi-Fi '$ssid' ON (${maxSpeedMbps} Mbps)" else "ZTE Guest Wi-Fi OFF")
                } else {
                    DriverActionResult(false, "ZTE Guest Wi-Fi rejected (HTTP ${resp.code}) — opening WebView", fallbackRequired = true)
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "ZTE Guest Wi-Fi error", fallbackRequired = true) }
    }

    override suspend fun setWpsEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                if (sessionToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
                refreshSessionToken(base, "wlan_wps_lua.lua")
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("Enable", if (enabled) "1" else "0")
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                client.newCall(
                    Request.Builder()
                        .url("$base/?_type=menuData&_tag=wlan_wps_lua.lua")
                        .header("Referer", "$base/")
                        .post(form)
                        .build()
                ).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val ok = resp.isSuccessful && !body.contains("login_entry", ignoreCase = true) &&
                        (!body.contains("IF_ERRORSTR", ignoreCase = true) || body.contains("IF_ERRORSTR>SUCC", ignoreCase = true))
                    DriverActionResult(ok, if (ok) "WPS disabled on ZTE" else "Open ZTE WebView to disable WPS", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, "Open ZTE WebView to disable WPS", fallbackRequired = true) }
        }

    override suspend fun setWifiChannel(credentials: RouterCredentials, channel24: Int): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                if (sessionToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
                refreshSessionToken(base, "wlan_basic_lua.lua")
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("Channel", channel24.toString())
                    .add("AutoChannelEnabled", "0")
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                client.newCall(
                    Request.Builder()
                        .url("$base/?_type=menuData&_tag=wlan_basic_lua.lua")
                        .header("Referer", "$base/")
                        .post(form)
                        .build()
                ).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val ok = resp.isSuccessful && !body.contains("login_entry", ignoreCase = true) &&
                        (!body.contains("IF_ERRORSTR", ignoreCase = true) || body.contains("IF_ERRORSTR>SUCC", ignoreCase = true))
                    DriverActionResult(ok, if (ok) "ZTE 2.4 GHz channel set to $channel24" else "Open ZTE WebView to change channel", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, "Open ZTE WebView to change channel", fallbackRequired = true) }
        }

    override suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        RouterQosProbeResult(
            supported = false,
            enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
            readOnlySafe = true,
            diagCode = "unsupported_model",
            messageEn = "ZTE WE firmware (H168N/H188A) does not expose a verified safe per-device QoS API — staying in read-only monitoring mode.",
            messageAr = "فيرموير راوترات ZTE (H168N/H188A) لا يوفر واجهة QoS آمنة ومؤكدة — تم إبقاء المود في وضع المراقبة الآمن لحماية الراوتر."
        )

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Read-only monitoring active for $mode — no ZTE router QoS settings were changed.",
        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
        diagCode = "unsupported_model",
        appliedOnRouter = false
    )

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?,
        config: SmartModeApplyConfig
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Read-only monitoring active for $mode — no ZTE router QoS settings were changed.",
        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
        diagCode = if (!config.allowRouterWrites) "safe_mode_off" else "unsupported_model",
        appliedOnRouter = false
    )

    override suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val form = FormBody.Builder()
                .add("IF_ACTION", "Apply")
                .add("DNSServer1", primaryDns)
                .add("DNSServer2", secondaryDns)
                .add("_sessionTOKEN", sessionToken)
                .build()
            client.newCall(
                Request.Builder().url("$base/?_type=menuData&_tag=localnet_lan_dhcps_lua.lua").post(form).build()
            ).execute().use { resp ->
                DriverActionResult(resp.isSuccessful, "ZTE DNS set to $primaryDns / $secondaryDns", fallbackRequired = !resp.isSuccessful)
            }
        }.getOrElse {
            DriverActionResult(false, "Set ZTE DNS to $primaryDns / $secondaryDns", fallbackRequired = true)
        }
    }

    companion object {
        fun parseZteLanDevicesXml(xml: String, isWifi: Boolean = false): List<ClientDevice> {
            if (xml.isBlank()) return emptyList()
            val instances = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            val parsed = instances.mapNotNull { match ->
                val block = match.groupValues[1]
                val mac = (extractPara(block, "MACAddress")
                    ?: extractPara(block, "MacAddr")
                    ?: extractPara(block, "MACAddr"))
                    ?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?.takeIf { it.length >= 12 }
                    ?: return@mapNotNull null
                val ip = (extractPara(block, "IPAddress")
                    ?: extractPara(block, "IpAddr")
                    ?: extractPara(block, "IPAddr"))
                    ?.trim()
                    ?.ifBlank { "0.0.0.0" }
                    ?: "0.0.0.0"
                val name = (extractPara(block, "HostName")
                    ?: extractPara(block, "AliasName")
                    ?: extractPara(block, "DevName")
                    ?: "").trim()
                val vendorMatch = OuiVendorDatabase.lookup(mac, name)
                ClientDevice(
                    mac = mac,
                    ip = ip,
                    hostname = name,
                    vendor = vendorMatch.vendor,
                    category = vendorMatch.defaultCategory,
                    band = if (isWifi) "Wi-Fi" else "LAN / Wi-Fi",
                    isOnline = true
                )
            }.toList()
            return DeviceDeduplicator.deduplicate(parsed)
        }

        private fun extractPara(block: String, name: String): String? =
            Regex("""<ParaName>$name</ParaName>\s*<ParaValue>([^<]*)</ParaValue>""")
                .find(block)?.groupValues?.getOrNull(1)

        private fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}
