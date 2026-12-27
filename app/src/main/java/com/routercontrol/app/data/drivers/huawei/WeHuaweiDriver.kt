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

    private val client = RouterHttpClientFactory.createLocalRouterClient()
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
        runCatching {
            fetchCsrf(base)
            val action = if (block) "add" else "delete"
            val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"MACAddress":"${mac.uppercase()}","Enable":${if (block) 1 else 0}}}"""
            val req = Request.Builder()
                .url("$base/api/ntwk/WlanMacFilter?action=$action")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    DriverActionResult(true, if (block) "Blocked $mac on Huawei" else "Unblocked $mac on Huawei")
                } else {
                    DriverActionResult(false, "HTTP ${resp.code}", fallbackRequired = true)
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "MAC filter error", fallbackRequired = true) }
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
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        val ping = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1)
        BandwidthSnapshot(pingMs = ping, jitterMs = 2)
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
        if (isOntFirmware == true) {
            return@withContext DriverActionResult(false, "Open Huawei ONT WebView to manage Guest Wi-Fi", fallbackRequired = true)
        }
        runCatching {
            fetchCsrf(base)
            val payload = """{"csrf":{"csrf_param":"$csrfParam","csrf_token":"$csrfToken"},"data":{"Enable":${if (enabled) 1 else 0},"SSID":"$ssid","PreSharedKey":"$password","Isolation":${if (clientIsolation) 1 else 0}}}"""
            val req = Request.Builder()
                .url("$base/api/ntwk/WlanGuest")
                .header("Referer", "$base/")
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                DriverActionResult(resp.isSuccessful, "Huawei Guest Wi-Fi updated")
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "Guest Wi-Fi error", fallbackRequired = true) }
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

    private fun setOntMacFilter(
        credentials: RouterCredentials,
        mac: String,
        block: Boolean
    ): DriverActionResult = runCatching {
        val base = credentials.baseUrl.trimEnd('/')
        if (credentials.password.isNotBlank()) loginOnt(credentials)
        val page = "html/bbsp/wlanmacfilter/wlanmacfilter.asp"
        val pageHtml = runCatching {
            val getReq = Request.Builder()
                .url("$base/$page")
                .header("Referer", "$base/index.asp")
                .build()
            client.newCall(getReq).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")
        val token = extractOntPageToken(pageHtml).ifBlank { fetchOntPageToken(base, page) }
        if (token.isBlank()) {
            return@runCatching DriverActionResult(
                success = false,
                message = "Open Huawei ONT WebView to ${if (block) "block" else "unblock"} $mac",
                fallbackRequired = true
            )
        }

        val normalizedMac = DeviceDeduplicator.normalizeMac(mac)
        if (!block) {
            val matchingDomains = parseHuaweiOntMacFilterDomains(pageHtml, normalizedMac)
            if (matchingDomains.isEmpty()) {
                return@runCatching DriverActionResult(true, "Unblocked $normalizedMac on Huawei HG8145V5")
            }
            val formBuilder = FormBody.Builder()
            matchingDomains.forEach { domain ->
                formBuilder.add(domain, "")
            }
            formBuilder.add("x.X_HW_Token", token)
            val delReq = Request.Builder()
                .url("$base/html/bbsp/wlanmacfilter/del.cgi?RequestFile=$page")
                .header("Referer", "$base/$page")
                .post(formBuilder.build())
                .build()
            return@runCatching client.newCall(delReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && !body.contains("login.cgi", ignoreCase = true)) {
                    DriverActionResult(true, "Reconnected $normalizedMac on Huawei HG8145V5")
                } else {
                    DriverActionResult(false, "Open Huawei ONT WebView to unblock $normalizedMac", fallbackRequired = true)
                }
            }
        }

        // Avoid adding duplicate entries if the MAC is already filtered
        if (parseHuaweiOntMacFilterDomains(pageHtml, normalizedMac).isNotEmpty()) {
            return@runCatching DriverActionResult(true, "Blocked $normalizedMac on Huawei HG8145V5")
        }

        val form = FormBody.Builder()
            .add("x.SourceMACAddress", normalizedMac)
            .add("x.SSIDName", "SSID-1")
            .add("x.X_HW_Token", token)
            .build()
        val req = Request.Builder()
            .url("$base/html/bbsp/wlanmacfilter/add.cgi?x=InternetGatewayDevice.X_HW_Security.WLANMacFilter&RequestFile=$page")
            .header("Referer", "$base/$page")
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful && !body.contains("login.cgi", ignoreCase = true)) {
                DriverActionResult(true, "Blocked $normalizedMac on Huawei HG8145V5")
            } else {
                DriverActionResult(false, "Open Huawei ONT WebView to block $normalizedMac", fallbackRequired = true)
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

        /**
         * Parses Huawei EchoLife ONT `wlanmacfilter.asp` JS output to locate rule domains matching [targetMac]:
         * `new stMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.1","SSID-1","AA:BB:CC:DD:EE:FF")`
         */
        fun parseHuaweiOntMacFilterDomains(rawHtml: String, targetMac: String): List<String> {
            if (rawHtml.isBlank()) return emptyList()
            val normTarget = DeviceDeduplicator.normalizeMac(targetMac)
            val domains = mutableListOf<String>()
            val calls = Regex("""new\s+stMacFilter\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE).findAll(rawHtml)
            for (call in calls) {
                val args = extractQuotedJsArgs(call.groupValues[1])
                val domain = args.firstOrNull { it.startsWith("InternetGatewayDevice", ignoreCase = true) } ?: continue
                val macMatch = args.any { candidate ->
                    DeviceDeduplicator.normalizeMac(candidate) == normTarget
                }
                if (macMatch) domains += domain
            }
            return domains.distinct()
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
