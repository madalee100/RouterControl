/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 *
 * ZTE Lua XML endpoint mappings & signed Check-header reboot flow adapted from
 * GPL-3.0 open-source reference https://github.com/juacas/zte_tracker
 * (covering ZXHN H188A V6.0, H288A, H168A, H168N V3.5, H169A, H2640, H3600P, H3640, H388X).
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
import com.routercontrol.app.domain.model.RouterWifiSettings
import com.routercontrol.app.domain.model.SmartModeApplyConfig
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.VdslLineStats
import com.routercontrol.app.domain.model.WifiRadioInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.net.ssl.SSLException

/**
 * Driver for WE / Telecom Egypt & ISP ZTE VDSL/Fiber Lua XML Gateways:
 * ZXHN H188A V6.0 (V6.0.10P2_TE / V6.0.10P3N3_TE), ZXHN H168N (V3.1 / V3.5),
 * ZXHN H288A, H168A, H169A, H2640, H3600P, H3640, H388X, ZXHN H108N.
 *
 * Uses strictly authenticated user-supplied credentials via the standard
 * ZTE `login_entry` (`sess_token`) + `login_token` + SHA-256 challenge flow.
 */
class WeZteDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private val client = RouterHttpClientFactory.createLocalRouterClient()
    @Volatile
    private var sessionToken: String = ""
    private val guidCounter = AtomicInteger(1)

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
                    body.contains("h3640") || body.contains("h388x") || body.contains("h2640") ||
                    body.contains("f660") || body.contains("f670") || body.contains("zte") ||
                    body.contains("login_entry") || body.contains("getpage.gch") ||
                    body.contains("template.gch") || body.contains("frm_username") ||
                    body.contains("_sessiontoken") || body.contains("common_page/login") ||
                    server.contains("mini web server") || server.contains("zte")
            }
        }.getOrDefault(false)
        if (rootMatched) return@withContext true

        // Secondary definitive ZTE Lua firmware probe (H188A V6.0 / H168N V3.5 / H288A)
        runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/?_type=loginData&_tag=login_token&_=${nextGuid()}")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()
            ).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                resp.isSuccessful && body.contains("<ajax_response_xml_root>", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            // Warm up session cookies (_TESTCOOKIESUPPORT / SID) used by H188A V6.0 / H288A
            runCatching {
                client.newCall(Request.Builder().url("$base/").build()).execute().close()
            }

            // Step 1: Fetch pre-login sess_token (required on ZXHN H188A V6.0 / H288A / H168A / F6600P)
            val preLogin = fetchLoginEntryJson(base)
            if (preLogin.lockingTime > 0) {
                return@runCatching DriverActionResult(
                    false,
                    "ZTE router is locked for ${preLogin.lockingTime}s due to failed attempts"
                )
            }
            val preSessToken = preLogin.sessToken

            // Step 2: Fetch numeric challenge login_token
            val tokenResp = client.newCall(
                Request.Builder()
                    .url("$base/?_type=loginData&_tag=login_token&_=${nextGuid()}")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()
            ).execute().use { it.body?.string().orEmpty() }

            val loginToken = Regex("""<ajax_response_xml_root>([^<]+)</ajax_response_xml_root>""")
                .find(tokenResp)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (loginToken.isBlank()) {
                return@runCatching DriverActionResult(false, "ZTE login token unavailable")
            }

            // Step 3: Challenge-response login POST with _sessionTOKEN
            val passDigest = sha256Hex(credentials.password + loginToken)
            val formBuilder = FormBody.Builder()
                .add("action", "login")
                .add("Username", credentials.username)
                .add("Password", passDigest)
            if (preSessToken.isNotBlank()) {
                formBuilder.add("_sessionTOKEN", preSessToken)
            }

            val req = Request.Builder()
                .url("$base/?_type=loginData&_tag=login_entry")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(formBuilder.build())
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val info = parseLoginEntryJson(body)
                if (info.sessToken.isNotBlank()) {
                    sessionToken = info.sessToken
                } else {
                    extractSessionToken(body)?.let { sessionToken = it }
                }

                if (info.lockingTime > 0) {
                    return@use DriverActionResult(
                        false,
                        "ZTE router locked for ${info.lockingTime}s (too many attempts)"
                    )
                }
                if (info.lockingTime == -1) {
                    return@use DriverActionResult(
                        false,
                        info.loginErrMsg.ifBlank { "ZTE router rejected login (locked)" }
                    )
                }
                val hasErrMsg = info.loginErrMsg.isNotBlank() &&
                    !info.loginErrMsg.equals("null", ignoreCase = true)
                if (hasErrMsg && !info.loginErrMsg.contains("success", ignoreCase = true)) {
                    return@use DriverActionResult(false, "ZTE login failed: ${info.loginErrMsg}")
                }
                if (!resp.isSuccessful || body.contains("login_error", ignoreCase = true)) {
                    return@use DriverActionResult(false, "ZTE authentication failed (HTTP ${resp.code})")
                }

                if (info.needRefresh) {
                    runCatching {
                        client.newCall(Request.Builder().url("$base/").build()).execute().close()
                    }
                }
                // Warm up token context on H188A V6.0 / H288A
                refreshSessionToken(base, "homePage&Menu3Location=0")
                DriverActionResult(true, "Logged in to ZTE ZXHN router")
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "ZTE login failed") }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        ensureLoggedIn(credentials, base)

        val collected = mutableListOf<ClientDevice>()

        // H188A V6.0 / H288A / H168A require localNetStatus view before serving accessdev_* tags
        val wlanTags = listOf(
            "accessdev_ssiddev_lua.lua",
            "wlan_client_stat_lua.lua",
            "accessdev_wlandev_lua.lua"
        )
        val lanTags = listOf(
            "accessdev_landevs_lua.lua",
            "accessdev_landev_lua.lua",
            "localnet_lan_dhcps_lua.lua"
        )

        fun fetchTagXml(tag: String, viewTag: String): String {
            val first = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
            if (first.isNotBlank() && !isZteSessionTimeout(first) && first.contains("<Instance>", ignoreCase = true)) {
                return first
            }
            if (isZteSessionTimeout(first) || first.isBlank()) {
                warmMenuView(base, viewTag)
                val second = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
                if (second.isNotBlank() && !isZteSessionTimeout(second)) {
                    return second
                }
            }
            return first
        }

        for (tag in wlanTags) {
            val xml = fetchTagXml(tag, "localNetStatus&Menu3Location=0")
            val parsed = parseZteLanDevicesXml(xml, isWifi = true)
            if (parsed.isNotEmpty()) {
                collected.addAll(parsed)
                break
            }
        }
        for (tag in lanTags) {
            val xml = fetchTagXml(tag, "localNetStatus&Menu3Location=0")
            val isWifi = false
            val parsed = parseZteLanDevicesXml(xml, isWifi = isWifi)
            if (parsed.isNotEmpty()) {
                collected.addAll(parsed)
                if (tag != "localnet_lan_dhcps_lua.lua") continue
            }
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
            if (!ensureLoggedIn(credentials, base)) {
                return@runCatching DriverActionResult(
                    success = false,
                    message = "ZTE login failed — opening router admin WebView",
                    fallbackRequired = true
                )
            }
            val filterTags = listOf("wlan_macfilter_lua.lua", "fw_macfilter_lua.lua")
            for (tag in filterTags) {
                refreshSessionToken(base, tag.removeSuffix("_lua.lua"))
                refreshSessionToken(base, tag)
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
                    .url("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}")
                    .header("Referer", "$base/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(formBuilder.build())
                    .build()
                val ok = client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val accepted = resp.isSuccessful && isZteWriteAccepted(body)
                    accepted
                }
                if (ok) {
                    return@runCatching DriverActionResult(
                        true,
                        if (block) "Blocked $normalizedMac on ZTE" else "Reconnected $normalizedMac on ZTE"
                    )
                }
            }
            DriverActionResult(
                success = false,
                message = "ZTE MAC filter rejected — opening router admin WebView",
                fallbackRequired = true
            )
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
            // Open rebootAndReset view so the router authorizes devmgr_restartmgr_lua.lua
            refreshSessionToken(base, "rebootAndReset&Menu3Location=0")
            val activeToken = sessionToken.ifBlank { fetchLoginEntryJson(base).sessToken }
            if (activeToken.isNotBlank()) sessionToken = activeToken

            val signedBody = "IF_ACTION=Restart&Btn_restart=&_sessionTOKEN=${URLEncoder.encode(sessionToken, "UTF-8")}"
            val rawCheck = buildZteRebootCheckHeader(signedBody, encrypted = false)
            val rsaCheck = buildZteRebootCheckHeader(signedBody, encrypted = true)

            val attempts = listOf(
                Triple(signedBody, rsaCheck, "application/x-www-form-urlencoded; charset=UTF-8"),
                Triple(signedBody, rawCheck, "application/x-www-form-urlencoded; charset=UTF-8"),
                Triple("IF_ACTION=devrestart&_sessionTOKEN=${URLEncoder.encode(sessionToken, "UTF-8")}", null, "application/x-www-form-urlencoded")
            )

            for ((postBody, checkHeader, contentType) in attempts) {
                try {
                    val reqBuilder = Request.Builder()
                        .url("$base/?_type=menuData&_tag=devmgr_restartmgr_lua.lua&_=${nextGuid()}")
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .post(postBody.toRequestBody(contentType.toMediaType()))
                    if (!checkHeader.isNullOrBlank()) {
                        reqBuilder.header("Check", checkHeader)
                    }
                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (resp.isSuccessful && isZteWriteAccepted(body)) {
                            return@runCatching DriverActionResult(true, "ZTE reboot command sent")
                        }
                    }
                } catch (e: IOException) {
                    if (isConnectionDrop(e)) {
                        // Router dropped the TCP socket immediately as reboot started
                        return@runCatching DriverActionResult(true, "ZTE reboot command sent")
                    }
                }
            }

            DriverActionResult(
                success = false,
                message = "ZTE reboot rejected — opening router admin WebView",
                fallbackRequired = true
            )
        }.getOrElse {
            DriverActionResult(
                success = false,
                message = "${it.message ?: "ZTE reboot failed"} — opening router admin WebView",
                fallbackRequired = true
            )
        }
    }

    private fun warmMenuView(base: String, viewTag: String) {
        runCatching {
            client.newCall(
                Request.Builder()
                    .url("$base/?_type=menuView&_tag=$viewTag&_=${nextGuid()}")
                    .header("Referer", "$base/")
                    .build()
            ).execute().use { resp ->
                extractSessionToken(resp.body?.string().orEmpty())?.let { sessionToken = it }
            }
        }
    }

    private fun refreshSessionToken(base: String, tag: String) {
        warmMenuView(base, tag)
    }

    private fun httpGetText(url: String, base: String): String = runCatching {
        client.newCall(
            Request.Builder()
                .url(url)
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
        ).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
    }.getOrDefault("")

    private suspend fun ensureLoggedIn(credentials: RouterCredentials, base: String): Boolean {
        if (sessionToken.isNotBlank()) return true
        if (credentials.password.isBlank()) return true
        return login(credentials).success
    }

    private fun fetchLoginEntryJson(base: String): LoginEntryInfo = runCatching {
        client.newCall(
            Request.Builder()
                .url("$base/?_type=loginData&_tag=login_entry&_=${nextGuid()}")
                .header("Referer", "$base/")
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
        ).execute().use { resp ->
            parseLoginEntryJson(resp.body?.string().orEmpty())
        }
    }.getOrDefault(LoginEntryInfo())

    private fun nextGuid(): Long = System.currentTimeMillis() + guidCounter.incrementAndGet()

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val ping = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1)
        val wanTags = listOf(
            "ethwan_status_lua.lua",
            "wan_internetstatus_lua.lua&TypeUplink=2&pageType=1",
            "wan_internet_lua.lua&TypeUplink=2&pageType=1"
        )
        var rx = 0L
        var tx = 0L
        for (tag in wanTags) {
            val xml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
            if (xml.isBlank() || isZteSessionTimeout(xml)) continue
            val r = (extractPara(xml, "BytesReceived") ?: extractPara(xml, "RxBytes") ?: extractPara(xml, "WAN_rx_bytes"))?.toLongOrNull() ?: 0L
            val t = (extractPara(xml, "BytesSent") ?: extractPara(xml, "TxBytes") ?: extractPara(xml, "WAN_tx_bytes"))?.toLongOrNull() ?: 0L
            if (r > 0L || t > 0L) {
                rx = r
                tx = t
                break
            }
        }
        BandwidthSnapshot(pingMs = ping, jitterMs = 2, wanRxBytesTotal = rx, wanTxBytesTotal = tx)
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        ensureLoggedIn(credentials, base)

        warmMenuView(base, "statusMgr&Menu3Location=0")
        val statusXml = httpGetText("$base/?_type=menuData&_tag=devmgr_statusmgr_lua.lua&_=${nextGuid()}", base)
        val statusInfo = parseZteStatusXml(statusXml)

        // Fetch VDSL2 line health (SNR / Attenuation / Max Rate / Actual Rate / CRC) on H188A V6.0
        val dslStats = runCatching {
            warmMenuView(base, "dslWanStatus")
            val dslXml = httpGetText("$base/?_type=menuData&_tag=dsl_interface_status_lua.lua&_=${nextGuid()}", base)
            parseZteDslStats(dslXml)
        }.getOrNull()

        // Fetch configured DHCP DNS if available
        val dhcpXml = httpGetText("$base/?_type=menuData&_tag=localnet_lan_dhcps_lua.lua&_=${nextGuid()}", base)
        val dns1 = extractPara(dhcpXml, "DNSServer1")?.takeIf { it.isNotBlank() } ?: "192.168.1.1"
        val dns2 = extractPara(dhcpXml, "DNSServer2")?.takeIf { it.isNotBlank() }.orEmpty()

        // Fetch UPnP status (returns null when unavailable — never assumes UPnP is active)
        val upnpStatus = runCatching {
            var detected: Boolean? = null
            for ((viewTag, dataTag) in ZTE_UPNP_ENDPOINTS) {
                warmMenuView(base, viewTag)
                val xml = httpGetText("$base/?_type=menuData&_tag=$dataTag&_=${nextGuid()}", base)
                val parsed = parseZteUpnpEnabled(xml)
                if (parsed != null) {
                    detected = parsed
                    break
                }
            }
            detected
        }.getOrNull()

        // Fetch dual-band (2.4 GHz & 5 GHz) Wi-Fi channels, SSIDs, and encryption
        val wifiSnapshot = runCatching {
            warmMenuView(base, "wlanConfig&Menu3Location=0")
            val basicXml = httpGetText("$base/?_type=menuData&_tag=wlan_wlanbasicadconf_lua.lua&_=${nextGuid()}", base)
                .ifBlank { httpGetText("$base/?_type=menuData&_tag=wlan_basic_lua.lua&_=${nextGuid()}", base) }
            val ssidXml = httpGetText("$base/?_type=menuData&_tag=wlan_wlanssidconf_lua.lua&_=${nextGuid()}", base)
                .ifBlank { basicXml }
            val wifiSettings = parseZteWifiSettings(basicXml, ssidXml)
            val (enc24, enc5) = parseZteBandEncryptions(ssidXml)
            Triple(wifiSettings, enc24, enc5)
        }.getOrNull()

        val wifiSettings = wifiSnapshot?.first
        val enc24 = wifiSnapshot?.second?.takeIf { it.isNotBlank() } ?: "WPA2-AES"
        val enc5 = wifiSnapshot?.third?.takeIf { it.isNotBlank() }

        RouterConfigSnapshot(
            modelName = statusInfo.modelName.ifBlank { "ZTE ZXHN H188A / WE Gateway" },
            firmwareVersion = statusInfo.firmwareVersion.ifBlank { "V6.0" },
            uptimeSeconds = statusInfo.uptimeSeconds,
            cpuUsagePercent = statusInfo.cpuUsagePercent,
            ramUsagePercent = statusInfo.ramUsagePercent,
            wifiEncryption = enc24,
            wifiEncryption5 = enc5,
            upnpEnabled = upnpStatus,
            currentDnsPrimary = dns1,
            currentDnsSecondary = dns2,
            wifiChannel24 = wifiSettings?.radio24?.channel?.takeIf { it in 1..13 } ?: 6,
            wifiChannel5 = wifiSettings?.radio5?.channel?.takeIf { it in 36..165 } ?: 36,
            autoChannel24 = wifiSettings?.radio24?.autoChannel ?: false,
            autoChannel5 = wifiSettings?.radio5?.autoChannel ?: false,
            ssid24 = wifiSettings?.radio24?.ssid.orEmpty(),
            password24 = wifiSettings?.radio24?.password.orEmpty(),
            ssid5 = wifiSettings?.radio5?.ssid.orEmpty(),
            password5 = wifiSettings?.radio5?.password.orEmpty(),
            vdslStats = dslStats
        )
    }

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                ensureLoggedIn(credentials, base)
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("RadioStatus", if (enabled) "1" else "0")
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                client.newCall(
                    Request.Builder().url("$base/?_type=menuData&_tag=wlan_basic_lua.lua").post(form).build()
                ).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val ok = resp.isSuccessful && isZteWriteAccepted(body)
                    DriverActionResult(ok, if (ok) "ZTE Wi-Fi updated" else "Open ZTE WebView to toggle Wi-Fi", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, it.message ?: "ZTE Wi-Fi error", fallbackRequired = true) }
        }

    override suspend fun getMainWifiSettings(credentials: RouterCredentials): RouterWifiSettings? =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (!ensureLoggedIn(credentials, base)) return@withContext null
            runCatching {
                warmMenuView(base, "wlanConfig&Menu3Location=0")
                val basicXml = httpGetText("$base/?_type=menuData&_tag=wlan_wlanbasicadconf_lua.lua&_=${nextGuid()}", base)
                    .ifBlank { httpGetText("$base/?_type=menuData&_tag=wlan_basic_lua.lua&_=${nextGuid()}", base) }
                val ssidXml = httpGetText("$base/?_type=menuData&_tag=wlan_wlanssidconf_lua.lua&_=${nextGuid()}", base)
                    .ifBlank { basicXml }
                val parsed = parseZteWifiSettings(basicXml, ssidXml)
                parsed
            }.getOrNull()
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
            if (!ensureLoggedIn(credentials, base)) {
                return@runCatching DriverActionResult(false, "ZTE login failed — opening WebView", fallbackRequired = true)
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
                val ok = resp.isSuccessful && isZteWriteAccepted(body)
                if (ok) {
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
                ensureLoggedIn(credentials, base)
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
                    val ok = resp.isSuccessful && isZteWriteAccepted(body)
                    DriverActionResult(ok, if (ok) "WPS disabled on ZTE" else "Open ZTE WebView to disable WPS", fallbackRequired = !ok)
                }
            }.getOrElse { DriverActionResult(false, "Open ZTE WebView to disable WPS", fallbackRequired = true) }
        }

    override suspend fun setUpnpEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                if (!ensureLoggedIn(credentials, base)) {
                    return@runCatching DriverActionResult(false, "ZTE login failed — open WebView", fallbackRequired = true)
                }
                val flag = if (enabled) "1" else "0"
                for ((viewTag, dataTag) in ZTE_UPNP_ENDPOINTS) {
                    warmMenuView(base, viewTag)
                    refreshSessionToken(base, dataTag)
                    val form = FormBody.Builder()
                        .add("IF_ACTION", "Apply")
                        .add("Enable", flag)
                        .add("EnableUPnP", flag)
                        .add("UpnpEnable", flag)
                        .add("_sessionTOKEN", sessionToken)
                        .build()
                    val respBody = client.newCall(
                        Request.Builder()
                            .url("$base/?_type=menuData&_tag=$dataTag&_=${nextGuid()}")
                            .header("Referer", "$base/")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .post(form)
                            .build()
                    ).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                    }
                    val explicitlyAccepted = respBody.contains("IF_ERRORSTR", ignoreCase = true) &&
                        isZteWriteAccepted(respBody) &&
                        !isZteSessionTimeout(respBody)
                    if (explicitlyAccepted) {
                        val verifyXml = httpGetText("$base/?_type=menuData&_tag=$dataTag&_=${nextGuid()}", base)
                        val verified = parseZteUpnpEnabled(verifyXml)
                        if (verified == null || verified == enabled) {
                            return@runCatching DriverActionResult(
                                true,
                                if (enabled) "UPnP enabled on ZTE" else "UPnP disabled on ZTE"
                            )
                        }
                    }
                }
                DriverActionResult(
                    false,
                    "Open ZTE WebView to ${if (enabled) "enable" else "disable"} UPnP",
                    fallbackRequired = true
                )
            }.getOrElse {
                DriverActionResult(
                    false,
                    "Open ZTE WebView to ${if (enabled) "enable" else "disable"} UPnP",
                    fallbackRequired = true
                )
            }
        }

    override suspend fun setWifiChannel(credentials: RouterCredentials, channel24: Int): DriverActionResult =
        setZteWifiChannel(credentials, is5Ghz = false, channel = channel24)

    override suspend fun setWifiChannel5(credentials: RouterCredentials, channel5: Int): DriverActionResult =
        setZteWifiChannel(credentials, is5Ghz = true, channel = channel5)

    private suspend fun setZteWifiChannel(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        channel: Int
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val isAuto = channel <= 0
        val chLabel = if (isAuto) "Auto" else "$channel"
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            if (!ensureLoggedIn(credentials, base)) {
                return@runCatching DriverActionResult(false, "ZTE login failed — open WebView", fallbackRequired = true)
            }
            val instId = if (is5Ghz) "DEV.WIFI.RD2" else "DEV.WIFI.RD1"
            val tags = listOf("wlan_wlanbasicadconf_lua.lua", "wlan_basic_lua.lua")
            for (tag in tags) {
                warmMenuView(base, "wlanBasic&Menu3Location=0")
                refreshSessionToken(base, tag)
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("_InstID", instId)
                    .add("InstId", instId)
                    .add("Channel", if (isAuto) "0" else channel.toString())
                    .add("AutoChannelEnabled", if (isAuto) "1" else "0")
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                val ok = try {
                    client.newCall(
                        Request.Builder()
                            .url("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}")
                            .header("Referer", "$base/")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .post(form)
                            .build()
                    ).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        resp.isSuccessful && isZteWriteAccepted(body)
                    }
                } catch (e: IOException) {
                    isConnectionDrop(e)
                }
                if (ok) {
                    return@runCatching DriverActionResult(true, "ZTE $bandLabel channel set to $chLabel")
                }
            }
            DriverActionResult(false, "Open ZTE WebView to change $bandLabel channel", fallbackRequired = true)
        }.getOrElse { DriverActionResult(false, "Open ZTE WebView to change $bandLabel channel", fallbackRequired = true) }
    }

    override suspend fun setMainWifiCredentials(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val cleanSsid = ssid.trim()
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            if (!ensureLoggedIn(credentials, base)) {
                return@runCatching DriverActionResult(false, "ZTE login failed — open WebView", fallbackRequired = true)
            }
            val instId = if (is5Ghz) "DEV.WIFI.AP5" else "DEV.WIFI.AP1"
            val tags = listOf("wlan_wlanssidconf_lua.lua", "wlan_basic_lua.lua")
            for (tag in tags) {
                warmMenuView(base, "wlanBasic&Menu3Location=0")
                refreshSessionToken(base, tag)
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("_InstID", instId)
                    .add("InstId", instId)
                    .add("ESSID", cleanSsid)
                    .add("KeyPassphrase", password)
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                val ok = try {
                    client.newCall(
                        Request.Builder()
                            .url("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}")
                            .header("Referer", "$base/")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .post(form)
                            .build()
                    ).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        resp.isSuccessful && isZteWriteAccepted(body)
                    }
                } catch (e: IOException) {
                    isConnectionDrop(e)
                }
                if (ok) {
                    return@runCatching DriverActionResult(true, "ZTE $bandLabel Wi-Fi updated to '$cleanSsid'")
                }
            }
            DriverActionResult(false, "Open ZTE WebView to update $bandLabel Wi-Fi", fallbackRequired = true)
        }.getOrElse {
            DriverActionResult(false, "Open ZTE WebView to update $bandLabel Wi-Fi", fallbackRequired = true)
        }
    }

    override suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        RouterQosProbeResult(
            supported = false,
            enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
            readOnlySafe = true,
            diagCode = "unsupported_model",
            messageEn = "ZTE WE firmware (H188A V6.0 / H168N) does not expose a verified safe per-device QoS API — staying in read-only monitoring mode.",
            messageAr = "فيرموير راوترات ZTE (H188A V6.0 / H168N) لا يوفر واجهة QoS آمنة ومؤكدة — تم إبقاء المود في وضع المراقبة الآمن لحماية الراوتر."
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
            if (!ensureLoggedIn(credentials, base)) {
                return@runCatching DriverActionResult(
                    false,
                    "ZTE login failed — set DNS $primaryDns / $secondaryDns in WebView",
                    fallbackRequired = true
                )
            }
            val tags = listOf("localnet_lan_dhcps_lua.lua", "lan_dhcps_lua.lua")
            for (tag in tags) {
                warmMenuView(base, "localNet&Menu3Location=0")
                refreshSessionToken(base, tag)
                val form = FormBody.Builder()
                    .add("IF_ACTION", "Apply")
                    .add("DNSServer1", primaryDns)
                    .add("DNSServer2", secondaryDns)
                    .add("SerIPAddress1", primaryDns)
                    .add("SerIPAddress2", secondaryDns)
                    .add("DnsServerSource", "0")
                    .add("_sessionTOKEN", sessionToken)
                    .build()
                val ok = client.newCall(
                    Request.Builder()
                        .url("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}")
                        .header("Referer", "$base/")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .post(form)
                        .build()
                ).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    resp.isSuccessful && isZteWriteAccepted(body)
                }
                if (ok) {
                    return@runCatching DriverActionResult(true, "ZTE DNS set to $primaryDns / $secondaryDns")
                }
            }
            DriverActionResult(
                false,
                "Could not update ZTE DNS automatically — set $primaryDns / $secondaryDns in WebView",
                fallbackRequired = true
            )
        }.getOrElse {
            DriverActionResult(false, "Set ZTE DNS to $primaryDns / $secondaryDns", fallbackRequired = true)
        }
    }

    data class LoginEntryInfo(
        val sessToken: String = "",
        val lockingTime: Int = 0,
        val loginErrMsg: String = "",
        val needRefresh: Boolean = false
    )

    data class ZteStatusInfo(
        val modelName: String = "",
        val firmwareVersion: String = "",
        val hardwareVersion: String = "",
        val uptimeSeconds: Long = 0L,
        val cpuUsagePercent: Int = 0,
        val ramUsagePercent: Int = 0
    )

    companion object {
        // ZTE ZXHN Lua firmware RSA-2048 public key for the reboot `Check` header (PKCS#1 v1.5)
        private const val ZTE_REBOOT_PUBLIC_KEY_2048_B64 =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAodPTerkUVCYmv28SOfRV" +
                "7UKHVujx/HjCUTAWy9l0L5H0JV0LfDudTdMNPEKloZsNam3YrtEnq6jqMLJV4ASb" +
                "1d6axmIgJ636wyTUS99gj4BKs6bQSTUSE8h/QkUYv4gEIt3saMS0pZpd90y6+B/9" +
                "hZxZE/RKU8e+zgRqp1/762TB7vcjtjOwXRDEL0w71Jk9i8VUQ59MR1Uj5E8X3WIc" +
                "fYSK5RWBkMhfaTRM6ozS9Bqhi40xlSOb3GBxCmliCifOJNLoO9kFoWgAIw5hkSIb" +
                "GH+4Csop9Uy8VvmmB+B3ubFLN35qIa5OG5+SDXn4L7FeAA5lRiGxRi8tsWrtew8w" +
                "nwIDAQAB"

        fun isZteSessionTimeout(body: String): Boolean {
            if (body.isBlank()) return false
            val err = Regex("""<IF_ERRORSTR>\s*([^<]+?)\s*</IF_ERRORSTR>""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)
            return err.equals("SessionTimeout", ignoreCase = true)
        }

        fun isZteWriteAccepted(body: String): Boolean {
            if (body.contains("login_entry", ignoreCase = true) ||
                body.contains("login_error", ignoreCase = true)
            ) {
                return false
            }
            val err = Regex("""<IF_ERRORSTR>\s*([^<]+?)\s*</IF_ERRORSTR>""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim()
                ?: return true
            return err.equals("SUCC", ignoreCase = true) ||
                err.equals("SUCCESS", ignoreCase = true) ||
                err.equals("OK", ignoreCase = true)
        }

        fun unescapeZteHex(raw: String): String =
            Regex("""\\x([0-9a-fA-F]{2})""").replace(raw) { m ->
                m.groupValues[1].toInt(16).toChar().toString()
            }

        fun extractSessionToken(body: String): String? {
            val patterns = listOf(
                Regex("""_sessionTmpToken\s*=\s*["']([^"']+)["']"""),
                Regex("""_sessionTOKEN\s*=\s*["']([^"']+)["']"""),
                Regex("""name=["']_sessionTOKEN["']\s+value=["']([^"']+)["']"""),
                Regex(""""sess_token"\s*:\s*"([^"]+)"""")
            )
            for (regex in patterns) {
                val match = regex.find(body)?.groupValues?.getOrNull(1)
                if (!match.isNullOrBlank()) return unescapeZteHex(match)
            }
            return null
        }

        fun parseLoginEntryJson(json: String): LoginEntryInfo {
            if (json.isBlank()) return LoginEntryInfo()
            val sess = Regex(""""sess_token"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.getOrNull(1).orEmpty()
            val locking = Regex(""""lockingTime"\s*:\s*(-?\d+)""").find(json)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val errMsg = Regex(""""loginErrMsg"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.getOrNull(1).orEmpty()
            val refresh = Regex(""""login_need_refresh"\s*:\s*(\d+)""").find(json)?.groupValues?.getOrNull(1) == "1"
            return LoginEntryInfo(
                sessToken = unescapeZteHex(sess),
                lockingTime = locking,
                loginErrMsg = errMsg,
                needRefresh = refresh
            )
        }

        fun buildZteRebootCheckHeader(postData: String, encrypted: Boolean = true): String {
            val digestHex = sha256Hex(postData)
            if (!encrypted) return digestHex
            return runCatching {
                val keyBytes = Base64.getDecoder().decode(ZTE_REBOOT_PUBLIC_KEY_2048_B64)
                val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
                val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
                cipher.init(Cipher.ENCRYPT_MODE, pubKey)
                val encryptedBytes = cipher.doFinal(digestHex.toByteArray(Charsets.UTF_8))
                Base64.getEncoder().encodeToString(encryptedBytes)
            }.getOrDefault(digestHex)
        }

        fun parseZteStatusXml(xml: String): ZteStatusInfo {
            if (xml.isBlank()) return ZteStatusInfo()
            val model = extractPara(xml, "ModelName").orEmpty()
            val sw = extractPara(xml, "SoftwareVer")
                ?: extractPara(xml, "SoftwareVersion").orEmpty()
            val hw = extractPara(xml, "HardwareVer")
                ?: extractPara(xml, "HardwareVersion").orEmpty()
            val uptime = (extractPara(xml, "PowerOnTime") ?: extractPara(xml, "UpTime"))
                ?.toLongOrNull() ?: 0L
            val cpu = extractPara(xml, "CpuUsage1")?.toIntOrNull() ?: 0
            val ram = extractPara(xml, "MemUsage")?.toIntOrNull() ?: 0
            return ZteStatusInfo(
                modelName = model,
                firmwareVersion = sw,
                hardwareVersion = hw,
                uptimeSeconds = uptime,
                cpuUsagePercent = cpu.coerceIn(0, 100),
                ramUsagePercent = ram.coerceIn(0, 100)
            )
        }

        /**
         * Parses VDSL2/ADSL2+ line diagnostics from ZTE `dsl_interface_status_lua.lua`.
         * Handles H188A V6.0 / H2640 integer tenths-of-dB values (e.g. `125` -> `12.5 dB`).
         */
        fun parseZteDslStats(xml: String): VdslLineStats? {
            if (xml.isBlank()) return null
            val snrDownRaw = extractPara(xml, "Downstream_noise_margin")?.toDoubleOrNull() ?: return null
            val snrUpRaw = extractPara(xml, "Upstream_noise_margin")?.toDoubleOrNull() ?: 0.0
            val attDownRaw = extractPara(xml, "Downstream_attenuation")?.toDoubleOrNull() ?: 0.0
            val attUpRaw = extractPara(xml, "Upstream_attenuation")?.toDoubleOrNull() ?: 0.0
            val maxDownKbps = extractPara(xml, "Downstream_max_rate")?.toDoubleOrNull() ?: 0.0
            val curDownKbps = extractPara(xml, "Downstream_current_rate")?.toDoubleOrNull() ?: 0.0
            val crc = (extractPara(xml, "Downstream_crc_errors")
                ?: extractPara(xml, "Showtime_crc_errors")
                ?: extractPara(xml, "CRCErrors"))?.toIntOrNull() ?: 0

            fun normalizeDb(v: Double): Double = if (v > 50.0) v / 10.0 else v

            return VdslLineStats(
                snrDownDb = normalizeDb(snrDownRaw),
                snrUpDb = normalizeDb(snrUpRaw),
                attenuationDownDb = normalizeDb(attDownRaw),
                attenuationUpDb = normalizeDb(attUpRaw),
                maxRateDownMbps = maxDownKbps / 1000.0,
                actualRateDownMbps = curDownKbps / 1000.0,
                crcErrors = crc
            )
        }

        fun parseZteWifiSettings(basicXml: String, ssidXml: String): RouterWifiSettings? {
            if (basicXml.isBlank() && ssidXml.isBlank()) return null
            val blocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(ssidXml)
                .map { it.groupValues[1] }
                .toList()

            var ssid24 = ""
            var pass24 = ""
            var ssid5 = ""
            var pass5 = ""
            var ch24 = 0
            var ch5 = 0

            for (block in blocks) {
                val instId = extractPara(block, "_InstID") ?: extractPara(block, "InstId").orEmpty()
                val essid = extractPara(block, "ESSID").orEmpty()
                val key = extractPara(block, "KeyPassphrase") ?: extractPara(block, "PreSharedKey").orEmpty()
                val lower = instId.lowercase()
                if (lower.contains("ap5") || lower.contains("wlan5") || lower.endsWith(".5")) {
                    if (essid.isNotBlank()) ssid5 = essid
                    if (key.isNotBlank()) pass5 = key
                } else if (lower.contains("ap1") || lower.contains("wlan1") || lower.endsWith(".1")) {
                    if (essid.isNotBlank()) ssid24 = essid
                    if (key.isNotBlank()) pass24 = key
                }
            }

            if (ssid24.isBlank()) ssid24 = extractPara(ssidXml, "ESSID").orEmpty()

            val basicBlocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(basicXml)
                .map { it.groupValues[1] }
                .toList()
            for (block in basicBlocks) {
                val instId = (extractPara(block, "_InstID") ?: extractPara(block, "InstId")).orEmpty().lowercase()
                val ch = extractPara(block, "Channel")?.toIntOrNull() ?: 0
                if (instId.contains("rd2") || instId.contains("5g") || ch in 36..165) {
                    ch5 = ch
                } else if (instId.contains("rd1") || instId.contains("2g") || ch in 1..13) {
                    ch24 = ch
                }
            }

            if (ssid24.isBlank() && ssid5.isBlank() && ch24 == 0 && ch5 == 0) return null
            return RouterWifiSettings(
                radio24 = WifiRadioInfo(
                    band = "2.4G",
                    ssid = ssid24,
                    password = pass24,
                    channel = ch24,
                    autoChannel = ch24 == 0
                ),
                radio5 = WifiRadioInfo(
                    band = "5G",
                    ssid = ssid5,
                    password = pass5,
                    channel = ch5,
                    autoChannel = ch5 == 0,
                    supported = ssid5.isNotBlank() || ch5 > 0
                ),
                hasDualBand = ssid5.isNotBlank() || ch5 > 0,
                loadedFromRouter = true
            )
        }

        val ZTE_UPNP_ENDPOINTS: List<Pair<String, String>> = listOf(
            "upnp&Menu3Location=0" to "upnp_lua.lua",
            "upnpCfg&Menu3Location=0" to "upnp_config_lua.lua",
            "internetUpnp&Menu3Location=0" to "internet_upnp_lua.lua",
            "localNetUpnp&Menu3Location=0" to "localnet_upnp_lua.lua"
        )

        /**
         * Strictly parses ZTE Lua XML UPnP enable flag.
         * Returns `null` if the response is empty, a SessionTimeout, or does not contain a recognized UPnP flag.
         */
        fun parseZteUpnpEnabled(xml: String): Boolean? {
            if (xml.isBlank() || isZteSessionTimeout(xml)) return null
            val raw = extractPara(xml, "EnableUPnP")
                ?: extractPara(xml, "UpnpEnable")
                ?: extractPara(xml, "EnableUpnp")
                ?: if (xml.contains("UPNP", ignoreCase = true)) extractPara(xml, "Enable") else null
            return when (raw?.trim()?.lowercase()) {
                "1", "true", "on", "yes" -> true
                "0", "false", "off", "no" -> false
                else -> null
            }
        }

        /**
         * Extracts normalized Wi-Fi encryption labels (e.g. `WPA2-AES`, `WPA/WPA2-TKIP`, `OPEN`)
         * independently for 2.4 GHz (AP1) and 5 GHz (AP5) from ZTE `wlan_wlanssidconf_lua.lua`.
         */
        fun parseZteBandEncryptions(ssidXml: String): Pair<String?, String?> {
            if (ssidXml.isBlank() || isZteSessionTimeout(ssidXml)) return null to null
            val blocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(ssidXml)
                .map { it.groupValues[1] }
                .toList()
            var enc24: String? = null
            var enc5: String? = null
            for (block in blocks) {
                val instId = (extractPara(block, "_InstID") ?: extractPara(block, "InstId")).orEmpty().lowercase()
                val label = normalizeZteEncryptionLabel(block) ?: continue
                if (instId.contains("ap5") || instId.contains("wlan5") || instId.endsWith(".5")) {
                    if (enc5 == null) enc5 = label
                } else if (instId.contains("ap1") || instId.contains("wlan1") || instId.endsWith(".1")) {
                    if (enc24 == null) enc24 = label
                }
            }
            return enc24 to enc5
        }

        private fun normalizeZteEncryptionLabel(block: String): String? {
            val beacon = extractPara(block, "BeaconType")?.trim().orEmpty()
            val wpaAuth = (extractPara(block, "11iAuthMode") ?: extractPara(block, "WPAAuthMode")).orEmpty().trim()
            val encMode = (extractPara(block, "WPAEncryptType")
                ?: extractPara(block, "IEEE11iEncryptionModes")
                ?: extractPara(block, "EncrypType")).orEmpty().trim()
            val combined = "$beacon $wpaAuth $encMode".uppercase()
            if (combined.isBlank()) return null
            return when {
                beacon.equals("None", ignoreCase = true) || beacon.equals("Open", ignoreCase = true) -> "OPEN"
                combined.contains("WEP") -> "WEP"
                combined.contains("WPA3") || combined.contains("SAE") -> "WPA3-AES"
                combined.contains("TKIP") && !combined.contains("AES") -> "WPA-TKIP"
                combined.contains("11I") || combined.contains("WPA2") || combined.contains("AES") -> {
                    if (combined.contains("TKIP")) "WPA2-TKIP/AES" else "WPA2-AES"
                }
                combined.contains("WPA") -> "WPA"
                else -> null
            }
        }

        fun parseZteLanDevicesXml(xml: String, isWifi: Boolean = false): List<ClientDevice> {
            if (xml.isBlank()) return emptyList()
            val instances = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            val parsed = instances.mapNotNull { match ->
                val block = match.groupValues[1]
                val activeFlag = extractPara(block, "Active")
                if (activeFlag != null && activeFlag == "0") return@mapNotNull null

                val mac = (extractPara(block, "MACAddress")
                    ?: extractPara(block, "MacAddr")
                    ?: extractPara(block, "MACAddr"))
                    ?.let { DeviceDeduplicator.normalizeMac(it) }
                    ?.takeIf { it.length >= 12 }
                    ?: return@mapNotNull null
                val ip = (extractPara(block, "IPAddress")
                    ?: extractPara(block, "IpAddr")
                    ?: extractPara(block, "IPAddr"))
                    .orEmpty()
                val hostname = (extractPara(block, "HostName")
                    ?: extractPara(block, "AliasName")
                    ?: extractPara(block, "Name"))
                    .orEmpty()
                val portRaw = (extractPara(block, "Port")
                    ?: extractPara(block, "InterfaceType")
                    ?: extractPara(block, "AliasName"))
                    .orEmpty()
                val band = when {
                    !isWifi -> "Ethernet"
                    portRaw.contains("5G", true) || Regex("""SSID[5-8]|ap[5-8]""", RegexOption.IGNORE_CASE).containsMatchIn(portRaw) -> "5 GHz"
                    portRaw.contains("2.4", true) || Regex("""SSID[1-4]|ap[1-4]""", RegexOption.IGNORE_CASE).containsMatchIn(portRaw) -> "2.4 GHz"
                    else -> "Wi-Fi"
                }
                val vendorMatch = OuiVendorDatabase.lookup(mac, hostname)
                ClientDevice(
                    mac = mac,
                    ip = ip,
                    hostname = hostname,
                    vendor = vendorMatch.vendor,
                    category = vendorMatch.defaultCategory,
                    isOnline = true,
                    band = band
                )
            }.toList()
            return DeviceDeduplicator.deduplicate(parsed)
        }

        private fun isConnectionDrop(e: IOException): Boolean =
            e is EOFException ||
                e is SocketException ||
                e is SocketTimeoutException ||
                e is InterruptedIOException ||
                e is ProtocolException ||
                e is SSLException

        private fun extractPara(block: String, name: String): String? {
            val regex = Regex(
                """<ParaName>${Regex.escape(name)}</ParaName>\s*<ParaValue>(.*?)</ParaValue>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            return regex.find(block)?.groupValues?.getOrNull(1)?.trim()
        }

        private fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
