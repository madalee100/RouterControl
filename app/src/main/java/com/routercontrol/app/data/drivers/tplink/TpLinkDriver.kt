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
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Unified driver for TP-Link routers, Range Extenders (RE200, RE315, RE305, RE450, TL-WA850RE),
 * Archer, Deco, and Mercusys nodes.
 *
 * Supports 4 firmware protocols automatically with per-device session isolation:
 *  1. TDDP JSON (`/stok=<stok>/ds`) — Mercusys & newer Archer JSON firmwares
 *  2. LuCI AES+RSA (`/cgi-bin/luci/;stok=<stok>/...` with `form=keys` + `form=auth`) — RE315, RE200 v5+
 *  3. LuCI RSA (`/cgi-bin/luci/;stok=<stok>/...` with `form=keys`) — RE200 v2–v4, RE305, older Archer LuCI
 *  4. Classic UserRpm (`/userRpm/SysRebootRpm.htm`) — RE200 v1, TL-WA850RE, TL-WR840N/841N
 */
class TpLinkDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private enum class TpLinkProtocol {
        UNKNOWN,
        TDDP_JSON,
        LUCI_AES,
        LUCI_RSA,
        CLASSIC_USERRPM
    }

    private data class TpLinkSession(
        val protocol: TpLinkProtocol = TpLinkProtocol.UNKNOWN,
        val stok: String = "",
        val cookieHeader: String = "",
        val aesKey: String = "",
        val aesIv: String = "",
        val aesHash: String = "",
        val signModulusHex: String = "",
        val signExponentHex: String = "",
        val seq: Long = 0L
    )

    private val client = RouterHttpClientFactory.createLocalRouterClient()
    private val sessions = ConcurrentHashMap<String, TpLinkSession>()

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

    private fun baseKey(baseUrl: String): String = baseUrl.trim().trimEnd('/').lowercase()

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val rootMatched = runCatching {
            client.newCall(Request.Builder().url("$base/").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                val server = resp.header("Server").orEmpty().lowercase()
                val wwwAuth = resp.header("WWW-Authenticate").orEmpty().lowercase()
                matchesTpLinkFingerprint(body, server, wwwAuth)
            }
        }.getOrDefault(false)
        if (rootMatched) return@withContext true

        // Fallback: directly probe LuCI keys endpoint used by RE200 / RE315 / RE305
        runCatching {
            val req = Request.Builder()
                .url("$base/cgi-bin/luci/;stok=/login?form=keys")
                .header("Referer", "$base/webpages/login.html")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(FormBody.Builder().add("operation", "read").build())
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                resp.isSuccessful && extractRsaKeyPair(body, "password") != null
            }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val key = baseKey(base)

        // 1. Try TP-Link LuCI (RE315, RE200 v2–v5, RE305, Archer C/AX)
        val luciResult = loginLuci(base, credentials.username, credentials.password)
        if (luciResult.first.success && luciResult.second != null) {
            sessions[key] = luciResult.second!!
            return@withContext luciResult.first
        }

        // 2. Try TDDP JSON (Mercusys / newer TP-Link JSON API)
        val tddpResult = loginTddp(base, credentials.password)
        if (tddpResult.first.success && tddpResult.second != null) {
            sessions[key] = tddpResult.second!!
            return@withContext tddpResult.first
        }

        // 3. Try Classic UserRpm (RE200 v1, TL-WA850RE, TL-WR840N/841N)
        val classicResult = loginClassicUserRpm(base, credentials.username, credentials.password)
        if (classicResult.first.success && classicResult.second != null) {
            sessions[key] = classicResult.second!!
            return@withContext classicResult.first
        }

        // Return the most informative failure message
        if (luciResult.first.message.contains("LuCI", ignoreCase = true) &&
            !luciResult.first.message.contains("not found", ignoreCase = true)
        ) {
            luciResult.first
        } else {
            tddpResult.first
        }
    }

    private fun loginTddp(base: String, password: String): Pair<DriverActionResult, TpLinkSession?> =
        runCatching {
            val payload = """{"method":"do","login":{"password":"$password"}}"""
            val req = Request.Builder()
                .url("$base/")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val token = Regex(""""stok"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1).orEmpty()
                val cookie = extractCookieHeader(resp.headers("Set-Cookie"))
                if (resp.isSuccessful && (token.isNotBlank() || body.contains("\"error_code\":0"))) {
                    DriverActionResult(true, "Logged in to TP-Link / Mercusys") to TpLinkSession(
                        protocol = TpLinkProtocol.TDDP_JSON,
                        stok = token,
                        cookieHeader = cookie
                    )
                } else {
                    DriverActionResult(false, "TP-Link auth rejected (HTTP ${resp.code})") to null
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link login failed") to null }

    private fun loginLuci(
        base: String,
        rawUsername: String,
        password: String
    ): Pair<DriverActionResult, TpLinkSession?> {
        if (password.isBlank()) {
            return DriverActionResult(false, "TP-Link LuCI password is empty") to null
        }

        val keysResp = runCatching {
            val req = Request.Builder()
                .url("$base/cgi-bin/luci/;stok=/login?form=keys")
                .header("Referer", "$base/webpages/login.html")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(FormBody.Builder().add("operation", "read").build())
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
        }.getOrDefault("")

        val pwdKeyPair = extractRsaKeyPair(keysResp, "password")
            ?: return DriverActionResult(false, "TP-Link LuCI endpoint not found") to null

        val usernameKeyExists = keysResp.contains("\"username\"") &&
            extractRsaKeyPair(keysResp, "username") != null
        val effectiveUser = rawUsername.ifBlank { "admin" }
        val encPwd = encryptRsaPkcs1Hex(password, pwdKeyPair.first, pwdKeyPair.second)
            ?: encryptRsaNoPaddingHex(password, pwdKeyPair.first, pwdKeyPair.second)
            ?: return DriverActionResult(false, "TP-Link LuCI RSA encryption failed") to null

        // Check if firmware uses encrypted AES+RSA signing (`form=auth` — RE315 & RE200 v5+)
        val authResp = runCatching {
            val req = Request.Builder()
                .url("$base/cgi-bin/luci/;stok=/login?form=auth")
                .header("Referer", "$base/webpages/login.html")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(FormBody.Builder().add("operation", "read").build())
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
        }.getOrDefault("")

        val signKeyPair = extractRsaKeyPair(authResp, "key")
        val seqVal = Regex(""""seq"\s*:\s*(\d+)""").find(authResp)?.groupValues?.getOrNull(1)?.toLongOrNull()

        if (signKeyPair != null && seqVal != null) {
            val aesRes = loginLuciAes(
                base = base,
                effectiveUser = effectiveUser,
                password = password,
                encPwd = encPwd,
                signKeyPair = signKeyPair,
                seq = seqVal,
                includeUsername = usernameKeyExists
            )
            if (aesRes.first.success) return aesRes
        }

        // Standard unencrypted LuCI login (RE200 v2/v3/v4, RE305, older Archer)
        return loginLuciPlain(base, effectiveUser, encPwd, usernameKeyExists, pwdKeyPair)
    }

    private fun loginLuciAes(
        base: String,
        effectiveUser: String,
        password: String,
        encPwd: String,
        signKeyPair: Pair<String, String>,
        seq: Long,
        includeUsername: Boolean
    ): Pair<DriverActionResult, TpLinkSession?> = runCatching {
        val aesKey = randomDigits(16)
        val aesIv = randomDigits(16)
        val aesHash = md5Hex(effectiveUser + password)

        val plainData = buildString {
            append("operation=login")
            if (includeUsername) append("&username=").append(effectiveUser)
            append("&password=").append(encPwd)
        }
        val encData = aesCbcEncryptBase64(plainData, aesKey, aesIv)
            ?: return DriverActionResult(false, "TP-Link LuCI AES encryption failed") to null
        val signPlain = "k=$aesKey&i=$aesIv&h=$aesHash&s=${seq + encData.length}"
        val sign = encryptRsaChunkedHex(signPlain, signKeyPair.first, signKeyPair.second)
            ?: return DriverActionResult(false, "TP-Link LuCI sign encryption failed") to null

        val req = Request.Builder()
            .url("$base/cgi-bin/luci/;stok=/login?form=login")
            .header("Referer", "$base/webpages/login.html")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(
                FormBody.Builder()
                    .add("sign", sign)
                    .add("data", encData)
                    .build()
            )
            .build()

        client.newCall(req).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            val cookie = extractCookieHeader(resp.headers("Set-Cookie"))
            val encPayload = Regex(""""data"\s*:\s*"([^"]+)"""").find(rawBody)?.groupValues?.getOrNull(1)
            val decrypted = if (!encPayload.isNullOrBlank()) {
                aesCbcDecryptBase64(encPayload, aesKey, aesIv).orEmpty()
            } else {
                rawBody
            }
            val token = extractLuciStok(decrypted).ifBlank { extractLuciStok(rawBody) }
            if (resp.isSuccessful && token.isNotBlank()) {
                DriverActionResult(true, "Logged in to TP-Link Extender (LuCI AES)") to TpLinkSession(
                    protocol = TpLinkProtocol.LUCI_AES,
                    stok = token,
                    cookieHeader = cookie,
                    aesKey = aesKey,
                    aesIv = aesIv,
                    aesHash = aesHash,
                    signModulusHex = signKeyPair.first,
                    signExponentHex = signKeyPair.second,
                    seq = seq
                )
            } else {
                DriverActionResult(false, "TP-Link LuCI auth rejected (HTTP ${resp.code})") to null
            }
        }
    }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link LuCI AES login failed") to null }

    private fun loginLuciPlain(
        base: String,
        effectiveUser: String,
        encPwd: String,
        includeUsername: Boolean,
        userKeyPair: Pair<String, String>
    ): Pair<DriverActionResult, TpLinkSession?> = runCatching {
        val formBuilder = FormBody.Builder()
            .add("operation", "login")
            .add("password", encPwd)
        if (includeUsername) {
            val encUser = encryptRsaPkcs1Hex(effectiveUser, userKeyPair.first, userKeyPair.second) ?: effectiveUser
            formBuilder.add("username", encUser)
        }
        val req = Request.Builder()
            .url("$base/cgi-bin/luci/;stok=/login?form=login")
            .header("Referer", "$base/webpages/login.html")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(formBuilder.build())
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val cookie = extractCookieHeader(resp.headers("Set-Cookie"))
            val token = extractLuciStok(body)
            if (resp.isSuccessful && token.isNotBlank()) {
                DriverActionResult(true, "Logged in to TP-Link Extender (LuCI)") to TpLinkSession(
                    protocol = TpLinkProtocol.LUCI_RSA,
                    stok = token,
                    cookieHeader = cookie
                )
            } else {
                DriverActionResult(false, "TP-Link LuCI auth rejected (HTTP ${resp.code})") to null
            }
        }
    }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link LuCI login failed") to null }

    private fun loginClassicUserRpm(
        base: String,
        rawUsername: String,
        password: String
    ): Pair<DriverActionResult, TpLinkSession?> = runCatching {
        if (password.isBlank()) return DriverActionResult(false, "Empty password") to null
        val user = rawUsername.ifBlank { "admin" }
        val md5Pass = md5Hex(password)
        val cookieToken = Base64.getEncoder().encodeToString("$user:$md5Pass".toByteArray(Charsets.UTF_8))
        val cookieHeader = "Authorization=Basic $cookieToken"
        val req = Request.Builder()
            .url("$base/userRpm/SysRebootRpm.htm")
            .header("Cookie", cookieHeader)
            .header("Referer", "$base/userRpm/MenuRpm.htm")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful && (body.contains("SysRebootRpm", true) || body.contains("Reboot", true))) {
                DriverActionResult(true, "Logged in to TP-Link Classic WebUI") to TpLinkSession(
                    protocol = TpLinkProtocol.CLASSIC_USERRPM,
                    cookieHeader = cookieHeader
                )
            } else {
                DriverActionResult(false, "TP-Link Classic auth rejected (HTTP ${resp.code})") to null
            }
        }
    }.getOrElse { DriverActionResult(false, it.message ?: "TP-Link Classic login failed") to null }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val key = baseKey(base)
        val session = sessions[key] ?: run {
            if (credentials.password.isNotBlank()) login(credentials)
            sessions[key]
        }

        if (session == null || session.protocol == TpLinkProtocol.TDDP_JSON) {
            val apiDevices = runCatching {
                val tok = session?.stok.orEmpty()
                val endpoint = if (tok.isNotBlank()) "$base/stok=$tok/ds" else "$base/ds"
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
        }

        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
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

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val key = baseKey(base)

        var session = sessions[key]
        if (session == null && credentials.password.isNotBlank()) {
            val loginRes = login(credentials)
            if (!loginRes.success) {
                return@withContext DriverActionResult(
                    success = false,
                    message = "TP-Link login failed before reboot: ${loginRes.message}",
                    fallbackRequired = true
                )
            }
            session = sessions[key]
        }

        val firstAttempt = executeRebootForSession(base, session)
        if (firstAttempt.success) return@withContext firstAttempt

        // Session may have expired on the AP — re-login once and retry cleanly
        if (credentials.password.isNotBlank()) {
            sessions.remove(key)
            val reLogin = login(credentials)
            if (reLogin.success) {
                val retryRes = executeRebootForSession(base, sessions[key])
                if (retryRes.success) return@withContext retryRes
                return@withContext retryRes
            }
        }

        firstAttempt
    }

    private suspend fun executeRebootForSession(
        base: String,
        session: TpLinkSession?
    ): DriverActionResult {
        return when (session?.protocol) {
            TpLinkProtocol.LUCI_AES -> rebootLuciAes(base, session)
            TpLinkProtocol.LUCI_RSA -> rebootLuciPlain(base, session)
            TpLinkProtocol.CLASSIC_USERRPM -> rebootClassicUserRpm(base, session)
            TpLinkProtocol.TDDP_JSON, null -> postDsInternal(
                base = base,
                stok = session?.stok.orEmpty(),
                payload = """{"system":{"reboot":null},"method":"do"}""",
                okMsg = "TP-Link rebooting",
                treatIoDropAsSuccess = session?.stok?.isNotBlank() == true
            )
            TpLinkProtocol.UNKNOWN -> DriverActionResult(
                false,
                "TP-Link session protocol unknown",
                fallbackRequired = true
            )
        }
    }

    private fun rebootLuciAes(base: String, session: TpLinkSession): DriverActionResult {
        val paths = listOf(
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=reboot",
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=system"
        )
        for (path in paths) {
            try {
                val plainData = "operation=reboot"
                val encData = aesCbcEncryptBase64(plainData, session.aesKey, session.aesIv)
                    ?: continue
                val signPlain = "h=${session.aesHash}&s=${session.seq + encData.length}"
                val sign = encryptRsaChunkedHex(signPlain, session.signModulusHex, session.signExponentHex)
                    ?: continue

                val reqBuilder = Request.Builder()
                    .url("$base$path")
                    .header("Referer", "$base/webpages/index.html")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Connection", "close")
                    .post(
                        FormBody.Builder()
                            .add("sign", sign)
                            .add("data", encData)
                            .build()
                    )
                if (session.cookieHeader.isNotBlank()) {
                    reqBuilder.header("Cookie", session.cookieHeader)
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val encPayload = Regex(""""data"\s*:\s*"([^"]+)"""").find(raw)?.groupValues?.getOrNull(1)
                    val decoded = if (!encPayload.isNullOrBlank()) {
                        aesCbcDecryptBase64(encPayload, session.aesKey, session.aesIv).orEmpty()
                    } else {
                        raw
                    }
                    if (resp.isSuccessful && isTpLinkLuciRebootOk(decoded.ifBlank { raw })) {
                        sessions.remove(baseKey(base))
                        return DriverActionResult(true, "TP-Link Extender rebooting")
                    }
                }
            } catch (_: IOException) {
                // Extenders frequently drop TCP immediately once reboot is accepted
                sessions.remove(baseKey(base))
                return DriverActionResult(true, "TP-Link Extender rebooting (connection dropped as expected)")
            } catch (_: Throwable) {
                // Try next path
            }
        }
        return DriverActionResult(
            success = false,
            message = "TP-Link LuCI AES reboot rejected — opening AP admin WebView",
            fallbackRequired = true
        )
    }

    private fun rebootLuciPlain(base: String, session: TpLinkSession): DriverActionResult {
        val paths = listOf(
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=reboot",
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=system"
        )
        for (path in paths) {
            try {
                val reqBuilder = Request.Builder()
                    .url("$base$path")
                    .header("Referer", "$base/webpages/index.html")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Connection", "close")
                    .post(FormBody.Builder().add("operation", "reboot").build())
                if (session.cookieHeader.isNotBlank()) {
                    reqBuilder.header("Cookie", session.cookieHeader)
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && isTpLinkLuciRebootOk(body)) {
                        sessions.remove(baseKey(base))
                        return DriverActionResult(true, "TP-Link Extender rebooting")
                    }
                }
            } catch (_: IOException) {
                sessions.remove(baseKey(base))
                return DriverActionResult(true, "TP-Link Extender rebooting (connection dropped as expected)")
            } catch (_: Throwable) {
                // Try next path
            }
        }
        return DriverActionResult(
            success = false,
            message = "TP-Link LuCI reboot rejected — opening AP admin WebView",
            fallbackRequired = true
        )
    }

    private fun rebootClassicUserRpm(base: String, session: TpLinkSession): DriverActionResult {
        return try {
            val req = Request.Builder()
                .url("$base/userRpm/SysRebootRpm.htm?Reboot=Reboot")
                .header("Cookie", session.cookieHeader)
                .header("Referer", "$base/userRpm/SysRebootRpm.htm")
                .header("Connection", "close")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    sessions.remove(baseKey(base))
                    DriverActionResult(true, "TP-Link Classic Extender rebooting")
                } else {
                    DriverActionResult(false, "TP-Link Classic reboot rejected (HTTP ${resp.code})", fallbackRequired = true)
                }
            }
        } catch (_: IOException) {
            sessions.remove(baseKey(base))
            DriverActionResult(true, "TP-Link Classic Extender rebooting (connection dropped as expected)")
        } catch (t: Throwable) {
            DriverActionResult(false, t.message ?: "TP-Link Classic reboot failed", fallbackRequired = true)
        }
    }

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        BandwidthSnapshot(pingMs = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1), jitterMs = 2)
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot =
        RouterConfigSnapshot(modelName = "TP-Link / Mercusys Node", firmwareVersion = "Archer / RE OS")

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
            val base = credentials.baseUrl.trimEnd('/')
            val key = baseKey(base)
            var session = sessions[key]
            if (session == null && credentials.password.isNotBlank()) {
                login(credentials)
                session = sessions[key]
            }
            postDsInternal(base, session?.stok.orEmpty(), payload, okMsg, treatIoDropAsSuccess = false)
        }

    private fun postDsInternal(
        base: String,
        stok: String,
        payload: String,
        okMsg: String,
        treatIoDropAsSuccess: Boolean
    ): DriverActionResult = try {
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
    } catch (_: IOException) {
        if (treatIoDropAsSuccess) {
            sessions.remove(baseKey(base))
            DriverActionResult(true, okMsg)
        } else {
            DriverActionResult(false, "TP-Link connection error", fallbackRequired = true)
        }
    } catch (t: Throwable) {
        DriverActionResult(false, t.message ?: "TP-Link command failed", fallbackRequired = true)
    }

    companion object {
        private val RANDOM = SecureRandom()

        fun matchesTpLinkFingerprint(body: String, server: String, wwwAuth: String = ""): Boolean {
            val bodyLower = body.lowercase()
            val serverLower = server.lowercase()
            val wwwAuthLower = wwwAuth.lowercase()
            return bodyLower.contains("tp-link") ||
                bodyLower.contains("tplink") ||
                bodyLower.contains("tplinkrepeater") ||
                bodyLower.contains("mercusys") ||
                bodyLower.contains("archer") ||
                bodyLower.contains("range extender") ||
                bodyLower.contains("tl-wr") ||
                bodyLower.contains("tl-wa") ||
                bodyLower.contains("re200") ||
                bodyLower.contains("re305") ||
                bodyLower.contains("re315") ||
                bodyLower.contains("re450") ||
                bodyLower.contains("webpages/login.html") ||
                bodyLower.contains("webpages/index.html") ||
                bodyLower.contains("su.min.js") ||
                bodyLower.contains("/userrpm/") ||
                serverLower.contains("tp-link") ||
                serverLower.contains("router webserver") ||
                wwwAuthLower.contains("tp-link") ||
                wwwAuthLower.contains("re200") ||
                wwwAuthLower.contains("re315")
        }

        fun extractRsaKeyPair(json: String, fieldName: String): Pair<String, String>? {
            if (json.isBlank()) return null
            val m = Regex(""""$fieldName"\s*:\s*\[\s*"([0-9a-fA-F]+)"\s*,\s*"([0-9a-fA-F]+)"\s*]""")
                .find(json) ?: return null
            return m.groupValues[1] to m.groupValues[2]
        }

        fun extractLuciStok(json: String): String =
            Regex(""""stok"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1).orEmpty()

        fun isTpLinkLuciRebootOk(body: String): Boolean {
            if (body.isBlank()) return true
            if (Regex(""""success"\s*:\s*true""", RegexOption.IGNORE_CASE).containsMatchIn(body)) return true
            if (Regex(""""success"\s*:\s*false""", RegexOption.IGNORE_CASE).containsMatchIn(body)) return false
            val errCode = Regex(""""errorcode"\s*:\s*"?(-?\d+)"?""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
            return errCode == null || errCode == 0
        }

        fun encryptRsaPkcs1Hex(plainText: String, modulusHex: String, exponentHex: String): String? =
            runCatching {
                val n = BigInteger(modulusHex, 16)
                val e = BigInteger(exponentHex, 16)
                val pubKey = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, e))
                val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
                cipher.init(Cipher.ENCRYPT_MODE, pubKey)
                val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                bytesToHex(encrypted)
            }.getOrNull()

        fun encryptRsaNoPaddingHex(plainText: String, modulusHex: String, exponentHex: String): String? =
            runCatching {
                val n = BigInteger(modulusHex, 16)
                val e = BigInteger(exponentHex, 16)
                val m = BigInteger(1, plainText.toByteArray(Charsets.UTF_8))
                val c = m.modPow(e, n)
                val hex = c.toString(16)
                val expectedLen = modulusHex.length.coerceAtLeast(hex.length)
                hex.padStart(expectedLen, '0')
            }.getOrNull()

        fun encryptRsaChunkedHex(plainText: String, modulusHex: String, exponentHex: String): String? =
            runCatching {
                val keyBytes = (modulusHex.length + 1) / 2
                val chunkSize = (keyBytes - 11).coerceAtLeast(1)
                val bytes = plainText.toByteArray(Charsets.UTF_8)
                val sb = StringBuilder()
                var offset = 0
                while (offset < bytes.size) {
                    val end = (offset + chunkSize).coerceAtMost(bytes.size)
                    val chunk = String(bytes, offset, end - offset, Charsets.UTF_8)
                    val enc = encryptRsaPkcs1Hex(chunk, modulusHex, exponentHex) ?: return null
                    sb.append(enc)
                    offset = end
                }
                sb.toString()
            }.getOrNull()

        fun aesCbcEncryptBase64(plainText: String, key: String, iv: String): String? = runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
                IvParameterSpec(iv.toByteArray(Charsets.UTF_8))
            )
            Base64.getEncoder().encodeToString(cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)))
        }.getOrNull()

        fun aesCbcDecryptBase64(cipherBase64: String, key: String, iv: String): String? = runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
                IvParameterSpec(iv.toByteArray(Charsets.UTF_8))
            )
            String(cipher.doFinal(Base64.getDecoder().decode(cipherBase64)), Charsets.UTF_8)
        }.getOrNull()

        private fun md5Hex(input: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            return bytesToHex(digest)
        }

        private fun bytesToHex(bytes: ByteArray): String =
            bytes.joinToString("") { "%02x".format(it) }

        private fun randomDigits(len: Int): String = buildString(len) {
            repeat(len) { append('0' + RANDOM.nextInt(10)) }
        }

        private fun extractCookieHeader(setCookies: List<String>): String =
            setCookies.mapNotNull { it.substringBefore(';').trim().takeIf { kv -> kv.contains('=') } }
                .joinToString("; ")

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
