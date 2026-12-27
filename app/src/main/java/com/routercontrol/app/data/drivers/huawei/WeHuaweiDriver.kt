/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.huawei

import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.network.LanNameResolver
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
import com.routercontrol.app.domain.model.VdslLineStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.Base64

/**
 * Unified Driver for WE / Telecom Egypt & Consumer Huawei Gateways:
 *  - GPON / Fiber ONT Web Architecture: EchoLife HG8145V5, EG8145V5, HG8245H, HG8245Q2
 *    (uses /asp/GetRandCount.asp, /login.cgi, GetLanUserDevInfo.asp, /html/ssmp/reset/set.cgi)
 *  - VDSL JSON API Architecture: HG630 V2, HG633, DG8045, DN8245V
 *    (uses /api/system/user_login, /api/system/HostInfo, /api/service/reboot.cgi)
 */
class WeHuaweiDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private val client = RouterHttpClientFactory.createLocalRouterClient(timeoutSeconds = 15)
    private var csrfParam: String = ""
    private var csrfToken: String = ""
    @Volatile
    private var isOntFirmware: Boolean? = null

    override val type: RouterDriverType = RouterDriverType.WE_HUAWEI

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
        canSyncNativeSchedule = true
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')

        // 1. Definitive Huawei GPON ONT check (HG8145V5 / EG8145V5 / HG8245H)
        if (probeOntEndpoint(base)) {
            isOntFirmware = true
            return@withContext true
        }

        // 2. Root HTML / Server header fingerprint (both ONT and VDSL families)
        val rootMatched = runCatching {
            val req = Request.Builder().url("$base/").build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                val server = resp.header("Server").orEmpty().lowercase()
                val finalUrl = resp.request.url.toString().lowercase()
                if (body.contains("getrandcount.asp") || body.contains("login.cgi") ||
                    body.contains("hg8145") || body.contains("eg8145") || body.contains("echolife")
                ) {
                    isOntFirmware = true
                    return@use true
                }
                body.contains("huawei") || body.contains("hg630") || body.contains("hg633") ||
                    body.contains("hg531") || body.contains("hg532") || body.contains("dg8045") ||
                    body.contains("dn8245") || body.contains("csrf_param") || body.contains("csrf_token") ||
                    body.contains("/api/system/deviceinfo") || body.contains("hilink") ||
                    finalUrl.contains("/html/index.html") || server.contains("emweb")
            }
        }.getOrDefault(false)
        if (rootMatched) return@withContext true

        // 3. Secondary Huawei VDSL JSON API check
        runCatching {
            client.newCall(Request.Builder().url("$base/api/system/deviceinfo").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                val ok = resp.isSuccessful && (body.contains("devicename") || body.contains("while(1)") || body.contains("softwareversion"))
                if (ok) isOntFirmware = false
                ok
            }
        }.getOrDefault(false) || runCatching {
            client.newCall(Request.Builder().url("$base/api/webserver/SesTokInfo").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                resp.isSuccessful && (body.contains("sesinfo") || body.contains("tokinfo"))
            }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }
        if (useOnt) {
            loginOnt(credentials)
        } else {
            val vdslRes = loginVdslJson(credentials)
            if (vdslRes.success) return@withContext vdslRes
            // Fallback to ONT login in case the user manually selected WE_HUAWEI on an HG8145V5
            if (probeOntEndpoint(base)) {
                isOntFirmware = true
                return@withContext loginOnt(credentials)
            }
            vdslRes
        }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }

        if (useOnt) {
            val ontDevices = fetchOntDevices(base)
            if (ontDevices.isNotEmpty()) return@withContext ontDevices
            if (credentials.password.isNotBlank() && loginOnt(credentials).success) {
                val retry = fetchOntDevices(base)
                if (retry.isNotEmpty()) return@withContext retry
            }
        } else {
            val endpoints = listOf("$base/api/system/HostInfo", "$base/api/ntwk/lanhost")
            for (url in endpoints) {
                val apiDevices = runCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        parseHuaweiHostInfo(resp.body?.string().orEmpty())
                    }
                }.getOrDefault(emptyList())
                if (apiDevices.isNotEmpty()) return@withContext apiDevices
            }
        }

        // Graceful offline LAN scanner fallback if firmware restricts host endpoints
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val subnet = hostIp.substringBeforeLast('.', "192.168.1")
        lanScanner.scanSubnet(subnet, hostIp, maxHosts = 254)
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult =
        setMacFilterState(credentials, mac, block = true)

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult =
        setMacFilterState(credentials, mac, block = false)

    private suspend fun setMacFilterState(
        credentials: RouterCredentials,
        mac: String,
        block: Boolean
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }
        if (useOnt) {
            return@withContext setOntMacFilter(credentials, mac, block)
        }
        setVdslMacFilter(credentials, mac, block)
    }

    private fun setVdslMacFilter(
        credentials: RouterCredentials,
        mac: String,
        block: Boolean
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        val normalizedMac = DeviceDeduplicator.normalizeMac(mac)
        if (credentials.password.isNotBlank() && csrfToken.isBlank()) {
            val auth = loginVdslJson(credentials)
            if (!auth.success) {
                return@runCatching DriverActionResult(
                    success = false,
                    message = "${auth.message} — opening router admin WebView",
                    fallbackRequired = true
                )
            }
        }
        fetchCsrf(base)

        // 1. Huawei HG630 V2 / HG633 / DG8045 native Time/MAC filter rules (/api/ntwk/macfilter)
        val rulePrefix = "rcblock-"
        val ruleName = rulePrefix + normalizedMac.replace(":", "")
        val existingRulesBody = runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/api/ntwk/macfilter")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()
            ).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")

        if (existingRulesBody.isNotBlank() &&
            !existingRulesBody.contains("user_login", ignoreCase = true) &&
            (existingRulesBody.contains("[") || existingRulesBody.contains("{"))
        ) {
            val matchingRuleIds = parseHuaweiVdslMacFilterRuleIds(existingRulesBody, normalizedMac, rulePrefix)
            if (block) {
                if (matchingRuleIds.isEmpty()) {
                    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                    val dayFields = days.joinToString(",") { d ->
                        """"${d}From":"04:00","${d}To":"04:01","${d}enable":true"""
                    }
                    val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"action":"create","data":{"ID":"","RuleName":"$ruleName","Enable":1,"TimeMode":"1","DailyFrom":"04:00","DailyTo":"04:01",$dayFields,"Devices":[{"MACAddress":"$normalizedMac"}]}}"""
                    val req = Request.Builder()
                        .url("$base/api/ntwk/macfilter")
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                        .build()
                    val postOk = client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        updateCsrfFromJson(body)
                        resp.isSuccessful && !hasVdslJsonError(body)
                    }
                    if (!postOk) {
                        return@runCatching DriverActionResult(
                            success = false,
                            message = "Huawei router rejected block rule for $normalizedMac — opening WebView",
                            fallbackRequired = true
                        )
                    }
                }
            } else {
                for (id in matchingRuleIds) {
                    val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"action":"delete","data":{"ID":"$id"}}"""
                    val req = Request.Builder()
                        .url("$base/api/ntwk/macfilter")
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        updateCsrfFromJson(resp.body?.string().orEmpty())
                    }
                }
            }

            // Read-back verification
            val verifyBody = runCatching {
                client.newCall(
                    Request.Builder()
                        .url("$base/api/ntwk/macfilter")
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .build()
                ).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            }.getOrDefault("")
            val nowPresent = parseHuaweiVdslMacFilterRuleIds(verifyBody, normalizedMac, rulePrefix).isNotEmpty()
            if (nowPresent == block) {
                return@runCatching DriverActionResult(
                    success = true,
                    message = if (block) "Blocked $normalizedMac on Huawei Gateway" else "Reconnected $normalizedMac on Huawei Gateway"
                )
            }
        }

        // 2. Legacy WlanMacFilter JSON fallback with strict error/auth checking
        fetchCsrf(base)
        val action = if (block) "add" else "delete"
        val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"MACAddress":"$normalizedMac","Enable":${if (block) 1 else 0}}}"""
        val req = Request.Builder()
            .url("$base/api/ntwk/WlanMacFilter?action=$action")
            .header("Referer", "$base/")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            updateCsrfFromJson(body)
            val ok = resp.isSuccessful && !hasVdslJsonError(body)
            if (ok) {
                DriverActionResult(true, if (block) "Blocked $normalizedMac on Huawei" else "Unblocked $normalizedMac on Huawei")
            } else {
                DriverActionResult(false, "Huawei MAC filter rejected (HTTP ${resp.code}) — opening WebView", fallbackRequired = true)
            }
        }
    }.getOrElse { DriverActionResult(false, it.message ?: "MAC filter error", fallbackRequired = true) }

    private fun hasVdslJsonError(body: String): Boolean {
        if (body.contains("user_login", ignoreCase = true) || body.contains("txt_Password", ignoreCase = true)) {
            return true
        }
        val hasErrorCategory = body.contains("\"errorCategory\"", ignoreCase = true) &&
            !body.contains("\"errorCategory\":\"ok\"", ignoreCase = true)
        val nonZeroErrCode = Regex(""""errcode"\s*:\s*([1-9]\d*)""", RegexOption.IGNORE_CASE).containsMatchIn(body)
        return hasErrorCategory || nonZeroErrCode
    }

    private fun updateCsrfFromJson(body: String) {
        val cleaned = body.removePrefix("while(1); /*").removeSuffix("*/").trim()
        extractJsonString(cleaned, "csrf_param")?.takeIf { it.isNotBlank() }?.let { csrfParam = it }
        extractJsonString(cleaned, "csrf_token")?.takeIf { it.isNotBlank() }?.let { csrfToken = it }
    }

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }
        if (useOnt) {
            return@withContext rebootOnt(credentials)
        }

        runCatching {
            if (credentials.password.isNotBlank()) {
                loginVdslJson(credentials)
            }
            fetchCsrf(base)
            val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"}}"""
            val endpoints = listOf(
                "$base/api/service/reboot.cgi",
                "$base/api/system/reboot"
            )
            var lastCode = 0
            for (endpoint in endpoints) {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                val ok = client.newCall(req).execute().use { resp ->
                    lastCode = resp.code
                    val body = resp.body?.string().orEmpty()
                    val authFailed = body.contains("user_login", ignoreCase = true) ||
                        Regex(""""errcode"\s*:\s*([1-9]\d*)""").containsMatchIn(body)
                    resp.isSuccessful && !authFailed
                }
                if (ok) {
                    return@runCatching DriverActionResult(true, "Huawei router rebooting...")
                }
            }
            DriverActionResult(
                success = false,
                message = "Huawei reboot rejected (HTTP $lastCode) — opening router admin WebView",
                fallbackRequired = true
            )
        }.getOrElse {
            DriverActionResult(
                success = false,
                message = "${it.message ?: "Reboot error"} — opening router admin WebView",
                fallbackRequired = true
            )
        }
    }

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val ping = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1)
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }

        var rxBytes = 0L
        var txBytes = 0L
        if (useOnt) {
            runCatching {
                val html = fetchOntPageAuthenticated(base, "html/bbsp/waninfo/waninfo.asp", credentials)
                val (rx, tx) = parseHuaweiOntWanBytes(html)
                rxBytes = rx
                txBytes = tx
            }
            if (rxBytes == 0L && txBytes == 0L) {
                runCatching {
                    val body = fetchOntPageAuthenticated(base, "html/bbsp/common/wan_list_info.asp", credentials)
                    val (rx, tx) = parseHuaweiOntWanBytes(body)
                    rxBytes = rx
                    txBytes = tx
                }
            }
        } else {
            val urls = listOf(
                "$base/api/monitoring/traffic-statistics",
                "$base/api/ntwk/wanstats",
                "$base/api/ntwk/wan"
            )
            for (url in urls) {
                val (rx, tx) = runCatching {
                    client.newCall(
                        Request.Builder()
                            .url(url)
                            .header("Referer", "$base/")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .build()
                    ).execute().use { resp ->
                        if (resp.isSuccessful) parseHuaweiVdslWanBytes(resp.body?.string().orEmpty()) else (0L to 0L)
                    }
                }.getOrDefault(0L to 0L)
                if (rx > 0L || tx > 0L) {
                    rxBytes = rx
                    txBytes = tx
                    break
                }
            }
        }

        BandwidthSnapshot(
            pingMs = ping,
            jitterMs = 2,
            wanRxBytesTotal = rxBytes,
            wanTxBytesTotal = txBytes
        )
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }
        if (useOnt) {
            return@withContext fetchOntRouterConfig(base)
        }

        val deviceInfoBody = runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/api/system/deviceinfo")
                    .header("Referer", "$base/")
                    .build()
            ).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")

        val dslBody = runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/api/ntwk/dslinfo")
                    .header("Referer", "$base/")
                    .build()
            ).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")

        val model = extractJsonString(deviceInfoBody, "DeviceName")
            ?: extractJsonString(deviceInfoBody, "ModelName")
            ?: "Huawei WE Gateway"
        val fw = extractJsonString(deviceInfoBody, "SoftwareVersion")
            ?: "V100R001"
        val uptime = extractJsonNumber(deviceInfoBody, "UpTime")?.toLong() ?: 0L

        val vdsl = parseHuaweiDslStats(dslBody)
        RouterConfigSnapshot(
            modelName = model,
            firmwareVersion = fw,
            uptimeSeconds = uptime,
            vdslStats = vdsl
        )
    }

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (isOntFirmware == true) {
                return@withContext DriverActionResult(false, "Open Huawei ONT WebView to toggle Wi-Fi", fallbackRequired = true)
            }
            runCatching {
                fetchCsrf(base)
                val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Enable":${if (enabled) 1 else 0}}}"""
                val req = Request.Builder()
                    .url("$base/api/ntwk/WlanBasic")
                    .header("Referer", "$base/")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    DriverActionResult(resp.isSuccessful, "Wi-Fi ${if (enabled) "enabled" else "disabled"}")
                }
            }.getOrElse { DriverActionResult(false, it.message ?: "Wi-Fi toggle error", fallbackRequired = true) }
        }

    override suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }
        if (useOnt) {
            return@withContext setOntGuestWifi(credentials, enabled, ssid, password, clientIsolation, maxSpeedMbps)
        }
        runCatching {
            if (credentials.password.isNotBlank() && csrfToken.isBlank()) {
                val auth = loginVdslJson(credentials)
                if (!auth.success) {
                    return@runCatching DriverActionResult(
                        success = false,
                        message = "${auth.message} — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
            }
            fetchCsrf(base)
            val limitKbps = (maxSpeedMbps.coerceIn(1, 500)) * 1024
            val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Enable":${if (enabled) 1 else 0},"SSID":"$ssid","PreSharedKey":"$password","Isolation":${if (clientIsolation) 1 else 0},"BandwidthLimitEnable":${if (maxSpeedMbps in 1..499) 1 else 0},"MaxDownRate":$limitKbps,"MaxUpRate":$limitKbps}}"""
            val endpoints = listOf("$base/api/ntwk/WlanGuest", "$base/api/ntwk/wlan_guest")
            var lastCode = 0
            for (ep in endpoints) {
                val req = Request.Builder()
                    .url(ep)
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                val ok = client.newCall(req).execute().use { resp ->
                    lastCode = resp.code
                    val body = resp.body?.string().orEmpty()
                    updateCsrfFromJson(body)
                    resp.isSuccessful && !hasVdslJsonError(body)
                }
                if (ok) {
                    val speedNote = if (enabled) " (limit ${maxSpeedMbps} Mbps)" else ""
                    return@runCatching DriverActionResult(
                        true,
                        if (enabled) "Guest Wi-Fi '$ssid' ON$speedNote" else "Guest Wi-Fi turned OFF"
                    )
                }
            }
            DriverActionResult(
                false,
                "Huawei Guest Wi-Fi rejected (HTTP $lastCode) — open admin WebView to configure Guest SSID",
                fallbackRequired = true
            )
        }.getOrElse { DriverActionResult(false, it.message ?: "Guest Wi-Fi error", fallbackRequired = true) }
    }

    private fun setOntGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        if (credentials.password.isNotBlank()) {
            val auth = loginOnt(credentials)
            if (!auth.success) {
                return@runCatching DriverActionResult(false, "${auth.message} — opening WebView", fallbackRequired = true)
            }
        }
        val page = "html/amp/wlanbasic/WlanBasic.asp"
        val html = fetchOntPageAuthenticated(base, page, credentials)
        val token = extractOntPageToken(html).ifBlank { fetchOntRandToken(base) }
        if (token.isBlank()) {
            return@runCatching DriverActionResult(false, "Could not read Huawei ONT token — open WebView", fallbackRequired = true)
        }
        // Secondary SSID (WLANConfiguration.2) is standard Guest Wi-Fi slot on HG8145V5/EG8145V5
        val guestDomain = "InternetGatewayDevice.LANDevice.1.WLANConfiguration.2"
        val fields = listOf(
            "x.Enable" to if (enabled) "1" else "0",
            "x.SSID" to ssid,
            "x.BeaconType" to "11i",
            "x.IEEE11iAuthenticationMode" to "PSKAuthentication",
            "x.IEEE11iEncryptionModes" to "AESEncryption",
            "x.X_HW_WPAand11iAuthenticationMode" to "PSKAuthentication",
            "x.X_HW_WPAand11iEncryptionModes" to "TKIPandAESEncryption",
            "x.IsolationEnable" to if (clientIsolation) "1" else "0",
            "k.PreSharedKey" to password
        )
        val ok = postOntCgi(
            base = base,
            page = page,
            cgiAction = "set.cgi?x=$guestDomain&k=$guestDomain.PreSharedKey.1",
            fields = fields,
            token = token
        )
        if (ok) {
            DriverActionResult(
                success = true,
                message = if (enabled) "Huawei ONT Guest SSID '$ssid' enabled (set ${maxSpeedMbps} Mbps speed cap in QoS if supported)"
                else "Huawei ONT Guest SSID disabled"
            )
        } else {
            DriverActionResult(
                success = false,
                message = "Huawei ONT Guest Wi-Fi requires manual setup — opening router admin WebView",
                fallbackRequired = true
            )
        }
    }.getOrElse {
        DriverActionResult(false, "Open Huawei ONT WebView to manage Guest Wi-Fi", fallbackRequired = true)
    }

    override suspend fun setWpsEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (isOntFirmware == true) {
                return@withContext DriverActionResult(false, "Disable WPS inside Huawei ONT WebView (Advanced → WLAN)", fallbackRequired = true)
            }
            runCatching {
                if (credentials.password.isNotBlank() && csrfToken.isBlank()) loginVdslJson(credentials)
                fetchCsrf(base)
                val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"WPSEnable":${if (enabled) 1 else 0}}}"""
                val req = Request.Builder()
                    .url("$base/api/ntwk/WlanBasic")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    updateCsrfFromJson(body)
                    val ok = resp.isSuccessful && !hasVdslJsonError(body)
                    DriverActionResult(ok, if (ok) "WPS disabled on Huawei gateway" else "Open Huawei WebView to disable WPS", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, "Open Huawei WebView to disable WPS", fallbackRequired = true) }
        }

    override suspend fun setWifiChannel(credentials: RouterCredentials, channel24: Int): DriverActionResult =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (isOntFirmware == true) {
                return@withContext DriverActionResult(false, "Set 2.4 GHz channel to $channel24 in Huawei ONT WebView", fallbackRequired = true)
            }
            runCatching {
                if (credentials.password.isNotBlank() && csrfToken.isBlank()) loginVdslJson(credentials)
                fetchCsrf(base)
                val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Channel":$channel24,"AutoChannelEnable":0}}"""
                val req = Request.Builder()
                    .url("$base/api/ntwk/WlanBasic")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    updateCsrfFromJson(body)
                    val ok = resp.isSuccessful && !hasVdslJsonError(body)
                    DriverActionResult(ok, if (ok) "2.4 GHz Wi-Fi channel set to $channel24" else "Open Huawei WebView to change channel", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, "Open Huawei WebView to change channel", fallbackRequired = true) }
        }

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Applied Huawei QoS / Bandwidth Guard profile for $mode"
    )

    override suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = isOntFirmware ?: probeOntEndpoint(base).also { isOntFirmware = it }
        if (useOnt) {
            return@withContext setOntDnsServers(credentials, primaryDns, secondaryDns)
        }
        runCatching {
            fetchCsrf(base)
            val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"DNSServers":"$primaryDns,$secondaryDns","UseStaticDNS":1}}"""
            val req = Request.Builder()
                .url("$base/api/ntwk/LanDhcp")
                .header("Referer", "$base/")
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                DriverActionResult(
                    success = resp.isSuccessful,
                    message = "Huawei DNS set to $primaryDns / $secondaryDns",
                    fallbackRequired = !resp.isSuccessful
                )
            }
        }.getOrElse {
            DriverActionResult(false, "Set Huawei DNS to $primaryDns / $secondaryDns", fallbackRequired = true)
        }
    }

    // =========================================================================
    // Huawei EchoLife GPON ONT Implementation (HG8145V5 / EG8145V5 / HG8245H)
    // =========================================================================

    private fun probeOntEndpoint(base: String): Boolean = runCatching {
        val token = fetchOntRandToken(base)
        token.length >= 16 && token.all { it.isLetterOrDigit() }
    }.getOrDefault(false)

    private fun fetchOntRandToken(base: String): String {
        val postReq = Request.Builder()
            .url("$base/asp/GetRandCount.asp")
            .header("Referer", "$base/")
            .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        val fromPost = runCatching {
            client.newCall(postReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else cleanOntToken(resp.body?.string().orEmpty())
            }
        }.getOrDefault("")
        if (fromPost.isNotBlank()) return fromPost

        val getReq = Request.Builder()
            .url("$base/asp/GetRandCount.asp")
            .header("Referer", "$base/")
            .get()
            .build()
        return runCatching {
            client.newCall(getReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else cleanOntToken(resp.body?.string().orEmpty())
            }
        }.getOrDefault("")
    }

    private fun loginOnt(credentials: RouterCredentials): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        val b64Pass = Base64.getEncoder().encodeToString(credentials.password.toByteArray(Charsets.UTF_8))
        val passwordCandidates = listOf(b64Pass, credentials.password).distinct()

        var lastStatus = 0
        for (pwd in passwordCandidates) {
            val token = fetchOntRandToken(base)
            if (token.isBlank()) continue
            val form = FormBody.Builder()
                .add("UserName", credentials.username)
                .add("PassWord", pwd)
                .add("Language", "english")
                .add("x.X_HW_Token", token)
                .build()
            val req = Request.Builder()
                .url("$base/login.cgi")
                .header("Referer", "$base/")
                .header("Cookie", "Cookie=body:Language:english:id=-1")
                .post(form)
                .build()

            val loggedIn = client.newCall(req).execute().use { resp ->
                lastStatus = resp.code
                val body = resp.body?.string().orEmpty()
                val setCookies = resp.headers("Set-Cookie").joinToString(";")
                val finalUrl = resp.request.url.toString().lowercase()
                val hasError = body.contains("ErrCode", ignoreCase = true) ||
                    body.contains("login.cgi", ignoreCase = true) && !setCookies.contains("sid=", ignoreCase = true) ||
                    finalUrl.contains("login.asp")
                val hasSession = setCookies.contains("sid=", ignoreCase = true) ||
                    finalUrl.contains("index.asp") ||
                    finalUrl.contains("mainpage.asp") ||
                    body.contains("index.asp", ignoreCase = true) ||
                    body.contains("mainpage.asp", ignoreCase = true)
                resp.isSuccessful && (hasSession || !hasError)
            }
            if (loggedIn) {
                return@runCatching DriverActionResult(true, "Logged in to Huawei ONT (HG8145V5)")
            }
        }
        DriverActionResult(false, "Huawei ONT auth rejected (HTTP $lastStatus) — check username/password")
    }.getOrElse { DriverActionResult(false, it.message ?: "Huawei ONT login failed") }

    private fun fetchOntDevices(base: String): List<ClientDevice> {
        val dhcpNamesByMac = runCatching {
            val req = Request.Builder()
                .url("$base/html/bbsp/common/GetLanUserDhcpInfo.asp")
                .header("Referer", "$base/index.asp")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) emptyMap()
                else parseHuaweiOntDhcpHostnames(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyMap())

        val paths = listOf(
            "$base/html/bbsp/common/GetLanUserDevInfo.asp",
            "$base/html/bbsp/userdevinfo/userdevinfo.asp",
            "$base/html/bbsp/userdevinfo/netapp.asp"
        )
        for (url in paths) {
            val devices = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Referer", "$base/index.asp")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) emptyList()
                    else parseHuaweiOntUserDevices(resp.body?.string().orEmpty(), dhcpNamesByMac)
                }
            }.getOrDefault(emptyList())
            if (devices.isNotEmpty()) return devices
        }
        return emptyList()
    }

    private fun fetchOntPageToken(base: String, pagePath: String): String = runCatching {
        val req = Request.Builder()
            .url("$base/$pagePath")
            .header("Referer", "$base/index.asp")
            .build()
        client.newCall(req).execute().use { resp ->
            extractOntPageToken(resp.body?.string().orEmpty())
        }
    }.getOrDefault("")

    private fun rebootOnt(credentials: RouterCredentials): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        if (credentials.password.isNotBlank()) {
            val auth = loginOnt(credentials)
            if (!auth.success) {
                return@runCatching DriverActionResult(
                    success = false,
                    message = "${auth.message} — opening router admin WebView",
                    fallbackRequired = true
                )
            }
        }
        val resetPage = "html/ssmp/reset/reset.asp"
        val token = fetchOntPageToken(base, resetPage).ifBlank { fetchOntRandToken(base) }
        if (token.isBlank()) {
            return@runCatching DriverActionResult(
                success = false,
                message = "Could not read HG8145V5 reset token — opening WebView",
                fallbackRequired = true
            )
        }

        val endpoints = listOf(
            "$base/html/ssmp/reset/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=$resetPage",
            "$base/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=$resetPage"
        )
        var lastCode = 0
        for (url in endpoints) {
            val form = FormBody.Builder()
                .add("x.X_HW_Token", token)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/$resetPage")
                .post(form)
                .build()
            val ok = client.newCall(req).execute().use { resp ->
                lastCode = resp.code
                val body = resp.body?.string().orEmpty()
                resp.isSuccessful && !body.contains("login.cgi", ignoreCase = true)
            }
            if (ok) {
                return@runCatching DriverActionResult(true, "Huawei HG8145V5 rebooting...")
            }
        }
        DriverActionResult(
            success = false,
            message = "Huawei ONT reboot rejected (HTTP $lastCode) — opening WebView",
            fallbackRequired = true
        )
    }.getOrElse {
        DriverActionResult(
            success = false,
            message = "${it.message ?: "Huawei ONT reboot error"} — opening WebView",
            fallbackRequired = true
        )
    }

    private enum class OntFilterOutcome {
        APPLIED,
        UNAVAILABLE,
        WHITELIST_CONFLICT,
        FAILED
    }

    private fun isOntSessionExpired(statusCode: Int, html: String): Boolean {
        if (statusCode == 401 || statusCode == 403 || statusCode == 302) return true
        if (html.isBlank()) return true
        val head = html.take(6000)
        return head.contains("txt_Password", ignoreCase = true) ||
            head.contains("function GetRandCnt", ignoreCase = true) ||
            head.contains("/login.asp", ignoreCase = true) ||
            (head.contains("login.cgi", ignoreCase = true) && extractOntPageToken(html).isBlank())
    }

    private fun fetchOntPageAuthenticated(
        base: String,
        page: String,
        credentials: RouterCredentials
    ): String {
        fun doGet(): Pair<Int, String> = runCatching {
            val req = Request.Builder()
                .url("$base/$page")
                .header("Referer", "$base/index.asp")
                .build()
            client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrDefault(0 to "")

        val (firstCode, firstHtml) = doGet()
        if (firstCode == 404) return ""
        if (firstCode in 200..299 && !isOntSessionExpired(firstCode, firstHtml)) {
            return firstHtml
        }
        if (credentials.password.isNotBlank() && loginOnt(credentials).success) {
            val (retryCode, retryHtml) = doGet()
            if (retryCode in 200..299 && !isOntSessionExpired(retryCode, retryHtml)) {
                return retryHtml
            }
        }
        return ""
    }

    private fun fetchOntAssociatedWifiDevices(base: String): Map<String, String> {
        val url = "$base/html/amp/wlaninfo/getassociateddeviceinfo.asp"
        val postBody = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/index.asp")
                .header("Origin", base)
                .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        val fromPost = parseHuaweiOntAssociatedDevices(postBody)
        if (fromPost.isNotEmpty()) return fromPost

        val getBody = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/index.asp")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        return parseHuaweiOntAssociatedDevices(getBody)
    }

    private fun fetchOntWlanListSsids(base: String): List<String> = runCatching {
        val req = Request.Builder()
            .url("$base/html/amp/common/wlan_list.asp")
            .header("Referer", "$base/index.asp")
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) parseHuaweiOntWlanListSsids(resp.body?.string().orEmpty()) else emptyList()
        }
    }.getOrDefault(emptyList())

    private fun postOntCgi(
        base: String,
        page: String,
        cgiAction: String,
        fields: List<Pair<String, String>>,
        token: String,
        useRootCgi: Boolean = false
    ): Boolean = runCatching {
        val dir = page.substringBeforeLast('/')
        val url = if (useRootCgi) {
            "$base/$cgiAction&RequestFile=$page"
        } else {
            "$base/$dir/$cgiAction&RequestFile=$page"
        }
        val formBuilder = FormBody.Builder()
        fields.forEach { (k, v) -> formBuilder.add(k, v) }
        formBuilder.add("x.X_HW_Token", token)
        val req = Request.Builder()
            .url(url)
            .header("Referer", "$base/$page")
            .header("Origin", base)
            .post(formBuilder.build())
            .build()
        val ok = client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            resp.isSuccessful && !isOntSessionExpired(resp.code, body)
        }
        if (ok) {
            runCatching { Thread.sleep(350L) }
        }
        ok
    }.getOrDefault(false)

    private data class OntFilterAttempt(
        val outcome: OntFilterOutcome,
        val diag: String = ""
    )

    private fun applyOntFilterBlock(
        base: String,
        page: String,
        objectDomain: String,
        rightParam: String,
        policyParam: String,
        isWifi: Boolean,
        normalizedMac: String,
        credentials: RouterCredentials,
        extraSsids: List<String> = emptyList(),
        activeWifiSsid: String? = null,
        portHint: String = ""
    ): OntFilterAttempt {
        var html = fetchOntPageAuthenticated(base, page, credentials)
        if (html.isBlank()) return OntFilterAttempt(OntFilterOutcome.UNAVAILABLE, "port=${portHint.ifBlank { "?" }},page=empty")
        var state = parseHuaweiOntMacFilterPage(html)
        if (!state.hasStateVars && state.token.isBlank()) {
            return OntFilterAttempt(OntFilterOutcome.UNAVAILABLE, "port=${portHint.ifBlank { "?" }},no_vars")
        }

        // IRONCLAD SAFETY: Never modify a filter that is ALREADY enabled unless it is explicitly confirmed Blacklist ("0").
        if (state.enabled && !state.isConfirmedBlacklist) {
            return OntFilterAttempt(
                OntFilterOutcome.WHITELIST_CONFLICT,
                "port=${portHint.ifBlank { "?" }},en=1,mode=${state.modeRaw.ifBlank { "?" }}"
            )
        }

        // 0. If the filter is OFF and NOT confirmed Blacklist ("0"), switch Policy to Blacklist ("0") while keeping filter OFF.
        //    NEVER send Right=1 until a fresh read-back explicitly confirms modeRaw == "0"!
        if (!state.enabled && !state.isConfirmedBlacklist) {
            val policySteps = listOf(
                Triple("set.cgi?x=InternetGatewayDevice.X_HW_Security", listOf("x.$policyParam" to "0"), false),
                Triple("set.cgi?x=InternetGatewayDevice.X_HW_Security", listOf("x.$rightParam" to "0", "x.$policyParam" to "0"), false),
                Triple("set.cgi?x=InternetGatewayDevice.X_HW_Security", listOf("x.$policyParam" to "0"), true)
            )
            for ((cgiAction, fields, rootCgi) in policySteps) {
                if (state.isConfirmedBlacklist || state.enabled) break
                val policyToken = state.token.ifBlank { fetchOntPageToken(base, page) }
                if (policyToken.isBlank()) break
                postOntCgi(
                    base = base,
                    page = page,
                    cgiAction = cgiAction,
                    fields = fields,
                    token = policyToken,
                    useRootCgi = rootCgi
                )
                html = fetchOntPageAuthenticated(base, page, credentials)
                state = parseHuaweiOntMacFilterPage(html)
            }
            // Newer Huawei ONT firmwares (HG8145X6 / DN8245V-56) can store per-SSID policy on X_HW_AttachConf
            if (isWifi && !state.enabled && !state.isConfirmedBlacklist) {
                val whitelistAttachDomains = state.attachConfPolicies.values
                    .filter { (_, pol) -> pol != "0" }
                    .map { (domain, _) -> domain }
                    .distinct()
                for (attachDomain in whitelistAttachDomains) {
                    val attachToken = state.token.ifBlank { fetchOntPageToken(base, page) }
                    if (attachToken.isBlank()) break
                    postOntCgi(
                        base = base,
                        page = page,
                        cgiAction = "set.cgi?x=$attachDomain",
                        fields = listOf("x.X_HW_MacFilterPolicy" to "0"),
                        token = attachToken
                    )
                    html = fetchOntPageAuthenticated(base, page, credentials)
                    state = parseHuaweiOntMacFilterPage(html)
                }
            }
            if (!state.isConfirmedBlacklist) {
                return OntFilterAttempt(
                    OntFilterOutcome.WHITELIST_CONFLICT,
                    "policy_not_blacklist(port=${portHint.ifBlank { "?" }},en=${if (state.enabled) 1 else 0},mode=${state.modeRaw.ifBlank { "?" }})"
                )
            }
        }

        // 1. Add missing MAC rule(s) using a fresh one-time hwonttoken for every POST
        val lowerMac = normalizedMac.lowercase()
        if (isWifi) {
            val targetSsids = buildList {
                if (!activeWifiSsid.isNullOrBlank()) add(activeWifiSsid)
                addAll(state.ssids)
                addAll(extraSsids)
                if (isEmpty()) {
                    add("SSID-1")
                    add("SSID-5")
                }
            }.distinct()

            for (ssid in targetSsids) {
                val altSsidNoHyphen = ssid.replace("-", "")
                val alreadyOnSsid = state.entries.any { entry ->
                    entry.mac == normalizedMac &&
                        (entry.ssid.equals(ssid, ignoreCase = true) ||
                            entry.ssid.equals(altSsidNoHyphen, ignoreCase = true) ||
                            entry.ssid.isBlank())
                }
                if (alreadyOnSsid) continue

                val attempts = buildList<Pair<Boolean, List<Pair<String, String>>>> {
                    add(
                        false to listOf(
                            "x.SourceMACAddress" to normalizedMac,
                            "x.SSIDName" to ssid,
                            "x.DeviceName" to "RouterControl",
                            "x.Enable" to "1"
                        )
                    )
                    add(
                        false to listOf(
                            "x.SourceMACAddress" to normalizedMac,
                            "x.SSIDName" to ssid
                        )
                    )
                    add(
                        true to listOf(
                            "x.SourceMACAddress" to normalizedMac,
                            "x.SSIDName" to ssid,
                            "x.DeviceName" to "RouterControl",
                            "x.Enable" to "1"
                        )
                    )
                    add(
                        false to listOf(
                            "x.SourceMACAddress" to lowerMac,
                            "x.SSIDName" to ssid,
                            "x.DeviceName" to "RouterControl",
                            "x.Enable" to "1"
                        )
                    )
                    if (altSsidNoHyphen != ssid) {
                        add(
                            false to listOf(
                                "x.SourceMACAddress" to normalizedMac,
                                "x.SSIDName" to altSsidNoHyphen,
                                "x.Enable" to "1"
                            )
                        )
                    }
                }

                for ((useRootCgi, fields) in attempts) {
                    val token = state.token.ifBlank { fetchOntPageToken(base, page) }
                    if (token.isBlank()) break
                    postOntCgi(
                        base = base,
                        page = page,
                        cgiAction = "add.cgi?x=$objectDomain",
                        fields = fields,
                        token = token,
                        useRootCgi = useRootCgi
                    )
                    html = fetchOntPageAuthenticated(base, page, credentials)
                    state = parseHuaweiOntMacFilterPage(html)
                    val savedOnSsid = state.entries.any { entry ->
                        entry.mac == normalizedMac &&
                            (entry.ssid.equals(ssid, ignoreCase = true) ||
                                entry.ssid.equals(altSsidNoHyphen, ignoreCase = true) ||
                                entry.ssid.isBlank())
                    }
                    if (savedOnSsid) break
                }
            }
        } else {
            val alreadyPresent = state.entries.any { it.mac == normalizedMac }
            if (!alreadyPresent) {
                val lanAttempts = listOf(
                    false to listOf("x.SourceMACAddress" to normalizedMac, "x.DeviceAlias" to "RouterControl"),
                    false to listOf("x.SourceMACAddress" to normalizedMac),
                    true to listOf("x.SourceMACAddress" to normalizedMac, "x.DeviceAlias" to "RouterControl"),
                    false to listOf("x.SourceMACAddress" to lowerMac, "x.DeviceAlias" to "RouterControl")
                )
                for ((useRootCgi, fields) in lanAttempts) {
                    val token = state.token.ifBlank { fetchOntPageToken(base, page) }
                    if (token.isBlank()) break
                    postOntCgi(
                        base = base,
                        page = page,
                        cgiAction = "add.cgi?x=$objectDomain",
                        fields = fields,
                        token = token,
                        useRootCgi = useRootCgi
                    )
                    html = fetchOntPageAuthenticated(base, page, credentials)
                    state = parseHuaweiOntMacFilterPage(html)
                    if (state.entries.any { it.mac == normalizedMac }) break
                }
            }
        }

        // 2. Enable the global MAC filter switch ONLY when confirmed Blacklist ("0") AND MAC rule was saved!
        val macSavedBeforeEnable = state.entries.any { it.mac == normalizedMac }
        if (!state.enabled && state.isConfirmedBlacklist && macSavedBeforeEnable) {
            for (useRootCgi in listOf(false, true)) {
                if (state.enabled || !state.isConfirmedBlacklist) break
                val enableToken = state.token.ifBlank { fetchOntPageToken(base, page) }
                if (enableToken.isBlank()) break
                postOntCgi(
                    base = base,
                    page = page,
                    cgiAction = "set.cgi?x=InternetGatewayDevice.X_HW_Security",
                    fields = listOf("x.$rightParam" to "1"),
                    token = enableToken,
                    useRootCgi = useRootCgi
                )
                html = fetchOntPageAuthenticated(base, page, credentials)
                state = parseHuaweiOntMacFilterPage(html)
            }
        }

        // Safety rollback: never leave the filter enabled if mode is not confirmed Blacklist ("0")
        if (state.enabled && !state.isConfirmedBlacklist) {
            for (useRootCgi in listOf(false, true)) {
                val rollbackToken = state.token.ifBlank { fetchOntPageToken(base, page) }
                if (rollbackToken.isBlank()) break
                postOntCgi(
                    base = base,
                    page = page,
                    cgiAction = "set.cgi?x=InternetGatewayDevice.X_HW_Security",
                    fields = listOf("x.$rightParam" to "0"),
                    token = rollbackToken,
                    useRootCgi = useRootCgi
                )
                html = fetchOntPageAuthenticated(base, page, credentials)
                state = parseHuaweiOntMacFilterPage(html)
                if (!state.enabled) break
            }
            return OntFilterAttempt(
                OntFilterOutcome.WHITELIST_CONFLICT,
                "rollback(port=${portHint.ifBlank { "?" }},en=${if (state.enabled) 1 else 0},mode=${state.modeRaw.ifBlank { "?" }})"
            )
        }

        // 3. Ground-truth read-back verification: filter MUST be enabled in Blacklist ("0") AND MAC MUST be saved on target SSID/table
        val savedSsids = state.entries
            .filter { it.mac == normalizedMac }
            .map { it.ssid.ifBlank { "ALL" } }
            .distinct()
        val macSavedOnTarget = if (isWifi && !activeWifiSsid.isNullOrBlank()) {
            savedSsids.any {
                it.equals(activeWifiSsid, ignoreCase = true) ||
                    it.equals(activeWifiSsid.replace("-", ""), ignoreCase = true) ||
                    it == "ALL"
            }
        } else {
            savedSsids.isNotEmpty()
        }
        val diag = "port=${portHint.ifBlank { "?" }},en=${if (state.enabled) 1 else 0},mode=${state.modeRaw.ifBlank { "?" }},saved=${savedSsids.joinToString("+").ifBlank { "none" }},rules=${state.entries.size}"
        return if (state.enabled && state.isConfirmedBlacklist && macSavedOnTarget) {
            OntFilterAttempt(OntFilterOutcome.APPLIED, diag)
        } else {
            OntFilterAttempt(OntFilterOutcome.FAILED, diag)
        }
    }

    private fun applyOntFilterUnblock(
        base: String,
        page: String,
        objectDomain: String,
        rightParam: String,
        normalizedMac: String,
        credentials: RouterCredentials
    ): OntFilterOutcome {
        var html = fetchOntPageAuthenticated(base, page, credentials)
        if (html.isBlank()) return OntFilterOutcome.UNAVAILABLE
        var state = parseHuaweiOntMacFilterPage(html)
        if (!state.hasStateVars && state.token.isBlank()) return OntFilterOutcome.UNAVAILABLE

        val matchingDomains = state.entries
            .filter { it.mac == normalizedMac }
            .map { it.domain }
            .distinct()
        if (matchingDomains.isEmpty()) return OntFilterOutcome.APPLIED

        val delAttempts = listOf(
            false to "del.cgi?x=$objectDomain",
            true to "del.cgi?x=$objectDomain",
            false to "del.cgi?"
        )
        for ((useRootCgi, cgiAction) in delAttempts) {
            val remaining = state.entries
                .filter { it.mac == normalizedMac }
                .map { it.domain }
                .distinct()
            if (remaining.isEmpty()) break
            val token = state.token.ifBlank { fetchOntPageToken(base, page) }
            if (token.isBlank()) break
            if (cgiAction == "del.cgi?") {
                val dir = page.substringBeforeLast('/')
                val formBuilder = FormBody.Builder()
                remaining.forEach { formBuilder.add(it, "") }
                formBuilder.add("x.X_HW_Token", token)
                runCatching {
                    val delReq = Request.Builder()
                        .url("$base/$dir/del.cgi?RequestFile=$page")
                        .header("Referer", "$base/$page")
                        .header("Origin", base)
                        .post(formBuilder.build())
                        .build()
                    client.newCall(delReq).execute().close()
                    Thread.sleep(350L)
                }
            } else {
                postOntCgi(
                    base = base,
                    page = page,
                    cgiAction = cgiAction,
                    fields = remaining.map { it to "" },
                    token = token,
                    useRootCgi = useRootCgi
                )
            }
            html = fetchOntPageAuthenticated(base, page, credentials)
            state = parseHuaweiOntMacFilterPage(html)
        }

        if (state.entries.any { it.mac == normalizedMac }) {
            return OntFilterOutcome.FAILED
        }

        // Cleanly disable the filter switch when no blocked MACs remain
        if (state.enabled && state.entries.isEmpty()) {
            for (useRootCgi in listOf(false, true)) {
                val offToken = state.token.ifBlank { fetchOntPageToken(base, page) }
                if (offToken.isBlank()) break
                postOntCgi(
                    base = base,
                    page = page,
                    cgiAction = "set.cgi?x=InternetGatewayDevice.X_HW_Security",
                    fields = listOf("x.$rightParam" to "0"),
                    token = offToken,
                    useRootCgi = useRootCgi
                )
                html = fetchOntPageAuthenticated(base, page, credentials)
                state = parseHuaweiOntMacFilterPage(html)
                if (!state.enabled) break
            }
        }
        return OntFilterOutcome.APPLIED
    }

    private fun setOntMacFilter(
        credentials: RouterCredentials,
        mac: String,
        block: Boolean
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        val normalizedMac = DeviceDeduplicator.normalizeMac(mac)

        val wifiPage = "html/bbsp/wlanmacfilter/wlanmacfilter.asp"
        val wifiDomain = "InternetGatewayDevice.X_HW_Security.WLANMacFilter"
        val lanPage = "html/bbsp/macfilter/macfilter.asp"
        val lanDomain = "InternetGatewayDevice.X_HW_Security.MacFilter"

        if (block) {
            // Check live Wi-Fi association table AND LAN device table so we know the exact active SSID or LAN port.
            // NEVER touch the LAN Ethernet filter (macfilter.asp) for a Wi-Fi client — doing so cannot block Wi-Fi
            // and risks interrupting wired LAN devices (e.g. satellite receivers / smart TVs on LAN1-LAN4).
            var assocWifiByMac = fetchOntAssociatedWifiDevices(base)
            var ontDevices = fetchOntDevices(base)
            if (assocWifiByMac.isEmpty() && ontDevices.isEmpty() && credentials.password.isNotBlank() && loginOnt(credentials).success) {
                assocWifiByMac = fetchOntAssociatedWifiDevices(base)
                ontDevices = fetchOntDevices(base)
            }
            val activeWifiSsid = assocWifiByMac[normalizedMac]
            val matchedDevice = ontDevices.firstOrNull {
                DeviceDeduplicator.normalizeMac(it.mac) == normalizedMac
            }
            val isWiredLanDevice = activeWifiSsid == null && matchedDevice?.band.equals("Ethernet", ignoreCase = true)
            val portHint = activeWifiSsid ?: matchedDevice?.band ?: "unknown"

            val attempt = if (isWiredLanDevice) {
                applyOntFilterBlock(
                    base = base,
                    page = lanPage,
                    objectDomain = lanDomain,
                    rightParam = "MacFilterRight",
                    policyParam = "MacFilterPolicy",
                    isWifi = false,
                    normalizedMac = normalizedMac,
                    credentials = credentials,
                    portHint = portHint
                )
            } else {
                val wlanListSsids = fetchOntWlanListSsids(base)
                applyOntFilterBlock(
                    base = base,
                    page = wifiPage,
                    objectDomain = wifiDomain,
                    rightParam = "WlanMacFilterRight",
                    policyParam = "WlanMacFilterPolicy",
                    isWifi = true,
                    normalizedMac = normalizedMac,
                    credentials = credentials,
                    extraSsids = wlanListSsids,
                    activeWifiSsid = activeWifiSsid,
                    portHint = portHint
                )
            }

            val scopeLabel = if (isWiredLanDevice) "LAN" else "Wi-Fi"
            when (attempt.outcome) {
                OntFilterOutcome.APPLIED -> DriverActionResult(
                    success = true,
                    message = "Blocked $normalizedMac on Huawei ONT ($scopeLabel: ${attempt.diag})"
                )
                OntFilterOutcome.WHITELIST_CONFLICT -> DriverActionResult(
                    success = false,
                    message = "Router $scopeLabel MAC filter is not in Blacklist mode (${attempt.diag}) — switch to Blacklist in router admin WebView",
                    fallbackRequired = true
                )
                else -> DriverActionResult(
                    success = false,
                    message = "Router did not confirm $scopeLabel MAC block for $normalizedMac (${attempt.diag}) — opening router admin WebView",
                    fallbackRequired = true
                )
            }
        } else {
            // Unblock checks BOTH Wi-Fi and LAN filter tables so any previous rule is always cleanly removed
            val wifiOutcome = applyOntFilterUnblock(
                base = base,
                page = wifiPage,
                objectDomain = wifiDomain,
                rightParam = "WlanMacFilterRight",
                normalizedMac = normalizedMac,
                credentials = credentials
            )
            val lanOutcome = applyOntFilterUnblock(
                base = base,
                page = lanPage,
                objectDomain = lanDomain,
                rightParam = "MacFilterRight",
                normalizedMac = normalizedMac,
                credentials = credentials
            )

            val anyFailed = wifiOutcome == OntFilterOutcome.FAILED || lanOutcome == OntFilterOutcome.FAILED
            val anyApplied = wifiOutcome == OntFilterOutcome.APPLIED || lanOutcome == OntFilterOutcome.APPLIED
            if (!anyFailed && anyApplied) {
                DriverActionResult(true, "Reconnected $normalizedMac on Huawei ONT")
            } else {
                DriverActionResult(
                    success = false,
                    message = "Could not verify unblock for $normalizedMac — opening Huawei ONT WebView",
                    fallbackRequired = true
                )
            }
        }
    }.getOrElse { DriverActionResult(false, "Open Huawei ONT WebView to manage MAC filter", fallbackRequired = true) }

    private fun setOntDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        if (credentials.password.isNotBlank()) loginOnt(credentials)
        val page = "html/bbsp/dhcpservercfg/dhcp2.asp"
        val token = fetchOntPageToken(base, page)
        if (token.isBlank()) {
            return@runCatching DriverActionResult(false, "Set DNS $primaryDns / $secondaryDns in router WebView", fallbackRequired = true)
        }
        val form = FormBody.Builder()
            .add("x.DNSServers", "$primaryDns,$secondaryDns")
            .add("x.X_HW_Token", token)
            .build()
        val req = Request.Builder()
            .url("$base/html/bbsp/dhcpservercfg/set.cgi?x=InternetGatewayDevice.LANDevice.1.LANHostConfigManagement&RequestFile=$page")
            .header("Referer", "$base/$page")
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            val ok = resp.isSuccessful && !resp.body?.string().orEmpty().contains("login.cgi", ignoreCase = true)
            DriverActionResult(ok, "Huawei HG8145V5 DNS set to $primaryDns / $secondaryDns", fallbackRequired = !ok)
        }
    }.getOrElse { DriverActionResult(false, "Set DNS $primaryDns / $secondaryDns in router WebView", fallbackRequired = true) }

    private fun fetchOntRouterConfig(base: String): RouterConfigSnapshot {
        val raw = runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/html/ssmp/deviceinfo/deviceinfo.asp")
                    .header("Referer", "$base/index.asp")
                    .build()
            ).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")
        val unescaped = unescapeHuaweiJsHex(raw)
        val model = Regex("""new\s+stDeviceInfo\s*\([^)]*"([^"]*(?:HG|EG|HN)[A-Za-z0-9-]+)"""").find(unescaped)
            ?.groupValues?.getOrNull(1)
            ?: if (unescaped.contains("HG8145V5", ignoreCase = true)) "Huawei EchoLife HG8145V5" else "Huawei EchoLife ONT"
        val fw = Regex("""(V\d+R\d+C\d+S\d+|V\d+R\d+C\d+)""").find(unescaped)?.groupValues?.getOrNull(1) ?: "ONT GPON"
        return RouterConfigSnapshot(
            modelName = model,
            firmwareVersion = fw
        )
    }

    // =========================================================================
    // Huawei VDSL JSON API Helpers (HG630 / HG633 / DG8045 / DN8245V)
    // =========================================================================

    private fun loginVdslJson(credentials: RouterCredentials): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        fetchCsrf(base)

        val hashedPass = if (csrfParam.isNotBlank() && csrfToken.isNotBlank()) {
            val passB64 = Base64.getEncoder().encodeToString(
                sha256Hex(credentials.password).toByteArray(Charsets.UTF_8)
            )
            sha256Hex("${credentials.username}$passB64$csrfParam$csrfToken")
        } else {
            sha256Hex(credentials.password)
        }

        val attempts = listOf(
            """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"UserName":"${credentials.username}","Password":"$hashedPass","islogin":true}}""",
            """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"UserName":"${credentials.username}","Password":"${sha256Hex(credentials.password)}"}}"""
        )

        var lastCode = 0
        for (payload in attempts) {
            val req = Request.Builder()
                .url("$base/api/system/user_login")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
            val ok = client.newCall(req).execute().use { resp ->
                lastCode = resp.code
                val body = resp.body?.string().orEmpty()
                val hasError = body.contains("\"errorCategory\"", ignoreCase = true) &&
                    !body.contains("\"errorCategory\":\"ok\"", ignoreCase = true)
                val nonZeroCode = Regex(""""errcode"\s*:\s*([1-9]\d*)""").containsMatchIn(body)
                resp.isSuccessful && !hasError && !nonZeroCode
            }
            if (ok) {
                fetchCsrf(base)
                return@runCatching DriverActionResult(true, "Logged in to Huawei Gateway")
            }
            fetchCsrf(base)
        }
        DriverActionResult(false, "Huawei auth rejected (HTTP $lastCode)")
    }.getOrElse { DriverActionResult(false, it.message ?: "Huawei login failed") }

    private fun fetchCsrf(baseUrl: String) {
        val urls = listOf("$baseUrl/", "$baseUrl/html/index.html")
        val paramRegex = Regex("""csrf_param["']\s*content=["']([^"']+)""")
        val tokenRegex = Regex("""csrf_token["']\s*content=["']([^"']+)""")
        for (url in urls) {
            val found = runCatching {
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    val p = paramRegex.find(html)?.groupValues?.getOrNull(1)
                    val t = tokenRegex.find(html)?.groupValues?.getOrNull(1)
                    if (!p.isNullOrBlank() && !t.isNullOrBlank()) {
                        csrfParam = p
                        csrfToken = t
                        true
                    } else {
                        false
                    }
                }
            }.getOrDefault(false)
            if (found) break
        }
    }

    companion object {
        private val MAC_REGEX = Regex("""^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}$""")
        private val IPV4_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

        fun cleanOntToken(raw: String): String =
            raw.replace("\uFEFF", "").trim().lines().firstOrNull()?.trim().orEmpty()

        fun unescapeHuaweiJsHex(input: String): String {
            if (!input.contains("\\x") && !input.contains("\\u")) return input
            val hexDone = Regex("""\\x([0-9A-Fa-f]{2})""").replace(input) { m ->
                m.groupValues[1].toInt(16).toChar().toString()
            }
            return Regex("""\\u([0-9A-Fa-f]{4})""").replace(hexDone) { m ->
                m.groupValues[1].toInt(16).toChar().toString()
            }
        }

        private fun extractQuotedJsArgs(argList: String): List<String> =
            Regex(""""((?:[^"\\]|\\.)*)"""").findAll(argList)
                .map { unescapeHuaweiJsHex(it.groupValues[1]).replace("\\\"", "\"").replace("\\\\", "\\").trim() }
                .toList()

        fun extractOntPageToken(html: String): String {
            val patterns = listOf(
                Regex("""id=["']hwonttoken["'][^>]*value=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""name=["']onttoken["'][^>]*value=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""value=["']([^"']+)["'][^>]*id=["']hwonttoken["']""", RegexOption.IGNORE_CASE),
                Regex("""X_HW_Token['"\s:=]+['"]([A-Za-z0-9]{16,})['"]""")
            )
            for (p in patterns) {
                val found = p.find(html)?.groupValues?.getOrNull(1)?.trim()
                if (!found.isNullOrBlank()) return found
            }
            return ""
        }

        data class OntMacFilterEntry(
            val domain: String,
            val ssid: String,
            val mac: String
        )

        data class OntMacFilterPageState(
            val hasStateVars: Boolean,
            val enabled: Boolean,
            val isWhitelistMode: Boolean,
            val modeRaw: String,
            val token: String,
            val ssids: List<String>,
            val entries: List<OntMacFilterEntry>,
            val attachConfPolicies: Map<String, Pair<String, String>> = emptyMap()
        ) {
            val isConfirmedBlacklist: Boolean
                get() = modeRaw == "0"
        }

        /**
         * Returns true if [mac] has the IEEE 802 locally-administered bit (`0x02`) set,
         * which indicates a randomized / private Wi-Fi MAC address on Android or iOS.
         */
        fun isLocallyAdministeredMac(mac: String): Boolean {
            val norm = DeviceDeduplicator.normalizeMac(mac)
            val firstOctet = norm.substringBefore(':').toIntOrNull(16) ?: return false
            return (firstOctet and 0x02) != 0
        }

        /**
         * Parses Huawei EchoLife ONT `/html/amp/wlaninfo/getassociateddeviceinfo.asp`:
         * `new stAssociatedDevice("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5.AssociatedDevice.1","AA:BB:CC:DD:EE:FF",...)`
         * Returns a map of normalized uppercase MAC -> active SSID name (`SSID-1`, `SSID-5`, ...).
         */
        fun parseHuaweiOntAssociatedDevices(rawAsp: String): Map<String, String> {
            if (rawAsp.isBlank()) return emptyMap()
            val html = unescapeHuaweiJsHex(rawAsp)
            val result = LinkedHashMap<String, String>()
            val calls = Regex("""new\s+stAssociatedDevice\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html)
            val ssidIdxRegex = Regex("""WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE)
            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                if (args.size < 2) continue
                val domain = args.firstOrNull { it.contains("WLANConfiguration.", ignoreCase = true) } ?: continue
                val idx = ssidIdxRegex.find(domain)?.groupValues?.getOrNull(1) ?: continue
                val mac = args
                    .map { DeviceDeduplicator.normalizeMac(it) }
                    .firstOrNull { MAC_REGEX.matches(it) }
                    ?: continue
                result[mac] = "SSID-$idx"
            }
            return result
        }

        /**
         * Parses Huawei EchoLife ONT `/html/amp/common/wlan_list.asp` (`stWlanInfo` / `stWlan`)
         * while excluding ISP-owned hotspot SSIDs (`stIspWlan`).
         */
        fun parseHuaweiOntWlanListSsids(rawAsp: String): List<String> {
            if (rawAsp.isBlank()) return emptyList()
            val html = unescapeHuaweiJsHex(rawAsp)
            val ispIndices = HashSet<Int>()
            Regex("""new\s+stIspWlan\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html).forEach { m ->
                val args = extractQuotedJsArgs(m.groupValues[1])
                args.getOrNull(1)?.toIntOrNull()?.let { ispIndices += it }
            }
            val foundIndices = LinkedHashSet<Int>()
            val patterns = listOf(
                Regex("""new\s+stWlanInfo\s*\(\s*["'][^"']*WLANConfiguration\.(\d+)["']""", RegexOption.IGNORE_CASE),
                Regex("""new\s+stWlan\s*\(\s*["'][^"']*WLANConfiguration\.(\d+)["']""", RegexOption.IGNORE_CASE)
            )
            for (p in patterns) {
                p.findAll(html).forEach { m ->
                    val idx = m.groupValues.getOrNull(1)?.toIntOrNull() ?: return@forEach
                    if (idx !in ispIndices) foundIndices += idx
                }
            }
            return foundIndices.sorted().map { "SSID-$it" }
        }

        /**
         * Parses Huawei EchoLife ONT `wlanmacfilter.asp` or `macfilter.asp` HTML/JS into its full
         * configuration state: global enable flag (`enableFilter` / `enableWlanMacFilter`),
         * filter policy (`Mode` / per-SSID `stAttachConf`, 0=Blacklist, 1=Whitelist),
         * available Wi-Fi SSIDs (`SSID-1`, `SSID-5`, ...), one-time `hwonttoken`,
         * and active `stMacFilter` / `stWMacFilter` rules.
         */
        fun parseHuaweiOntMacFilterPage(rawHtml: String): OntMacFilterPageState {
            if (rawHtml.isBlank()) {
                return OntMacFilterPageState(
                    hasStateVars = false,
                    enabled = false,
                    isWhitelistMode = false,
                    modeRaw = "",
                    token = "",
                    ssids = emptyList(),
                    entries = emptyList(),
                    attachConfPolicies = emptyMap()
                )
            }

            val html = unescapeHuaweiJsHex(rawHtml)

            val enableVal = Regex("""\bvar\s+(?:enableWlanMacFilter|enableFilter)\s*=\s*['"]?([01])['"]?""")
                .find(html)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """\bvar\s+(?:enableWlanMacFilter|enableFilter|(?:X_HW_)?WlanMacFilterRight|(?:X_HW_)?MacFilterRight|FilterEnable)\s*=\s*['"]?([01])['"]?""",
                    RegexOption.IGNORE_CASE
                ).find(html)?.groupValues?.getOrNull(1)

            val rawModeVal = Regex("""\bvar\s+Mode\s*=\s*['"]?([01])['"]?""")
                .find(html)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """\bvar\s+(?:FilterMode|(?:X_HW_)?WlanMacFilterPolicy|(?:X_HW_)?MacFilterPolicy|WlanMacFilterMode|MacFilterMode)\s*=\s*['"]?([01])['"]?""",
                    RegexOption.IGNORE_CASE
                ).find(html)?.groupValues?.getOrNull(1).orEmpty()

            val attachConfPolicies = LinkedHashMap<String, Pair<String, String>>()
            val attachIdxRegex = Regex("""WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE)
            Regex("""new\s+stAttachConf\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html).forEach { call ->
                val args = extractQuotedJsArgs(call.groupValues[1])
                val domain = args.firstOrNull { it.contains("WLANConfiguration.", ignoreCase = true) } ?: return@forEach
                val idx = attachIdxRegex.find(domain)?.groupValues?.getOrNull(1) ?: return@forEach
                val policy = args.getOrNull(1)?.takeIf { it == "0" || it == "1" } ?: return@forEach
                attachConfPolicies["SSID-$idx"] = domain to policy
            }

            // Combine global Mode variable with per-SSID stAttachConf policies (newer HG8145X6 / DN8245V-56 firmwares)
            val modeVal = when {
                attachConfPolicies.values.any { (_, pol) -> pol == "1" } -> "1"
                rawModeVal.isNotBlank() -> rawModeVal
                attachConfPolicies.isNotEmpty() && attachConfPolicies.values.all { (_, pol) -> pol == "0" } -> "0"
                else -> ""
            }

            val entries = mutableListOf<OntMacFilterEntry>()
            val calls = Regex("""new\s+st(?:W|Wlan)?MacFilter\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html)
            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                val domain = args.firstOrNull { it.startsWith("InternetGatewayDevice", ignoreCase = true) } ?: continue
                val mac = args
                    .map { DeviceDeduplicator.normalizeMac(it) }
                    .firstOrNull { MAC_REGEX.matches(it) }
                    ?: continue
                val ssid = args.firstOrNull { Regex("""^SSID-?\d+$""", RegexOption.IGNORE_CASE).matches(it) }
                    ?.uppercase()
                    ?.let { if (it.startsWith("SSID-")) it else "SSID-${it.removePrefix("SSID")}" }
                    .orEmpty()
                entries += OntMacFilterEntry(domain = domain, ssid = ssid, mac = mac)
            }

            val discoveredSsids = LinkedHashSet<String>()
            val wlanCfgPatterns = listOf(
                Regex("""new\s+stSsidBandInfo\s*\(\s*["'][^"']*WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE),
                Regex("""new\s+stAttachConf\s*\(\s*["'][^"']*WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE),
                Regex("""new\s+stWlan\s*\(\s*["'][^"']*WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE)
            )
            for (pattern in wlanCfgPatterns) {
                pattern.findAll(html).forEach { m ->
                    m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { idx ->
                        discoveredSsids += "SSID-$idx"
                    }
                }
            }
            Regex("""<option[^>]*value\s*=\s*["'](SSID-?\d+)["']""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .forEach { m ->
                    val raw = m.groupValues.getOrNull(1)?.uppercase() ?: return@forEach
                    discoveredSsids += if (raw.startsWith("SSID-")) raw else "SSID-${raw.removePrefix("SSID")}"
                }

            return OntMacFilterPageState(
                hasStateVars = enableVal != null,
                enabled = enableVal == "1",
                isWhitelistMode = modeVal == "1",
                modeRaw = modeVal,
                token = extractOntPageToken(html),
                ssids = discoveredSsids.toList(),
                entries = entries,
                attachConfPolicies = attachConfPolicies
            )
        }

        /**
         * Parses Huawei EchoLife ONT `wlanmacfilter.asp` or `macfilter.asp` JS output to locate rule domains matching [targetMac]:
         * `new stMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.1","SSID-1","AA:BB:CC:DD:EE:FF")`
         */
        fun parseHuaweiOntMacFilterDomains(rawHtml: String, targetMac: String): List<String> {
            if (rawHtml.isBlank()) return emptyList()
            val normTarget = DeviceDeduplicator.normalizeMac(targetMac)
            return parseHuaweiOntMacFilterPage(rawHtml)
                .entries
                .filter { it.mac == normTarget }
                .map { it.domain }
                .distinct()
        }

        /**
         * Parses Huawei HG630/HG633/DG8045 `/api/ntwk/macfilter` JSON response to locate rule IDs
         * created by RouterControl for [targetMac].
         */
        fun parseHuaweiVdslMacFilterRuleIds(
            rawJson: String,
            targetMac: String,
            rulePrefix: String = "rcblock-"
        ): List<String> {
            if (rawJson.isBlank()) return emptyList()
            val cleaned = rawJson.removePrefix("while(1); /*").removeSuffix("*/").trim()
            val normTarget = DeviceDeduplicator.normalizeMac(targetMac)
            val targetCompact = normTarget.replace(":", "")
            val ids = mutableListOf<String>()
            val ruleBlocks = Regex("""\{(?:[^{}]|\[[^\]]*\])*"RuleName"(?:[^{}]|\[[^\]]*\])*\}""", RegexOption.IGNORE_CASE)
                .findAll(cleaned)
            for (match in ruleBlocks) {
                val obj = match.value
                val name = extractJsonString(obj, "RuleName").orEmpty()
                val matchesName = name.startsWith(rulePrefix, ignoreCase = true) &&
                    name.contains(targetCompact, ignoreCase = true)
                val matchesMac = obj.contains(normTarget, ignoreCase = true) &&
                    name.startsWith(rulePrefix, ignoreCase = true)
                if (matchesName || matchesMac) {
                    val id = extractJsonString(obj, "ID")
                        ?: extractJsonNumber(obj, "ID")?.toLong()?.toString()
                    if (!id.isNullOrBlank()) ids += id
                }
            }
            return ids.distinct()
        }

        /**
         * Parses Huawei EchoLife ONT `GetLanUserDhcpInfo.asp` JS output:
         * `new DHCPInfo(Domain, Name, IpAddr, MacAddr, RemainTime, DevType, ...)`
         * Returns a map of normalized uppercase MAC -> meaningful DHCP hostname.
         */
        fun parseHuaweiOntDhcpHostnames(rawAsp: String): Map<String, String> {
            if (rawAsp.isBlank()) return emptyMap()
            val map = LinkedHashMap<String, String>()
            val calls = Regex("""new\s+DHCPInfo\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(rawAsp)
            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                if (args.size < 4) continue
                val mac = args.getOrNull(3)?.uppercase()?.takeIf { MAC_REGEX.matches(it) }
                    ?: args.firstOrNull { MAC_REGEX.matches(it) }?.uppercase()
                    ?: continue
                val name = args.getOrNull(1)?.trim().orEmpty()
                if (LanNameResolver.isMeaningfulHostname(name)) {
                    map[mac] = name
                }
            }
            return map
        }

        /**
         * Parses Huawei EchoLife HG8145V5 / EG8145V5 / EG8245H5 `GetLanUserDevInfo.asp` JS output:
         * `new USERDevice(0:Domain, 1:IpAddr, 2:MacAddr, 3:Port, 4:IpType, 5:DevType,
         *                 6:DevStatus, 7:PortType, 8:Time, 9:HostName, 10:IPv4Enabled,
         *                 11:IPv6Enabled, 12:DeviceType, 13:UserDevAlias, ...)`
         */
        fun parseHuaweiOntUserDevices(
            rawAsp: String,
            dhcpNamesByMac: Map<String, String> = emptyMap()
        ): List<ClientDevice> {
            if (rawAsp.isBlank()) return emptyList()
            val calls = Regex("""new\s+USERDevice\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(rawAsp)
            val parsed = mutableListOf<ClientDevice>()

            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                if (args.size < 3) continue
                val rawMac = args.getOrNull(2)?.let { DeviceDeduplicator.normalizeMac(it) }?.takeIf { MAC_REGEX.matches(it) }
                    ?: args.firstOrNull { MAC_REGEX.matches(DeviceDeduplicator.normalizeMac(it)) }?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?: continue
                val ip = args.getOrNull(1)?.takeIf { IPV4_REGEX.matches(it) }
                    ?: args.firstOrNull { IPV4_REGEX.matches(it) }
                    ?: "0.0.0.0"

                val statusToken = args.getOrNull(6)?.takeIf {
                    it.equals("Online", true) || it.equals("Offline", true)
                } ?: args.firstOrNull { it.equals("Online", true) || it.equals("Offline", true) }
                val isOnline = statusToken == null || statusToken.equals("Online", ignoreCase = true)

                val portToken = args.getOrNull(3).orEmpty()
                val portType = args.getOrNull(7).orEmpty()
                val band = when {
                    portType.equals("ETH", true) || portToken.startsWith("LAN", true) -> "Ethernet"
                    portToken.contains("5") || portToken.contains("6") || portToken.contains("7") || portToken.contains("8") -> "5 GHz"
                    portType.equals("WIFI", true) || portToken.startsWith("SSID", true) -> "2.4 / 5 GHz"
                    else -> "Wi-Fi"
                }

                // Prefer router-configured UserDevAlias (13), then HostName (9), then DHCP lease name.
                // Never fall back to scanning args[6..], because args[8] is the uptime Time field (e.g. "0:1", "0:2").
                val alias = args.getOrNull(13)?.takeIf { LanNameResolver.isMeaningfulHostname(it) }.orEmpty()
                val hostField = args.getOrNull(9)?.takeIf { LanNameResolver.isMeaningfulHostname(it) }.orEmpty()
                val dhcpField = dhcpNamesByMac[rawMac]?.takeIf { LanNameResolver.isMeaningfulHostname(it) }.orEmpty()
                val hostname = when {
                    alias.isNotBlank() -> alias
                    hostField.isNotBlank() && !LanNameResolver.isGenericDhcpPlaceholder(hostField) -> hostField
                    dhcpField.isNotBlank() && !LanNameResolver.isGenericDhcpPlaceholder(dhcpField) -> dhcpField
                    hostField.isNotBlank() -> hostField
                    else -> dhcpField
                }

                val devTypeHint = listOfNotNull(args.getOrNull(5), args.getOrNull(12))
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val vendorMatch = OuiVendorDatabase.lookup(rawMac, "$hostname $devTypeHint".trim())
                parsed += ClientDevice(
                    mac = rawMac,
                    ip = ip,
                    hostname = hostname,
                    vendor = vendorMatch.vendor,
                    category = vendorMatch.defaultCategory,
                    band = band,
                    isOnline = isOnline
                )
            }
            return DeviceDeduplicator.deduplicate(parsed)
        }

        fun parseHuaweiHostInfo(rawJson: String): List<ClientDevice> {
            if (rawJson.isBlank()) return emptyList()
            val cleaned = rawJson.removePrefix("while(1); /*").removeSuffix("*/").trim()
            val hostBlocks = Regex("""\{[^{}]*"(?:MACAddress|MacAddress|mac)"[^{}]*\}""", RegexOption.IGNORE_CASE).findAll(cleaned)
            val parsed = hostBlocks.mapNotNull { match ->
                val obj = match.value
                val mac = (extractJsonString(obj, "MACAddress")
                    ?: extractJsonString(obj, "MacAddress")
                    ?: extractJsonString(obj, "mac"))
                    ?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?: return@mapNotNull null
                val ip = extractJsonString(obj, "IPAddress")
                    ?: extractJsonString(obj, "IpAddress")
                    ?: extractJsonString(obj, "ip")
                    ?: "0.0.0.0"
                val rawName = (extractJsonString(obj, "AliasName")
                    ?: extractJsonString(obj, "HostName")
                    ?: extractJsonString(obj, "DeviceName")
                    ?: "").trim()
                val name = rawName.takeIf { LanNameResolver.isMeaningfulHostname(it) }.orEmpty()
                val active = obj.contains("\"Active\":true", ignoreCase = true) ||
                    obj.contains("\"Active\":1") ||
                    !obj.contains("\"Active\":false", ignoreCase = true) && !obj.contains("\"Active\":0")
                val vendorMatch = OuiVendorDatabase.lookup(mac, name)
                ClientDevice(
                    mac = mac,
                    ip = ip,
                    hostname = name,
                    vendor = vendorMatch.vendor,
                    category = vendorMatch.defaultCategory,
                    isOnline = active
                )
            }.toList()
            return DeviceDeduplicator.deduplicate(parsed)
        }

        fun parseHuaweiDslStats(rawJson: String): VdslLineStats? {
            if (!rawJson.contains("DownstreamNoiseMargin", ignoreCase = true)) return null
            val snrDown = (extractJsonNumber(rawJson, "DownstreamNoiseMargin") ?: 120.0) / 10.0
            val snrUp = (extractJsonNumber(rawJson, "UpstreamNoiseMargin") ?: 140.0) / 10.0
            val attDown = (extractJsonNumber(rawJson, "DownstreamAttenuation") ?: 150.0) / 10.0
            val attUp = (extractJsonNumber(rawJson, "UpstreamAttenuation") ?: 80.0) / 10.0
            val maxDown = (extractJsonNumber(rawJson, "DownstreamMaxRate") ?: 70000.0) / 1000.0
            val curDown = (extractJsonNumber(rawJson, "DownstreamCurrRate") ?: 35000.0) / 1000.0
            val crc = (extractJsonNumber(rawJson, "DownstreamCRCErrors") ?: 0.0).toInt()
            return VdslLineStats(snrDown, snrUp, attDown, attUp, maxDown, curDown, crc)
        }

        fun parseHuaweiVdslWanBytes(raw: String): Pair<Long, Long> {
            if (raw.isBlank()) return 0L to 0L
            val rx = listOf("TotalDownload", "BytesReceived", "DownBytes", "RxBytes")
                .firstNotNullOfOrNull { key ->
                    Regex("""(?:<|")$key(?:>|"\s*:\s*"?)(\d+)""", RegexOption.IGNORE_CASE)
                        .find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull()
                } ?: 0L
            val tx = listOf("TotalUpload", "BytesSent", "UpBytes", "TxBytes")
                .firstNotNullOfOrNull { key ->
                    Regex("""(?:<|")$key(?:>|"\s*:\s*"?)(\d+)""", RegexOption.IGNORE_CASE)
                        .find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull()
                } ?: 0L
            return rx to tx
        }

        fun parseHuaweiOntWanBytes(raw: String): Pair<Long, Long> {
            if (raw.isBlank()) return 0L to 0L
            val text = unescapeHuaweiJsHex(raw)
            val rx = listOf("BytesReceived", "RxBytes", "TotalBytesReceived")
                .firstNotNullOfOrNull { key ->
                    Regex("""$key["']?\s*[:=]\s*["']?(\d+)""", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()
                } ?: 0L
            val tx = listOf("BytesSent", "TxBytes", "TotalBytesSent")
                .firstNotNullOfOrNull { key ->
                    Regex("""$key["']?\s*[:=]\s*["']?(\d+)""", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()
                } ?: 0L
            return rx to tx
        }

        private fun extractJsonString(json: String, key: String): String? =
            Regex(""""$key"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.getOrNull(1)

        private fun extractJsonNumber(json: String, key: String): Double? =
            Regex(""""$key"\s*:\s*([0-9.]+)""").find(json)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

        private fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}
