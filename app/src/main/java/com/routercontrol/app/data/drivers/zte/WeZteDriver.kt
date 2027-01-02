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
import kotlinx.coroutines.delay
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
        canQueryLiveGuestStatus = false,
        canRenewWanIp = true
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
            val filterEndpoints = listOf(
                "wlanMacFilter&Menu3Location=0" to "wlan_macfilter_lua.lua",
                "macFilter&Menu3Location=0" to "fw_macfilter_lua.lua",
                "wlanConfig&Menu3Location=0" to "wlan_macfilter_lua.lua"
            )
            val failures = mutableListOf<String>()
            for ((index, endpoint) in filterEndpoints.withIndex()) {
                val (viewTag, tag) = endpoint
                warmMenuView(base, viewTag)
                val existingXml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
                val existingInstId = if (existingXml.isNotBlank() && !isZteSessionTimeout(existingXml)) {
                    findZteMacFilterInstId(existingXml, normalizedMac)
                } else null

                if (block && existingInstId != null) {
                    return@runCatching DriverActionResult(true, "Already blocked $normalizedMac on ZTE")
                }

                val fields = mutableListOf<Pair<String, String>>()
                if (block) {
                    fields += "IF_ACTION" to "Apply"
                    fields += "_InstID" to "-1"
                    fields += "Enable" to "1"
                    fields += "MACAddress" to normalizedMac
                    fields += "MacAddr" to normalizedMac
                    fields += "Policy" to "Discard"
                    fields += "FilterMode" to "Discard"
                    fields += "Name" to "RC_${normalizedMac.replace(":", "").takeLast(6)}"
                } else {
                    if (existingInstId == null) {
                        // On H188A V6.0, deleting without the real _InstID always fails; skip to next tag
                        if (existingXml.contains("<Instance>", ignoreCase = true) && !isZteSessionTimeout(existingXml)) {
                            // Live table parsed cleanly and MAC is not blocked
                            continue
                        }
                        fields += "IF_ACTION" to "Delete"
                        fields += "MACAddress" to normalizedMac
                        fields += "MacAddr" to normalizedMac
                    } else {
                        fields += "IF_ACTION" to "Delete"
                        fields += "_InstID" to existingInstId
                        fields += "MACAddress" to normalizedMac
                        fields += "MacAddr" to normalizedMac
                    }
                }

                val out = applyZteForm(
                    credentials = credentials,
                    base = base,
                    viewTag = viewTag,
                    tagQuery = tag,
                    fields = fields,
                    allowRelogin = index == 0
                )
                if (out.accepted) {
                    return@runCatching DriverActionResult(
                        true,
                        if (block) "Blocked $normalizedMac on ZTE" else "Reconnected $normalizedMac on ZTE"
                    )
                }
                failures += "$tag: ${zteOutcomeReason(out, tag)}"
            }
            DriverActionResult(
                success = false,
                message = "ZTE MAC filter rejected (${failures.joinToString("; ")}) — opening router admin WebView",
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

            val failures = mutableListOf<String>()
            val rebootTags = listOf("devmgr_restartmgr_lua.lua", "deviceManag_lua.lua")
            for (rebootTag in rebootTags) {
                for ((index, attempt) in attempts.withIndex()) {
                    val (postBody, checkHeader, contentType) = attempt
                    try {
                        val reqBuilder = Request.Builder()
                            .url("$base/?_type=menuData&_tag=$rebootTag&_=${nextGuid()}")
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
                            failures += "$rebootTag#${index + 1}: ${describeZteWriteFailure(rebootTag, resp.code, body)}"
                        }
                    } catch (e: IOException) {
                        if (isConnectionDrop(e)) {
                            // Router dropped the TCP socket immediately as reboot started
                            return@runCatching DriverActionResult(true, "ZTE reboot command sent")
                        }
                        failures += "$rebootTag#${index + 1}: network error ${e.message ?: e.javaClass.simpleName}"
                    }
                }
            }

            DriverActionResult(
                success = false,
                message = "ZTE reboot rejected (${failures.joinToString("; ")}) — opening router admin WebView",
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

    /**
     * Renews the public WAN IPv4 address via safe PPPoE reconnect on `IGD.WD1.WCD1.WCPPP1`
     * (without rebooting the router or dropping Wi-Fi/LAN clients).
     */
    override suspend fun renewWanIp(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            if (!ensureLoggedIn(credentials, base)) {
                return@runCatching DriverActionResult(
                    success = false,
                    message = "ZTE login failed — could not renew WAN IP",
                    fallbackRequired = false
                )
            }
            val endpoints = listOf(
                "internetWan&Menu3Location=0" to "wan_ppp_lua.lua",
                "internetConfig&Menu3Location=0" to "internet_wan_ppp_lua.lua",
                "ethWanStatus&Menu3Location=0" to "wan_ppp_lua.lua"
            )
            val failures = mutableListOf<String>()
            for ((idx, endpoint) in endpoints.withIndex()) {
                val (viewTag, tag) = endpoint
                warmMenuView(base, viewTag)
                val xml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
                val pppBlock = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                    .findAll(xml)
                    .map { it.groupValues[1] }
                    .firstOrNull { block ->
                        val id = (extractPara(block, "_InstID") ?: extractPara(block, "InstId")).orEmpty()
                        id.contains("PPP", ignoreCase = true) || id.contains("WCPPP", ignoreCase = true)
                    }
                val instId = pppBlock?.let {
                    extractPara(it, "_InstID") ?: extractPara(it, "InstId")
                }?.takeIf { it.isNotBlank() } ?: "IGD.WD1.WCD1.WCPPP1"

                val disconnectFields = listOf(
                    "IF_ACTION" to "DisConnect",
                    "_InstID" to instId,
                    "InstId" to instId
                )
                val disOut = applyZteForm(credentials, base, viewTag, tag, disconnectFields, allowRelogin = idx == 0)
                if (disOut.accepted) {
                    delay(1200L)
                    val connectFields = listOf(
                        "IF_ACTION" to "Connect",
                        "_InstID" to instId,
                        "InstId" to instId
                    )
                    applyZteForm(credentials, base, viewTag, tag, connectFields, allowRelogin = false)
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "WAN IP renewal triggered on ZTE ($instId)"
                    )
                }

                // Fallback: Apply with live fields & Reconnect trigger
                val reconnectFields = buildZteInstanceForm(
                    block = pppBlock,
                    fallbackInstId = instId,
                    overrides = mapOf("IF_ACTION" to "Apply", "ConnTrigger" to "AlwaysOn")
                )
                val recOut = applyZteForm(credentials, base, viewTag, tag, reconnectFields, allowRelogin = false)
                if (recOut.accepted) {
                    return@runCatching DriverActionResult(
                        success = true,
                        message = "WAN IP renewal triggered on ZTE ($instId)"
                    )
                }
                failures += "$tag: ${zteOutcomeReason(disOut, tag)}"
            }
            DriverActionResult(
                success = false,
                message = "Could not renew WAN IP (${failures.joinToString("; ")})",
                fallbackRequired = false
            )
        }.getOrElse {
            DriverActionResult(false, "Renew WAN IP failed: ${it.message ?: it.javaClass.simpleName}", fallbackRequired = false)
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

    private data class ZtePostOutcome(
        val httpCode: Int,
        val body: String,
        val accepted: Boolean,
        val networkError: String = ""
    )

    private data class ZteApEntry(
        val instId: String,
        val viewName: String,
        val block: String,
        val pskInstId: String,
        val pskPassphrase: String,
        val guest: Boolean
    )

    /** Verified WLAN config tag first, legacy (misspelled) tag only as fallback. */
    private fun fetchZteSsidConfXml(base: String): Pair<String, String> {
        for (tag in listOf(ZTE_WLAN_SSID_TAG, ZTE_WLAN_SSID_TAG_LEGACY)) {
            val xml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
            if (xml.isNotBlank() && !isZteSessionTimeout(xml) && xml.contains("<Instance>", ignoreCase = true)) {
                return tag to xml
            }
        }
        return ZTE_WLAN_SSID_TAG to ""
    }

    /** Parses AP instances (DEV.WIFI.APn), their PSK passphrase instance and guest marker. */
    private fun parseZteApEntries(xml: String): List<ZteApEntry> {
        if (xml.isBlank()) return emptyList()
        val blocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml).map { it.groupValues[1] }.toList()
        val pskById = mutableMapOf<String, String>()
        val guestFlags = mutableMapOf<Int, Boolean>()
        for (b in blocks) {
            val id = (extractPara(b, "_InstID") ?: extractPara(b, "InstId")).orEmpty()
            if (id.contains(".PSK", ignoreCase = true)) {
                pskById[id.lowercase()] = extractPara(b, "KeyPassphrase") ?: extractPara(b, "PreSharedKey").orEmpty()
            }
            val m = Regex("""^DEV\.GuestWifi(\d+)$""", RegexOption.IGNORE_CASE).find(id)
            if (m != null) {
                val n = m.groupValues[1].toIntOrNull()
                if (n != null) guestFlags[n] = (extractPara(b, "GuestWifi") ?: "").trim() == "1"
            }
        }
        return blocks.mapNotNull { b ->
            val id = (extractPara(b, "_InstID") ?: extractPara(b, "InstId")).orEmpty()
            val lower = id.lowercase()
            if (!Regex("""^dev\.wifi\.ap\d+$""").matches(lower)) return@mapNotNull null
            val viewName = extractPara(b, "WLANViewName").orEmpty()
            val apNum = lower.removePrefix("dev.wifi.ap").toIntOrNull()
            val pskId = "$id.PSK1"
            val guestMark = (extractPara(b, "GuestWifi") ?: "").trim() == "1" ||
                !extractPara(b, "_InstID_GUEST").isNullOrBlank() ||
                (apNum != null && guestFlags[apNum] == true)
            ZteApEntry(
                instId = id,
                viewName = viewName,
                block = b,
                pskInstId = pskId,
                pskPassphrase = pskById[pskId.lowercase()].orEmpty(),
                guest = guestMark
            )
        }
    }

    private fun findPrimaryZteAp(entries: List<ZteApEntry>, is5Ghz: Boolean): ZteApEntry? {
        val nonGuest = entries.filter { !it.guest }
        val preferredInst = if (is5Ghz) "DEV.WIFI.AP5" else "DEV.WIFI.AP1"
        val preferredView = if (is5Ghz) "RD2" else "RD1"
        return nonGuest.firstOrNull { it.instId.equals(preferredInst, ignoreCase = true) }
            ?: nonGuest.firstOrNull { it.viewName.contains(preferredView, ignoreCase = true) }
    }

    /** Builds the SSID Apply form from the live AP instance fields + verified extra fields. */
    private fun buildZteSsidForm(entry: ZteApEntry, overrides: Map<String, String>): List<Pair<String, String>> {
        val fields = LinkedHashMap<String, String>()
        fields["IF_ACTION"] = "Apply"
        fields["_InstID"] = entry.instId
        for ((k, v) in extractZteInstanceFields(entry.block)) {
            if (k.equals("_InstID", true) || k.equals("InstId", true) ||
                k.equals("Alias", true) || k.equals("WLANViewName", true)
            ) continue
            fields[k] = v
        }
        val apNum = Regex("""(\d+)$""").find(entry.instId)?.groupValues?.getOrNull(1).orEmpty().ifBlank { "1" }
        val defaults = linkedMapOf(
            "_WEPCONIG" to "N",
            "_PSKCONIG" to "Y",
            "_InstID_WEP0" to "${entry.instId}.WEP1",
            "_InstID_WEP1" to "${entry.instId}.WEP2",
            "_InstID_WEP2" to "${entry.instId}.WEP3",
            "_InstID_WEP3" to "${entry.instId}.WEP4",
            "_InstID_PSK" to entry.pskInstId,
            "_InstID_GUEST" to "DEV.GuestWifi$apNum",
            "BeaconType" to "11i",
            "WEPAuthMode" to "None",
            "WPAAuthMode" to "PSKAuthentication",
            "11iAuthMode" to "PSKAuthentication",
            "WPAEncryptType" to "TKIPandAESEncryption",
            "11iEncryptType" to "AESEncryption",
            "WPA3AuthMode" to "SAEAuthentication",
            "WPA3EncryptType" to "AESEncryption",
            "ESSIDHideEnable" to "0",
            "WEPKeyIndex" to "1",
            "MaxUserNum" to "32",
            "VapIsolationEnable" to "0",
            "GuestWifi" to if (entry.guest) "1" else "0"
        )
        for ((k, v) in defaults) if (!fields.containsKey(k)) fields[k] = v
        if (!fields.containsKey("KeyPassphrase") && entry.pskPassphrase.isNotBlank()) {
            fields["KeyPassphrase"] = entry.pskPassphrase
        }
        for ((k, v) in overrides) fields[k] = v
        return fields.entries.map { it.key to it.value }
    }

    /** POSTs an urlencoded form to a ZTE menuData tag, capturing rotated `_sessionTOKEN` from replies. */
    private fun postZteForm(
        base: String,
        tagQuery: String,
        fields: List<Pair<String, String>>,
        withCheck: Boolean = true,
        encryptedCheck: Boolean = true
    ): ZtePostOutcome {
        val token = sessionToken
        val withToken = if (token.isBlank() || fields.any { it.first.equals("_sessionTOKEN", ignoreCase = true) }) {
            fields
        } else {
            fields + ("_sessionTOKEN" to token)
        }
        val body = withToken.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val builder = Request.Builder()
            .url("$base/?_type=menuData&_tag=$tagQuery&_=${nextGuid()}")
            .header("Referer", "$base/")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(body.toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaType()))
        if (withCheck) {
            runCatching { builder.header("Check", buildZteRebootCheckHeader(body, encrypted = encryptedCheck)) }
        }
        return try {
            client.newCall(builder.build()).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                extractSessionToken(respBody)?.let { if (it.isNotBlank()) sessionToken = it }
                ZtePostOutcome(resp.code, respBody, resp.isSuccessful && isZteWriteAccepted(respBody))
            }
        } catch (e: IOException) {
            ZtePostOutcome(0, "", false, e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Refreshes the page token, posts using RSA Check -> plain SHA-256 Check -> unsigned fallbacks
     * (matching ZXHN H188A V6.0 firmware variants), and retries once after a fresh login on SessionTimeout.
     */
    private suspend fun applyZteForm(
        credentials: RouterCredentials,
        base: String,
        viewTag: String,
        tagQuery: String,
        fields: List<Pair<String, String>>,
        withCheck: Boolean = true,
        allowRelogin: Boolean = true
    ): ZtePostOutcome {
        warmMenuView(base, viewTag)
        val modes = if (withCheck) {
            listOf(true to true, true to false, false to false)
        } else {
            listOf(false to false)
        }
        var lastOut = ZtePostOutcome(0, "", false)
        for ((useCheck, encrypted) in modes) {
            lastOut = postZteForm(base, tagQuery, fields, withCheck = useCheck, encryptedCheck = encrypted)
            if (lastOut.accepted || lastOut.httpCode == 0) return lastOut
            val sessionExpired = lastOut.body.isNotBlank() && (
                isZteSessionTimeout(lastOut.body) ||
                    lastOut.body.contains("loginWrapper", ignoreCase = true) ||
                    lastOut.body.contains("login_entry", ignoreCase = true)
                )
            if (sessionExpired) break
        }
        if (!allowRelogin || credentials.password.isBlank()) return lastOut
        val sessionExpired = lastOut.httpCode > 0 && lastOut.body.isNotBlank() && (
            isZteSessionTimeout(lastOut.body) ||
                lastOut.body.contains("loginWrapper", ignoreCase = true) ||
                lastOut.body.contains("login_entry", ignoreCase = true)
            )
        if (!sessionExpired) return lastOut
        sessionToken = ""
        if (!login(credentials).success) return lastOut
        warmMenuView(base, viewTag)
        for ((useCheck, encrypted) in modes) {
            lastOut = postZteForm(base, tagQuery, fields, withCheck = useCheck, encryptedCheck = encrypted)
            if (lastOut.accepted || lastOut.httpCode == 0) return lastOut
        }
        return lastOut
    }

    /** Builds an Apply form preserving live XML `<Instance>` fields and overriding only changed keys. */
    private fun buildZteInstanceForm(
        block: String?,
        overrides: Map<String, String>,
        fallbackInstId: String? = null
    ): List<Pair<String, String>> {
        val fields = LinkedHashMap<String, String>()
        fields["IF_ACTION"] = "Apply"
        if (!block.isNullOrBlank()) {
            for ((k, v) in extractZteInstanceFields(block)) {
                fields[k] = v
            }
        }
        if (!fields.containsKey("_InstID") && !fallbackInstId.isNullOrBlank()) {
            fields["_InstID"] = fallbackInstId
        }
        for ((k, v) in overrides) fields[k] = v
        return fields.entries.map { it.key to it.value }
    }

    private fun zteOutcomeReason(out: ZtePostOutcome, tag: String): String =
        if (out.httpCode == 0) "network error: ${out.networkError.ifBlank { "unknown" }}"
        else describeZteWriteFailure(tag, out.httpCode, out.body)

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

        // Verified WAN DNS field (comma-separated) from wan_internetstatus_lua.lua; DHCP tag kept as fallback
        warmMenuView(base, "ethWanStatus&Menu3Location=0")
        val wanDnsXml = httpGetText("$base/?_type=menuData&_tag=wan_internetstatus_lua.lua&TypeUplink=2&pageType=1&_=${nextGuid()}", base)
        val wanDns = extractPara(wanDnsXml, "DNSServers").orEmpty()
            .split(",").map { it.trim() }.filter { it.isNotBlank() }
        val dhcpXml = httpGetText("$base/?_type=menuData&_tag=localnet_lan_dhcps_lua.lua&_=${nextGuid()}", base)
        val dns1 = wanDns.getOrNull(0) ?: extractPara(dhcpXml, "DNSServer1")?.takeIf { it.isNotBlank() } ?: "192.168.1.1"
        val dns2 = wanDns.getOrNull(1) ?: extractPara(dhcpXml, "DNSServer2")?.takeIf { it.isNotBlank() }.orEmpty()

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
            val (_, confirmedSsidXml) = fetchZteSsidConfXml(base)
            val basicXml = httpGetText("$base/?_type=menuData&_tag=wlan_wlanbasicadconf_lua.lua&_=${nextGuid()}", base)
                .ifBlank { httpGetText("$base/?_type=menuData&_tag=wlan_basic_lua.lua&_=${nextGuid()}", base) }
            val effectiveSsidXml = confirmedSsidXml.ifBlank { basicXml }
            val wifiSettings = parseZteWifiSettings(basicXml, effectiveSsidXml)
            val (enc24, enc5) = parseZteBandEncryptions(effectiveSsidXml)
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
                if (!ensureLoggedIn(credentials, base)) {
                    return@runCatching DriverActionResult(false, "ZTE login failed — opening router admin WebView", fallbackRequired = true)
                }
                val (tag, xml) = fetchZteSsidConfXml(base)
                val entries = parseZteApEntries(xml)
                val targets = listOfNotNull(
                    findPrimaryZteAp(entries, is5Ghz = false),
                    findPrimaryZteAp(entries, is5Ghz = true)
                ).distinctBy { it.instId }
                if (targets.isEmpty()) {
                    val reason = if (xml.isBlank()) "no response from $tag" else "no primary AP instance found in $tag"
                    return@runCatching DriverActionResult(
                        false,
                        "ZTE Wi-Fi toggle failed ($reason) — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
                val failures = mutableListOf<String>()
                for (ap in targets) {
                    val fields = buildZteSsidForm(ap, mapOf("Enable" to if (enabled) "1" else "0"))
                    val out = applyZteForm(credentials, base, "wlanConfig&Menu3Location=0", tag, fields)
                    if (!out.accepted) failures += "${ap.instId}: ${zteOutcomeReason(out, tag)}"
                }
                if (failures.isEmpty()) {
                    DriverActionResult(true, if (enabled) "ZTE Wi-Fi updated" else "ZTE Wi-Fi disabled")
                } else {
                    DriverActionResult(
                        false,
                        "ZTE Wi-Fi toggle failed (${failures.joinToString("; ")}) — opening router admin WebView",
                        fallbackRequired = true
                    )
                }
            }.getOrElse { DriverActionResult(false, "ZTE Wi-Fi error: ${it.message ?: it.javaClass.simpleName} — opening router admin WebView", fallbackRequired = true) }
        }

    override suspend fun getMainWifiSettings(credentials: RouterCredentials): RouterWifiSettings? =
        withContext(Dispatchers.IO) {
            val base = credentials.baseUrl.trimEnd('/')
            if (!ensureLoggedIn(credentials, base)) return@withContext null
            runCatching {
                warmMenuView(base, "wlanConfig&Menu3Location=0")
                val (_, confirmedSsidXml) = fetchZteSsidConfXml(base)
                val basicXml = httpGetText("$base/?_type=menuData&_tag=wlan_wlanbasicadconf_lua.lua&_=${nextGuid()}", base)
                    .ifBlank { httpGetText("$base/?_type=menuData&_tag=wlan_basic_lua.lua&_=${nextGuid()}", base) }
                val effectiveSsidXml = confirmedSsidXml.ifBlank { basicXml }
                val parsed = parseZteWifiSettings(basicXml, effectiveSsidXml)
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
            val failures = mutableListOf<String>()
            // Primary path: the verified SSID Apply write on the guest AP instance from wlan_wlansssidconf_lua.lua
            val (tag, xml) = fetchZteSsidConfXml(base)
            val entries = parseZteApEntries(xml)
            val guestAp = entries.firstOrNull { it.guest }
            if (guestAp != null) {
                val overrides = mutableMapOf(
                    "Enable" to if (enabled) "1" else "0",
                    "VapIsolationEnable" to if (clientIsolation) "1" else "0",
                    "GuestWifi" to "1"
                )
                if (ssid.isNotBlank()) overrides["ESSID"] = ssid.trim()
                if (password.isNotBlank()) overrides["KeyPassphrase"] = password
                val fields = buildZteSsidForm(guestAp, overrides)
                val out = applyZteForm(credentials, base, "wlanConfig&Menu3Location=0", tag, fields)
                if (out.accepted) {
                    return@runCatching DriverActionResult(
                        true,
                        if (enabled) "ZTE Guest Wi-Fi '${ssid.trim()}' ON" else "ZTE Guest Wi-Fi OFF"
                    )
                }
                failures += "${guestAp.instId}: ${zteOutcomeReason(out, tag)}"
            } else {
                val reason = if (xml.isBlank()) "no response from $tag" else "no guest AP instance found in $tag (${entries.size} AP found)"
                failures += reason
            }
            // Legacy unverified endpoint (kept for older firmwares), reason reported if it fails too
            val limitKbps = (maxSpeedMbps.coerceIn(1, 500)) * 1024
            val legacyFields = listOf(
                "IF_ACTION" to "Apply",
                "Enable" to if (enabled) "1" else "0",
                "ESSID" to ssid,
                "KeyPassphrase" to password,
                "VapIsolationEnable" to if (clientIsolation) "1" else "0",
                "DownRateLimit" to limitKbps.toString(),
                "UpRateLimit" to limitKbps.toString()
            )
            val legacyOut = applyZteForm(credentials, base, "wlanConfig&Menu3Location=0", "wlan_guest_lua.lua", legacyFields)
            if (legacyOut.accepted) {
                return@runCatching DriverActionResult(
                    true,
                    if (enabled) "ZTE Guest Wi-Fi '$ssid' ON (${maxSpeedMbps} Mbps)" else "ZTE Guest Wi-Fi OFF"
                )
            }
            failures += "wlan_guest_lua.lua: ${zteOutcomeReason(legacyOut, "wlan_guest_lua.lua")}"
            DriverActionResult(
                false,
                "ZTE Guest Wi-Fi rejected (${failures.joinToString("; ")}) — opening WebView",
                fallbackRequired = true
            )
        }.getOrElse { DriverActionResult(false, "ZTE Guest Wi-Fi error: ${it.message ?: it.javaClass.simpleName} — opening WebView", fallbackRequired = true) }
    }

    override suspend fun setWpsEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                if (!ensureLoggedIn(credentials, base)) {
                    return@runCatching DriverActionResult(false, "ZTE login failed — open WebView", fallbackRequired = true)
                }
                val flag = if (enabled) "1" else "0"
                val endpoints = listOf(
                    "wlanWps&Menu3Location=0" to "wlan_wps_lua.lua",
                    "wlanConfig&Menu3Location=0" to "wlan_wps_lua.lua"
                )
                val failures = mutableListOf<String>()
                for ((idx, endpoint) in endpoints.withIndex()) {
                    val (viewTag, tag) = endpoint
                    warmMenuView(base, viewTag)
                    val xml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
                    val blocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                        .findAll(xml).map { it.groupValues[1] }
                        .filter { !(extractPara(it, "_InstID") ?: extractPara(it, "InstId")).isNullOrBlank() }
                        .toList()
                    if (blocks.isNotEmpty()) {
                        var anyAccepted = false
                        val innerFailures = mutableListOf<String>()
                        for (block in blocks) {
                            val fields = buildZteInstanceForm(
                                block = block,
                                overrides = mapOf("Enable" to flag, "WPSEnable" to flag)
                            )
                            val out = applyZteForm(credentials, base, viewTag, tag, fields, allowRelogin = idx == 0)
                            if (out.accepted) anyAccepted = true
                            else innerFailures += zteOutcomeReason(out, tag)
                        }
                        if (anyAccepted && innerFailures.isEmpty()) {
                            return@runCatching DriverActionResult(true, if (enabled) "WPS enabled on ZTE" else "WPS disabled on ZTE")
                        }
                        failures += innerFailures
                    } else {
                        val fields = listOf(
                            "IF_ACTION" to "Apply",
                            "Enable" to flag,
                            "WPSEnable" to flag
                        )
                        val out = applyZteForm(credentials, base, viewTag, tag, fields, allowRelogin = idx == 0)
                        if (out.accepted) {
                            return@runCatching DriverActionResult(true, if (enabled) "WPS enabled on ZTE" else "WPS disabled on ZTE")
                        }
                        failures += "$tag: ${zteOutcomeReason(out, tag)}"
                    }
                }
                DriverActionResult(
                    false,
                    "ZTE WPS update rejected (${failures.joinToString("; ")}) — open WebView",
                    fallbackRequired = true
                )
            }.getOrElse { DriverActionResult(false, "ZTE WPS update failed: ${it.message ?: it.javaClass.simpleName} — open WebView", fallbackRequired = true) }
        }

    override suspend fun setUpnpEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = credentials.baseUrl.trimEnd('/')
                if (!ensureLoggedIn(credentials, base)) {
                    return@runCatching DriverActionResult(false, "ZTE login failed — open WebView", fallbackRequired = true)
                }
                val flag = if (enabled) "1" else "0"
                val failures = mutableListOf<String>()
                for ((idx, endpoint) in ZTE_UPNP_ENDPOINTS.withIndex()) {
                    val (viewTag, dataTag) = endpoint
                    warmMenuView(base, viewTag)
                    val existingXml = httpGetText("$base/?_type=menuData&_tag=$dataTag&_=${nextGuid()}", base)
                    val firstBlock = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                        .find(existingXml)?.groupValues?.getOrNull(1)
                    val fields = buildZteInstanceForm(
                        block = firstBlock,
                        overrides = mapOf(
                            "Enable" to flag,
                            "EnableUPnP" to flag,
                            "UpnpEnable" to flag
                        )
                    )
                    val out = applyZteForm(credentials, base, viewTag, dataTag, fields, allowRelogin = idx == 0)
                    val respBody = out.body
                    val explicitlyAccepted = out.httpCode in 200..299 &&
                        respBody.contains("IF_ERRORSTR", ignoreCase = true) &&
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
                        failures += "$dataTag: read-back=$verified after SUCC"
                    } else {
                        failures += "$dataTag: ${zteOutcomeReason(out, dataTag)}"
                    }
                }
                DriverActionResult(
                    false,
                    "ZTE UPnP update rejected (${failures.joinToString("; ")}) — open WebView",
                    fallbackRequired = true
                )
            }.getOrElse {
                DriverActionResult(
                    false,
                    "ZTE UPnP update failed: ${it.message ?: it.javaClass.simpleName} — open WebView",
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
            val endpoints = listOf(
                "wlanBasic&Menu3Location=0" to "wlan_wlanbasicadconf_lua.lua",
                "wlanConfig&Menu3Location=0" to ZTE_WLAN_SSID_TAG,
                "wlanBasic&Menu3Location=0" to "wlan_basic_lua.lua"
            )
            val failures = mutableListOf<String>()
            for ((index, endpoint) in endpoints.withIndex()) {
                val (viewTag, tag) = endpoint
                warmMenuView(base, viewTag)
                val xml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
                val matchingBlock = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                    .findAll(xml)
                    .map { it.groupValues[1] }
                    .firstOrNull { block ->
                        val id = (extractPara(block, "_InstID") ?: extractPara(block, "InstId")).orEmpty()
                        id.equals(instId, ignoreCase = true)
                    }
                val fields = buildZteInstanceForm(
                    block = matchingBlock,
                    fallbackInstId = instId,
                    overrides = mapOf(
                        "Channel" to if (isAuto) "0" else channel.toString(),
                        "AutoChannelEnabled" to if (isAuto) "1" else "0",
                        "AutoChannelEnable" to if (isAuto) "1" else "0"
                    )
                )
                val out = applyZteForm(
                    credentials = credentials,
                    base = base,
                    viewTag = viewTag,
                    tagQuery = tag,
                    fields = fields,
                    allowRelogin = index == 0
                )
                if (out.accepted) {
                    return@runCatching DriverActionResult(true, "ZTE $bandLabel channel set to $chLabel")
                }
                failures += "$tag: ${zteOutcomeReason(out, tag)}"
            }
            DriverActionResult(
                false,
                "ZTE $bandLabel channel change rejected (${failures.joinToString("; ")}) — open WebView",
                fallbackRequired = true
            )
        }.getOrElse { DriverActionResult(false, "ZTE $bandLabel channel change failed: ${it.message ?: it.javaClass.simpleName} — open WebView", fallbackRequired = true) }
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
            val (tag, xml) = fetchZteSsidConfXml(base)
            val entries = parseZteApEntries(xml)
            val target = findPrimaryZteAp(entries, is5Ghz = is5Ghz)
            if (target == null) {
                val reason = if (xml.isBlank()) "no response from $tag" else "no primary AP instance found in $tag (${entries.size} AP found)"
                return@runCatching DriverActionResult(
                    false,
                    "ZTE $bandLabel Wi-Fi update failed ($reason) — open WebView",
                    fallbackRequired = true
                )
            }
            val overrides = mutableMapOf(
                "Enable" to "1",
                "ESSID" to cleanSsid
            )
            if (password.isNotBlank()) overrides["KeyPassphrase"] = password
            val fields = buildZteSsidForm(target, overrides)
            val out = applyZteForm(credentials, base, "wlanConfig&Menu3Location=0", tag, fields)
            if (out.accepted) {
                DriverActionResult(true, "ZTE $bandLabel Wi-Fi updated to '$cleanSsid'")
            } else {
                DriverActionResult(
                    false,
                    "ZTE $bandLabel Wi-Fi update failed (${target.instId}: ${zteOutcomeReason(out, tag)}) — open WebView",
                    fallbackRequired = true
                )
            }
        }.getOrElse {
            DriverActionResult(
                false,
                "ZTE $bandLabel Wi-Fi update failed: ${it.message ?: it.javaClass.simpleName} — open WebView",
                fallbackRequired = true
            )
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
            val endpoints = listOf(
                "localNet&Menu3Location=0" to "localnet_lan_dhcps_lua.lua",
                "localNet&Menu3Location=0" to "lan_dhcps_lua.lua"
            )
            val failures = mutableListOf<String>()
            for ((index, endpoint) in endpoints.withIndex()) {
                val (viewTag, tag) = endpoint
                warmMenuView(base, viewTag)
                val xml = httpGetText("$base/?_type=menuData&_tag=$tag&_=${nextGuid()}", base)
                val dhcpBlock = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                    .findAll(xml)
                    .map { it.groupValues[1] }
                    .firstOrNull { block ->
                        block.contains("DNSServer", ignoreCase = true) ||
                            block.contains("SerIPAddress", ignoreCase = true) ||
                            block.contains("MinAddress", ignoreCase = true)
                    } ?: Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                        .find(xml)?.groupValues?.getOrNull(1)
                val fields = buildZteInstanceForm(
                    block = dhcpBlock,
                    overrides = mapOf(
                        "DNSServer1" to primaryDns,
                        "DNSServer2" to secondaryDns,
                        "SerIPAddress1" to primaryDns,
                        "SerIPAddress2" to secondaryDns,
                        "DnsServerSource" to "0",
                        "DnsServerEnable" to "1"
                    )
                )
                val out = applyZteForm(credentials, base, viewTag, tag, fields, allowRelogin = index == 0)
                if (out.accepted) {
                    return@runCatching DriverActionResult(true, "ZTE DNS set to $primaryDns / $secondaryDns")
                }
                failures += "$tag: ${zteOutcomeReason(out, tag)}"
            }
            DriverActionResult(
                false,
                "Could not update ZTE DNS automatically (${failures.joinToString("; ")}) — set $primaryDns / $secondaryDns in WebView",
                fallbackRequired = true
            )
        }.getOrElse {
            DriverActionResult(false, "Set ZTE DNS to $primaryDns / $secondaryDns failed: ${it.message ?: it.javaClass.simpleName}", fallbackRequired = true)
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
        /** Verified ZTE H288A/H168A-family WLAN SSID/RADIO config tag (captured from router web UI). */
        const val ZTE_WLAN_SSID_TAG = "wlan_wlansssidconf_lua.lua"
        /** Legacy/typo spelling kept only as a read fallback. */
        const val ZTE_WLAN_SSID_TAG_LEGACY = "wlan_wlanssidconf_lua.lua"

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

        fun extractZteErrorStr(body: String): String {
            if (body.isBlank()) return ""
            return Regex("""<IF_ERRORSTR>\s*([^<]*?)\s*</IF_ERRORSTR>""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        fun extractZteErrorId(body: String): String {
            if (body.isBlank()) return ""
            return Regex("""<IF_ERRORID>\s*([^<]*?)\s*</IF_ERRORID>""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        fun isZteWriteAccepted(body: String): Boolean {
            if (body.contains("login_entry", ignoreCase = true) ||
                body.contains("login_error", ignoreCase = true) ||
                body.contains("loginWrapper", ignoreCase = true)
            ) {
                return false
            }
            // ZTE write replies always carry a result status; a missing status is not success.
            val err = extractZteErrorStr(body)
            if (err.isBlank()) return false
            return err.equals("SUCC", ignoreCase = true) ||
                err.equals("SUCCESS", ignoreCase = true) ||
                err.equals("OK", ignoreCase = true)
        }

        /**
         * Human-readable reason for a failed ZTE write: which tag was called, HTTP code,
         * router IF_ERRORSTR / IF_ERRORID, and hints for empty body or login page replies.
         * Never includes credentials or response values other than the status codes.
         */
        fun describeZteWriteFailure(tag: String, httpCode: Int, body: String): String {
            val parts = mutableListOf<String>()
            parts += "tag=$tag"
            parts += "HTTP $httpCode"
            if (body.isBlank()) {
                parts += "empty response"
            } else {
                val errStr = extractZteErrorStr(body)
                val errId = extractZteErrorId(body)
                if (errStr.isNotBlank()) parts += "IF_ERRORSTR=$errStr"
                if (errId.isNotBlank() && errId != "0") parts += "IF_ERRORID=$errId"
                if (errStr.isBlank()) parts += "no IF_ERRORSTR in response"
                if (errStr.equals("SessionTimeout", ignoreCase = true) || body.contains("loginWrapper", ignoreCase = true)) {
                    parts += "session expired or endpoint not present on this firmware"
                }
                if (body.contains("login_entry", ignoreCase = true) || body.contains("login_error", ignoreCase = true)) {
                    parts += "login page returned (not authenticated)"
                }
            }
            return parts.joinToString(", ")
        }

        /** Extracts all ParaName/ParaValue pairs from one ZTE XML `<Instance>` block, in order. */
        fun extractZteInstanceFields(block: String): List<Pair<String, String>> {
            val fields = mutableListOf<Pair<String, String>>()
            val pairRegex = Regex(
                """<ParaName>(.*?)</ParaName>\s*(?:<ParaValue>(.*?)</ParaValue>|<ParaValue\s*/>)""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            for (m in pairRegex.findAll(block)) {
                val name = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (name.isBlank()) continue
                fields += name to m.groupValues.getOrNull(2).orEmpty().trim()
            }
            return fields
        }

        /** Finds the real `_InstID` of a MAC filter rule matching [normalizedMac] in ZTE Lua XML. */
        fun findZteMacFilterInstId(xml: String, normalizedMac: String): String? {
            if (xml.isBlank() || normalizedMac.isBlank()) return null
            val target = DeviceDeduplicator.normalizeMac(normalizedMac)
            val blocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(xml).map { it.groupValues[1] }
            for (block in blocks) {
                val macValue = (extractPara(block, "MACAddress")
                    ?: extractPara(block, "MacAddr")
                    ?: extractPara(block, "SrcMac")
                    ?: extractPara(block, "SourceMAC")).orEmpty()
                if (macValue.isNotBlank() && DeviceDeduplicator.normalizeMac(macValue).equals(target, ignoreCase = true)) {
                    val instId = (extractPara(block, "_InstID") ?: extractPara(block, "InstId")).orEmpty()
                    if (instId.isNotBlank()) return instId
                }
            }
            return null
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
            val allBlocks = Regex("""<Instance>(.*?)</Instance>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(ssidXml + "\n" + basicXml)
                .map { it.groupValues[1] }
                .toList()

            fun instOf(block: String): String =
                (extractPara(block, "_InstID") ?: extractPara(block, "InstId")).orEmpty()

            // Verified H288A-family shape: passphrase lives in DEV.WIFI.APn.PSK1 (KeyPassphrase)
            val pskByAp = mutableMapOf<String, String>()
            for (block in allBlocks) {
                val lower = instOf(block).lowercase()
                if (lower.contains(".psk")) {
                    val key = extractPara(block, "KeyPassphrase") ?: extractPara(block, "PreSharedKey").orEmpty()
                    if (key.isNotBlank()) pskByAp[lower.substringBeforeLast(".psk", lower)] = key
                }
            }

            val guestAps = mutableSetOf<String>()
            for (block in allBlocks) {
                val lower = instOf(block).lowercase()
                val m = Regex("""^dev\.guestwifi(\d+)$""").find(lower)
                if (m != null && (extractPara(block, "GuestWifi") ?: "").trim() == "1") {
                    guestAps += "dev.wifi.ap${m.groupValues[1]}"
                }
            }

            var ssid24 = ""
            var pass24 = ""
            var ssid5 = ""
            var pass5 = ""
            var ch24 = 0
            var ch5 = 0
            var auto24 = false
            var auto5 = false

            val apBlocks = allBlocks
                .filter { Regex("""^dev\.wifi\.ap\d+$""").matches(instOf(it).lowercase()) }
                .sortedBy { block ->
                    val inst = instOf(block).lowercase()
                    if (inst.endsWith("ap1") || inst.endsWith("ap5")) 0 else 1
                }

            for (block in apBlocks) {
                val inst = instOf(block)
                val lower = inst.lowercase()
                val view = extractPara(block, "WLANViewName").orEmpty().lowercase()
                val isGuest = guestAps.contains(lower) ||
                    (extractPara(block, "GuestWifi") ?: "").trim() == "1" ||
                    !extractPara(block, "_InstID_GUEST").isNullOrBlank()
                if (isGuest) continue
                val bandIs5 = view.contains("rd2") || lower.endsWith("ap5") || lower.contains("wlan5")
                val bandIs24 = view.contains("rd1") || lower.endsWith("ap1") || lower.contains("wlan1")
                val essid = extractPara(block, "ESSID").orEmpty()
                val inlineKey = extractPara(block, "KeyPassphrase") ?: extractPara(block, "PreSharedKey").orEmpty()
                val key = inlineKey.ifBlank { pskByAp[lower].orEmpty() }
                if (bandIs5) {
                    if (ssid5.isBlank() && essid.isNotBlank()) ssid5 = essid
                    if (pass5.isBlank() && key.isNotBlank()) pass5 = key
                } else if (bandIs24) {
                    if (ssid24.isBlank() && essid.isNotBlank()) ssid24 = essid
                    if (pass24.isBlank() && key.isNotBlank()) pass24 = key
                }
            }

            if (ssid24.isBlank()) ssid24 = extractPara(ssidXml, "ESSID").orEmpty()

            for (block in allBlocks) {
                val instId = instOf(block).lowercase()
                val isGuestBlock = guestAps.contains(instId) ||
                    (instId.matches(Regex("""^dev\.wifi\.ap\d+$""")) && (
                        (extractPara(block, "GuestWifi") ?: "").trim() == "1" ||
                            !extractPara(block, "_InstID_GUEST").isNullOrBlank()
                        ))
                if (isGuestBlock) continue
                val ch = extractPara(block, "Channel")?.toIntOrNull() ?: 0
                val auto = (extractPara(block, "AutoChannelEnabled")
                    ?: extractPara(block, "AutoChannelEnable") ?: "").trim() == "1"
                if (instId.contains("rd2") || instId.contains("5g") || ch in 36..165) {
                    if (ch > 0) ch5 = ch
                    if (auto) auto5 = true
                } else if (instId.contains("rd1") || instId.contains("2g") || ch in 1..13) {
                    if (ch > 0) ch24 = ch
                    if (auto) auto24 = true
                }
            }

            if (ssid24.isBlank() && ssid5.isBlank() && ch24 == 0 && ch5 == 0) return null
            return RouterWifiSettings(
                radio24 = WifiRadioInfo(
                    band = "2.4G",
                    ssid = ssid24,
                    password = pass24,
                    channel = ch24,
                    autoChannel = auto24 || ch24 == 0
                ),
                radio5 = WifiRadioInfo(
                    band = "5G",
                    ssid = ssid5,
                    password = pass5,
                    channel = ch5,
                    autoChannel = auto5 || ch5 == 0,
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
         * independently for 2.4 GHz (RD1) and 5 GHz (RD2) from ZTE `wlan_wlansssidconf_lua.lua`
         * (and the legacy `wlan_wlanssidconf_lua.lua` spelling).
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
                if (!Regex("""^dev\.wifi\.ap\d+$""").matches(instId)) continue
                val isGuest = (extractPara(block, "GuestWifi") ?: "").trim() == "1" ||
                    !extractPara(block, "_InstID_GUEST").isNullOrBlank()
                if (isGuest) continue
                val label = normalizeZteEncryptionLabel(block) ?: continue
                val view = extractPara(block, "WLANViewName").orEmpty().lowercase()
                val bandIs5 = view.contains("rd2") || instId.contains("ap5") || instId.contains("wlan5") || instId.endsWith(".5")
                val bandIs24 = view.contains("rd1") || instId.contains("ap1") || instId.contains("wlan1") || instId.endsWith(".1")
                if (bandIs5) {
                    if (enc5 == null) enc5 = label
                } else if (bandIs24) {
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
