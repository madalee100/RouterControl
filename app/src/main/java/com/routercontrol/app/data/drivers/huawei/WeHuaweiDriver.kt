/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.huawei

import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.network.LanNameResolver
import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.network.OuiVendorDatabase
import com.routercontrol.app.data.drivers.DriverActionResult
import com.routercontrol.app.data.drivers.GuestWifiRouterStatus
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
import com.routercontrol.app.domain.model.RouterWifiSettings
import com.routercontrol.app.domain.model.SmartModeApplyConfig
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.VdslLineStats
import com.routercontrol.app.domain.model.WifiRadioInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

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
    private val ontAuthLock = Any()
    @Volatile
    private var ontSessionCookie: String? = null
    private val ontClient = RouterHttpClientFactory.createLocalRouterClient(
        timeoutSeconds = 8,
        useCookieJar = false
    ).newBuilder()
        .callTimeout(10, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            if (req.header("Cookie") != null) {
                chain.proceed(req)
            } else {
                val cookie = ontSessionCookie
                if (!cookie.isNullOrBlank()) {
                    chain.proceed(req.newBuilder().header("Cookie", cookie).build())
                } else {
                    chain.proceed(req)
                }
            }
        }
        .build()
    private var csrfParam: String = ""
    private var csrfToken: String = ""
    private val ontFirmwareByBaseUrl = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    @Volatile
    private var isOntFirmware: Boolean? = null

    @Volatile
    private var lastGuestSsidIndex: Int? = null

    val isHuaweiOntDetected: Boolean
        get() = isOntFirmware == true || ontFirmwareByBaseUrl.values.any { it }

    private fun resolveIsOnt(base: String): Boolean {
        val key = base.trim().trimEnd('/').lowercase()
        ontFirmwareByBaseUrl[key]?.let { return it }
        val detected = probeOntEndpoint(base)
        ontFirmwareByBaseUrl[key] = detected
        if (isOntFirmware == null) isOntFirmware = detected
        return detected
    }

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
        canSyncNativeSchedule = true,
        canSetDns = true,
        hasRealQos = false,
        canQueryLiveGuestStatus = true
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val key = base.lowercase()

        // 1. Definitive Huawei GPON ONT check (HG8145V5 / EG8145V5 / HG8245H)
        if (probeOntEndpoint(base)) {
            ontFirmwareByBaseUrl[key] = true
            if (isOntFirmware == null) isOntFirmware = true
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
                    ontFirmwareByBaseUrl[key] = true
                    if (isOntFirmware == null) isOntFirmware = true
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
                if (ok) ontFirmwareByBaseUrl[key] = false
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
        val useOnt = resolveIsOnt(base)
        if (useOnt) {
            isOntFirmware = true
            loginOnt(credentials)
        } else {
            val vdslRes = loginVdslJson(credentials)
            if (vdslRes.success) return@withContext vdslRes
            // Fallback to ONT login in case the user manually selected WE_HUAWEI on an HG8145V5
            if (probeOntEndpoint(base)) {
                ontFirmwareByBaseUrl[base.lowercase()] = true
                isOntFirmware = true
                return@withContext loginOnt(credentials)
            }
            vdslRes
        }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = resolveIsOnt(base)

        if (useOnt) {
            var ontDevices = fetchOntDevices(base)
            if (ontDevices == null && credentials.password.isNotBlank() && loginOnt(credentials).success) {
                ontDevices = fetchOntDevices(base)
            }
            if (ontDevices != null) return@withContext ontDevices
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

        // Graceful offline LAN scanner fallback if firmware restricts host endpoints (local Wi-Fi only)
        if (!credentials.allowLanFallback) return@withContext emptyList()
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val subnet = hostIp.substringBeforeLast('.', "")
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
        val useOnt = resolveIsOnt(base)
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
        val useOnt = resolveIsOnt(base)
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
        val useOnt = resolveIsOnt(base)

        var rxBytes = 0L
        var txBytes = 0L
        if (useOnt) {
            val wanPages = listOf(
                "html/bbsp/waninfo/wanstatistics.asp",
                "html/bbsp/common/getwanstats.asp",
                "html/bbsp/waninfo/waninfo.asp",
                "html/bbsp/common/wan_list_info.asp",
                "html/amp/ponstatistics/ponstatistics.asp"
            )
            for (page in wanPages) {
                val (rx, tx) = runCatching {
                    val html = fetchOntPageAuthenticated(base, page, credentials)
                    parseHuaweiOntWanBytes(html)
                }.getOrDefault(0L to 0L)
                if (rx > 0L || tx > 0L) {
                    rxBytes = rx
                    txBytes = tx
                    break
                }
            }
            // Standard Huawei EchoLife ONTs (HG8145V5 / EG8145V5 / HG8145X6) expose cumulative
            // byte counters on Eth Port Info (ethinfo.asp) + WLAN Info (wlaninfo.asp).
            // LAN/WLAN TX (router -> clients) = internet download (WAN RX);
            // LAN/WLAN RX (clients -> router) = internet upload (WAN TX).
            if (rxBytes == 0L && txBytes == 0L) {
                val ethStats = runCatching {
                    val html = fetchOntPageAuthenticated(base, "html/amp/ethinfo/ethinfo.asp", credentials)
                    parseHuaweiOntInterfaceStats(html)
                }.getOrDefault(0L to 0L)
                val wlanStats = runCatching {
                    val html = fetchOntPageAuthenticated(base, "html/amp/wlaninfo/wlaninfo.asp", credentials)
                    parseHuaweiOntInterfaceStats(html)
                }.getOrDefault(0L to 0L)
                val totalClientSideRx = ethStats.first + wlanStats.first
                val totalClientSideTx = ethStats.second + wlanStats.second
                if (totalClientSideRx > 0L || totalClientSideTx > 0L) {
                    rxBytes = totalClientSideTx
                    txBytes = totalClientSideRx
                }
            }
        } else {
            if (credentials.password.isNotBlank() && csrfToken.isBlank()) {
                runCatching { loginVdslJson(credentials) }
            }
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
        val useOnt = resolveIsOnt(base)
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
        val useOnt = resolveIsOnt(base)
        if (useOnt) {
            return@withContext setOntGuestWifi(credentials, enabled, ssid, password, clientIsolation)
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
            val payload = if (maxSpeedMbps in 1..499) {
                val limitKbps = maxSpeedMbps * 1024
                """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Enable":${if (enabled) 1 else 0},"SSID":"$ssid","PreSharedKey":"$password","Isolation":${if (clientIsolation) 1 else 0},"BandwidthLimitEnable":1,"MaxDownRate":$limitKbps,"MaxUpRate":$limitKbps}}"""
            } else {
                """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Enable":${if (enabled) 1 else 0},"SSID":"$ssid","PreSharedKey":"$password","Isolation":${if (clientIsolation) 1 else 0}}}"""
            }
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
                    return@runCatching DriverActionResult(
                        true,
                        if (enabled) "Guest Wi-Fi '$ssid' ON" else "Guest Wi-Fi turned OFF"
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

    private fun buildOntWlanSetFields(
        radio: OntWlanRadio,
        enabled: Boolean,
        ssid: String,
        password: String
    ): List<Pair<String, String>> {
        val beacon = radio.beaconType.ifBlank { "11i" }
        val authMode = radio.authMode.ifBlank { "PSKAuthentication" }
        val encModes = radio.encModes.ifBlank { "AESEncryption" }
        val fields = mutableListOf(
            "y.Enable" to if (enabled) "1" else "0",
            "y.SSID" to ssid,
            "y.SSIDAdvertisementEnabled" to if (radio.advertised) "1" else "0",
            "y.WMMEnable" to radio.wmm.ifBlank { "1" },
            "y.X_HW_AssociateNum" to radio.deviceNum.ifBlank { "32" },
            "y.BeaconType" to beacon,
            "y.X_HW_GroupRekey" to radio.rekey.ifBlank { "3600" },
            "k.PreSharedKey" to password,
            "c1.ActionType" to "0",
            "c2.ActionType" to "1",
            "c2.SSIDList" to radio.index.toString()
        )
        when (beacon) {
            "11i" -> {
                fields += "y.IEEE11iAuthenticationMode" to authMode
                fields += "y.IEEE11iEncryptionModes" to encModes
            }
            "WPA" -> {
                fields += "y.WPAAuthenticationMode" to authMode
                fields += "y.WPAEncryptionModes" to encModes
            }
            else -> {
                fields += "y.X_HW_WPAand11iAuthenticationMode" to authMode
                fields += "y.X_HW_WPAand11iEncryptionModes" to encModes
            }
        }
        return fields
    }

    override suspend fun getGuestWifiStatus(credentials: RouterCredentials): GuestWifiRouterStatus? =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            val useOnt = resolveIsOnt(base)
            if (!useOnt) return@withContext null
            runCatching {
                var wlanHtml = ""
                for (p in listOf("html/amp/wlanbasic/WlanBasic.asp?2G", "html/amp/wlanbasic/WlanBasic.asp")) {
                    val fetched = fetchOntPageAuthenticated(base, p, credentials)
                    if (fetched.isBlank()) continue
                    if (wlanHtml.isBlank()) wlanHtml = fetched
                    if (parseHuaweiOntWlanRadios(fetched).isNotEmpty()) {
                        wlanHtml = fetched
                        break
                    }
                }
                val wlanListHtml = fetchOntPageAuthenticated(base, "html/amp/common/wlan_list.asp", credentials)
                val ispIndices = parseHuaweiOntIspWlanIndices(wlanListHtml) + parseHuaweiOntIspWlanIndices(wlanHtml)
                val radios = mergeOntWlanRadios(wlanHtml, wlanListHtml)
                val slot = radios.firstOrNull { w ->
                    w.enabled && w.index !in setOf(1, 5) && w.index !in ispIndices && w.ssid.contains("guest", ignoreCase = true)
                } ?: radios.firstOrNull { w ->
                    w.enabled && w.index in 2..4 && w.index !in ispIndices
                } ?: radios.firstOrNull { w ->
                    w.index !in setOf(1, 5) && w.index !in ispIndices && w.ssid.contains("guest", ignoreCase = true)
                } ?: radios.firstOrNull { w ->
                    w.index in 2..4 && w.index !in ispIndices
                }
                if (slot != null) {
                    lastGuestSsidIndex = if (slot.enabled) slot.index else null
                    return@runCatching GuestWifiRouterStatus(
                        enabled = slot.enabled,
                        ssid = slot.ssid,
                        password = slot.password
                    )
                }
                for (guestPage in listOf("html/amp/wlanbasic/WlanGuestWifi.asp", "html/amp/wlanbasic/simplewificfg.asp")) {
                    val guestHtml = fetchOntPageAuthenticated(base, guestPage, credentials)
                    if (guestHtml.isBlank()) continue
                    val guestInfo = parseHuaweiOntGuestWifiPage(guestHtml)
                    if (guestInfo.hasGuestSupport) {
                        lastGuestSsidIndex = if (guestInfo.enabled) guestInfo.wlanIndex else null
                        return@runCatching GuestWifiRouterStatus(enabled = guestInfo.enabled)
                    }
                }
                if (radios.isEmpty()) return@runCatching null
                lastGuestSsidIndex = null
                GuestWifiRouterStatus(enabled = false)
            }.getOrNull()
        }

    private fun setOntGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')

        // 1. Primary path: Standard Huawei EchoLife ONT secondary SSID via WlanBasic.asp?2G
        //    (WE/TEDATA HG8145V5, EG8145V5, HG8245H — never touches primary SSID-1/SSID-5 or ISP hotspots)
        //    fetchOntPageAuthenticated automatically reuses the active cookie or logs in once if needed.
        val wlanPageCandidates = listOf(
            "html/amp/wlanbasic/WlanBasic.asp?2G",
            "html/amp/wlanbasic/WlanBasic.asp",
            "html/amp/wlanbasic/wlanbasic.asp"
        )
        var tokenPage = "html/amp/wlanbasic/WlanBasic.asp?2G"
        var requestFile = "html/amp/wlanbasic/WlanBasic.asp"
        var pageHtml = ""
        for (candidate in wlanPageCandidates) {
            val fetched = fetchOntPageAuthenticated(base, candidate, credentials)
            if (fetched.isNotBlank()) {
                tokenPage = candidate
                requestFile = candidate.substringBefore('?')
                pageHtml = fetched
                break
            }
        }

        // Fallback to dedicated WlanGuestWifi.asp only if WlanBasic.asp is absent on this ONT firmware
        if (pageHtml.isBlank()) {
            val guestPages = listOf(
                "html/amp/wlanbasic/WlanGuestWifi.asp",
                "html/amp/wlanbasic/simplewificfg.asp"
            )
            for (guestPage in guestPages) {
                val guestHtml = fetchOntPageAuthenticated(base, guestPage, credentials)
                if (guestHtml.isBlank()) continue
                val guestInfo = parseHuaweiOntGuestWifiPage(guestHtml)
                if (!guestInfo.hasGuestSupport) continue
                val guestDomain = guestInfo.guestDomain.ifBlank { "InternetGatewayDevice.LANDevice.1.X_HW_GuestWifi.1" }
                val wlanDomain = guestInfo.wlanDomain.ifBlank { "InternetGatewayDevice.LANDevice.1.WLANConfiguration.${guestInfo.wlanIndex}" }
                val guestAttempts = if (enabled) {
                    listOf(
                        Triple(
                            "set.cgi?x=$guestDomain&y=$wlanDomain&z=$wlanDomain.PreSharedKey.1",
                            listOf(
                                "x.Enable" to "1",
                                "y.Enable" to "1",
                                "y.SSID" to ssid,
                                "y.SSIDAdvertisementEnabled" to "1",
                                "y.BeaconType" to "11i",
                                "y.IEEE11iAuthenticationMode" to "PSKAuthentication",
                                "y.IEEE11iEncryptionModes" to "AESEncryption",
                                "z.PreSharedKey" to password
                            ),
                            true
                        ),
                        Triple(
                            "set.cgi?x=$guestDomain",
                            listOf("x.Enable" to "1", "x.SSID" to ssid, "x.PreSharedKey" to password),
                            true
                        )
                    )
                } else {
                    listOf(
                        Triple("set.cgi?x=$guestDomain&y=$wlanDomain", listOf("x.Enable" to "0", "y.Enable" to "0"), true),
                        Triple("set.cgi?x=$guestDomain", listOf("x.Enable" to "0"), true)
                    )
                }
                var guestToken = guestInfo.token
                for ((cgiAction, fields, rootCgi) in guestAttempts) {
                    val freshToken = guestToken.ifBlank { fetchOntPageTokenAuthenticated(base, guestPage, credentials) }
                    guestToken = ""
                    if (freshToken.isBlank()) break
                    val res = postOntCgiDetailed(
                        base = base,
                        page = guestPage,
                        cgiAction = cgiAction,
                        fields = fields,
                        token = freshToken,
                        useRootCgi = rootCgi
                    )
                    if (res.nextToken.isNotBlank()) guestToken = res.nextToken
                    if (res.ok || res.ioError) {
                        if (res.ioError) runCatching { Thread.sleep(1500L) }
                        val verifyHtml = fetchOntPageAuthenticated(base, guestPage, credentials)
                        val verified = parseHuaweiOntGuestWifiPage(verifyHtml)
                        if (!enabled && !verified.enabled && (res.ok || verifyHtml.isNotBlank())) {
                            return@runCatching DriverActionResult(true, "Huawei ONT Guest Wi-Fi turned OFF")
                        }
                        if (enabled && (verified.enabled || verifyHtml.contains(ssid, ignoreCase = true))) {
                            return@runCatching DriverActionResult(true, "Huawei ONT Guest Wi-Fi '$ssid' ON")
                        }
                    }
                }
            }
            return@runCatching DriverActionResult(
                success = false,
                message = "Could not load Huawei ONT WLAN page (session=${if (ontSessionCookie.isNullOrBlank()) "none" else "set"}) — opening router admin WebView",
                fallbackRequired = true
            )
        }

        val wlanListHtml = fetchOntPageAuthenticated(base, "html/amp/common/wlan_list.asp", credentials)
        val ispIndices = parseHuaweiOntIspWlanIndices(wlanListHtml.ifBlank { pageHtml })

        // Reuse the one-time hwonttoken from WlanBasic.asp and from each set.cgi redirect response
        // so we avoid an extra GET round-trip before every single CGI write.
        var cachedToken = extractOntPageToken(pageHtml)

        fun postWlanCgi(
            cgiAction: String,
            fields: List<Pair<String, String>>,
            useRootCgi: Boolean = true
        ): OntCgiResult {
            val tok1 = cachedToken.ifBlank { fetchOntPageTokenAuthenticated(base, tokenPage, credentials) }
            cachedToken = ""
            if (tok1.isBlank()) return OntCgiResult(ok = false, errCode = "notok")
            val res1 = postOntCgiDetailed(
                base = base,
                page = tokenPage,
                requestFile = requestFile,
                cgiAction = cgiAction,
                fields = fields,
                token = tok1,
                useRootCgi = useRootCgi
            )
            if (res1.nextToken.isNotBlank()) cachedToken = res1.nextToken
            if (!res1.ok && res1.httpCode == 403 && useRootCgi && credentials.password.isNotBlank()) {
                ontSessionCookie = null
                if (loginOnt(credentials).success) {
                    val tok2 = fetchOntPageTokenAuthenticated(base, tokenPage, credentials)
                    if (tok2.isNotBlank()) {
                        val res2 = postOntCgiDetailed(
                            base = base,
                            page = tokenPage,
                            requestFile = requestFile,
                            cgiAction = cgiAction,
                            fields = fields,
                            token = tok2,
                            useRootCgi = useRootCgi
                        )
                        if (res2.nextToken.isNotBlank()) cachedToken = res2.nextToken
                        return res2
                    }
                }
            }
            return res1
        }

        fun loadCurrentRadios(cachedWlanHtml: String = "", cachedListHtml: String = ""): List<OntWlanRadio> {
            val freshHtml = cachedWlanHtml.ifBlank { fetchOntPageAuthenticated(base, tokenPage, credentials) }
            if (cachedWlanHtml.isBlank()) {
                val t = extractOntPageToken(freshHtml)
                if (t.isNotBlank()) cachedToken = t
            }
            val listFallback = cachedListHtml.ifBlank {
                fetchOntPageAuthenticated(base, "html/amp/common/wlan_list.asp", credentials)
            }
            return mergeOntWlanRadios(freshHtml, listFallback)
        }

        fun loadCurrentRadiosWithRetry(attempts: Int = 2, delayMs: Long = 900L): List<OntWlanRadio> {
            repeat(attempts) { idx ->
                val list = loadCurrentRadios()
                if (list.isNotEmpty()) return list
                if (idx < attempts - 1) runCatching { Thread.sleep(delayMs) }
            }
            return emptyList()
        }

        fun pickGuestSlot(radios: List<OntWlanRadio>): OntWlanRadio? =
            radios.firstOrNull { w ->
                w.index !in setOf(1, 5) && w.index !in ispIndices && w.ssid.equals(ssid, ignoreCase = true)
            } ?: radios.firstOrNull { w ->
                w.index !in setOf(1, 5) && w.index !in ispIndices && w.ssid.contains("guest", ignoreCase = true)
            } ?: radios.firstOrNull { w ->
                w.index in 2..4 && w.index !in ispIndices
            }

        val existingRadios = loadCurrentRadios(cachedWlanHtml = pageHtml, cachedListHtml = wlanListHtml)
        var guestSlot = pickGuestSlot(existingRadios)

        val cfgActionNode = "InternetGatewayDevice.X_HW_DEBUG.WLANConfigAction"
        val wifiCoverNode = "InternetGatewayDevice.X_HW_DEBUG.AMP.WifiCoverSetWlanBasic"

        fun unhideGuestSlots(indices: List<Int>): String {
            val parts = mutableListOf<String>()
            for (idx in indices) {
                val dom = "InternetGatewayDevice.LANDevice.1.WLANConfiguration.$idx"
                val r = postWlanCgi(
                    cgiAction = "set.cgi?q=$dom.X_HW_AttachConf",
                    fields = listOf("q.X_HW_GuestNetwork" to "0"),
                    useRootCgi = true
                )
                parts += "$idx:${r.diagTag}"
            }
            return parts.joinToString("+").ifBlank { "skip" }
        }

        fun tryDisableDedicatedGuestPage(): String {
            for (guestPage in listOf("html/amp/wlanbasic/WlanGuestWifi.asp", "html/amp/wlanbasic/simplewificfg.asp")) {
                val guestHtml = fetchOntPageAuthenticated(base, guestPage, credentials)
                if (guestHtml.isBlank()) continue
                val guestInfo = parseHuaweiOntGuestWifiPage(guestHtml)
                if (!guestInfo.hasGuestSupport) continue
                val gDomain = guestInfo.guestDomain.ifBlank { "InternetGatewayDevice.LANDevice.1.X_HW_GuestWifi.1" }
                val wDomain = guestInfo.wlanDomain.ifBlank { "InternetGatewayDevice.LANDevice.1.WLANConfiguration.${guestInfo.wlanIndex}" }
                val tok = guestInfo.token.ifBlank { fetchOntPageTokenAuthenticated(base, guestPage, credentials) }
                if (tok.isBlank()) return "notok"
                val r1 = postOntCgiDetailed(
                    base = base,
                    page = guestPage,
                    cgiAction = "set.cgi?x=$gDomain&y=$wDomain",
                    fields = listOf("x.Enable" to "0", "y.Enable" to "0"),
                    token = tok,
                    useRootCgi = true
                )
                if (r1.ok) return "ok"
                val tok2 = r1.nextToken.ifBlank { fetchOntPageTokenAuthenticated(base, guestPage, credentials) }
                if (tok2.isBlank()) return r1.diagTag
                val r2 = postOntCgiDetailed(
                    base = base,
                    page = guestPage,
                    cgiAction = "set.cgi?x=$gDomain",
                    fields = listOf("x.Enable" to "0"),
                    token = tok2,
                    useRootCgi = true
                )
                return r2.diagTag
            }
            return "skip"
        }

        val primaryGuestIdx = (2..4).firstOrNull { it !in ispIndices } ?: 2

        if (!enabled) {
            val detectedOffSlots = existingRadios.filter { w ->
                w.index !in setOf(1, 5) && w.index !in ispIndices &&
                    (w.ssid.equals(ssid, ignoreCase = true) || w.ssid.contains("guest", ignoreCase = true) || w.index in 2..4)
            }

            // Step 0: Only clear X_HW_GuestNetwork=0 if no guest slot was visible on WlanBasic.asp.
            // Skipping this when the slot is already visible saves a full WLAN config write and avoids timeouts.
            val unhDiag = if (detectedOffSlots.isEmpty()) {
                unhideGuestSlots(listOf(primaryGuestIdx))
            } else {
                "skip"
            }

            // Re-read once ONLY if no guest slot was visible initially and unhide was accepted
            val resolvedOffSlots = if (detectedOffSlots.isNotEmpty()) {
                detectedOffSlots
            } else if (unhDiag.contains(":ok")) {
                loadCurrentRadios().filter { w ->
                    w.index !in setOf(1, 5) && w.index !in ispIndices &&
                        (w.ssid.equals(ssid, ignoreCase = true) || w.ssid.contains("guest", ignoreCase = true) || w.index in 2..4)
                }
            } else {
                emptyList()
            }
            val hadConfirmedSlot = resolvedOffSlots.isNotEmpty()
            val targetOffSlots = resolvedOffSlots.ifEmpty {
                listOf(
                    OntWlanRadio(
                        domain = "InternetGatewayDevice.LANDevice.1.WLANConfiguration.$primaryGuestIdx",
                        index = primaryGuestIdx,
                        band = "2.4G",
                        ifName = "ath${primaryGuestIdx - 1}",
                        ssid = ssid.ifBlank { "Home_Guest" },
                        enabled = true
                    )
                )
            }

            // Step 1: Turn radio OFF immediately (Enable=0 + hide SSID) via WifiCover/WLANConfigAction trigger
            val set5Parts = mutableListOf<String>()
            val setxParts = mutableListOf<String>()
            var anyDisableAccepted = false
            var hadWriteIoBlip = false
            for (slot in targetOffSlots) {
                val offPass = slot.password.ifBlank { password.ifBlank { "Guest2027!" } }
                val res5 = postWlanCgi(
                    cgiAction = "set.cgi?c1=$cfgActionNode&w=$wifiCoverNode&y=${slot.domain}&k=${slot.domain}.PreSharedKey.1&c2=$cfgActionNode",
                    fields = buildOntWlanSetFields(slot, enabled = false, ssid = slot.ssid.ifBlank { ssid }, password = offPass),
                    useRootCgi = true
                )
                set5Parts += "${slot.index}:${res5.diagTag}"
                if (res5.ok) {
                    anyDisableAccepted = true
                } else if (res5.ioError) {
                    // Radio may have just reset while applying Enable=0 — avoid piling another write onto a blipping link
                    hadWriteIoBlip = true
                } else {
                    val resX = postWlanCgi(
                        cgiAction = "set.cgi?x=${slot.domain}",
                        fields = listOf("x.Enable" to "0", "x.SSIDAdvertisementEnabled" to "0"),
                        useRootCgi = true
                    )
                    setxParts += "${slot.index}:${resX.diagTag}"
                    if (resX.ok) anyDisableAccepted = true
                    if (resX.ioError) hadWriteIoBlip = true
                }
            }

            // Step 2: 2-step remove (ParallelDelSsid + del.cgi) — hardware-verified on WE HG8145V5.
            // Skip immediate delete if Step 1 already caused a Wi-Fi radio blip so we verify first instead of timing out.
            val delInstances = targetOffSlots.joinToString(",") { it.index.toString() }
            val step1 = if (!hadWriteIoBlip) {
                postWlanCgi(
                    cgiAction = "set.cgi?y=InternetGatewayDevice.X_HW_DEBUG.AMP.ParallelDelSsid",
                    fields = listOf("y.DeleteInstArray" to delInstances),
                    useRootCgi = true
                )
            } else {
                OntCgiResult(ok = false, errCode = "skip")
            }
            val step2 = if (!hadWriteIoBlip && !step1.ioError) {
                postWlanCgi(
                    cgiAction = "del.cgi?",
                    fields = targetOffSlots.map { it.domain to "" },
                    useRootCgi = true
                )
            } else {
                OntCgiResult(ok = false, errCode = "skip")
            }
            if (step1.ioError || step2.ioError) hadWriteIoBlip = true
            val anyDeleteAccepted = step1.ok && step2.ok

            // Step 3: If no guest slot was visible on WlanBasic.asp, also check dedicated WlanGuestWifi.asp
            val gwDiag = if (!hadConfirmedSlot && !hadWriteIoBlip) tryDisableDedicatedGuestPage() else "skip"
            val guestPageTurnedOff = gwDiag == "ok"

            // Step 4: Verify honestly (give Wi-Fi a short breather if a radio blip occurred)
            if (hadWriteIoBlip) runCatching { Thread.sleep(1500L) }
            val after = loadCurrentRadiosWithRetry(attempts = 2, delayMs = 900L)
            val stillActive = after.any { r ->
                targetOffSlots.any { it.index == r.index } && r.enabled
            }
            val confirmedOff = !stillActive && (
                anyDisableAccepted ||
                    anyDeleteAccepted ||
                    guestPageTurnedOff ||
                    (hadWriteIoBlip && after.isNotEmpty())
                )
            if (confirmedOff) {
                lastGuestSsidIndex = null
                val label = targetOffSlots.first().ssid
                val suffix = if (anyDeleteAccepted) "turned OFF & removed" else "turned OFF"
                return@runCatching DriverActionResult(
                    true,
                    "Huawei ONT Guest Wi-Fi '$label' $suffix"
                )
            }

            val offDiag = "r=${existingRadios.size},had=$hadConfirmedSlot,unh=$unhDiag,s5=${set5Parts.joinToString("+").ifBlank { "skip" }},sx=${setxParts.joinToString("+").ifBlank { "skip" }},pdel=${step1.diagTag},del=${step2.diagTag},gw=$gwDiag"
            return@runCatching DriverActionResult(
                success = false,
                message = "Could not disable Huawei ONT Guest Wi-Fi automatically ($offDiag) — opening router admin WebView",
                fallbackRequired = true
            )
        }

        // Enabling Guest Wi-Fi: first unhide ONLY the primary guest slot if hidden by X_HW_GuestNetwork=1
        var unhEnableDiag = "skip"
        if (guestSlot == null) {
            unhEnableDiag = unhideGuestSlots(listOf(primaryGuestIdx))
            if (unhEnableDiag.contains(":ok")) {
                guestSlot = pickGuestSlot(loadCurrentRadios())
            }
        }

        // Create a secondary 2.4G SSID with addcfg.cgi / add.cgi only if none exists yet
        val addDiags = mutableListOf<String>()
        var duplicateSsidDetected = false
        val createdNewSlot = guestSlot == null
        if (guestSlot == null) {
            val addCfgFields = listOf(
                "y.Enable" to "1",
                "y.SSID" to ssid,
                "y.SSIDAdvertisementEnabled" to "1",
                "y.WMMEnable" to "1",
                "y.LowerLayers" to "InternetGatewayDevice.LANDevice.1.WiFi.Radio.1",
                "y.X_HW_AssociateNum" to "32",
                "y.BeaconType" to "11i",
                "y.IEEE11iAuthenticationMode" to "PSKAuthentication",
                "y.IEEE11iEncryptionModes" to "AESEncryption",
                "y.X_HW_GroupRekey" to "3600"
            )
            val addAttempts = listOf(
                Triple("addcfg.cgi?y=InternetGatewayDevice.LANDevice.1.WLANConfiguration", addCfgFields, true),
                Triple(
                    "add.cgi?x=InternetGatewayDevice.LANDevice.1.WLANConfiguration",
                    listOf(
                        "x.Enable" to "1",
                        "x.SSID" to ssid,
                        "x.SSIDAdvertisementEnabled" to "1",
                        "x.WMMEnable" to "1",
                        "x.LowerLayers" to "InternetGatewayDevice.LANDevice.1.WiFi.Radio.1",
                        "x.X_HW_AssociateNum" to "32",
                        "x.BeaconType" to "11i",
                        "x.IEEE11iAuthenticationMode" to "PSKAuthentication",
                        "x.IEEE11iEncryptionModes" to "AESEncryption",
                        "x.X_HW_GroupRekey" to "3600"
                    ),
                    true
                ),
                Triple(
                    "add.cgi?x=InternetGatewayDevice.LANDevice.1.WLANConfiguration",
                    listOf(
                        "x.Enable" to "1",
                        "x.SSID" to ssid,
                        "x.SSIDAdvertisementEnabled" to "1",
                        "x.BeaconType" to "WPAand11i",
                        "x.X_HW_WPAand11iAuthenticationMode" to "PSKAuthentication",
                        "x.X_HW_WPAand11iEncryptionModes" to "TKIPandAESEncryption",
                        "x.X_HW_ServiceEnable" to "1",
                        "x.X_HW_RFBand" to "2.4GHz"
                    ),
                    false
                )
            )
            for ((idx, attempt) in addAttempts.withIndex()) {
                val (cgiAction, fields, rootCgi) = attempt
                val res = postWlanCgi(cgiAction, fields, useRootCgi = rootCgi)
                addDiags += "a${idx + 1}=${res.diagTag}"
                if (res.errCode.equals("0xf7603001", ignoreCase = true)) {
                    duplicateSsidDetected = true
                    break
                }
                if (res.ok || res.ioError) {
                    if (res.ioError) runCatching { Thread.sleep(1500L) }
                    val refreshed = loadCurrentRadiosWithRetry(attempts = 2, delayMs = 800L)
                    guestSlot = refreshed.firstOrNull { w ->
                        w.index !in setOf(1, 5) && w.index !in ispIndices && w.ssid.equals(ssid, ignoreCase = true)
                    } ?: refreshed.firstOrNull { w ->
                        w.index in 2..4 && w.index !in ispIndices && existingRadios.none { it.index == w.index }
                    }
                    if (guestSlot != null) break
                }
            }
        }

        val activeSlot = guestSlot ?: OntWlanRadio(
            domain = "InternetGatewayDevice.LANDevice.1.WLANConfiguration.$primaryGuestIdx",
            index = primaryGuestIdx,
            band = "2.4G",
            ifName = "ath${primaryGuestIdx - 1}",
            ssid = ssid,
            enabled = false
        )
        val targetDomain = activeSlot.domain

        // Apply SSID + Password + Enable=1 (addcfg.cgi does not set PreSharedKey)
        val setAttempts = listOf(
            Triple(
                "set.cgi?c1=$cfgActionNode&w=$wifiCoverNode&y=$targetDomain&k=$targetDomain.PreSharedKey.1&c2=$cfgActionNode",
                buildOntWlanSetFields(activeSlot, enabled = true, ssid = ssid, password = password),
                true
            ),
            Triple(
                "set.cgi?x=$targetDomain&k=$targetDomain.PreSharedKey.1",
                listOf(
                    "x.Enable" to "1",
                    "x.SSID" to ssid,
                    "x.SSIDAdvertisementEnabled" to "1",
                    "x.BeaconType" to "11i",
                    "x.IEEE11iAuthenticationMode" to "PSKAuthentication",
                    "x.IEEE11iEncryptionModes" to "AESEncryption",
                    "k.PreSharedKey" to password
                ),
                true
            ),
            Triple(
                "set.cgi?x=$targetDomain&k=$targetDomain.PreSharedKey.1",
                listOf(
                    "x.Enable" to "1",
                    "x.SSID" to ssid,
                    "k.KeyPassphrase" to password
                ),
                true
            )
        )

        var applied = false
        val setDiags = mutableListOf<String>()
        var afterCount = -1
        for ((idx, attempt) in setAttempts.withIndex()) {
            val (cgiAction, fields, rootCgi) = attempt
            val res = postWlanCgi(cgiAction, fields, useRootCgi = rootCgi)
            setDiags += "s${idx + 1}=${res.diagTag}"
            if (res.ok || res.ioError) {
                if (res.ioError) runCatching { Thread.sleep(1600L) }
                val afterRadios = loadCurrentRadiosWithRetry(attempts = 2, delayMs = 900L)
                afterCount = afterRadios.size
                val match = afterRadios.firstOrNull {
                    it.domain.equals(targetDomain, ignoreCase = true) ||
                        (it.index !in setOf(1, 5) && it.ssid.equals(ssid, ignoreCase = true))
                }
                val passwordVerified = match != null && (
                    match.password == password ||
                        (match.password.isBlank() && !createdNewSlot) ||
                        afterRadios.none { it.password.isNotBlank() }
                )
                val radioBlipAfterAcceptedWrite = res.ok && afterRadios.isEmpty() && guestSlot != null
                if ((match != null && match.enabled && match.ssid.equals(ssid, ignoreCase = true) && passwordVerified) ||
                    radioBlipAfterAcceptedWrite
                ) {
                    applied = true
                    lastGuestSsidIndex = match?.index ?: activeSlot.index
                    val attachDomain = match?.domain ?: targetDomain
                    // Best-effort Client Isolation on X_HW_AttachConf (do NOT set X_HW_GuestNetwork=1,
                    // which hides the SSID from WE/TEDATA HG8145V5's own 2.4G Basic Network Settings page)
                    runCatching {
                        postWlanCgi(
                            cgiAction = "set.cgi?q=$attachDomain.X_HW_AttachConf",
                            fields = listOf(
                                "q.X_HW_IsolationEnable" to if (clientIsolation) "1" else "0",
                                "q.X_HW_PortIsolation" to if (clientIsolation) "1" else "0"
                            ),
                            useRootCgi = true
                        )
                    }
                    break
                }
                // If 5-node set.cgi succeeded on a hidden existing SSID (duplicateSsidDetected), don't stall on redundant retries
                if (duplicateSsidDetected && match == null) break
            }
        }

        if (applied) {
            DriverActionResult(
                success = true,
                message = "Huawei ONT Guest Wi-Fi '$ssid' turned ON"
            )
        } else {
            val diag = "slots=${existingRadios.size},after=$afterCount,isp=${ispIndices.joinToString("+").ifBlank { "none" }},unh=$unhEnableDiag,add=${addDiags.joinToString("+").ifBlank { "skip" }},set=${setDiags.joinToString("+").ifBlank { "none" }}"
            DriverActionResult(
                success = false,
                message = "Huawei ONT Guest Wi-Fi requires manual setup ($diag) — opening router admin WebView",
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
            val targetCh = if (channel24 <= 0) 0 else channel24.coerceIn(1, 13)
            if (resolveIsOnt(base)) {
                return@withContext setOntWifiChannelForBand(credentials, targetCh, is5Ghz = false)
            }
            val autoFlag = if (targetCh == 0) 1 else 0
            val label = if (targetCh == 0) "Auto" else "$targetCh"
            runCatching {
                if (credentials.password.isNotBlank() && csrfToken.isBlank()) loginVdslJson(credentials)
                fetchCsrf(base)
                val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Channel":$targetCh,"AutoChannelEnable":$autoFlag}}"""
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
                    DriverActionResult(ok, if (ok) "2.4 GHz Wi-Fi channel set to $label" else "Open Huawei WebView to change 2.4 GHz channel", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, "Open Huawei WebView to change 2.4 GHz channel", fallbackRequired = true) }
        }

    override suspend fun setWifiChannel5(credentials: RouterCredentials, channel5: Int): DriverActionResult =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            val targetCh = if (channel5 <= 0) 0 else channel5.coerceIn(36, 165)
            if (resolveIsOnt(base)) {
                return@withContext setOntWifiChannelForBand(credentials, targetCh, is5Ghz = true)
            }
            val autoFlag = if (targetCh == 0) 1 else 0
            val label = if (targetCh == 0) "Auto" else "$targetCh"
            runCatching {
                if (credentials.password.isNotBlank() && csrfToken.isBlank()) loginVdslJson(credentials)
                for (endpoint in listOf("api/ntwk/WlanBasic5G", "api/ntwk/WlanBasic")) {
                    fetchCsrf(base)
                    val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Channel":$targetCh,"AutoChannelEnable":$autoFlag,"FrequencyBand":"5GHz"}}"""
                    val req = Request.Builder()
                        .url("$base/$endpoint")
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                        .build()
                    val ok = client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        updateCsrfFromJson(body)
                        resp.isSuccessful && !hasVdslJsonError(body)
                    }
                    if (ok) {
                        return@withContext DriverActionResult(true, "5 GHz Wi-Fi channel set to $label")
                    }
                }
                DriverActionResult(false, "Open Huawei WebView to change 5 GHz channel", fallbackRequired = true)
            }.getOrElse { DriverActionResult(false, "Open Huawei WebView to change 5 GHz channel", fallbackRequired = true) }
        }

    /**
     * Switches the 2.4 GHz or 5 GHz Wi-Fi channel natively on Huawei EchoLife ONT gateways
     * (HG8145V5, EG8145V5, HG8245H, etc.) via `WlanAdvance.asp` + `set.cgi`.
     * Passing `channel = 0` enables Auto channel selection.
     * Handles the brief Wi-Fi radio hop that occurs while the interface changes frequency.
     */
    private fun setOntWifiChannelForBand(
        credentials: RouterCredentials,
        channel: Int,
        is5Ghz: Boolean
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val chLabel = if (channel == 0) "Auto" else "$channel"
        val pageCandidates = if (is5Ghz) {
            listOf(
                "html/amp/wlanadv/WlanAdvance.asp?5G",
                "html/amp/wlanadv/WlanAdvance.asp",
                "html/amp/wlanbasic/WlanBasic.asp?5G"
            )
        } else {
            listOf(
                "html/amp/wlanadv/WlanAdvance.asp?2G",
                "html/amp/wlanadv/WlanAdvance.asp",
                "html/amp/wlanbasic/WlanBasic.asp?2G"
            )
        }
        var tokenPage = if (is5Ghz) "html/amp/wlanadv/WlanAdvance.asp?5G" else "html/amp/wlanadv/WlanAdvance.asp?2G"
        var requestFile = "html/amp/wlanadv/WlanAdvance.asp"
        var pageHtml = ""
        for (candidate in pageCandidates) {
            val html = fetchOntPageAuthenticated(base, candidate, credentials)
            if (html.isNotBlank()) {
                tokenPage = candidate
                requestFile = candidate.substringBefore('?')
                pageHtml = html
                break
            }
        }
        if (pageHtml.isBlank()) {
            return@runCatching DriverActionResult(
                success = false,
                message = "Could not load Huawei ONT $bandLabel WLAN settings — set channel to $chLabel in WebView",
                fallbackRequired = true
            )
        }

        val currentCh = if (is5Ghz) parseHuaweiOntWifiChannel5(pageHtml) else parseHuaweiOntWifiChannel24(pageHtml)
        if (channel > 0 && currentCh == channel) {
            return@runCatching DriverActionResult(true, "$bandLabel Wi-Fi channel is already set to $channel")
        }

        // Primary 2.4 GHz radio is WLANConfiguration.1; primary 5 GHz radio is WLANConfiguration.5 on EchoLife ONTs.
        val domainPattern = if (is5Ghz) {
            """(InternetGatewayDevice\.LANDevice\.1\.WLANConfiguration\.[5-8])"""
        } else {
            """(InternetGatewayDevice\.LANDevice\.1\.WLANConfiguration\.[1-4])"""
        }
        val defaultDomain = if (is5Ghz) {
            "InternetGatewayDevice.LANDevice.1.WLANConfiguration.5"
        } else {
            "InternetGatewayDevice.LANDevice.1.WLANConfiguration.1"
        }
        val radioDomain = Regex(domainPattern, RegexOption.IGNORE_CASE)
            .find(unescapeHuaweiJsHex(pageHtml))
            ?.groupValues?.getOrNull(1)
            ?: defaultDomain

        var cachedToken = extractOntPageToken(pageHtml)
        fun postAdvCgi(
            cgiAction: String,
            fields: List<Pair<String, String>>,
            useRootCgi: Boolean
        ): OntCgiResult {
            val tok1 = cachedToken.ifBlank { fetchOntPageTokenAuthenticated(base, tokenPage, credentials) }
            cachedToken = ""
            if (tok1.isBlank()) return OntCgiResult(ok = false, errCode = "notok")
            val res1 = postOntCgiDetailed(
                base = base,
                page = tokenPage,
                requestFile = requestFile,
                cgiAction = cgiAction,
                fields = fields,
                token = tok1,
                useRootCgi = useRootCgi
            )
            if (res1.nextToken.isNotBlank()) cachedToken = res1.nextToken
            if (!res1.ok && res1.httpCode == 403 && useRootCgi && credentials.password.isNotBlank()) {
                ontSessionCookie = null
                if (loginOnt(credentials).success) {
                    val tok2 = fetchOntPageTokenAuthenticated(base, tokenPage, credentials)
                    if (tok2.isNotBlank()) {
                        val res2 = postOntCgiDetailed(
                            base = base,
                            page = tokenPage,
                            requestFile = requestFile,
                            cgiAction = cgiAction,
                            fields = fields,
                            token = tok2,
                            useRootCgi = useRootCgi
                        )
                        if (res2.nextToken.isNotBlank()) cachedToken = res2.nextToken
                        return res2
                    }
                }
            }
            return res1
        }

        val chStr = channel.toString()
        val autoEnableStr = if (channel == 0) "1" else "0"
        val cfgActionNode = "InternetGatewayDevice.X_HW_DEBUG.WLANConfigAction"
        val wifiCoverAdvNode = "InternetGatewayDevice.X_HW_DEBUG.AMP.WifiCoverSetWlanAdvance"
        val attempts = listOf(
            Triple(
                "set.cgi?y=$radioDomain",
                listOf("y.AutoChannelEnable" to autoEnableStr, "y.Channel" to chStr),
                true
            ),
            Triple(
                "set.cgi?c1=$cfgActionNode&w=$wifiCoverAdvNode&y=$radioDomain&c2=$cfgActionNode",
                listOf(
                    "c1.Action" to "1",
                    "w.AutoChannelEnable" to autoEnableStr,
                    "w.Channel" to chStr,
                    "y.AutoChannelEnable" to autoEnableStr,
                    "y.Channel" to chStr,
                    "c2.Action" to "0"
                ),
                true
            ),
            Triple(
                "set.cgi?x=$radioDomain",
                listOf("x.AutoChannelEnable" to autoEnableStr, "x.Channel" to chStr),
                true
            ),
            Triple(
                "set.cgi?x=$radioDomain",
                listOf("x.AutoChannelEnable" to autoEnableStr, "x.Channel" to chStr),
                false
            )
        )

        val diags = mutableListOf<String>()
        for ((idx, attempt) in attempts.withIndex()) {
            val (cgiAction, fields, rootCgi) = attempt
            val res = postAdvCgi(cgiAction, fields, rootCgi)
            diags += "c${idx + 1}=${res.diagTag}"
            if (res.ok || res.ioError) {
                // Switching Wi-Fi channel can briefly interrupt Wi-Fi while the radio retunes.
                runCatching { Thread.sleep(if (res.ioError) 2200L else 1000L) }
                val verifyHtml = fetchOntPageAuthenticated(base, tokenPage, credentials)
                val verifiedCh = if (is5Ghz) parseHuaweiOntWifiChannel5(verifyHtml) else parseHuaweiOntWifiChannel24(verifyHtml)
                if (channel > 0 && verifiedCh == channel) {
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "Huawei ONT $bandLabel channel set to $chLabel"
                    )
                }
                // If the ONT accepted the write cleanly (HTTP 200, errCode=0x0) and we switched to Auto
                // or the page couldn't be parsed/timed out during radio retune, treat the accepted write as success.
                if (res.ok && (channel == 0 || verifyHtml.isBlank() || verifiedCh == null)) {
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "Huawei ONT $bandLabel channel set to $chLabel"
                    )
                }
                if (res.ioError && verifyHtml.isBlank()) break
            }
        }

        DriverActionResult(
            success = false,
            message = "Could not switch $bandLabel channel automatically (${diags.joinToString("+")}) — set channel to $chLabel in WebView",
            fallbackRequired = true
        )
    }.getOrElse {
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val chLabel = if (channel == 0) "Auto" else "$channel"
        DriverActionResult(false, "Set $bandLabel channel to $chLabel in Huawei ONT WebView", fallbackRequired = true)
    }

    override suspend fun getMainWifiSettings(credentials: RouterCredentials): RouterWifiSettings? =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (!resolveIsOnt(base)) {
                return@withContext null
            }
            runCatching {
                val html2 = fetchOntPageAuthenticated(base, "html/amp/wlanbasic/WlanBasic.asp?2G", credentials)
                val html5 = fetchOntPageAuthenticated(base, "html/amp/wlanbasic/WlanBasic.asp?5G", credentials)
                val listHtml = fetchOntPageAuthenticated(base, "html/amp/common/wlan_list.asp", credentials)
                val adv2 = fetchOntPageAuthenticated(base, "html/amp/wlanadv/WlanAdvance.asp?2G", credentials)
                val adv5 = fetchOntPageAuthenticated(base, "html/amp/wlanadv/WlanAdvance.asp?5G", credentials)

                val radios2 = mergeOntWlanRadios(html2, listHtml)
                val radios5 = mergeOntWlanRadios(html5, listHtml)
                val primary24 = radios2.firstOrNull { it.index == 1 }
                    ?: radios2.firstOrNull { it.band == "2.4G" && it.index < 5 }
                val primary5 = radios5.firstOrNull { it.index == 5 }
                    ?: radios5.firstOrNull { it.band == "5G" || it.index >= 5 }
                    ?: radios2.firstOrNull { it.index == 5 || it.band == "5G" }

                val ch24 = parseHuaweiOntWifiChannel24(adv2) ?: 0
                val ch5 = parseHuaweiOntWifiChannel5(adv5) ?: 0
                val loaded = primary24 != null || primary5 != null
                if (!loaded) return@runCatching null

                RouterWifiSettings(
                    radio24 = WifiRadioInfo(
                        band = "2.4G",
                        ssid = primary24?.ssid.orEmpty(),
                        password = primary24?.password.orEmpty(),
                        channel = ch24,
                        autoChannel = ch24 == 0,
                        enabled = primary24?.enabled ?: true,
                        supported = primary24 != null
                    ),
                    radio5 = WifiRadioInfo(
                        band = "5G",
                        ssid = primary5?.ssid.orEmpty(),
                        password = primary5?.password.orEmpty(),
                        channel = ch5,
                        autoChannel = ch5 == 0,
                        enabled = primary5?.enabled ?: true,
                        supported = primary5 != null || html5.isNotBlank() || adv5.isNotBlank()
                    ),
                    hasDualBand = primary5 != null || html5.isNotBlank() || adv5.isNotBlank(),
                    loadedFromRouter = true
                )
            }.getOrNull()
        }

    override suspend fun setMainWifiCredentials(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val cleanSsid = ssid.trim()
        if (resolveIsOnt(base)) {
            return@withContext setOntMainWifiCredentials(credentials, is5Ghz, cleanSsid, password)
        }
        runCatching {
            if (credentials.password.isNotBlank() && csrfToken.isBlank()) loginVdslJson(credentials)
            val escapedSsid = cleanSsid.replace("\\", "\\\\").replace("\"", "\\\"")
            val escapedPass = password.replace("\\", "\\\\").replace("\"", "\\\"")
            val endpoints = if (is5Ghz) listOf("api/ntwk/WlanBasic5G", "api/ntwk/WlanBasic") else listOf("api/ntwk/WlanBasic")
            for (endpoint in endpoints) {
                fetchCsrf(base)
                val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"SSID":"$escapedSsid","PreSharedKey":"$escapedPass","WifiEnable":1}}"""
                val req = Request.Builder()
                    .url("$base/$endpoint")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()
                val ok = client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    updateCsrfFromJson(body)
                    resp.isSuccessful && !hasVdslJsonError(body)
                }
                if (ok) {
                    return@withContext DriverActionResult(
                        success = true,
                        message = "$bandLabel Wi-Fi updated to '$cleanSsid'"
                    )
                }
            }
            DriverActionResult(false, "Open Huawei WebView to update $bandLabel Wi-Fi name and password", fallbackRequired = true)
        }.getOrElse {
            DriverActionResult(false, "Open Huawei WebView to update $bandLabel Wi-Fi name and password", fallbackRequired = true)
        }
    }

    /**
     * Updates primary 2.4 GHz (WLANConfiguration.1) or 5 GHz (WLANConfiguration.5) SSID & WPA2
     * password on Huawei EchoLife ONT gateways using the same 5-node `set.cgi` flow as Guest Wi-Fi.
     * Never modifies Guest or ISP hotspot slots.
     */
    private fun setOntMainWifiCredentials(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val tokenPage = if (is5Ghz) "html/amp/wlanbasic/WlanBasic.asp?5G" else "html/amp/wlanbasic/WlanBasic.asp?2G"
        val requestFile = "html/amp/wlanbasic/WlanBasic.asp"
        val pageHtml = fetchOntPageAuthenticated(base, tokenPage, credentials)
            .ifBlank { fetchOntPageAuthenticated(base, requestFile, credentials) }
        if (pageHtml.isBlank()) {
            return@runCatching DriverActionResult(
                success = false,
                message = "Could not load Huawei ONT $bandLabel Wi-Fi settings — update in WebView",
                fallbackRequired = true
            )
        }
        val listHtml = fetchOntPageAuthenticated(base, "html/amp/common/wlan_list.asp", credentials)
        val radios = mergeOntWlanRadios(pageHtml, listHtml)
        val targetIndex = if (is5Ghz) 5 else 1
        val targetRadio = radios.firstOrNull { it.index == targetIndex }
            ?: radios.firstOrNull { if (is5Ghz) it.band == "5G" || it.index >= 5 else it.band == "2.4G" && it.index < 5 }
            ?: OntWlanRadio(
                domain = "InternetGatewayDevice.LANDevice.1.WLANConfiguration.$targetIndex",
                index = targetIndex,
                band = if (is5Ghz) "5G" else "2.4G",
                ifName = if (is5Ghz) "ath4" else "ath0",
                ssid = ssid,
                enabled = true
            )
        val targetDomain = targetRadio.domain
        var cachedToken = extractOntPageToken(pageHtml)

        fun postMainWlanCgi(
            cgiAction: String,
            fields: List<Pair<String, String>>,
            useRootCgi: Boolean
        ): OntCgiResult {
            val tok1 = cachedToken.ifBlank { fetchOntPageTokenAuthenticated(base, tokenPage, credentials) }
            cachedToken = ""
            if (tok1.isBlank()) return OntCgiResult(ok = false, errCode = "notok")
            val res1 = postOntCgiDetailed(
                base = base,
                page = tokenPage,
                requestFile = requestFile,
                cgiAction = cgiAction,
                fields = fields,
                token = tok1,
                useRootCgi = useRootCgi
            )
            if (res1.nextToken.isNotBlank()) cachedToken = res1.nextToken
            if (!res1.ok && res1.httpCode == 403 && credentials.password.isNotBlank()) {
                ontSessionCookie = null
                if (loginOnt(credentials).success) {
                    val tok2 = fetchOntPageTokenAuthenticated(base, tokenPage, credentials)
                    if (tok2.isNotBlank()) {
                        val res2 = postOntCgiDetailed(
                            base = base,
                            page = tokenPage,
                            requestFile = requestFile,
                            cgiAction = cgiAction,
                            fields = fields,
                            token = tok2,
                            useRootCgi = useRootCgi
                        )
                        if (res2.nextToken.isNotBlank()) cachedToken = res2.nextToken
                        return res2
                    }
                }
            }
            return res1
        }

        val cfgActionNode = "InternetGatewayDevice.X_HW_DEBUG.WLANConfigAction"
        val wifiCoverNode = "InternetGatewayDevice.X_HW_DEBUG.AMP.WifiCoverSetWlanBasic"
        val attempts = listOf(
            Triple(
                "set.cgi?y=$targetDomain&k=$targetDomain.PreSharedKey.1",
                listOf(
                    "y.Enable" to "1",
                    "y.SSID" to ssid,
                    "y.SSIDAdvertisementEnabled" to if (targetRadio.advertised) "1" else "0",
                    "y.BeaconType" to targetRadio.beaconType.ifBlank { "11i" },
                    "y.IEEE11iAuthenticationMode" to targetRadio.authMode.ifBlank { "PSKAuthentication" },
                    "y.IEEE11iEncryptionModes" to targetRadio.encModes.ifBlank { "AESEncryption" },
                    "k.PreSharedKey" to password
                ),
                false
            ),
            Triple(
                "set.cgi?c1=$cfgActionNode&w=$wifiCoverNode&y=$targetDomain&k=$targetDomain.PreSharedKey.1&c2=$cfgActionNode",
                buildOntWlanSetFields(targetRadio, enabled = true, ssid = ssid, password = password),
                true
            ),
            Triple(
                "set.cgi?x=$targetDomain&k=$targetDomain.PreSharedKey.1",
                listOf(
                    "x.Enable" to "1",
                    "x.SSID" to ssid,
                    "x.SSIDAdvertisementEnabled" to if (targetRadio.advertised) "1" else "0",
                    "x.BeaconType" to targetRadio.beaconType.ifBlank { "11i" },
                    "x.IEEE11iAuthenticationMode" to targetRadio.authMode.ifBlank { "PSKAuthentication" },
                    "x.IEEE11iEncryptionModes" to targetRadio.encModes.ifBlank { "AESEncryption" },
                    "k.PreSharedKey" to password
                ),
                true
            ),
            Triple(
                "set.cgi?x=$targetDomain&k=$targetDomain.PreSharedKey.1",
                listOf(
                    "x.Enable" to "1",
                    "x.SSID" to ssid,
                    "k.KeyPassphrase" to password
                ),
                true
            )
        )

        val diags = mutableListOf<String>()
        for ((idx, triple) in attempts.withIndex()) {
            val (cgiAction, fields, rootCgi) = triple
            val res = postMainWlanCgi(cgiAction, fields, rootCgi)
            diags += "m${idx + 1}=${res.diagTag}"
            if (res.ok || res.ioError) {
                // Main Wi-Fi update immediately restarts the radio and disconnects current clients.
                runCatching { Thread.sleep(if (res.ioError) 2200L else 1200L) }
                val verifyHtml = fetchOntPageAuthenticated(base, tokenPage, credentials)
                val verifiedRadios = parseHuaweiOntWlanRadios(verifyHtml)
                val match = verifiedRadios.firstOrNull { it.domain.equals(targetDomain, ignoreCase = true) || it.index == targetIndex }
                if (match != null && match.ssid.equals(ssid, ignoreCase = true)) {
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "Huawei ONT $bandLabel Wi-Fi updated to '$ssid'"
                    )
                }
                if (res.ok && (verifyHtml.isBlank() || verifiedRadios.isEmpty())) {
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "Huawei ONT $bandLabel Wi-Fi updated to '$ssid' (reconnect with new details)"
                    )
                }
                if (res.ioError && verifyHtml.isBlank()) {
                    // Accepted drop right as the Wi-Fi radio restarted with new credentials
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "Huawei ONT $bandLabel Wi-Fi update sent — reconnect to '$ssid'"
                    )
                }
            }
        }

        DriverActionResult(
            success = false,
            message = "Could not update $bandLabel Wi-Fi automatically (${diags.joinToString("+")}) — update in WebView",
            fallbackRequired = true
        )
    }.getOrElse {
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        DriverActionResult(false, "Update $bandLabel Wi-Fi name and password in Huawei ONT WebView", fallbackRequired = true)
    }

    private val ontQosLock = Any()

    override suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (!resolveIsOnt(base)) {
                return@withContext RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    diagCode = "unsupported_model",
                    messageEn = "Read-only monitoring mode — this Huawei VDSL firmware does not have a verified safe QoS write API yet.",
                    messageAr = "وضع مراقبة آمن فقط — واجهة QoS الآمنة غير مؤكدة بعد لهذا الإصدار من Huawei VDSL."
                )
            }
            if (credentials.password.isBlank() && ontSessionCookie.isNullOrBlank()) {
                return@withContext RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    diagCode = "h403",
                    messageEn = "Log in with router admin credentials to inspect QoS support (read-only).",
                    messageAr = "سجّل دخول الراوتر أولاً لفحص دعم QoS (قراءة فقط بدون تعديل)."
                )
            }
            withTimeoutOrNull(12_000L) {
                synchronized(ontQosLock) {
                    val html = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
                    if (html.isBlank()) {
                        return@synchronized RouterQosProbeResult(
                            supported = false,
                            enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                            readOnlySafe = true,
                            diagCode = "qos_unavailable",
                            messageEn = "QoS page (qosconfig.asp) is hidden or unavailable on this firmware — staying in safe read-only mode.",
                            messageAr = "صفحة QoS غير متاحة أو مخفية على فيرموير الراوتر — سنبقى في وضع المراقبة الآمن بدون أي تعديل."
                        )
                    }
                    evaluateOntQosProbe(parseOntQosPage(html))
                }
            } ?: RouterQosProbeResult(
                supported = false,
                enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                readOnlySafe = true,
                diagCode = "timeout",
                messageEn = "Router took too long to answer QoS read-only check — staying in safe mode.",
                messageAr = "الراوتر تأخر في الرد على فحص QoS الآمن — تم إيقاف الفحص بدون أي تعديل."
            )
        }

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Safe read-only mode active — enable router QoS writes manually after running the read-only probe.",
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
                message = "Safe read-only mode active — no router settings were changed.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "safe_mode_off",
                appliedOnRouter = false
            )
        }
        if (mode == SmartModeType.NORMAL) {
            return@withContext clearSmartModeQos(credentials, config.knownOwnedRules)
        }
        val base = credentials.baseUrl.trimEnd('/')
        if (!resolveIsOnt(base)) {
            return@withContext DriverActionResult(
                success = false,
                message = "Read-only monitoring mode active — no changes written to this Huawei VDSL model.",
                fallbackRequired = false,
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "unsupported_model",
                appliedOnRouter = false
            )
        }

        val cappedTargets = selectHuaweiCapTargets(
            mode = mode,
            priorityMac = priorityMac,
            otherDeviceMacs = config.otherDeviceMacs,
            excludedMacs = config.excludedMacs,
            maxRules = MAX_OWNED_ONT_QOS_RULES
        )
        val capMbps = when (mode) {
            SmartModeType.BROWSING -> config.otherDevicesCapMbps.coerceIn(2, 100)
            SmartModeType.GAME, SmartModeType.STREAMING, SmartModeType.DOWNLOADING ->
                config.otherDevicesCapMbps.coerceIn(1, 100)
            SmartModeType.NORMAL -> 0
        }

        withTimeoutOrNull(22_000L) {
            synchronized(ontQosLock) {
                applyOntSmartModeQosLocked(
                    base = base,
                    credentials = credentials,
                    mode = mode,
                    targetMacs = cappedTargets,
                    capMbps = capMbps,
                    knownOwnedRules = config.knownOwnedRules
                )
            }
        } ?: DriverActionResult(
            success = false,
            message = "Huawei ONT QoS timed out safely — no further writes attempted.",
            fallbackRequired = true,
            qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
            diagCode = "timeout",
            appliedOnRouter = false,
            ownedRules = config.knownOwnedRules
        )
    }

    override suspend fun clearSmartModeQos(
        credentials: RouterCredentials,
        ownedRules: List<RouterQosRuleRef>
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val safeOwned = ownedRules.filter { it.domain.startsWith(ONT_QOS_CLASS_PREFIX) }
        if (safeOwned.isEmpty()) {
            return@withContext DriverActionResult(
                success = true,
                message = "No RouterControl QoS rules active on router.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "noop",
                appliedOnRouter = false,
                ownedRules = emptyList()
            )
        }
        val base = credentials.baseUrl.trimEnd('/')
        if (!resolveIsOnt(base)) {
            return@withContext DriverActionResult(
                success = true,
                message = "No active Huawei ONT rules to remove.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "noop",
                appliedOnRouter = false,
                ownedRules = emptyList()
            )
        }
        withTimeoutOrNull(18_000L) {
            synchronized(ontQosLock) {
                val html = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
                if (html.isBlank()) {
                    return@synchronized DriverActionResult(
                        success = false,
                        message = "Could not open qosconfig.asp to remove RouterControl rules.",
                        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                        diagCode = "qos_unavailable",
                        appliedOnRouter = false,
                        ownedRules = safeOwned
                    )
                }
                val snap = parseOntQosPage(html)
                val existingDomains = snap.rules.map { it.domain }.toSet()
                val toDelete = safeOwned.map { it.domain }.filter { it in existingDomains }
                if (toDelete.isEmpty()) {
                    return@synchronized DriverActionResult(
                        success = true,
                        message = "RouterControl QoS rules were already cleared.",
                        qosLevel = QosEnforcementLevel.POLICER_LIMIT,
                        diagCode = "ok",
                        appliedOnRouter = true,
                        ownedRules = emptyList()
                    )
                }
                val deleted = deleteOntQosRulesLocked(base, credentials, toDelete, html)
                if (deleted) {
                    DriverActionResult(
                        success = true,
                        message = "Removed ${toDelete.size} RouterControl QoS rule(s); user rules untouched.",
                        qosLevel = QosEnforcementLevel.POLICER_LIMIT,
                        diagCode = "ok",
                        appliedOnRouter = true,
                        ownedRules = emptyList()
                    )
                } else {
                    DriverActionResult(
                        success = false,
                        message = "Router did not confirm deleting RouterControl QoS rules.",
                        qosLevel = QosEnforcementLevel.POLICER_LIMIT,
                        diagCode = "delete_failed",
                        appliedOnRouter = false,
                        ownedRules = safeOwned
                    )
                }
            }
        } ?: DriverActionResult(
            success = false,
            message = "Timed out while clearing RouterControl QoS rules.",
            qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
            diagCode = "timeout",
            appliedOnRouter = false,
            ownedRules = safeOwned
        )
    }

    private fun applyOntSmartModeQosLocked(
        base: String,
        credentials: RouterCredentials,
        mode: SmartModeType,
        targetMacs: List<String>,
        capMbps: Int,
        knownOwnedRules: List<RouterQosRuleRef>
    ): DriverActionResult {
        val initialHtml = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
        if (initialHtml.isBlank()) {
            return DriverActionResult(
                success = false,
                message = "QoS page (qosconfig.asp) is unavailable on this firmware — no changes made.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "qos_unavailable",
                appliedOnRouter = false,
                ownedRules = knownOwnedRules
            )
        }
        val initialSnap = parseOntQosPage(initialHtml)
        val probe = evaluateOntQosProbe(initialSnap)
        if (!probe.supported) {
            return DriverActionResult(
                success = false,
                message = probe.messageEn,
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = probe.diagCode,
                appliedOnRouter = false,
                ownedRules = knownOwnedRules
            )
        }

        // Remove only our previously created rules before adding the new mode's rules.
        val ownedDomainSet = knownOwnedRules
            .map { it.domain }
            .filter { it.startsWith(ONT_QOS_CLASS_PREFIX) }
            .toSet()
        val staleOwned = initialSnap.rules.map { it.domain }.filter { it in ownedDomainSet }
        if (staleOwned.isNotEmpty()) {
            val cleaned = deleteOntQosRulesLocked(base, credentials, staleOwned, initialHtml)
            if (!cleaned) {
                return DriverActionResult(
                    success = false,
                    message = "Could not clear previous RouterControl QoS rules — aborted safely.",
                    qosLevel = QosEnforcementLevel.POLICER_LIMIT,
                    diagCode = "cleanup_failed",
                    appliedOnRouter = false,
                    ownedRules = knownOwnedRules
                )
            }
        }

        if (targetMacs.isEmpty()) {
            return DriverActionResult(
                success = true,
                message = "Mode $mode active — no other online devices needed speed capping.",
                qosLevel = QosEnforcementLevel.POLICER_LIMIT,
                diagCode = "ok",
                appliedOnRouter = false,
                ownedRules = emptyList()
            )
        }

        // Never overwrite pre-existing user rules on the same MAC address.
        val freshHtml0 = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
        if (freshHtml0.isBlank()) {
            return DriverActionResult(
                success = false,
                message = "Failed to refresh qosconfig.asp before applying rules — aborted safely.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "qos_unavailable",
                appliedOnRouter = false,
                ownedRules = emptyList()
            )
        }
        val freshSnap0 = parseOntQosPage(freshHtml0)
        val userProtectedMacs = freshSnap0.rules
            .flatMap { listOf(it.srcMac.uppercase(), it.destMac.uppercase()) }
            .filter { it.isNotBlank() }
            .toSet()
        val safeMacs = targetMacs.filter { it.uppercase() !in userProtectedMacs }
        if (safeMacs.isEmpty()) {
            return DriverActionResult(
                success = true,
                message = "Existing router QoS rules already cover those devices — left untouched.",
                qosLevel = QosEnforcementLevel.POLICER_LIMIT,
                diagCode = "user_rules_preserved",
                appliedOnRouter = false,
                ownedRules = emptyList()
            )
        }

        val createdRefs = mutableListOf<RouterQosRuleRef>()
        var currentHtml = freshHtml0
        val bps = (capMbps.toLong() * 1_000_000L).coerceAtLeast(1_000_000L)

        for (mac in safeMacs) {
            val policerId = ensureOntPolicerLocked(base, credentials, bps, currentHtml)
            if (policerId.isBlank()) {
                // Roll back only rules we created in this call.
                if (createdRefs.isNotEmpty()) {
                    deleteOntQosRulesLocked(base, credentials, createdRefs.map { it.domain }, "")
                }
                return DriverActionResult(
                    success = false,
                    message = "Router did not allocate a QoS policer — rolled back safely.",
                    qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    diagCode = "policer_failed",
                    appliedOnRouter = false,
                    ownedRules = emptyList()
                )
            }
            currentHtml = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
            val beforeDomains = parseOntQosPage(currentHtml).rules.map { it.domain }.toSet()
            val addedOk = addOntClassificationRuleLocked(
                base = base,
                credentials = credentials,
                mac = mac.uppercase(),
                policerId = policerId,
                pageHtml = currentHtml
            )
            if (!addedOk) {
                if (createdRefs.isNotEmpty()) {
                    deleteOntQosRulesLocked(base, credentials, createdRefs.map { it.domain }, "")
                }
                return DriverActionResult(
                    success = false,
                    message = "Router rejected QoS rule for $mac — rolled back safely.",
                    qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    diagCode = "class_add_failed",
                    appliedOnRouter = false,
                    ownedRules = emptyList()
                )
            }
            val verifyHtml = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
            val verifySnap = parseOntQosPage(verifyHtml)
            val newRule = verifySnap.rules.firstOrNull {
                it.domain !in beforeDomains && it.destMac.equals(mac, ignoreCase = true)
            }
            if (newRule == null) {
                if (createdRefs.isNotEmpty()) {
                    deleteOntQosRulesLocked(base, credentials, createdRefs.map { it.domain }, verifyHtml)
                }
                return DriverActionResult(
                    success = false,
                    message = "Router did not confirm saving QoS rule for $mac — rolled back safely.",
                    qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    diagCode = "verify_failed",
                    appliedOnRouter = false,
                    ownedRules = emptyList()
                )
            }
            createdRefs += RouterQosRuleRef(
                domain = newRule.domain,
                policerId = policerId,
                targetMac = mac.uppercase(),
                direction = "inbound",
                limitMbps = capMbps.toDouble()
            )
            currentHtml = verifyHtml
        }

        return DriverActionResult(
            success = true,
            message = "Applied ${createdRefs.size} verified QoS cap(s) (${capMbps} Mbps) on Huawei ONT for $mode.",
            qosLevel = QosEnforcementLevel.POLICER_LIMIT,
            diagCode = "ok",
            appliedOnRouter = true,
            ownedRules = createdRefs
        )
    }

    private fun postOntQosCgiLocked(
        base: String,
        credentials: RouterCredentials,
        cgiUrl: String,
        formBuilder: (token: String) -> FormBody,
        cachedHtml: String
    ): Pair<Int, String> {
        fun exec(tok: String): Pair<Int, String> = runCatching {
            val req = Request.Builder()
                .url(cgiUrl)
                .header("Referer", "$base/$ONT_QOS_PAGE")
                .header("Connection", "close")
                .post(formBuilder(tok))
                .build()
            ontClient.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrDefault(0 to "")

        var token = if (cachedHtml.isNotBlank()) extractOntPageToken(cachedHtml) else ""
        if (token.isBlank()) {
            token = fetchOntPageTokenAuthenticated(base, ONT_QOS_PAGE, credentials)
        }
        if (token.isBlank()) return 403 to ""

        val (code, body) = exec(token)
        if (code == 403 || isOntSessionExpired(code, body)) {
            val refreshed = fetchOntPageTokenAuthenticated(base, ONT_QOS_PAGE, credentials)
            if (refreshed.isNotBlank()) {
                return exec(refreshed)
            }
        }
        return code to body
    }

    private fun ensureOntPolicerLocked(
        base: String,
        credentials: RouterCredentials,
        bps: Long,
        cachedHtml: String
    ): String {
        val snap = parseOntQosPage(cachedHtml)
        val usedPolicers = snap.rules.map { it.policerId }.toSet()
        snap.policers.firstOrNull { it.enabled && it.peakRateBps == bps && it.id !in usedPolicers }?.let {
            return it.id
        }
        val b = bps.toString()
        val (code, body) = postOntQosCgiLocked(
            base = base,
            credentials = credentials,
            cgiUrl = "$base/html/bbsp/qosconfig/add.cgi?y=$ONT_QOS_POLICER_PATH&RequestFile=$ONT_QOS_PAGE",
            formBuilder = { tok ->
                FormBody.Builder()
                    .add("y.CommittedRate", b)
                    .add("y.CommittedBurstSize", b)
                    .add("y.PeakRate", b)
                    .add("y.PeakBurstSize", b)
                    .add("y.PolicerEnable", "1")
                    .add("x.X_HW_Token", tok)
                    .build()
            },
            cachedHtml = cachedHtml
        )
        if (!isOntQosWriteAccepted(code, body)) return ""
        val verifyHtml = fetchOntPageAuthenticated(base, ONT_QOS_PAGE, credentials)
        val verifySnap = parseOntQosPage(verifyHtml)
        val nowUsed = verifySnap.rules.map { it.policerId }.toSet()
        return verifySnap.policers
            .firstOrNull { it.enabled && it.peakRateBps == bps && it.id !in nowUsed }
            ?.id.orEmpty()
    }

    private fun addOntClassificationRuleLocked(
        base: String,
        credentials: RouterCredentials,
        mac: String,
        policerId: String,
        pageHtml: String
    ): Boolean {
        val (code, body) = postOntQosCgiLocked(
            base = base,
            credentials = credentials,
            cgiUrl = "$base/html/bbsp/qosconfig/add.cgi?x=$ONT_QOS_CLASS_PATH&RequestFile=$ONT_QOS_PAGE",
            formBuilder = { tok ->
                FormBody.Builder()
                    .add("x.X_HW_Dircetion", "inbound") // Huawei firmware's exact spelling
                    .add("x.ClassInterface", "ALLLAN")
                    .add("x.SourceMACAddress", "")
                    .add("x.DestMACAddress", mac)
                    .add("x.DestIP", "")
                    .add("x.DestMask", "")
                    .add("x.SourceIP", "")
                    .add("x.SourceMask", "")
                    .add("x.Protocol", "-1")
                    .add("x.DestPort", "-1")
                    .add("x.DestPortRangeMax", "-1")
                    .add("x.SourcePort", "-1")
                    .add("x.SourcePortRangeMax", "-1")
                    .add("x.DSCPMark", "-1")
                    .add("x.EthernetPriorityMark", "-1")
                    .add("x.X_HW_OutHardwareQueue", "0")
                    .add("x.ClassPolicer", policerId)
                    .add("x.X_HW_Token", tok)
                    .build()
            },
            cachedHtml = pageHtml
        )
        return isOntQosWriteAccepted(code, body)
    }

    private fun deleteOntQosRulesLocked(
        base: String,
        credentials: RouterCredentials,
        domains: List<String>,
        cachedHtml: String
    ): Boolean {
        val safeDomains = domains.filter { it.startsWith(ONT_QOS_CLASS_PREFIX) }
        if (safeDomains.isEmpty()) return true
        val (code, body) = postOntQosCgiLocked(
            base = base,
            credentials = credentials,
            cgiUrl = "$base/html/bbsp/qosconfig/del.cgi?RequestFile=$ONT_QOS_PAGE",
            formBuilder = { tok ->
                val fb = FormBody.Builder()
                safeDomains.forEach { fb.add(it, "") }
                fb.add("x.X_HW_Token", tok)
                fb.build()
            },
            cachedHtml = cachedHtml
        )
        return isOntQosWriteAccepted(code, body)
    }

    override suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val useOnt = resolveIsOnt(base)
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

    private fun fetchOntRandToken(base: String, forLogin: Boolean = false): String {
        val postReq = Request.Builder()
            .url("$base/asp/GetRandCount.asp")
            .header("Referer", "$base/")
            .header("Cookie", "Cookie=body:english:id=-1")
            .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        val fromPost = runCatching {
            ontClient.newCall(postReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else cleanOntToken(resp.body?.string().orEmpty())
            }
        }.getOrDefault("")
        if (fromPost.isNotBlank()) return fromPost

        val getReq = Request.Builder()
            .url("$base/asp/GetRandCount.asp")
            .header("Referer", "$base/")
            .header("Cookie", "Cookie=body:english:id=-1")
            .get()
            .build()
        return runCatching {
            ontClient.newCall(getReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else cleanOntToken(resp.body?.string().orEmpty())
            }
        }.getOrDefault("")
    }

    private fun hasActiveOntSession(base: String): Boolean {
        if (ontSessionCookie.isNullOrBlank()) return false
        val active = runCatching {
            val req = Request.Builder()
                .url("$base/html/amp/wlanbasic/WlanBasic.asp?2G")
                .header("Referer", "$base/index.asp")
                .get()
                .build()
            ontClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body?.string().orEmpty()
                !isOntSessionExpired(resp.code, body) &&
                    (extractOntPageToken(body).isNotBlank() || body.contains("stWlan", ignoreCase = true))
            }
        }.getOrDefault(false)
        if (!active) {
            ontSessionCookie = null
        }
        return active
    }

    private fun loginOnt(credentials: RouterCredentials): DriverActionResult = synchronized(ontAuthLock) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            if (hasActiveOntSession(base)) {
                return@runCatching DriverActionResult(true, "Huawei ONT session active")
            }

            val b64Pass = Base64.getEncoder().encodeToString(credentials.password.toByteArray(Charsets.UTF_8))
            val passwordCandidates = listOf(b64Pass, credentials.password).distinct()

            var lastStatus = 0
            var sessionLockedOrBusy = false
            for (pwd in passwordCandidates) {
                ontSessionCookie = null
                val token = fetchOntRandToken(base, forLogin = true)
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
                    .header("Cookie", "Cookie=body:english:id=-1")
                    .post(form)
                    .build()

                val loggedIn = ontClient.newCall(req).execute().use { resp ->
                    lastStatus = resp.code
                    val body = resp.body?.string().orEmpty()
                    val allSetCookiesList = buildList {
                        addAll(resp.headers("Set-Cookie"))
                        var prior = resp.priorResponse
                        while (prior != null) {
                            addAll(prior.headers("Set-Cookie"))
                            prior = prior.priorResponse
                        }
                    }
                    val sidCookie = allSetCookiesList
                        .firstOrNull { it.contains("sid=", ignoreCase = true) }
                        ?.substringBefore(';')
                        ?.trim()
                    if (!sidCookie.isNullOrBlank()) {
                        ontSessionCookie = sidCookie
                    }
                    val finalUrl = resp.request.url.toString().lowercase()
                    val hasSessionCookie = !sidCookie.isNullOrBlank()
                    val hasError = body.contains("ErrCode", ignoreCase = true) ||
                        body.contains("ErrInfo", ignoreCase = true) ||
                        body.contains("txt_Password", ignoreCase = true) ||
                        body.contains("function GetRandCnt", ignoreCase = true) ||
                        (body.contains("login.cgi", ignoreCase = true) && !hasSessionCookie) ||
                        finalUrl.contains("login.asp")
                    val hasSession = hasSessionCookie ||
                        finalUrl.contains("index.asp") ||
                        finalUrl.contains("mainpage.asp") ||
                        body.contains("index.asp", ignoreCase = true) ||
                        body.contains("mainpage.asp", ignoreCase = true)
                    val lowerBody = body.lowercase()
                    if (lowerBody.contains("already") || lowerBody.contains("other user") ||
                        lowerBody.contains("locked") || lowerBody.contains("too many")
                    ) {
                        sessionLockedOrBusy = true
                    }
                    resp.isSuccessful && hasSession && !hasError
                }
                if (loggedIn && !ontSessionCookie.isNullOrBlank()) {
                    return@runCatching DriverActionResult(true, "Logged in to Huawei ONT (HG8145V5)")
                }
                if (sessionLockedOrBusy) break
            }
            val reason = if (sessionLockedOrBusy) {
                "Huawei ONT admin session busy/locked — wait 1 minute or log out from browser"
            } else {
                "Huawei ONT auth rejected (HTTP $lastStatus) — check username/password"
            }
            DriverActionResult(false, reason)
        }.getOrElse { DriverActionResult(false, it.message ?: "Huawei ONT login failed") }
    }

    private fun fetchOntDevices(base: String): List<ClientDevice>? {
        val dhcpRaw = fetchOntAspRaw(base, "html/bbsp/common/GetLanUserDhcpInfo.asp")
        val dhcpEntries = parseHuaweiOntDhcpEntries(dhcpRaw)
        val dhcpNamesByMac = dhcpEntries
            .filter { it.hostname.isNotBlank() }
            .associate { it.mac to it.hostname }
        val dhcpByMac = dhcpEntries.associateBy { it.mac }

        val assocDetails = fetchOntAssociatedWifiDetails(base)
        val wlanNamesByIndex = if (assocDetails.isNotEmpty()) fetchOntWlanNameByIndex(base) else emptyMap()

        val paths = listOf(
            "html/bbsp/common/GetLanUserDevInfo.asp",
            "html/bbsp/common/lanuserinfo.asp",
            "html/bbsp/userdevinfo/userdevinfo.asp",
            "html/bbsp/userdevinfo/netapp.asp"
        )
        var parsedFromUserDev: List<ClientDevice>? = null
        for (path in paths) {
            val raw = fetchOntAspRaw(base, path)
            if (raw.isBlank() || isOntSessionExpired(200, raw)) continue
            if (!raw.contains("USERDevice", ignoreCase = true)) continue
            val parsed = parseHuaweiOntUserDevices(raw, dhcpNamesByMac)
            parsedFromUserDev = parsed
            if (parsed.isNotEmpty()) break
        }

        if (parsedFromUserDev == null && assocDetails.isEmpty()) {
            return null
        }

        val combined = mutableListOf<ClientDevice>()
        val seenMacs = HashSet<String>()
        parsedFromUserDev.orEmpty().forEach { dev ->
            val normMac = DeviceDeduplicator.normalizeMac(dev.mac)
            val assoc = assocDetails[normMac]
            // Only keep devices the router reports as Online (or actively associated on Wi-Fi)
            if (!dev.isOnline && assoc == null) return@forEach
            val enrichedBand = when {
                assoc != null -> bandFromOntSsid(assoc.ssid, wlanNamesByIndex)
                else -> dev.band
            }
            val enrichedIp = if (DeviceDeduplicator.isValidIp(dev.ip)) dev.ip else (dhcpByMac[normMac]?.ip ?: dev.ip)
            combined += dev.copy(
                mac = normMac,
                ip = enrichedIp,
                band = enrichedBand,
                signalDbm = assoc?.rssiDbm ?: dev.signalDbm,
                isOnline = true
            )
            seenMacs += normMac
        }

        // Also include any actively Wi-Fi-associated device (with real MAC + DHCP IP) missed by USERDevice
        assocDetails.forEach { (mac, assoc) ->
            if (mac in seenMacs) return@forEach
            val dhcp = dhcpByMac[mac]
            val ip = dhcp?.ip ?: return@forEach
            val hostname = dhcp.hostname
            val vendorMatch = OuiVendorDatabase.lookup(mac, hostname)
            combined += ClientDevice(
                mac = mac,
                ip = ip,
                hostname = hostname,
                vendor = vendorMatch.vendor,
                category = vendorMatch.defaultCategory,
                band = bandFromOntSsid(assoc.ssid, wlanNamesByIndex),
                signalDbm = assoc.rssiDbm,
                isOnline = true
            )
            seenMacs += mac
        }

        return DeviceDeduplicator.deduplicate(combined)
    }

    private fun fetchOntAspRaw(base: String, path: String): String {
        val url = "$base/$path"
        val getBody = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/index.asp")
                .build()
            ontClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        if (getBody.isNotBlank() && !isOntSessionExpired(200, getBody)) {
            return getBody
        }
        val postBody = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/index.asp")
                .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            ontClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        return if (!isOntSessionExpired(200, postBody)) postBody else ""
    }

    private fun fetchOntAssociatedWifiDetails(base: String): Map<String, OntWifiAssocInfo> {
        val url = "$base/html/amp/wlaninfo/getassociateddeviceinfo.asp"
        val postBody = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/index.asp")
                .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            ontClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        val fromPost = parseHuaweiOntAssociatedDetails(postBody)
        if (fromPost.isNotEmpty()) return fromPost

        val getBody = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/index.asp")
                .get()
                .build()
            ontClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        return parseHuaweiOntAssociatedDetails(getBody)
    }

    private fun fetchOntWlanNameByIndex(base: String): Map<Int, String> = runCatching {
        val req = Request.Builder()
            .url("$base/html/amp/common/wlan_list.asp")
            .header("Referer", "$base/index.asp")
            .build()
        ontClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyMap()
            parseHuaweiOntWlanEntries(resp.body?.string().orEmpty())
                .filter { it.ssid.isNotBlank() }
                .associate { it.index to it.ssid.trim() }
        }
    }.getOrDefault(emptyMap())

    private fun bandFromOntSsid(ssid: String, wlanNamesByIndex: Map<Int, String> = emptyMap()): String {
        val idx = ssid.substringAfter('-', "").toIntOrNull() ?: 0
        val baseBand = when {
            idx >= 5 -> "5 GHz"
            idx in 1..4 -> "2.4 GHz"
            else -> "Wi-Fi"
        }
        val guestIdx = lastGuestSsidIndex
        val isGuest = guestIdx != null && idx == guestIdx
        val realName = wlanNamesByIndex[idx]
            ?.replace("•", "-")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        return buildString {
            append(baseBand)
            if (isGuest) append(" • Guest")
            if (realName != null) append(" • ").append(realName)
        }
    }

    private fun fetchOntPageToken(base: String, pagePath: String): String = runCatching {
        val req = Request.Builder()
            .url("$base/$pagePath")
            .header("Referer", "$base/index.asp")
            .build()
        ontClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (isOntSessionExpired(resp.code, body)) "" else extractOntPageToken(body)
        }
    }.getOrDefault("")

    private fun fetchOntPageTokenAuthenticated(
        base: String,
        pagePath: String,
        credentials: RouterCredentials
    ): String {
        val html = fetchOntPageAuthenticated(base, pagePath, credentials)
        return extractOntPageToken(html)
    }

    private fun isOntHostReachable(base: String): Boolean = runCatching {
        val probeClient = ontClient.newBuilder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .writeTimeout(2, TimeUnit.SECONDS)
            .callTimeout(2500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
        val req = Request.Builder()
            .url("$base/asp/GetRandCount.asp")
            .header("Referer", "$base/")
            .header("Cookie", "Cookie=body:english:id=-1")
            .header("Connection", "close")
            .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        probeClient.newCall(req).execute().use { resp ->
            resp.isSuccessful && cleanOntToken(resp.body?.string().orEmpty()).length >= 16
        }
    }.getOrDefault(false)

    private fun rebootOnt(credentials: RouterCredentials): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        if (credentials.password.isNotBlank()) {
            val auth = loginOnt(credentials)
            if (!auth.success && ontSessionCookie.isNullOrBlank()) {
                return@runCatching DriverActionResult(
                    success = false,
                    message = "${auth.message} — opening router admin WebView",
                    fallbackRequired = true
                )
            }
        }

        val rebootClient = ontClient.newBuilder()
            .retryOnConnectionFailure(false)
            .build()

        fun fetchFreshResetToken(pagePath: String, allowIndexFallback: Boolean): String {
            val pageHtml = fetchOntPageAuthenticated(base, pagePath, credentials)
            val fromPage = extractOntPageToken(pageHtml)
            if (fromPage.isNotBlank()) return fromPage
            if (pageHtml.isBlank() && !allowIndexFallback) return ""
            return fetchOntPageTokenAuthenticated(base, "index.asp", credentials)
        }

        val candidates = listOf(
            Triple(
                "html/ssmp/reset/reset.asp",
                "$base/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=html/ssmp/reset/reset.asp",
                true
            ),
            Triple(
                "html/ssmp/reset/reset.asp",
                "$base/html/ssmp/reset/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=html/ssmp/reset/reset.asp",
                true
            ),
            Triple(
                "html/ssmp/accoutcfg/ontmngt.asp",
                "$base/html/ssmp/accoutcfg/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=html/ssmp/accoutcfg/ontmngt.asp",
                false
            )
        )

        val diagParts = mutableListOf<String>()
        for ((resetPage, url, isPrimaryPage) in candidates) {
            var didReauth = false
            while (true) {
                val token = fetchFreshResetToken(resetPage, allowIndexFallback = isPrimaryPage)
                if (token.isBlank()) {
                    diagParts += if (isPrimaryPage) "notok" else "no_ontmngt"
                    break
                }

                val form = FormBody.Builder()
                    .add("x.X_HW_Token", token)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("Referer", "$base/$resetPage")
                    .header("Connection", "close")
                    .post(form)
                    .build()

                val outcome = try {
                    rebootClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        val expired = isOntSessionExpired(resp.code, body)
                        val errCode = extractOntErrCode(body)
                        val errFailed = !errCode.isNullOrBlank() && !errCode.equals("0x0", ignoreCase = true)
                        when {
                            resp.isSuccessful && !expired && !errFailed -> {
                                ontSessionCookie = null
                                return@runCatching DriverActionResult(true, "Huawei ONT rebooting...")
                            }
                            (resp.code == 403 || expired) && !didReauth && credentials.password.isNotBlank() -> {
                                ontSessionCookie = null
                                "reauth"
                            }
                            !errCode.isNullOrBlank() -> "err=$errCode"
                            else -> "h${resp.code}"
                        }
                    }
                } catch (err: IOException) {
                    if (isRebootConnectionDrop(err)) {
                        runCatching { Thread.sleep(1500L) }
                        if (!isOntHostReachable(base)) {
                            ontSessionCookie = null
                            return@runCatching DriverActionResult(true, "Huawei ONT rebooting...")
                        }
                        // Some ONT firmwares abort the active socket slightly before tearing down HTTPS
                        runCatching { Thread.sleep(2000L) }
                        if (!isOntHostReachable(base)) {
                            ontSessionCookie = null
                            return@runCatching DriverActionResult(true, "Huawei ONT rebooting...")
                        }
                    }
                    err.javaClass.simpleName
                }

                if (outcome == "reauth") {
                    didReauth = true
                    if (loginOnt(credentials).success) {
                        continue
                    }
                    diagParts += "reauth_fail"
                    break
                }
                diagParts += outcome
                break
            }
        }

        val diag = diagParts.distinct().joinToString(",").ifBlank { "unknown" }
        DriverActionResult(
            success = false,
            message = "Huawei ONT reboot rejected ($diag) — opening WebView",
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
            (html.length < 2000 && head.contains("Waiting...", ignoreCase = true)) ||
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
            ontClient.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrDefault(0 to "")

        if (!ontSessionCookie.isNullOrBlank()) {
            val (firstCode, firstHtml) = doGet()
            if (firstCode == 404) return ""
            if (firstCode in 200..299 && !isOntSessionExpired(firstCode, firstHtml)) {
                return firstHtml
            }
        }
        if (credentials.password.isNotBlank()) {
            ontSessionCookie = null
            if (loginOnt(credentials).success) {
                val (retryCode, retryHtml) = doGet()
                if (retryCode in 200..299 && !isOntSessionExpired(retryCode, retryHtml)) {
                    return retryHtml
                }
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
                .post("".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            ontClient.newCall(req).execute().use { resp ->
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
            ontClient.newCall(req).execute().use { resp ->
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
        ontClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) parseHuaweiOntWlanListSsids(resp.body?.string().orEmpty()) else emptyList()
        }
    }.getOrDefault(emptyList())

    private data class OntCgiResult(
        val ok: Boolean,
        val httpCode: Int = 0,
        val errCode: String? = null,
        val nextToken: String = "",
        val ioError: Boolean = false
    ) {
        val diagTag: String
            get() = when {
                ok -> "ok"
                !errCode.isNullOrBlank() -> errCode
                httpCode > 0 -> "h$httpCode"
                ioError -> "io"
                else -> "err"
            }
    }

    private fun postOntCgiDetailed(
        base: String,
        page: String,
        cgiAction: String,
        fields: List<Pair<String, String>>,
        token: String,
        useRootCgi: Boolean = false,
        requestFile: String = page.substringBefore('?')
    ): OntCgiResult = runCatching {
        val cleanPage = requestFile.substringBefore('?')
        val dir = cleanPage.substringBeforeLast('/')
        val separator = if (cgiAction.endsWith("?")) "" else "&"
        val url = if (useRootCgi) {
            "$base/$cgiAction${separator}RequestFile=$cleanPage"
        } else {
            "$base/$dir/$cgiAction${separator}RequestFile=$cleanPage"
        }
        val formBuilder = FormBody.Builder()
        fields.forEach { (k, v) -> formBuilder.add(k, v) }
        formBuilder.add("x.X_HW_Token", token)
        val req = Request.Builder()
            .url(url)
            .header("Referer", "$base/$page")
            .post(formBuilder.build())
            .build()
        val result = ontClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val expired = isOntSessionExpired(resp.code, body)
            if (expired && resp.code == 403 && useRootCgi) {
                ontSessionCookie = null
            }
            val errCode = extractOntErrCode(body)
            val errFailed = !errCode.isNullOrBlank() && !errCode.equals("0x0", ignoreCase = true)
            val ok = resp.isSuccessful && !expired && !errFailed
            OntCgiResult(
                ok = ok,
                httpCode = resp.code,
                errCode = errCode,
                nextToken = if (ok) extractOntPageToken(body) else ""
            )
        }
        if (result.ok) {
            runCatching { Thread.sleep(300L) }
        }
        result
    }.getOrElse { OntCgiResult(ok = false, ioError = true) }

    private fun postOntCgi(
        base: String,
        page: String,
        cgiAction: String,
        fields: List<Pair<String, String>>,
        token: String,
        useRootCgi: Boolean = false
    ): Boolean = postOntCgiDetailed(
        base = base,
        page = page,
        cgiAction = cgiAction,
        fields = fields,
        token = token,
        useRootCgi = useRootCgi
    ).ok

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
                        .post(formBuilder.build())
                        .build()
                    ontClient.newCall(delReq).execute().close()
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
            var ontDevices = fetchOntDevices(base).orEmpty()
            if (assocWifiByMac.isEmpty() && ontDevices.isEmpty() && credentials.password.isNotBlank() && loginOnt(credentials).success) {
                assocWifiByMac = fetchOntAssociatedWifiDevices(base)
                ontDevices = fetchOntDevices(base).orEmpty()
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
        val cleanPrimary = primaryDns.trim()
        val cleanSecondary = secondaryDns.trim()
        val dnsList = listOf(cleanPrimary, cleanSecondary).filter { it.isNotBlank() }.joinToString(",")
        if (dnsList.isBlank()) {
            return@runCatching DriverActionResult(
                success = false,
                message = "Primary DNS address is empty",
                fallbackRequired = false
            )
        }

        val pageCandidates = listOf(
            "html/bbsp/dhcpservercfg/dhcp2.asp",
            "html/bbsp/dhcp/dhcp.asp"
        )
        var tokenPage = ""
        var pageHtml = ""
        for (candidate in pageCandidates) {
            val html = fetchOntPageAuthenticated(base, candidate, credentials)
            if (html.isNotBlank() && (extractOntPageToken(html).isNotBlank() || html.contains("LANHostConfigManagement", true))) {
                tokenPage = candidate
                pageHtml = html
                break
            }
        }
        if (pageHtml.isBlank()) {
            return@runCatching DriverActionResult(
                success = false,
                message = "Could not open Huawei ONT DHCP/DNS page — set DNS $cleanPrimary / $cleanSecondary in WebView",
                fallbackRequired = true
            )
        }

        // Reuse the one-time hwonttoken from dhcp2.asp and from each set.cgi redirect response
        var cachedToken = extractOntPageToken(pageHtml)

        fun postDnsCgi(
            cgiAction: String,
            fields: List<Pair<String, String>>,
            useRootCgi: Boolean
        ): OntCgiResult {
            val tok1 = cachedToken.ifBlank { fetchOntPageTokenAuthenticated(base, tokenPage, credentials) }
            cachedToken = ""
            if (tok1.isBlank()) return OntCgiResult(ok = false, errCode = "notok")
            val res1 = postOntCgiDetailed(
                base = base,
                page = tokenPage,
                requestFile = tokenPage,
                cgiAction = cgiAction,
                fields = fields,
                token = tok1,
                useRootCgi = useRootCgi
            )
            if (res1.nextToken.isNotBlank()) cachedToken = res1.nextToken
            if (!res1.ok && res1.httpCode == 403 && credentials.password.isNotBlank()) {
                ontSessionCookie = null
                if (loginOnt(credentials).success) {
                    val tok2 = fetchOntPageTokenAuthenticated(base, tokenPage, credentials)
                    if (tok2.isNotBlank()) {
                        val res2 = postOntCgiDetailed(
                            base = base,
                            page = tokenPage,
                            requestFile = tokenPage,
                            cgiAction = cgiAction,
                            fields = fields,
                            token = tok2,
                            useRootCgi = useRootCgi
                        )
                        if (res2.nextToken.isNotBlank()) cachedToken = res2.nextToken
                        return res2
                    }
                }
            }
            return res1
        }

        // Exact real Huawei EchoLife ONT (HG8145V5 / DN8245V-56 / TEDATA2) dhcp2.asp protocol:
        // POST /html/bbsp/dhcpservercfg/set.cgi?z=InternetGatewayDevice.LANDevice.1.LANHostConfigManagement&RequestFile=html/bbsp/dhcpservercfg/dhcp2.asp
        // Body: z.X_HW_DNSList=<pri>,<sec>&x.X_HW_Token=<token>
        val lanCfgDomain = "InternetGatewayDevice.LANDevice.1.LANHostConfigManagement"
        val attempts = buildList {
            add(Triple("set.cgi?z=$lanCfgDomain", listOf("z.X_HW_DNSList" to dnsList), false))
            add(Triple("set.cgi?z=$lanCfgDomain", listOf("z.X_HW_DNSList" to dnsList), true))
            add(Triple("set.cgi?x=$lanCfgDomain", listOf("x.X_HW_DNSList" to dnsList), false))
            add(Triple("set.cgi?x=$lanCfgDomain", listOf("x.X_HW_DNSList" to dnsList), true))
            add(Triple("set.cgi?x=$lanCfgDomain", listOf("x.DNSServers" to dnsList), false))
            add(Triple("set.cgi?x=$lanCfgDomain", listOf("x.DNSServers" to dnsList), true))
            add(Triple("set.cgi?y=$lanCfgDomain", listOf("y.DNSServers" to dnsList), false))
            if (pageHtml.contains("X_HW_DHCPPool.1", ignoreCase = true)) {
                add(Triple("set.cgi?x=$lanCfgDomain.X_HW_DHCPPool.1", listOf("x.DNSServers" to dnsList), false))
                add(Triple("set.cgi?x=$lanCfgDomain.X_HW_DHCPPool.1", listOf("x.DNSServers" to dnsList), true))
            }
        }

        val diags = mutableListOf<String>()
        for ((idx, attempt) in attempts.withIndex()) {
            val (cgiAction, fields, rootCgi) = attempt
            val res = postDnsCgi(cgiAction, fields, rootCgi)
            diags += "d${idx + 1}=${res.diagTag}"
            if (res.ok) {
                var verified: Pair<String, String>? = null
                repeat(2) { tryIdx ->
                    runCatching { Thread.sleep(if (tryIdx == 0) 400L else 700L) }
                    val verifyHtml = fetchOntPageAuthenticated(base, tokenPage, credentials)
                    verified = parseHuaweiOntDhcpDns(verifyHtml)
                    if (verified?.first.equals(cleanPrimary, ignoreCase = true)) {
                        return@runCatching DriverActionResult(
                            success = true,
                            message = "Huawei ONT DNS set to $cleanPrimary${if (cleanSecondary.isNotBlank()) " / $cleanSecondary" else ""}"
                        )
                    }
                }
                if (verified == null) {
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "Huawei ONT DNS set to $cleanPrimary${if (cleanSecondary.isNotBlank()) " / $cleanSecondary" else ""}"
                    )
                }
            }
        }

        DriverActionResult(
            success = false,
            message = "Could not apply Huawei DNS automatically (${diags.joinToString("+")}) — set DNS $cleanPrimary / $cleanSecondary in WebView",
            fallbackRequired = true
        )
    }.getOrElse {
        DriverActionResult(false, "Set DNS $primaryDns / $secondaryDns in router WebView", fallbackRequired = true)
    }

    private fun fetchOntRouterConfig(base: String): RouterConfigSnapshot {
        val raw = runCatching {
            ontClient.newCall(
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
        val ch24 = if (!ontSessionCookie.isNullOrBlank()) {
            val advRaw = runCatching {
                ontClient.newCall(
                    Request.Builder()
                        .url("$base/html/amp/wlanadv/WlanAdvance.asp?2G")
                        .header("Referer", "$base/index.asp")
                        .build()
                ).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            parseHuaweiOntWifiChannel24(advRaw)
        } else {
            null
        }
        val ch5 = if (!ontSessionCookie.isNullOrBlank()) {
            val adv5Raw = runCatching {
                ontClient.newCall(
                    Request.Builder()
                        .url("$base/html/amp/wlanadv/WlanAdvance.asp?5G")
                        .header("Referer", "$base/index.asp")
                        .build()
                ).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            parseHuaweiOntWifiChannel5(adv5Raw)
        } else {
            null
        }
        val dhcpDns = if (!ontSessionCookie.isNullOrBlank()) {
            val dhcpRaw = runCatching {
                ontClient.newCall(
                    Request.Builder()
                        .url("$base/html/bbsp/dhcpservercfg/dhcp2.asp")
                        .header("Referer", "$base/index.asp")
                        .build()
                ).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            parseHuaweiOntDhcpDns(dhcpRaw)
        } else {
            null
        }
        return RouterConfigSnapshot(
            modelName = model,
            firmwareVersion = fw,
            wifiChannel24 = ch24 ?: 6,
            wifiChannel5 = ch5 ?: 36,
            autoChannel24 = ch24 == 0,
            autoChannel5 = ch5 == 0,
            currentDnsPrimary = dhcpDns?.first ?: "192.168.100.1",
            currentDnsSecondary = dhcpDns?.second ?: ""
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
            Regex("""(?:"((?:[^"\\]|\\.)*)"|'((?:[^'\\]|\\.)*)')""").findAll(argList)
                .map { m ->
                    val raw = if (m.groupValues[1].isNotEmpty() || m.value.startsWith("\"")) {
                        m.groupValues[1]
                    } else {
                        m.groupValues[2]
                    }
                    unescapeHuaweiJsHex(raw)
                        .replace("\\\"", "\"")
                        .replace("\\'", "'")
                        .replace("\\\\", "\\")
                        .trim()
                }
                .toList()

        fun extractOntPageToken(html: String): String {
            val patterns = listOf(
                Regex("""id=["']hwonttoken["'][^>]*value=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""value=["']([^"']+)["'][^>]*id=["']hwonttoken["']""", RegexOption.IGNORE_CASE),
                Regex("""id=["']onttoken["'][^>]*value=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""value=["']([^"']+)["'][^>]*id=["']onttoken["']""", RegexOption.IGNORE_CASE),
                Regex("""name=["']onttoken["'][^>]*value=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""value=["']([^"']+)["'][^>]*name=["']onttoken["']""", RegexOption.IGNORE_CASE),
                Regex("""X_HW_Token['"\s:=]+['"]([A-Za-z0-9]{16,})['"]""")
            )
            for (p in patterns) {
                val found = p.find(html)?.groupValues?.getOrNull(1)?.trim()
                if (!found.isNullOrBlank()) return found
            }
            return ""
        }

        /**
         * Returns true when an IOException during a ResetBoard POST matches the typical
         * TCP/TLS abort or reset emitted by Huawei EchoLife ONTs as they start rebooting.
         */
        fun isRebootConnectionDrop(err: Throwable): Boolean =
            err is EOFException ||
                err is SocketException ||
                err is SocketTimeoutException ||
                err is InterruptedIOException ||
                err is ProtocolException ||
                err is SSLException ||
                (err.message?.let { m ->
                    val low = m.lowercase()
                    low.contains("abort") ||
                        low.contains("reset") ||
                        low.contains("broken pipe") ||
                        low.contains("closed") ||
                        low.contains("unexpected end of stream")
                } == true)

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

        data class OntWifiAssocInfo(
            val mac: String,
            val ssid: String,
            val rssiDbm: Int? = null
        )

        data class OntDhcpEntry(
            val mac: String,
            val ip: String,
            val hostname: String
        )

        data class OntWlanEntry(
            val domain: String,
            val index: Int,
            val ssid: String,
            val enabled: Boolean
        )

        data class OntWlanRadio(
            val domain: String,
            val index: Int,
            val band: String = "2.4G",
            val ifName: String = "ath0",
            val ssid: String = "",
            val enabled: Boolean = false,
            val advertised: Boolean = true,
            val deviceNum: String = "32",
            val wmm: String = "1",
            val beaconType: String = "11i",
            val authMode: String = "PSKAuthentication",
            val encModes: String = "AESEncryption",
            val rekey: String = "3600",
            val password: String = ""
        )

        data class OntGuestWifiPageState(
            val hasGuestSupport: Boolean,
            val enabled: Boolean,
            val guestDomain: String,
            val wlanDomain: String,
            val wlanIndex: Int,
            val token: String
        )

        /**
         * Extracts Huawei ONT CGI error code from HTML/JS responses (`ErrCode = "0x1"` / `ErrCode="0x0"`).
         */
        fun extractOntErrCode(rawBody: String): String? {
            if (rawBody.isBlank()) return null
            return Regex("""\bErrCode\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(rawBody)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

        /**
         * Parses Huawei EchoLife ONT `/html/amp/wlaninfo/getassociateddeviceinfo.asp`:
         * `new stAssociatedDevice("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5.AssociatedDevice.1","AA:BB:CC:DD:EE:FF",...,"-48")`
         * Returns normalized MAC -> active SSID + live RSSI (dBm) when present.
         */
        fun parseHuaweiOntAssociatedDetails(rawAsp: String): Map<String, OntWifiAssocInfo> {
            if (rawAsp.isBlank()) return emptyMap()
            val html = unescapeHuaweiJsHex(rawAsp)
            val result = LinkedHashMap<String, OntWifiAssocInfo>()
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
                val rssi = args.drop(2)
                    .mapNotNull { it.toIntOrNull() }
                    .firstOrNull { it in -105..-15 }
                result[mac] = OntWifiAssocInfo(mac = mac, ssid = "SSID-$idx", rssiDbm = rssi)
            }
            return result
        }

        /**
         * Parses Huawei EchoLife ONT `/html/amp/wlaninfo/getassociateddeviceinfo.asp`:
         * Returns a map of normalized uppercase MAC -> active SSID name (`SSID-1`, `SSID-5`, ...).
         */
        fun parseHuaweiOntAssociatedDevices(rawAsp: String): Map<String, String> =
            parseHuaweiOntAssociatedDetails(rawAsp).mapValues { it.value.ssid }

        fun parseHuaweiOntIspWlanIndices(rawAsp: String): Set<Int> {
            if (rawAsp.isBlank()) return emptySet()
            val html = unescapeHuaweiJsHex(rawAsp)
            val ispIndices = HashSet<Int>()
            Regex("""new\s+stIspWlan\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html).forEach { m ->
                val args = extractQuotedJsArgs(m.groupValues[1])
                args.getOrNull(1)?.toIntOrNull()?.let { ispIndices += it }
            }
            return ispIndices
        }

        /**
         * Parses full Huawei EchoLife ONT `WlanBasic.asp` `stWlan(...)` + `stPreSharedKey(...)` definitions
         * so writes can echo back exact radio security fields instead of guessing.
         */
        fun parseHuaweiOntWlanRadios(rawHtml: String): List<OntWlanRadio> {
            if (rawHtml.isBlank()) return emptyList()
            val html = unescapeHuaweiJsHex(rawHtml)
            val idxRegex = Regex("""WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE)
            val keysByDomain = LinkedHashMap<String, String>()
            Regex("""new\s+stPreSharedKey\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html).forEach { m ->
                val args = extractQuotedJsArgs(m.groupValues[1])
                val keyDomain = args.getOrNull(0).orEmpty()
                val keyVal = args.getOrNull(1).orEmpty()
                if (keyDomain.isNotBlank()) {
                    keysByDomain[keyDomain] = keyVal
                }
            }

            val byIndex = LinkedHashMap<Int, OntWlanRadio>()
            Regex("""new\s+stWlan\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html).forEach { call ->
                val args = extractQuotedJsArgs(call.groupValues[1])
                val domain = args.getOrNull(0)?.takeIf { it.contains("WLANConfiguration.", ignoreCase = true) } ?: return@forEach
                val idx = idxRegex.find(domain)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@forEach
                val ifName = args.getOrNull(1).orEmpty().ifBlank { "ath${(idx - 1).coerceAtLeast(0)}" }
                val arg2 = args.getOrNull(2).orEmpty()
                val arg3 = args.getOrNull(3).orEmpty()
                val (ssid, enabled) = when {
                    arg2 == "0" || arg2 == "1" -> arg3 to (arg2 == "1")
                    arg3 == "0" || arg3 == "1" -> arg2 to (arg3 == "1")
                    else -> arg2.ifBlank { arg3 } to true
                }
                val advertised = args.getOrNull(4)?.let { it != "0" } ?: true
                val deviceNum = args.getOrNull(5).orEmpty().ifBlank { "32" }
                val wmm = args.getOrNull(6).orEmpty().ifBlank { "1" }
                val rawBeacon = args.getOrNull(7).orEmpty()
                val beaconType = if (rawBeacon in setOf("11i", "WPA", "WPAand11i")) rawBeacon else "11i"
                val authMode = when (beaconType) {
                    "11i" -> args.getOrNull(15).orEmpty()
                    "WPA" -> args.getOrNull(13).orEmpty()
                    else -> args.getOrNull(17).orEmpty()
                }.ifBlank { "PSKAuthentication" }
                val encModes = when (beaconType) {
                    "11i" -> args.getOrNull(14).orEmpty()
                    "WPA" -> args.getOrNull(12).orEmpty()
                    else -> args.getOrNull(16).orEmpty()
                }.ifBlank { "AESEncryption" }
                val rekey = args.getOrNull(18).orEmpty().ifBlank { "3600" }
                val lowerLayers = args.getOrNull(23).orEmpty()
                val band = when {
                    lowerLayers.endsWith(".2") -> "5G"
                    lowerLayers.endsWith(".1") -> "2.4G"
                    idx >= 5 -> "5G"
                    else -> "2.4G"
                }
                val psk = keysByDomain["$domain.PreSharedKey.1"].orEmpty()
                byIndex[idx] = OntWlanRadio(
                    domain = domain,
                    index = idx,
                    band = band,
                    ifName = ifName,
                    ssid = ssid,
                    enabled = enabled,
                    advertised = advertised,
                    deviceNum = deviceNum,
                    wmm = wmm,
                    beaconType = beaconType,
                    authMode = authMode,
                    encModes = encModes,
                    rekey = rekey,
                    password = psk
                )
            }
            return byIndex.values.sortedBy { it.index }
        }

        /**
         * Parses Huawei EchoLife ONT `wlan_list.asp` / `WlanBasic.asp` `stWlanInfo` / `stWlan` entries.
         */
        fun parseHuaweiOntWlanEntries(rawAsp: String): List<OntWlanEntry> {
            if (rawAsp.isBlank()) return emptyList()
            val html = unescapeHuaweiJsHex(rawAsp)
            val byIndex = LinkedHashMap<Int, OntWlanEntry>()
            val idxRegex = Regex("""WLANConfiguration\.(\d+)""", RegexOption.IGNORE_CASE)
            val calls = Regex("""new\s+stWlan(?:Info|Wifi|Data)?\b\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(html)
            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                val domain = args.firstOrNull { it.contains("WLANConfiguration.", ignoreCase = true) } ?: continue
                val idx = idxRegex.find(domain)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: continue
                // stWlanInfo(domain, name, ssid, enable, ...) or stWlan(domain, name, enable, ssid, ...)
                val arg2 = args.getOrNull(2).orEmpty()
                val arg3 = args.getOrNull(3).orEmpty()
                val (ssid, enabled) = when {
                    arg2 == "0" || arg2 == "1" -> arg3 to (arg2 == "1")
                    arg3 == "0" || arg3 == "1" -> arg2 to (arg3 == "1")
                    else -> arg2.ifBlank { arg3 } to true
                }
                byIndex[idx] = OntWlanEntry(
                    domain = domain,
                    index = idx,
                    ssid = ssid,
                    enabled = enabled
                )
            }
            return byIndex.values.sortedBy { it.index }
        }

        /**
         * Merges full `WlanBasic.asp` radio details with `wlan_list.asp` entries so a partial
         * `WlanBasic.asp?2G` response never hides an active secondary/guest SSID.
         */
        fun mergeOntWlanRadios(wlanBasicHtml: String, wlanListHtml: String): List<OntWlanRadio> {
            val merged = LinkedHashMap<Int, OntWlanRadio>()
            parseHuaweiOntWlanRadios(wlanBasicHtml).forEach { merged[it.index] = it }
            val fallbackEntries = parseHuaweiOntWlanEntries(wlanListHtml) +
                parseHuaweiOntWlanEntries(wlanBasicHtml)
            for (e in fallbackEntries) {
                if (e.index !in merged) {
                    merged[e.index] = OntWlanRadio(
                        domain = e.domain,
                        index = e.index,
                        band = if (e.index >= 5) "5G" else "2.4G",
                        ifName = "ath${(e.index - 1).coerceAtLeast(0)}",
                        ssid = e.ssid,
                        enabled = e.enabled
                    )
                }
            }
            return merged.values.sortedBy { it.index }
        }

        /**
         * Parses the configured 2.4 GHz Wi-Fi channel (1..13) from Huawei EchoLife ONT
         * `WlanAdvance.asp?2G` / `WlanAdvance.asp`.
         * Reads the JS constructor parameter index (`function stWlan...(..., Channel, ...)`)
         * when present so it adapts cleanly across HG8145V5 / HG8245H firmware revisions.
         */
        fun parseHuaweiOntWifiChannel24(rawHtml: String): Int? {
            if (rawHtml.isBlank()) return null
            val html = unescapeHuaweiJsHex(rawHtml)

            // 1. Inspect JS constructor signature(s) like:
            //    function stWlan(domain, name, enable, ..., Channel, AutoChannelEnable, ...)
            //    function stWlanAdv(domain, ..., Channel, ...)
            val fnRegex = Regex("""function\s+(stWlan[A-Za-z0-9_]*)\s*\(([^)]+)\)""", RegexOption.IGNORE_CASE)
            for (fn in fnRegex.findAll(html)) {
                val fnName = fn.groupValues[1]
                val params = fn.groupValues[2].split(",").map { it.trim() }
                val chIdx = params.indexOfFirst {
                    it.equals("Channel", ignoreCase = true) ||
                        it.equals("X_HW_CurrentChannel", ignoreCase = true)
                }
                if (chIdx < 0) continue
                val callRegex = Regex("""new\s+${Regex.escape(fnName)}\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE)
                val calls = callRegex.findAll(html).toList()
                // Prefer WLANConfiguration.1 (2.4 GHz primary) before falling back to first matching 2.4G slot
                val preferred = calls.firstOrNull { c ->
                    val args = extractQuotedJsArgs(c.groupValues[1])
                    args.firstOrNull()?.contains("WLANConfiguration.1", ignoreCase = true) == true
                } ?: calls.firstOrNull { c ->
                    val args = extractQuotedJsArgs(c.groupValues[1])
                    val dom = args.firstOrNull().orEmpty()
                    dom.contains("WLANConfiguration.", ignoreCase = true) &&
                        !dom.contains("WLANConfiguration.5", ignoreCase = true)
                }
                val args = preferred?.let { extractQuotedJsArgs(it.groupValues[1]) }.orEmpty()
                val ch = args.getOrNull(chIdx)?.toIntOrNull()
                if (ch != null && ch in 1..13) return ch
            }

            // 2. Fallback: explicit JS / JSON key assignments (e.g. Channel = '11' or "Channel": 1)
            Regex("""(?<![A-Za-z0-9_])Channel\s*[:=]\s*['"]?(\d{1,2})['"]?""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .firstOrNull { it in 1..13 }
                ?.let { return it }

            Regex("""X_HW_CurrentChannel\s*[:=]\s*['"]?(\d{1,2})['"]?""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .firstOrNull { it in 1..13 }
                ?.let { return it }

            return null
        }

        /**
         * Parses the configured 5 GHz Wi-Fi channel (36..165, or 0 for Auto) from Huawei EchoLife
         * ONT `WlanAdvance.asp?5G` / `WlanAdvance.asp`.
         * Reads the JS constructor parameter index when present so it adapts across ONT firmware builds.
         */
        fun parseHuaweiOntWifiChannel5(rawHtml: String): Int? {
            if (rawHtml.isBlank()) return null
            val html = unescapeHuaweiJsHex(rawHtml)

            val fnRegex = Regex("""function\s+(stWlan[A-Za-z0-9_]*)\s*\(([^)]+)\)""", RegexOption.IGNORE_CASE)
            for (fn in fnRegex.findAll(html)) {
                val fnName = fn.groupValues[1]
                val params = fn.groupValues[2].split(",").map { it.trim() }
                val chIdx = params.indexOfFirst {
                    it.equals("Channel", ignoreCase = true) ||
                        it.equals("X_HW_CurrentChannel", ignoreCase = true)
                }
                val autoIdx = params.indexOfFirst { it.equals("AutoChannelEnable", ignoreCase = true) }
                if (chIdx < 0) continue
                val callRegex = Regex("""new\s+${Regex.escape(fnName)}\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE)
                val calls = callRegex.findAll(html).toList()
                val preferred = calls.firstOrNull { c ->
                    val args = extractQuotedJsArgs(c.groupValues[1])
                    args.firstOrNull()?.contains("WLANConfiguration.5", ignoreCase = true) == true
                } ?: calls.firstOrNull { c ->
                    val args = extractQuotedJsArgs(c.groupValues[1])
                    val dom = args.firstOrNull().orEmpty()
                    Regex("""WLANConfiguration\.[5-8]""", RegexOption.IGNORE_CASE).containsMatchIn(dom)
                }
                val args = preferred?.let { extractQuotedJsArgs(it.groupValues[1]) }.orEmpty()
                if (autoIdx >= 0 && args.getOrNull(autoIdx) == "1") return 0
                val ch = args.getOrNull(chIdx)?.toIntOrNull()
                if (ch == 0 || (ch != null && ch in 36..165)) return ch
            }

            Regex("""(?<![A-Za-z0-9_])Channel\s*[:=]\s*['"]?(\d{1,3})['"]?""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .firstOrNull { it in 36..165 }
                ?.let { return it }

            Regex("""X_HW_CurrentChannel\s*[:=]\s*['"]?(\d{1,3})['"]?""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .firstOrNull { it in 36..165 }
                ?.let { return it }

            return null
        }

        /**
         * Parses primary & secondary DNS server IPs from Huawei EchoLife ONT `dhcp2.asp` / `dhcp.asp`.
         * Handles JS hex-escaped strings (`\x2e`, `\x2c`), `DNSServers` / `X_HW_DNSList`,
         * `dnsMainPri`/`dnsMainSec` form inputs, and `stDhcp` constructor arrays.
         */
        fun parseHuaweiOntDhcpDns(rawHtml: String): Pair<String, String>? {
            if (rawHtml.isBlank()) return null
            val html = unescapeHuaweiJsHex(rawHtml)
            val ipv4 = """\d{1,3}(?:\.\d{1,3}){3}"""

            fun splitPair(raw: String): Pair<String, String>? {
                val ips = raw.split(',', ';', ' ')
                    .map { it.trim() }
                    .filter { it.matches(Regex("^$ipv4$")) && it != "0.0.0.0" }
                if (ips.isEmpty()) return null
                return ips[0] to ips.getOrElse(1) { "" }
            }

            // 0. Real Huawei EchoLife ONT `dhcpmainst(...)` constructor used on `dhcp2.asp`
            //    where column `MainDNS` (typically index 16) holds `X_HW_DNSList` (`"8.8.8.8,8.8.4.4"`).
            val mainDnsIdx = Regex("""function\s+dhcpmainst\s*\(([^)]+)\)""", RegexOption.IGNORE_CASE)
                .find(html)
                ?.groupValues?.getOrNull(1)
                ?.split(",")
                ?.map { it.trim() }
                ?.indexOfFirst {
                    it.equals("MainDNS", ignoreCase = true) ||
                        it.equals("DNSServers", ignoreCase = true) ||
                        it.equals("X_HW_DNSList", ignoreCase = true)
                }
                ?.takeIf { it >= 0 }
                ?: 16
            Regex("""new\s+dhcpmainst\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .forEach { call ->
                    val args = extractQuotedJsArgs(call.groupValues[1])
                    val rawDns = args.getOrNull(mainDnsIdx).orEmpty()
                    splitPair(rawDns)?.let { return it }
                }

            // 1. Named JS assignment (`DNSServers`, `X_HW_DNSList`, `X_HW_DnsServer`)
            Regex(
                """(?:DNSServers|X_HW_DNSList|X_HW_DnsServer)\s*["']?\s*[:=]\s*["']($ipv4(?:\s*,\s*$ipv4)?)["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)?.let { raw ->
                splitPair(raw)?.let { return it }
            }

            // 2. HTML input fields (`dnsMainPri` / `dnsMainSec`)
            val pri = Regex(
                """(?:id|name)=["'](?:dnsMainPri|MainPriDNS|PriDNS)["'][^>]*value=["']($ipv4)["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)?.takeIf { it != "0.0.0.0" }
            if (pri != null) {
                val sec = Regex(
                    """(?:id|name)=["'](?:dnsMainSec|MainSecDNS|SecDNS)["'][^>]*value=["']($ipv4)["']""",
                    RegexOption.IGNORE_CASE
                ).find(html)?.groupValues?.getOrNull(1)?.takeIf { it != "0.0.0.0" }.orEmpty()
                return pri to sec
            }

            // 3. `stDhcp` / `MainDhcpRange` comma-separated DNS pair
            Regex("""(?:stDhcp|MainDhcpRange)[^;]*?["']($ipv4\s*,\s*$ipv4)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.let { raw ->
                    splitPair(raw)?.let { return it }
                }

            return null
        }

        /**
         * Parses Huawei EchoLife ONT `WlanGuestWifi.asp` / `simplewificfg.asp` state.
         */
        fun parseHuaweiOntGuestWifiPage(rawHtml: String): OntGuestWifiPageState {
            if (rawHtml.isBlank()) {
                return OntGuestWifiPageState(false, false, "", "", 2, "")
            }
            val html = unescapeHuaweiJsHex(rawHtml)
            val hasGuest = html.contains("GuestWifi", ignoreCase = true) ||
                html.contains("X_HW_GuestWifi", ignoreCase = true)
            if (!hasGuest) {
                return OntGuestWifiPageState(false, false, "", "", 2, "")
            }
            val guestCall = Regex("""new\s+stGuestWifi\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).find(html)
            val guestArgs = guestCall?.let { extractQuotedJsArgs(it.groupValues[1]) }.orEmpty()
            val guestDomain = guestArgs.firstOrNull { it.contains("X_HW_GuestWifi", ignoreCase = true) }
                ?: Regex("""(InternetGatewayDevice\.LANDevice\.1\.X_HW_GuestWifi\.\d+)""").find(html)?.groupValues?.getOrNull(1)
                ?: ""
            val wlanIdx = guestArgs.drop(1)
                .mapNotNull { it.toIntOrNull() }
                .firstOrNull { it in 2..8 }
                ?: Regex("""WLANConfiguration\.([2-8])""").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: 2
            val wlanDomain = "InternetGatewayDevice.LANDevice.1.WLANConfiguration.$wlanIdx"
            val enabled = guestArgs.drop(1).any { it == "1" } ||
                Regex("""\bvar\s+GuestWifiEnable\s*=\s*['"]?1['"]?""", RegexOption.IGNORE_CASE).containsMatchIn(html)
            return OntGuestWifiPageState(
                hasGuestSupport = true,
                enabled = enabled,
                guestDomain = guestDomain,
                wlanDomain = wlanDomain,
                wlanIndex = wlanIdx,
                token = extractOntPageToken(html)
            )
        }

        /**
         * Parses Huawei EchoLife ONT `/html/amp/common/wlan_list.asp` (`stWlanInfo` / `stWlan`)
         * while excluding ISP-owned hotspot SSIDs (`stIspWlan`).
         */
        fun parseHuaweiOntWlanListSsids(rawAsp: String): List<String> {
            if (rawAsp.isBlank()) return emptyList()
            val ispIndices = parseHuaweiOntIspWlanIndices(rawAsp)
            return parseHuaweiOntWlanEntries(rawAsp)
                .map { it.index }
                .filter { it !in ispIndices }
                .distinct()
                .sorted()
                .map { "SSID-$it" }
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
         * Parses Huawei EchoLife ONT `GetLanUserDhcpInfo.asp` JS output into full MAC + IP + Hostname records:
         * `new DHCPInfo(Domain, Name, IpAddr, MacAddr, RemainTime, DevType, ...)`
         */
        fun parseHuaweiOntDhcpEntries(rawAsp: String): List<OntDhcpEntry> {
            if (rawAsp.isBlank()) return emptyList()
            val entries = mutableListOf<OntDhcpEntry>()
            val calls = Regex("""new\s+DHCPInfo\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(rawAsp)
            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                if (args.size < 4) continue
                val mac = args.getOrNull(3)?.let { DeviceDeduplicator.normalizeMac(it) }?.takeIf { MAC_REGEX.matches(it) }
                    ?: args.firstOrNull { MAC_REGEX.matches(DeviceDeduplicator.normalizeMac(it)) }?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?: continue
                val ip = args.getOrNull(2)?.takeIf { IPV4_REGEX.matches(it) }
                    ?: args.firstOrNull { IPV4_REGEX.matches(it) }
                    ?: ""
                val rawName = args.getOrNull(1)?.trim().orEmpty()
                val name = if (LanNameResolver.isMeaningfulHostname(rawName)) rawName else ""
                entries += OntDhcpEntry(mac = mac, ip = ip, hostname = name)
            }
            return entries
        }

        /**
         * Parses Huawei EchoLife ONT `GetLanUserDhcpInfo.asp` JS output:
         * `new DHCPInfo(Domain, Name, IpAddr, MacAddr, RemainTime, DevType, ...)`
         * Returns a map of normalized uppercase MAC -> meaningful DHCP hostname.
         */
        fun parseHuaweiOntDhcpHostnames(rawAsp: String): Map<String, String> =
            parseHuaweiOntDhcpEntries(rawAsp)
                .filter { it.hostname.isNotBlank() }
                .associate { it.mac to it.hostname }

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
            val rx = listOf("X_HW_TotalBytesReceived", "TotalBytesReceived", "BytesReceived", "RxBytes", "RecvBytes")
                .firstNotNullOfOrNull { key ->
                    Regex("""$key["']?\s*[:=]\s*["']?(\d+)""", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()
                } ?: 0L
            val tx = listOf("X_HW_TotalBytesSent", "TotalBytesSent", "BytesSent", "TxBytes", "SendBytes")
                .firstNotNullOfOrNull { key ->
                    Regex("""$key["']?\s*[:=]\s*["']?(\d+)""", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()
                } ?: 0L
            if (rx > 0L || tx > 0L) return rx to tx
            return parseHuaweiOntInterfaceStats(text)
        }

        /**
         * Parses cumulative interface RX/TX byte counters from Huawei EchoLife ONT ASP pages
         * such as `ethinfo.asp`, `wlaninfo.asp`, `wanstatistics.asp`, and `ponstatistics.asp`.
         *
         * Dynamically inspects JS `function <Ctor>(param0, param1, ...)` signatures inside the
         * ASP page to locate exact byte-counter argument indices across any Huawei firmware version,
         * and sums across all reported interfaces.
         */
        fun parseHuaweiOntInterfaceStats(rawAsp: String): Pair<Long, Long> {
            if (rawAsp.isBlank()) return 0L to 0L
            val text = unescapeHuaweiJsHex(rawAsp)

            fun isRxByteParam(name: String): Boolean {
                val p = name.trim().lowercase()
                return p.contains("byte") && (p.contains("rx") || p.contains("recv") || p.contains("receiv") || p.contains("down"))
            }

            fun isTxByteParam(name: String): Boolean {
                val p = name.trim().lowercase()
                return p.contains("byte") && (p.contains("tx") || p.contains("send") || p.contains("sent") || p.contains("up"))
            }

            // 1. Dynamic constructor-signature inspection (works across all Huawei ONT firmware revisions)
            val ctorDefs = Regex("""function\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""").findAll(text)
            var totalRx = 0L
            var totalTx = 0L
            var matchedDynamic = false

            for (def in ctorDefs) {
                val ctorName = def.groupValues[1]
                val params = def.groupValues[2].split(",").map { it.trim() }
                val rxIdx = params.indexOfFirst { isRxByteParam(it) }
                val txIdx = params.indexOfFirst { isTxByteParam(it) }
                if (rxIdx < 0 && txIdx < 0) continue

                val callRegex = Regex("""new\s+${Regex.escape(ctorName)}\s*\(([^)]*)\)""")
                for (call in callRegex.findAll(text)) {
                    val args = extractQuotedJsArgs(call.groupValues[1])
                    val rxVal = if (rxIdx >= 0) args.getOrNull(rxIdx)?.toLongOrNull() ?: 0L else 0L
                    val txVal = if (txIdx >= 0) args.getOrNull(txIdx)?.toLongOrNull() ?: 0L else 0L
                    if (rxVal > 0L || txVal > 0L) {
                        totalRx += rxVal
                        totalTx += txVal
                        matchedDynamic = true
                    }
                }
            }
            if (matchedDynamic) return totalRx to totalTx

            // 2. Fallback for raw ASP responses without inline `function` declarations
            // stPacketInfo(domain, totalBytesSent, totalPacketsSent, totalBytesReceived, totalPacketsReceived)
            for (call in Regex("""new\s+stPacketInfo\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(text)) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                val txVal = args.getOrNull(1)?.toLongOrNull() ?: 0L
                val rxVal = args.getOrNull(3)?.toLongOrNull() ?: 0L
                if (rxVal > 0L || txVal > 0L) {
                    totalRx += rxVal
                    totalTx += txVal
                }
            }
            if (totalRx > 0L || totalTx > 0L) return totalRx to totalTx

            // stStats / stEthStats / UserEthInfos(domain, rxBytes, rxPackets, ..., txBytes, txPackets)
            for (call in Regex("""new\s+(?:stStats|stEthStats|stUserEthInfo|UserEthInfos)\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(text)) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                val rxVal = args.getOrNull(1)?.toLongOrNull() ?: 0L
                val txVal = args.getOrNull(3)?.toLongOrNull() ?: 0L
                if (rxVal > 0L || txVal > 0L) {
                    totalRx += rxVal
                    totalTx += txVal
                }
            }
            return totalRx to totalTx
        }

        private fun extractJsonString(json: String, key: String): String? =
            Regex(""""$key"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.getOrNull(1)

        private fun extractJsonNumber(json: String, key: String): Double? =
            Regex(""""$key"\s*:\s*([0-9.]+)""").find(json)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

        private fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray())
                .joinToString("") { "%02x".format(it) }

        const val ONT_QOS_PAGE = "html/bbsp/qosconfig/qosconfig.asp"
        const val ONT_QOS_POLICER_PATH = "InternetGatewayDevice.QueueManagement.Policer"
        const val ONT_QOS_CLASS_PATH = "InternetGatewayDevice.QueueManagement.Classification"
        const val ONT_QOS_CLASS_PREFIX = "InternetGatewayDevice.QueueManagement.Classification."
        const val MAX_OWNED_ONT_QOS_RULES = 4

        data class HuaweiOntPolicer(
            val id: String,
            val domain: String,
            val peakRateBps: Long,
            val enabled: Boolean
        )

        data class HuaweiOntQosRule(
            val domain: String,
            val policerId: String,
            val srcMac: String,
            val destMac: String
        )

        data class HuaweiOntQosSnapshot(
            val schemaRecognized: Boolean,
            val noGlobalCeiling: Boolean,
            val qosEnabled: Boolean,
            val upKbps: Long,
            val downKbps: Long,
            val policers: List<HuaweiOntPolicer>,
            val rules: List<HuaweiOntQosRule>
        )

        fun parseOntQosPage(html: String): HuaweiOntQosSnapshot {
            if (html.isBlank()) {
                return HuaweiOntQosSnapshot(false, false, false, 0L, 0L, emptyList(), emptyList())
            }
            val noCeiling = Regex("""QosBandLimitFlag\s*=\s*['"]?1['"]?""").containsMatchIn(html)
            val enableCall = Regex("""new\s+QosSmartEnableInfo\s*\(([^)]*)\)""")
                .find(html)?.groupValues?.getOrNull(1)
            val enableArgs = if (enableCall != null) extractQuotedJsArgs(enableCall) else emptyList()
            val enableFlag = enableArgs.getOrNull(1)?.trim().orEmpty()
            val schemaRecognized = enableFlag == "0" || enableFlag == "1" ||
                html.contains("QosSmartItem") || html.contains("QosSmartRateItem")
            val qosEnabled = enableFlag == "1" || (noCeiling && enableFlag.isBlank() && html.contains("QosSmartItem"))
            val upKbps = enableArgs.getOrNull(2)?.toLongOrNull() ?: 0L
            val downKbps = enableArgs.getOrNull(3)?.toLongOrNull() ?: 0L

            val policers = Regex("""new\s+QosSmartRateItem\s*\(([^)]*)\)""")
                .findAll(html)
                .mapNotNull { m ->
                    val a = extractQuotedJsArgs(m.groupValues[1])
                    val domain = a.getOrNull(0)?.trim().orEmpty()
                    if (domain.isBlank() || a.size < 4) return@mapNotNull null
                    HuaweiOntPolicer(
                        id = domain.substringAfterLast('.'),
                        domain = domain,
                        peakRateBps = a.getOrNull(2)?.toDoubleOrNull()?.toLong() ?: 0L,
                        enabled = a.getOrNull(3)?.trim() == "1"
                    )
                }.toList()

            val rules = Regex("""new\s+QosSmartItem\s*\(([^)]*)\)""")
                .findAll(html)
                .mapNotNull { m ->
                    val a = extractQuotedJsArgs(m.groupValues[1])
                    val domain = a.getOrNull(0)?.trim().orEmpty()
                    if (domain.isBlank() || a.size < 19) return@mapNotNull null
                    HuaweiOntQosRule(
                        domain = domain,
                        policerId = a.getOrNull(16)?.trim().orEmpty(),
                        srcMac = a.getOrNull(17)?.trim()?.uppercase().orEmpty(),
                        destMac = a.getOrNull(18)?.trim()?.uppercase().orEmpty()
                    )
                }.toList()

            return HuaweiOntQosSnapshot(
                schemaRecognized = schemaRecognized,
                noGlobalCeiling = noCeiling,
                qosEnabled = qosEnabled,
                upKbps = upKbps,
                downKbps = downKbps,
                policers = policers,
                rules = rules
            )
        }

        fun evaluateOntQosProbe(snapshot: HuaweiOntQosSnapshot): RouterQosProbeResult {
            if (!snapshot.schemaRecognized) {
                return RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    diagCode = "unrecognized_schema",
                    messageEn = "QoS page format was not recognized on this firmware — refusing writes to keep firmware safe.",
                    messageAr = "تنسيق صفحة QoS غير معروف على هذا الفيرموير — تم منع أي تعديل لحماية الراوتر."
                )
            }
            val activeRules = snapshot.rules.filter { (it.policerId.toIntOrNull() ?: -1) >= 0 }
            if (!snapshot.qosEnabled && activeRules.isNotEmpty()) {
                return RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    qosCurrentlyEnabled = false,
                    hasExistingUserRules = true,
                    hasGlobalBandwidthCeiling = !snapshot.noGlobalCeiling,
                    existingRulesCount = activeRules.size,
                    diagCode = "sleeping_limit",
                    messageEn = "QoS is currently OFF but holds ${activeRules.size} old rule(s). Refusing to enable it so those devices are not slowed down.",
                    messageAr = "الـ QoS مطفي حالياً لكنه يحتوي على ${activeRules.size} قاعدة قديمة. تم منع تفعيله لحماية الأجهزة الأخرى."
                )
            }
            if (!snapshot.qosEnabled && !snapshot.noGlobalCeiling) {
                return RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    qosCurrentlyEnabled = false,
                    hasExistingUserRules = false,
                    hasGlobalBandwidthCeiling = true,
                    existingRulesCount = 0,
                    diagCode = "global_qos_off",
                    messageEn = "Global QoS is OFF on this router. RouterControl will NOT force-enable global bandwidth limits — enable QoS manually in the router WebUI first, or stay in safe monitoring mode.",
                    messageAr = "الـ QoS العام مطفي على الراوتر. التطبيق لن يجبر تفعيل سقف سرعة عام — فعّل QoS يدوياً من صفحة الراوتر أولاً أو استمر في وضع المراقبة الآمن."
                )
            }
            return RouterQosProbeResult(
                supported = true,
                enforcementLevel = QosEnforcementLevel.POLICER_LIMIT,
                readOnlySafe = true,
                qosCurrentlyEnabled = snapshot.qosEnabled,
                hasExistingUserRules = activeRules.isNotEmpty(),
                hasGlobalBandwidthCeiling = !snapshot.noGlobalCeiling,
                existingRulesCount = activeRules.size,
                diagCode = "ok",
                messageEn = "Compatible Huawei ONT QoS detected (${activeRules.size} existing rule(s)). Writes stay OFF until you enable them.",
                messageAr = "تم اكتشاف دعم QoS متوافق على راوتر Huawei ONT (${activeRules.size} قاعدة حالية). التعديل يظل موقوفاً حتى تفعّله بنفسك."
            )
        }

        fun selectHuaweiCapTargets(
            mode: SmartModeType,
            priorityMac: String?,
            otherDeviceMacs: List<String>,
            excludedMacs: Set<String>,
            maxRules: Int = MAX_OWNED_ONT_QOS_RULES
        ): List<String> {
            if (mode == SmartModeType.NORMAL || maxRules <= 0) return emptyList()
            val excluded = excludedMacs.map { DeviceDeduplicator.normalizeMac(it).uppercase() }.toSet()
            val priority = priorityMac?.takeIf { it.isNotBlank() }
                ?.let { DeviceDeduplicator.normalizeMac(it).uppercase() }
            return otherDeviceMacs
                .map { DeviceDeduplicator.normalizeMac(it).uppercase() }
                .filter { it.matches(Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")) }
                .filter { it != priority && it !in excluded }
                .distinct()
                .take(maxRules)
        }

        fun isOntQosWriteAccepted(statusCode: Int, body: String): Boolean {
            if (statusCode !in 200..302) return false
            if (body.contains("login.cgi", ignoreCase = true) || body.contains("txt_Password", ignoreCase = true)) {
                return false
            }
            val errMatch = Regex("""ErrCode\s*=\s*['"]?(0x[0-9a-fA-F]+|\d+)['"]?""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)
            if (errMatch != null) {
                val parsed = if (errMatch.startsWith("0x", ignoreCase = true)) {
                    errMatch.substring(2).toLongOrNull(16)
                } else {
                    errMatch.toLongOrNull()
                }
                return parsed == 0L
            }
            return true
        }
    }
}
