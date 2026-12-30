/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.math.BigInteger
import java.net.URLEncoder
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
 * Unified driver for TP-Link routers, Range Extenders (RE315, RE200 v1–v5, RE305, RE450, TL-WA850RE),
 * Archer, Deco, and Mercusys nodes.
 *
 * Supports 5 firmware protocols automatically with per-device session isolation:
 *  1. MER/GDPR (`POST /?code=<op>&asyn=<0|1>&id=<id>` + `sign`/`data` AES+RSA) — RE315 & modern TP-Link REs
 *  2. LuCI AES+RSA (`/cgi-bin/luci/;stok=<stok>/...` with `form=keys` + `form=auth`) — RE200 v5+, Archer C/AX
 *  3. LuCI RSA (`/cgi-bin/luci/;stok=<stok>/...` with `form=login` / `form=keys`, `operation=write`) — RE200 v2–v4, RE305
 *  4. TDDP JSON (`/stok=<stok>/ds`) — Mercusys & Archer JSON firmwares
 *  5. Classic UserRpm (`/userRpm/SysRebootRpm.htm`) — RE200 v1, TL-WA850RE, TL-WR840N/841N
 */
class TpLinkDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private enum class TpLinkProtocol {
        UNKNOWN,
        MER_GDPR,
        LUCI_AES,
        LUCI_RSA,
        TDDP_JSON,
        CLASSIC_USERRPM
    }

    private data class TpLinkSession(
        val protocol: TpLinkProtocol = TpLinkProtocol.UNKNOWN,
        val stok: String = "",
        val cookieHeader: String = "",
        val sessionId: String = "",
        val gdprEnabled: Boolean = false,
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

        // 1. Fast root page fingerprint
        val rootMatched = runCatching {
            client.newCall(Request.Builder().url("$base/").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val server = resp.header("Server").orEmpty()
                val wwwAuth = resp.header("WWW-Authenticate").orEmpty()
                matchesTpLinkFingerprint(body, server, wwwAuth)
            }
        }.getOrDefault(false)
        if (rootMatched) return@withContext true

        // 2. RE315 / modern TP-Link MER/GDPR probe (`/config/device.json` or `?code=16&asyn=0`)
        val merMatched = runCatching {
            val req = Request.Builder()
                .url("$base/config/device.json")
                .header("Referer", "$base/")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                resp.isSuccessful && body.contains("rebootTime") && body.contains("isDualband")
            }
        }.getOrDefault(false)
        if (merMatched) return@withContext true

        // 3. RE200 v2–v5 / LuCI RSA key probe (`?form=login` or `?form=keys`)
        for (form in listOf("login", "keys")) {
            val luciMatched = runCatching {
                val req = Request.Builder()
                    .url("$base/cgi-bin/luci/;stok=/login?form=$form")
                    .header("Referer", "$base/webpages/login.html")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(FormBody.Builder().add("operation", "read").build())
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    resp.isSuccessful && extractRsaKeyPair(body, "password") != null
                }
            }.getOrDefault(false)
            if (luciMatched) return@withContext true
        }

        false
    }

    /** Best-effort model label for LAN-discovered TP-Link APs (e.g. "TP-Link RE315", "TP-Link RE200"). */
    suspend fun detectModelLabel(baseUrl: String): String? = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        runCatching {
            val html = client.newCall(
                Request.Builder().url("$base/").header("Referer", "$base/").build()
            ).execute().use { it.body?.string().orEmpty() }
            val title = Regex("""<title>\s*([^<]{2,48})\s*</title>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (title.isNotBlank() && !title.equals("Login", ignoreCase = true) && !title.contains("Opening", ignoreCase = true)) {
                return@runCatching title
            }
            val modelMatch = Regex("""\b(RE\d{3}[A-Z]?|TL-W[AR]\d{3,4}[A-Z]*|Archer\s+[A-Z0-9]+|Deco\s+[A-Z0-9]+)\b""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)
            if (!modelMatch.isNullOrBlank()) return@runCatching "TP-Link $modelMatch"
            null
        }.getOrNull()
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        val base = credentials.baseUrl.trimEnd('/')
        val key = baseKey(base)

        // 1. Try MER/GDPR protocol first (TP-Link RE315 & modern extenders)
        val merOutcome = loginMerGdpr(base, credentials.password)
        if (merOutcome.result.success && merOutcome.session != null) {
            sessions[key] = merOutcome.session
            return@withContext merOutcome.result
        }
        // If this device is genuinely confirmed to speak MER/GDPR (e.g. RE315) and rejected auth or is locked out,
        // stop immediately instead of probing other protocols or burning more lockout attempts!
        if (merOutcome.isConfirmedMerDevice) {
            return@withContext merOutcome.result
        }

        // 2. Try TP-Link LuCI (RE200 v2–v5, RE305, Archer C/AX)
        val luciResult = loginLuci(base, credentials.username, credentials.password)
        if (luciResult.first.success && luciResult.second != null) {
            sessions[key] = luciResult.second!!
            return@withContext luciResult.first
        }

        // 3. Try TDDP JSON (Mercusys / newer TP-Link JSON API)
        val tddpResult = loginTddp(base, credentials.password)
        if (tddpResult.first.success && tddpResult.second != null) {
            sessions[key] = tddpResult.second!!
            return@withContext tddpResult.first
        }

        // 4. Try Classic UserRpm (RE200 v1, TL-WA850RE, TL-WR840N/841N)
        val classicResult = loginClassicUserRpm(base, credentials.username, credentials.password)
        if (classicResult.first.success && classicResult.second != null) {
            sessions[key] = classicResult.second!!
            return@withContext classicResult.first
        }

        when {
            merOutcome.isConfirmedMerDevice -> merOutcome.result
            luciResult.first.message.contains("LuCI", true) && !luciResult.first.message.contains("not found", true) ->
                luciResult.first
            else -> tddpResult.first
        }
    }

    private data class MerLoginOutcome(
        val result: DriverActionResult,
        val session: TpLinkSession? = null,
        val isConfirmedMerDevice: Boolean = false
    )

    // =========================================================================
    // Protocol 1: TP-Link RE315 MERProxy + GDPR AES/RSA (`/?code=<op>&asyn=..`)
    // =========================================================================
    private fun loginMerGdpr(
        base: String,
        password: String
    ): MerLoginOutcome = runCatching {
        if (password.isBlank()) {
            return MerLoginOutcome(DriverActionResult(false, "TP-Link MER password is empty"))
        }

        val textPlain = "text/plain;charset=UTF-8".toMediaType()

        // Step 1: Check GDPR availability (`POST /?code=16&asyn=0` body: "enable")
        val gdprEnableResp = runCatching {
            val req = Request.Builder()
                .url("$base/?code=16&asyn=0")
                .header("Referer", "$base/")
                .post("enable".toRequestBody(textPlain))
                .build()
            client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrNull()

        val gdprEnabled = gdprEnableResp != null &&
            gdprEnableResp.first in 200..299 &&
            isMerStatusOk(gdprEnableResp.second)

        // Step 2: Check auth & retrieve authInfo challenge (`POST /?code=7&asyn=1`)
        val checkResp = runCatching {
            val req = Request.Builder()
                .url("$base/?code=7&asyn=1")
                .header("Referer", "$base/")
                .post("".toRequestBody(textPlain))
                .build()
            client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrNull()

        if (checkResp == null || (checkResp.first == 404 && !gdprEnabled)) {
            return MerLoginOutcome(DriverActionResult(false, "TP-Link MER endpoint not found"))
        }

        val challenge = parseMerAuthChallenge(checkResp.second)
        if (challenge.isLockedOut) {
            return MerLoginOutcome(
                result = DriverActionResult(
                    false,
                    "TP-Link MER locked for 2 hours after failed logins — unplug & replug the extender for 5s to reset"
                ),
                isConfirmedMerDevice = true
            )
        }
        // Only treat this host as a MER/GDPR device when GDPR enable succeeded with exact `00000`
        // OR the `code=7&asyn=1` body matches MERProxy's wire format. Non-MER devices like RE200
        // often return HTTP 200 HTML or 403 error pages on `/?code=7&asyn=1` and must fall through to LuCI!
        if (!gdprEnabled && !challenge.isConfirmedMer) {
            return MerLoginOutcome(DriverActionResult(false, "TP-Link MER endpoint not found"))
        }

        val challengeKey = challenge.challengeKey.ifBlank { DEFAULT_TP_XOR_KEY }
        val challengeDict = challenge.challengeDict.takeIf { it.length >= 64 } ?: DEFAULT_TP_XOR_DICT

        // Step 2b: If GDPR encryption is enabled, fetch RSA params BEFORE auth (matches RE315 `resetEncryptor`)
        var gdprParams: Triple<String, String, Long>? = null
        if (gdprEnabled) {
            val paramsReq = Request.Builder()
                .url("$base/?code=16&asyn=0")
                .header("Referer", "$base/")
                .post("get".toRequestBody(textPlain))
                .build()
            val paramsBody = client.newCall(paramsReq).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
            gdprParams = parseMerGdprParams(paramsBody)
        }

        // Step 3: Compute two-stage RE315 session `id` (`doEncrypt` then `localLoginProxy.auth`)
        val sessionId = computeMerSessionId(password, challengeKey, challengeDict)
        val encodedId = encodeUriComponent(sessionId)

        val authReq = Request.Builder()
            .url("$base/?code=7&asyn=0&id=$encodedId")
            .header("Referer", "$base/")
            .post("".toRequestBody(textPlain))
            .build()
        val authOk = client.newCall(authReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty().trim()
            if (resp.isSuccessful && isMerStatusOk(body)) {
                true
            } else if (!gdprEnabled && resp.code == 404) {
                return MerLoginOutcome(DriverActionResult(false, "TP-Link MER endpoint not found"))
            } else {
                val failInfo = parseMerAuthChallenge(body)
                val msg = when {
                    failInfo.isLockedOut ->
                        "TP-Link MER locked for 2 hours — unplug & replug the extender for 5s to unlock immediately"
                    failInfo.isConfirmedMer && failInfo.statusCode == 0 ->
                        "TP-Link MER session busy (another browser is logged in)"
                    else ->
                        "TP-Link MER auth rejected (HTTP ${resp.code})"
                }
                return MerLoginOutcome(
                    result = DriverActionResult(false, msg),
                    isConfirmedMerDevice = true
                )
            }
        }
        if (!authOk) {
            return MerLoginOutcome(
                result = DriverActionResult(false, "TP-Link MER auth rejected"),
                isConfirmedMerDevice = true
            )
        }

        // Step 4: If GDPR encryption is enabled, sync AES key via RSA (`code=16` `set`)
        if (gdprEnabled) {
            val resolvedParams = gdprParams ?: run {
                val paramsReq = Request.Builder()
                    .url("$base/?code=16&asyn=0&id=$encodedId")
                    .header("Referer", "$base/")
                    .post("get".toRequestBody(textPlain))
                    .build()
                val paramsBody = client.newCall(paramsReq).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
                parseMerGdprParams(paramsBody)
            } ?: return MerLoginOutcome(
                result = DriverActionResult(false, "TP-Link MER GDPR params parse failed"),
                isConfirmedMerDevice = true
            )
            val (ee, nn, seq) = resolvedParams

            val aesKey = randomDigits(16)
            val aesIv = randomDigits(16)
            val keyString = "k=$aesKey&i=$aesIv"
            val encodedAesKey = encryptRsaPkcs1Hex(keyString, nn, ee)
                ?: return MerLoginOutcome(
                    result = DriverActionResult(false, "TP-Link MER RSA key wrap failed"),
                    isConfirmedMerDevice = true
                )

            val setReq = Request.Builder()
                .url("$base/?code=16&asyn=0&id=$encodedId")
                .header("Referer", "$base/")
                .post("set $encodedAesKey".toRequestBody(textPlain))
                .build()
            val setOk = client.newCall(setReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty().trim()
                resp.isSuccessful && isMerStatusOk(body)
            }
            if (!setOk) {
                return MerLoginOutcome(
                    result = DriverActionResult(false, "TP-Link MER GDPR key sync rejected"),
                    isConfirmedMerDevice = true
                )
            }

            return MerLoginOutcome(
                result = DriverActionResult(true, "Logged in to TP-Link Extender (MER/GDPR)"),
                session = TpLinkSession(
                    protocol = TpLinkProtocol.MER_GDPR,
                    sessionId = sessionId,
                    gdprEnabled = true,
                    aesKey = aesKey,
                    aesIv = aesIv,
                    signModulusHex = nn,
                    signExponentHex = ee,
                    seq = seq
                ),
                isConfirmedMerDevice = true
            )
        }

        MerLoginOutcome(
            result = DriverActionResult(true, "Logged in to TP-Link Extender (MER)"),
            session = TpLinkSession(
                protocol = TpLinkProtocol.MER_GDPR,
                sessionId = sessionId,
                gdprEnabled = false
            ),
            isConfirmedMerDevice = true
        )
    }.getOrElse {
        MerLoginOutcome(
            result = DriverActionResult(false, it.message ?: "TP-Link MER login failed"),
            isConfirmedMerDevice = false
        )
    }

    private fun rebootMerGdpr(base: String, session: TpLinkSession): DriverActionResult {
        val textPlain = "text/plain;charset=UTF-8".toMediaType()
        val encodedId = encodeUriComponent(session.sessionId)
        val url = "$base/?code=6&asyn=1&id=$encodedId"

        return try {
            val payload = if (session.gdprEnabled) {
                val encData = aesCbcEncryptBase64("", session.aesKey, session.aesIv)
                    ?: return DriverActionResult(false, "TP-Link MER AES encrypt failed", fallbackRequired = true)
                val signPlain = "k=${session.aesKey}&i=${session.aesIv}&s=${session.seq + encData.length}"
                val sign = encryptRsaChunkedHex(
                    plainText = signPlain,
                    modulusHex = session.signModulusHex,
                    exponentHex = session.signExponentHex,
                    maxChunkBytes = 53
                ) ?: return DriverActionResult(false, "TP-Link MER RSA sign failed", fallbackRequired = true)
                "sign=$sign\r\ndata=$encData"
            } else {
                ""
            }

            val req = Request.Builder()
                .url(url)
                .header("Referer", "$base/")
                .header("Connection", "close")
                .post(payload.toRequestBody(textPlain))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                val decoded = if (session.gdprEnabled && raw.isNotBlank() && !raw.startsWith("00000")) {
                    aesCbcDecryptBase64(raw, session.aesKey, session.aesIv)?.trim().orEmpty()
                } else {
                    raw
                }
                if (resp.isSuccessful && (decoded.isBlank() || decoded.startsWith("00000"))) {
                    sessions.remove(baseKey(base))
                    DriverActionResult(true, "TP-Link Extender (RE315) rebooting")
                } else {
                    DriverActionResult(
                        success = false,
                        message = "TP-Link MER reboot rejected (HTTP ${resp.code})",
                        fallbackRequired = true
                    )
                }
            }
        } catch (_: IOException) {
            sessions.remove(baseKey(base))
            DriverActionResult(true, "TP-Link Extender rebooting (connection dropped as expected)")
        } catch (t: Throwable) {
            DriverActionResult(false, t.message ?: "TP-Link MER reboot failed", fallbackRequired = true)
        }
    }

    // =========================================================================
    // Protocol 2 & 3: TP-Link LuCI (RE200 v2–v5, RE305, Archer C/AX)
    // =========================================================================
    private fun loginLuci(
        base: String,
        rawUsername: String,
        password: String
    ): Pair<DriverActionResult, TpLinkSession?> {
        if (password.isBlank()) {
            return DriverActionResult(false, "TP-Link LuCI password is empty") to null
        }

        // RE200 v4 serves RSA keys on `?form=login`; newer Archer/RE200 v5 serves on `?form=keys`
        var keysResp = ""
        for (form in listOf("login", "keys")) {
            val candidate = runCatching {
                val req = Request.Builder()
                    .url("$base/cgi-bin/luci/;stok=/login?form=$form")
                    .header("Referer", "$base/webpages/login.html")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(FormBody.Builder().add("operation", "read").build())
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
            }.getOrDefault("")
            if (extractRsaKeyPair(candidate, "password") != null) {
                keysResp = candidate
                break
            }
        }

        val pwdKeyPair = extractRsaKeyPair(keysResp, "password")
            ?: return DriverActionResult(false, "TP-Link LuCI endpoint not found") to null

        val userKeyPair = extractRsaKeyPair(keysResp, "username")
        val usernameKeyExists = userKeyPair != null
        val effectiveUser = rawUsername.ifBlank { "admin" }
        val encPwd = encryptRsaPkcs1Hex(password, pwdKeyPair.first, pwdKeyPair.second)
            ?: encryptRsaNoPaddingHex(password, pwdKeyPair.first, pwdKeyPair.second)
            ?: return DriverActionResult(false, "TP-Link LuCI RSA encryption failed") to null

        // Check if firmware uses encrypted AES+RSA signing (`form=auth`)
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

        // Standard LuCI RSA login (RE200 v2/v3/v4, RE305, older Archer)
        return loginLuciPlain(base, effectiveUser, encPwd, usernameKeyExists, userKeyPair ?: pwdKeyPair)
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

    // =========================================================================
    // Protocol 4 & 5: TDDP JSON & Classic UserRpm
    // =========================================================================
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

        if (!credentials.allowLanFallback) return@withContext emptyList()
        val hostIp = base.substringAfter("://").substringBefore(":").substringBefore("/")
        val subnet = hostIp.substringBeforeLast('.', "")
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

        val hadCachedSession = sessions[key] != null
        var session = sessions[key]
        if (session == null && credentials.password.isNotBlank()) {
            val loginRes = login(credentials)
            if (!loginRes.success) {
                return@withContext DriverActionResult(
                    success = false,
                    message = "TP-Link login failed before reboot: ${loginRes.message}",
                    fallbackRequired = !loginRes.message.contains("locked for 2 hours", true)
                )
            }
            session = sessions[key]
        }

        val firstAttempt = executeRebootForSession(base, session)
        if (firstAttempt.success) return@withContext firstAttempt

        // Only re-login once if we used a previously cached session that may have expired —
        // never re-login after a fresh login to avoid burning TP-Link's 10-attempt lockout counter!
        if (hadCachedSession && credentials.password.isNotBlank()) {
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

    private fun executeRebootForSession(
        base: String,
        session: TpLinkSession?
    ): DriverActionResult {
        return when (session?.protocol) {
            TpLinkProtocol.MER_GDPR -> rebootMerGdpr(base, session)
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
        val attempts = listOf(
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=reboot" to "operation=write",
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=reboot" to "operation=reboot",
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=system" to "operation=reboot"
        )
        for ((path, plainData) in attempts) {
            try {
                val encData = aesCbcEncryptBase64(plainData, session.aesKey, session.aesIv) ?: continue
                val signPlain = "h=${session.aesHash}&s=${session.seq + encData.length}"
                val sign = encryptRsaChunkedHex(signPlain, session.signModulusHex, session.signExponentHex) ?: continue

                val reqBuilder = Request.Builder()
                    .url("$base$path")
                    .header("Referer", "$base/webpages/index.html")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Connection", "close")
                    .post(FormBody.Builder().add("sign", sign).add("data", encData).build())
                if (session.cookieHeader.isNotBlank()) reqBuilder.header("Cookie", session.cookieHeader)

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
                sessions.remove(baseKey(base))
                return DriverActionResult(true, "TP-Link Extender rebooting (connection dropped as expected)")
            } catch (_: Throwable) {
                // Try next attempt
            }
        }
        return DriverActionResult(
            success = false,
            message = "TP-Link LuCI AES reboot rejected — opening AP admin WebView",
            fallbackRequired = true
        )
    }

    private fun rebootLuciPlain(base: String, session: TpLinkSession): DriverActionResult {
        // Verified verbatim on RE200 v4.0: `/admin/system?form=reboot` expects `operation=write`
        val attempts = listOf(
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=reboot" to "write",
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=reboot" to "reboot",
            "/cgi-bin/luci/;stok=${session.stok}/admin/system?form=system" to "reboot"
        )
        for ((path, operation) in attempts) {
            try {
                val reqBuilder = Request.Builder()
                    .url("$base$path")
                    .header("Referer", "$base/webpages/index.html")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Connection", "close")
                    .post(FormBody.Builder().add("operation", operation).build())
                if (session.cookieHeader.isNotBlank()) reqBuilder.header("Cookie", session.cookieHeader)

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
                // Try next attempt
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

    override suspend fun setWifiChannel(credentials: RouterCredentials, channel24: Int): DriverActionResult {
        val chVal = if (channel24 <= 0) "0" else channel24.toString()
        val label = if (channel24 <= 0) "Auto" else "$channel24"
        return postDs(credentials, """{"wireless":{"wlan_host_2g":{"channel":"$chVal"}},"method":"set"}""", "TP-Link 2.4 GHz channel set to $label")
    }

    override suspend fun setWifiChannel5(credentials: RouterCredentials, channel5: Int): DriverActionResult {
        val chVal = if (channel5 <= 0) "0" else channel5.toString()
        val label = if (channel5 <= 0) "Auto" else "$channel5"
        return postDs(credentials, """{"wireless":{"wlan_host_5g":{"channel":"$chVal"}},"method":"set"}""", "TP-Link 5 GHz channel set to $label")
    }

    override suspend fun setMainWifiCredentials(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult {
        val section = if (is5Ghz) "wlan_host_5g" else "wlan_host_2g"
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val cleanSsid = ssid.trim()
        val escSsid = cleanSsid.replace("\\", "\\\\").replace("\"", "\\\"")
        val escPass = password.replace("\\", "\\\\").replace("\"", "\\\"")
        return postDs(
            credentials,
            """{"wireless":{"$section":{"ssid":"$escSsid","key":"$escPass"}},"method":"set"}""",
            "TP-Link $bandLabel Wi-Fi updated to '$cleanSsid'"
        )
    }

    override suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        RouterQosProbeResult(
            supported = true,
            enforcementLevel = QosEnforcementLevel.NATIVE_PRIORITY,
            readOnlySafe = true,
            diagCode = "ok",
            messageEn = "TP-Link QoS API available (model compatibility verified on write). Writes stay OFF until enabled.",
            messageAr = "واجهة QoS متاحة على TP-Link (يتم التحقق عند التطبيق). التعديل يظل موقوفاً حتى تفعّله بنفسك."
        )

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Safe read-only mode active — enable router QoS writes manually to update TP-Link QoS.",
        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
        diagCode = "safe_mode_off",
        appliedOnRouter = false
    )

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?,
        config: SmartModeApplyConfig
    ): DriverActionResult {
        if (!config.allowRouterWrites) {
            return DriverActionResult(
                success = true,
                message = "Safe read-only mode active — no TP-Link settings were changed.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "safe_mode_off",
                appliedOnRouter = false
            )
        }
        val res = postDs(
            credentials,
            """{"qos":{"set_priority":{"mac":"${priorityMac.orEmpty()}","mode":"${mode.name}"}},"method":"set"}""",
            "TP-Link QoS set to $mode"
        )
        return res.copy(
            qosLevel = if (res.success) QosEnforcementLevel.NATIVE_PRIORITY else QosEnforcementLevel.ADVISORY_ONLY,
            diagCode = if (res.success) "ok" else "tplink_rejected",
            appliedOnRouter = res.success
        )
    }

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

        private const val DEFAULT_TP_XOR_KEY = "RDpbLfCPsJZ7fiv"
        private const val DEFAULT_TP_XOR_DICT =
            "yLwVl0zKqws7LgKPRQ84Mdt708T1qQ3Ha7xv3H7NyU84p21BriUWBU43odz3iP4rBL3cD02KZciX" +
                "TysVXiV8ngg6vL48rPJyAUw0HurW20xqxv9aYb4M9wK1Ae0wlro510qXeU07kV57fQMc8L6aLgML" +
                "wygtc0F10a0Dg70TOoouyFhdysuRMO51yY5ZlOZZLEal1h0t9YQW0Ko7oBwmCAHoic4HYbUyVeU3" +
                "sfQ1xtXcPcf1aT303wAQhv66qzW"

        fun isMerStatusOk(rawBody: String): Boolean =
            rawBody.trim().lineSequence().firstOrNull()?.trim() == "00000"

        data class MerAuthChallenge(
            val statusCode: Int? = null,
            val attemptsOrInfo: Int? = null,
            val challengeKey: String = "",
            val challengeDict: String = "",
            val hasMerPrefix: Boolean = false
        ) {
            /**
             * True only when the response body matches TP-Link MERProxy's wire format,
             * preventing HTML/JSON responses from non-MER devices (e.g. RE200 LuCI) from
             * being misidentified as MER auth challenges or lockouts.
             */
            val isConfirmedMer: Boolean
                get() = statusCode != null && (
                    (hasMerPrefix && statusCode in 0..99) ||
                        (attemptsOrInfo != null && challengeKey.isNotBlank() && challengeDict.length >= 64)
                    )

            val isLockedOut: Boolean get() = isConfirmedMer && statusCode == 1
        }

        /**
         * Parses RE315 `POST /?code=7&asyn=1` (and rejected `asyn=0`) HTTP 401 responses:
         * `00007\r\n<status>\r\n<attempts>\r\n<authInfo[3] challengeKey>\r\n<authInfo[4] 255-char dict>\r\n00000`
         * MERProxy strips line[0] (`00007`) before mapping `authInfo[1..4]`.
         */
        fun parseMerAuthChallenge(rawBody: String): MerAuthChallenge {
            val rawLines = rawBody
                .removeSuffix("\r\n")
                .removeSuffix("\n")
                .split(Regex("""\r?\n"""))
                .map { it.trim() }
            if (rawLines.isEmpty() || rawLines.all { it.isEmpty() }) return MerAuthChallenge()

            // Strip leading 5-digit MER error code (e.g. "00007") when present before status/challenge lines
            val hasMerPrefix = rawLines.size >= 2 &&
                rawLines[0].matches(Regex("""\d{5}""")) &&
                rawLines[1].matches(Regex("""\d{1,5}"""))
            val payload = if (hasMerPrefix) rawLines.drop(1) else rawLines

            val statusCode = payload.getOrNull(0)?.toIntOrNull()
            val attempts = payload.getOrNull(1)?.toIntOrNull()
            val key = payload.getOrNull(2).orEmpty()
            val dict = payload.getOrNull(3).orEmpty()
            return MerAuthChallenge(
                statusCode = statusCode,
                attemptsOrInfo = attempts,
                challengeKey = key,
                challengeDict = dict,
                hasMerPrefix = hasMerPrefix
            )
        }

        /**
         * Computes the exact two-stage RE315 MER/GDPR login session `id`:
         *  1. `hashedPwd = $.su.encrypt(rawPassword)` (`doEncrypt` with default key/dict)
         *  2. `sessionId = $.su.encrypt(authInfo[3], hashedPwd, authInfo[4])` (`localLoginProxy.auth`)
         */
        fun computeMerSessionId(
            rawPassword: String,
            challengeKey: String = DEFAULT_TP_XOR_KEY,
            challengeDict: String = DEFAULT_TP_XOR_DICT
        ): String {
            val hashedPwd = tpXorEncrypt(rawPassword, DEFAULT_TP_XOR_KEY, DEFAULT_TP_XOR_DICT)
            return tpXorEncrypt(challengeKey, hashedPwd, challengeDict)
        }

        /**
         * TP-Link `$.su.encrypt(input1, input2, dict)` dictionary-XOR hash used by RE315 MER/GDPR auth (`code=7`).
         */
        fun tpXorEncrypt(input1: String, input2: String, dict: String = DEFAULT_TP_XOR_DICT): String {
            val a = input1
            val b = input2.ifEmpty { DEFAULT_TP_XOR_KEY }
            val d = dict.ifEmpty { DEFAULT_TP_XOR_DICT }
            val len = maxOf(a.length, b.length)
            val sb = StringBuilder(len)
            for (i in 0 until len) {
                val cl = if (i >= a.length) 0xBB else a[i].code
                val cr = if (i >= b.length) 0xBB else b[i].code
                sb.append(d[(cl xor cr) % d.length])
            }
            return sb.toString()
        }

        /**
         * Parses RE315 `POST /?code=16&asyn=0` (`get`) response lines:
         * `ee\r\nnn\r\nseq` (or prefixed by `00000\r\n` on some builds).
         */
        fun parseMerGdprParams(rawBody: String): Triple<String, String, Long>? {
            val lines = rawBody.trim()
                .split(Regex("""\r?\n"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (lines.size < 3) return null
            val startIdx = if (lines.size >= 4 && lines[0] == "00000") 1 else 0
            val ee = lines.getOrNull(startIdx)?.takeIf { it.matches(Regex("[0-9a-fA-F]+")) } ?: return null
            val nn = lines.getOrNull(startIdx + 1)?.takeIf { it.length >= 64 && it.matches(Regex("[0-9a-fA-F]+")) } ?: return null
            val seq = lines.getOrNull(startIdx + 2)?.toLongOrNull() ?: return null
            return Triple(ee, nn, seq)
        }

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
                bodyLower.contains("tpencrypt.min.js") ||
                bodyLower.contains("js/su/frame.js") ||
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

        fun encryptRsaChunkedHex(
            plainText: String,
            modulusHex: String,
            exponentHex: String,
            maxChunkBytes: Int? = null
        ): String? = runCatching {
            val keyBytes = (modulusHex.length + 1) / 2
            val autoChunk = (keyBytes - 11).coerceAtLeast(1)
            val chunkSize = if (maxChunkBytes != null) minOf(maxChunkBytes, autoChunk) else autoChunk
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

        private fun encodeUriComponent(value: String): String =
            URLEncoder.encode(value, "UTF-8")
                .replace("+", "%20")
                .replace("%21", "!")
                .replace("%27", "'")
                .replace("%28", "(")
                .replace("%29", ")")
                .replace("%7E", "~")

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
