/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.isp

import com.routercontrol.app.domain.model.IspErrorKind
import com.routercontrol.app.domain.model.IspProviderType
import com.routercontrol.app.domain.model.IspQuotaBundle
import com.routercontrol.app.domain.model.IspQuotaSnapshot
import com.routercontrol.app.domain.model.WeLandlineInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.round

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val expiresAt: Long = Long.MAX_VALUE
)

@Serializable
data class WeIspSession(
    val landline: String,
    val password: String = "",
    val rememberPassword: Boolean = false,
    val fbbId: String,
    val csrfToken: String,
    val uToken: String = "",
    val subscriberId: String,
    val accountId: String = "",
    val ownerName: String = "",
    val cookies: List<StoredCookie> = emptyList(),
    val savedAtMillis: Long = System.currentTimeMillis(),
    val lastOkAtMillis: Long = 0L
)

sealed interface WeLoginResult {
    data class CaptchaRequired(
        val landline: String,
        val captchaToken: String,
        val captchaImageBase64: String,
        val seedCookies: List<StoredCookie>
    ) : WeLoginResult

    data class Authenticated(
        val session: WeIspSession,
        val snapshot: IspQuotaSnapshot
    ) : WeLoginResult

    data class Failure(
        val kind: IspErrorKind,
        val messageEn: String,
        val messageAr: String
    ) : WeLoginResult
}

sealed interface WeFetchResult {
    data class Success(
        val updatedSession: WeIspSession,
        val snapshot: IspQuotaSnapshot
    ) : WeFetchResult

    data class Failure(
        val kind: IspErrorKind,
        val messageEn: String,
        val messageAr: String
    ) : WeFetchResult
}

data class WeOfferMeta(
    val mainOfferId: String = "",
    val offerAr: String = "",
    val offerEn: String = "",
    val planDownMbps: Double? = null,
    val planUpMbps: Double? = null,
    val renewalEgp: Double? = null,
    val remainingDaysHint: Int? = null,
    val renewsMillis: Long = 0L,
    val subscribedMillis: Long = 0L
)

/**
 * Direct-to-ISP client for WE (Telecom Egypt / my.te.eg) E-Channel self-care endpoints.
 *
 * Security & Compliance Design:
 * - Connects directly over HTTPS to `my.te.eg`, `api-my.te.eg`, and `captcha.te.eg` (zero cloud relays).
 * - Never performs automated CAPTCHA solving or bypass: whenever WE requests human verification
 *   (`requireInteraction == true`), returns the CAPTCHA image for the user to solve directly in the UI.
 * - Never retries failed logins in background loops, protecting the user's line from WE's ~1h lockout.
 */
class WeIspQuotaClient(
    private val baseClient: OkHttpClient = defaultHttpClient()
) {
    private class InMemoryCookieJar(initial: List<StoredCookie> = emptyList()) : CookieJar {
        private val lock = Any()
        private val store = LinkedHashMap<String, Cookie>()

        init {
            initial.forEach { c ->
                val cleanDomain = c.domain.trim().trimStart('.')
                if (cleanDomain.isNotEmpty() && c.name.isNotBlank()) {
                    runCatching {
                        val builder = Cookie.Builder()
                            .name(c.name)
                            .value(c.value)
                            .domain(cleanDomain)
                            .path(c.path.ifBlank { "/" })
                            .expiresAt(c.expiresAt)
                        if (c.secure) builder.secure()
                        if (c.httpOnly) builder.httpOnly()
                        val cookie = builder.build()
                        store["${cookie.domain}|${cookie.path}|${cookie.name}"] = cookie
                    }
                }
            }
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                cookies.forEach { cookie ->
                    val key = "${cookie.domain}|${cookie.path}|${cookie.name}"
                    if (cookie.expiresAt < now || cookie.value.isEmpty()) {
                        store.remove(key)
                    } else {
                        store[key] = cookie
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                val expired = store.entries.filter { it.value.expiresAt < now }.map { it.key }
                expired.forEach { store.remove(it) }
                return store.values.filter { it.matches(url) }
            }
        }

        fun exportCookies(): List<StoredCookie> = synchronized(lock) {
            store.values.map {
                StoredCookie(
                    name = it.name,
                    value = it.value,
                    domain = it.domain,
                    path = it.path,
                    secure = it.secure,
                    httpOnly = it.httpOnly,
                    expiresAt = it.expiresAt
                )
            }
        }
    }

    /**
     * Initiates WE login.
     * - Seeds portal cookies (`my.te.eg` + `querySysParams`) and requests `GenerateCaptcha`.
     * - If WE sets `requireInteraction = true`, returns [WeLoginResult.CaptchaRequired] with the JPEG image.
     * - If WE sets `requireInteraction = false`, authenticates immediately and fetches the live quota.
     */
    suspend fun beginLogin(
        rawLandline: String,
        password: String,
        rememberPassword: Boolean
    ): WeLoginResult = withContext(Dispatchers.IO) {
        val landline = normalizeLandline(rawLandline)
            ?: return@withContext WeLoginResult.Failure(
                kind = IspErrorKind.BAD_CREDS,
                messageEn = "Enter your Egyptian landline with governorate code (9–10 digits, e.g. 0223456789).",
                messageAr = "أدخل رقم التليفون الأرضي بكود المحافظة (9 أو 10 أرقام، مثال: 0223456789)."
            )
        if (password.isBlank()) {
            return@withContext WeLoginResult.Failure(
                kind = IspErrorKind.BAD_CREDS,
                messageEn = "Enter your my.te.eg account password.",
                messageAr = "أدخل كلمة السر الخاصة بحساب my.te.eg."
            )
        }

        val jar = InMemoryCookieJar()
        val client = baseClient.newBuilder().cookieJar(jar).build()

        // Best-effort portal warm-up so WE sets initial session cookies just like the browser SPA
        runCatching {
            val req = Request.Builder()
                .url(PORTAL_URL)
                .header("User-Agent", UA_CHROME)
                .get()
                .build()
            client.newCall(req).execute().use { /* seed cookies */ }
        }
        runCatching {
            postJson(client, "$API_BASE/v1/common/querySysParams", apiHeaders(), "{}")
        }

        val capPayload = buildJsonObject {
            put("merchantName", "E-Care")
            put("serviceName", "Login")
            put("identifier", landline)
        }.toString()

        val capJson = try {
            postJson(client, CAPTCHA_URL, corsHeaders(), capPayload)
        } catch (e: WeNetworkException) {
            return@withContext WeLoginResult.Failure(e.kind, e.messageEn, e.messageAr)
        }

        val status = capJson.str("status").lowercase()
        val token = capJson.str("token")
        if (status == "blocked" || token.isBlank()) {
            return@withContext WeLoginResult.Failure(
                kind = IspErrorKind.BLOCKED,
                messageEn = "WE temporarily paused login attempts for this line. Please wait about an hour and try again.",
                messageAr = "أوقفت WE محاولات الدخول مؤقتاً لهذا الخط بسبب كثرة المحاولات — انتظر قرابة ساعة ثم حاول مجدداً."
            )
        }

        val requireInteraction = capJson.bool("requireInteraction") == true
        val rawImage = capJson.str("captcha")
        if (requireInteraction || rawImage.isNotBlank()) {
            val pureBase64 = stripDataUriPrefix(rawImage)
            if (pureBase64.isBlank()) {
                return@withContext WeLoginResult.Failure(
                    kind = IspErrorKind.ERROR,
                    messageEn = "WE requested CAPTCHA verification but returned an empty image. Tap Refresh to try again.",
                    messageAr = "طلبت WE رمز التحقق لكن الصورة لم تصل — اضغط تحديث للمحاولة مرة أخرى."
                )
            }
            return@withContext WeLoginResult.CaptchaRequired(
                landline = landline,
                captchaToken = token,
                captchaImageBase64 = pureBase64,
                seedCookies = jar.exportCookies()
            )
        }

        authenticateAndFetch(
            client = client,
            jar = jar,
            landline = landline,
            password = password,
            rememberPassword = rememberPassword,
            captchaToken = token,
            captchaCode = null
        )
    }

    /**
     * Completes WE login after the user types the human-entered CAPTCHA code.
     */
    suspend fun completeLoginWithCaptcha(
        rawLandline: String,
        password: String,
        rememberPassword: Boolean,
        captchaToken: String,
        captchaCode: String,
        seedCookies: List<StoredCookie> = emptyList()
    ): WeLoginResult = withContext(Dispatchers.IO) {
        val landline = normalizeLandline(rawLandline)
            ?: return@withContext WeLoginResult.Failure(
                kind = IspErrorKind.BAD_CREDS,
                messageEn = "Invalid landline number.",
                messageAr = "رقم التليفون الأرضي غير صحيح."
            )
        val cleanCode = captchaCode.trim()
        if (cleanCode.isEmpty()) {
            return@withContext WeLoginResult.Failure(
                kind = IspErrorKind.CAPTCHA_WRONG,
                messageEn = "Enter the verification code shown in the image.",
                messageAr = "اكتب رمز التحقق الظاهر في الصورة."
            )
        }

        val jar = InMemoryCookieJar(seedCookies)
        val client = baseClient.newBuilder().cookieJar(jar).build()

        authenticateAndFetch(
            client = client,
            jar = jar,
            landline = landline,
            password = password,
            rememberPassword = rememberPassword,
            captchaToken = captchaToken,
            captchaCode = cleanCode
        )
    }

    /**
     * Refreshes live quota using an existing encrypted [WeIspSession] without logging in again.
     * If WE rejects the session token, returns [IspErrorKind.SESSION_EXPIRED] without looping.
     */
    suspend fun fetchQuotaWithSession(session: WeIspSession): WeFetchResult = withContext(Dispatchers.IO) {
        if (session.csrfToken.isBlank() || session.subscriberId.isBlank() || session.fbbId.isBlank()) {
            return@withContext WeFetchResult.Failure(
                kind = IspErrorKind.SESSION_EXPIRED,
                messageEn = "WE session expired — please sign in again.",
                messageAr = "انتهت جلسة WE — يرجى تسجيل الدخول مرة أخرى."
            )
        }

        val jar = InMemoryCookieJar(session.cookies)
        val client = baseClient.newBuilder().cookieJar(jar).build()
        val headers = apiHeaders(csrfToken = session.csrfToken)

        // 1. Optional account balance (best-effort; does not fail the quota sync if unavailable)
        val balanceEgp: Double? = if (session.accountId.isNotBlank()) {
            runCatching {
                val payload = buildJsonObject { put("acctId", session.accountId) }.toString()
                val bv = postJson(client, "$API_BASE/cbs/ar/queryBalance", headers, payload)
                if (isRetOk(bv)) parseBalanceJson(bv) else null
            }.getOrNull()
        } else {
            null
        }

        // 2. Subscribed offerings (mainOfferId, plan name, speed, renewal cost & dates)
        val offersPayload = buildJsonObject {
            put("msisdn", session.fbbId)
            put("numberServiceType", "FBB")
            put("groupId", "")
        }.toString()

        val offersJson = try {
            postJson(client, "$API_BASE/cz/v1/auth/getSubscribedOfferings", headers, offersPayload)
        } catch (e: WeNetworkException) {
            return@withContext WeFetchResult.Failure(e.kind, e.messageEn, e.messageAr)
        }

        if (!isRetOk(offersJson)) {
            return@withContext WeFetchResult.Failure(
                kind = IspErrorKind.SESSION_EXPIRED,
                messageEn = "WE session expired (${extractHeaderMessage(offersJson)}). Sign in again to refresh.",
                messageAr = "انتهت جلسة WE (${extractHeaderMessage(offersJson)}) — سجّل الدخول مرة أخرى للتحديث."
            )
        }

        val offerMeta = parseOfferingsJson(offersJson)
        if (offerMeta.mainOfferId.isBlank()) {
            return@withContext WeFetchResult.Failure(
                kind = IspErrorKind.ERROR,
                messageEn = "Could not identify the active primary internet plan on your WE line.",
                messageAr = "تعذّر تحديد الباقة الأساسية النشطة على خط WE الخاص بك."
            )
        }

        // 3. Free unit quota (main + add-on bundles)
        val unitsPayload = buildJsonObject {
            put("subscriberId", session.subscriberId)
            put("mainOfferId", offerMeta.mainOfferId)
        }.toString()

        val unitsJson = try {
            postJson(client, "$API_BASE/cz/cbs/bb/queryFreeUnit", headers, unitsPayload)
        } catch (e: WeNetworkException) {
            return@withContext WeFetchResult.Failure(e.kind, e.messageEn, e.messageAr)
        }

        if (!isRetOk(unitsJson)) {
            return@withContext WeFetchResult.Failure(
                kind = IspErrorKind.SESSION_EXPIRED,
                messageEn = "WE session expired (${extractHeaderMessage(unitsJson)}). Sign in again to refresh.",
                messageAr = "انتهت جلسة WE (${extractHeaderMessage(unitsJson)}) — سجّل الدخول مرة أخرى للتحديث."
            )
        }

        val snapshot = parseFreeUnitsJson(
            root = unitsJson,
            offerMeta = offerMeta,
            balanceEgp = balanceEgp,
            ownerName = session.ownerName,
            maskedNumber = maskLandline(session.landline)
        ) ?: return@withContext WeFetchResult.Failure(
            kind = IspErrorKind.ERROR,
            messageEn = "No active internet quota bundles were returned by WE for this line.",
            messageAr = "لم يرجع سيرفر WE أي باقات إنترنت نشطة لهذا الخط."
        )

        // 4. Optional associated landline (WE Ardy) check — strictly best-effort
        val landlineInfo = runCatching {
            val assocHeaders = apiHeaders(csrfToken = session.csrfToken, uToken = session.uToken.ifBlank { null })
            val assocJson = postJson(client, "$API_BASE/v1/auth/getAssociatedLines", assocHeaders, "{}")
            if (isRetOk(assocJson)) {
                parseAssociatedLandlineJson(assocJson, session.landline)
            } else {
                null
            }
        }.getOrNull()

        val now = System.currentTimeMillis()
        val updatedSession = session.copy(
            cookies = jar.exportCookies(),
            lastOkAtMillis = now
        )
        WeFetchResult.Success(updatedSession, snapshot.copy(landlineInfo = landlineInfo))
    }

    private suspend fun authenticateAndFetch(
        client: OkHttpClient,
        jar: InMemoryCookieJar,
        landline: String,
        password: String,
        rememberPassword: Boolean,
        captchaToken: String,
        captchaCode: String?
    ): WeLoginResult {
        val fbbId = "FBB" + landline.drop(1)
        val payload = buildJsonObject {
            put("acctId", fbbId)
            put("password", password)
            put("appLocale", "en-US")
            put("isSelfcare", "Y")
            put("isMobile", "N")
            put("imgCacheKey", captchaToken)
            if (!captchaCode.isNullOrBlank()) {
                put("imgCode", captchaCode.trim())
            }
        }.toString()

        val authJson = try {
            postJson(client, "$API_BASE/v1/auth/userAuthenticate", apiHeaders(), payload)
        } catch (e: WeNetworkException) {
            return WeLoginResult.Failure(e.kind, e.messageEn, e.messageAr)
        }

        if (!isRetOk(authJson)) {
            val (kind, en, ar) = classifyAuthError(authJson)
            return WeLoginResult.Failure(kind, en, ar)
        }

        val body = authJson.obj("body")
        val csrfToken = body.str("token")
        val subscriberId = body.obj("subscriber").str("subscriberId")
        val accountId = body.obj("account").str("acctId")
        val uToken = body.str("utoken").ifBlank { body.str("uToken") }

        if (csrfToken.isBlank() || subscriberId.isBlank()) {
            return WeLoginResult.Failure(
                kind = IspErrorKind.ERROR,
                messageEn = "WE returned an incomplete login session. Please try again.",
                messageAr = "أرجع سيرفر WE بيانات جلسة غير مكتملة — حاول مرة أخرى."
            )
        }

        val session = WeIspSession(
            landline = landline,
            password = if (rememberPassword) password else "",
            rememberPassword = rememberPassword,
            fbbId = fbbId,
            csrfToken = csrfToken,
            uToken = uToken,
            subscriberId = subscriberId,
            accountId = accountId,
            ownerName = extractOwnerName(body, landline),
            cookies = jar.exportCookies(),
            savedAtMillis = System.currentTimeMillis()
        )

        return when (val fetched = fetchQuotaWithSession(session)) {
            is WeFetchResult.Success -> WeLoginResult.Authenticated(fetched.updatedSession, fetched.snapshot)
            is WeFetchResult.Failure -> WeLoginResult.Failure(fetched.kind, fetched.messageEn, fetched.messageAr)
        }
    }

    private fun postJson(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String>,
        jsonBody: String
    ): JsonObject {
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
        headers.forEach { (k, v) -> builder.header(k, v) }

        val response = try {
            client.newCall(builder.build()).execute()
        } catch (e: IOException) {
            throw WeNetworkException(
                kind = IspErrorKind.NETWORK,
                messageEn = "Could not reach WE servers — check your internet connection.",
                messageAr = "تعذّر الاتصال بسيرفرات WE — تأكد من اتصال الإنترنت."
            )
        }

        response.use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && raw.isBlank()) {
                throw WeNetworkException(
                    kind = IspErrorKind.NETWORK,
                    messageEn = "WE server returned HTTP ${resp.code}. Please try again shortly.",
                    messageAr = "رد غير متوقع من سيرفر WE (HTTP ${resp.code}) — حاول بعد قليل."
                )
            }
            val parsed = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            if (parsed == null) {
                throw WeNetworkException(
                    kind = IspErrorKind.ERROR,
                    messageEn = "Unexpected response format from WE (HTTP ${resp.code}).",
                    messageAr = "تنسيق رد غير متوقع من WE (HTTP ${resp.code})."
                )
            }
            return parsed
        }
    }

    private class WeNetworkException(
        val kind: IspErrorKind,
        val messageEn: String,
        val messageAr: String
    ) : Exception(messageEn)

    companion object {
        const val PORTAL_URL = "https://my.te.eg/"
        const val SITE_ORIGIN = "https://my.te.eg"
        const val API_BASE = "https://api-my.te.eg/echannel/service/besapp/base/rest/busiservice"
        const val CAPTCHA_URL = "https://captcha.te.eg/api/Captcha/GenerateCaptcha"

        private const val UA_CHROME =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()

        internal fun corsHeaders(): Map<String, String> = mapOf(
            "User-Agent" to UA_CHROME,
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "en-US,en;q=0.9,ar;q=0.8",
            "Origin" to SITE_ORIGIN,
            "Referer" to PORTAL_URL,
            "Sec-Fetch-Dest" to "empty",
            "Sec-Fetch-Mode" to "cors",
            "Sec-Fetch-Site" to "same-site"
        )

        internal fun apiHeaders(csrfToken: String? = null, uToken: String? = null): Map<String, String> {
            val map = LinkedHashMap<String, String>(corsHeaders())
            map["channelid"] = "702"
            map["isselfcare"] = "true"
            if (!csrfToken.isNullOrBlank()) map["csrftoken"] = csrfToken
            if (!uToken.isNullOrBlank()) map["u-token"] = uToken
            return map
        }

        /**
         * Normalizes an Egyptian landline number with governorate code (9–10 digits starting with `0`).
         * Supports Arabic-Indic digits (`٠١٢٣٤٥٦٧٨٩`), spaces/hyphens, and `+20` / `0020` prefixes.
         */
        fun normalizeLandline(raw: String): String? {
            val ascii = buildString(raw.length) {
                for (ch in raw) {
                    val mapped = when (ch) {
                        in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
                        in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
                        else -> ch
                    }
                    if (mapped in '0'..'9') append(mapped)
                }
            }
            val normalized = when {
                ascii.startsWith("0020") && ascii.length in 12..14 -> {
                    val rest = ascii.drop(4)
                    if (rest.startsWith("0")) rest else "0$rest"
                }
                ascii.startsWith("200") && ascii.length in 11..12 -> ascii.drop(2)
                ascii.startsWith("20") && ascii.length in 10..11 -> "0${ascii.drop(2)}"
                else -> ascii
            }
            if (!normalized.startsWith("0") || normalized.startsWith("00")) return null
            if (normalized.length !in 9..10) return null
            return normalized
        }

        /** Masks middle digits for safe UI display (e.g. `0223456789` -> `02****6789`). */
        fun maskLandline(landline: String): String {
            val clean = landline.trim()
            if (clean.isEmpty()) return ""
            if (clean.length <= 6) return "*".repeat(clean.length)
            return clean.take(2) + "*".repeat(clean.length - 6) + clean.takeLast(4)
        }

        fun stripDataUriPrefix(raw: String): String {
            val trimmed = raw.trim()
            val commaIdx = trimmed.indexOf(',')
            return if (trimmed.startsWith("data:image", ignoreCase = true) && commaIdx >= 0) {
                trimmed.substring(commaIdx + 1).trim()
            } else {
                trimmed
            }
        }

        fun isRetOk(root: JsonObject): Boolean =
            root.obj("header").str("retCode") == "0"

        fun extractHeaderMessage(root: JsonObject): String {
            val h = root.obj("header")
            for (k in listOf("retMsg", "errorMsg", "description")) {
                val v = h.str(k)
                if (v.isNotBlank()) return v
            }
            val code = h.str("retCode").ifBlank { "?" }
            return "code $code"
        }

        fun classifyAuthError(root: JsonObject): Triple<IspErrorKind, String, String> {
            val h = root.obj("header")
            val errNo = h.str("errorNo")
            when (errNo) {
                "60301023110815001" -> return Triple(
                    IspErrorKind.BAD_CREDS,
                    "Incorrect landline number or password. Please double-check your my.te.eg credentials.",
                    "رقم التليفون الأرضي أو كلمة السر غير صحيحة — تأكد من بيانات حساب my.te.eg."
                )
                "60301023110815002" -> return Triple(
                    IspErrorKind.BLOCKED,
                    "Too many failed login attempts. WE temporarily locked sign-in — wait about an hour and try again.",
                    "وصلت للحد الأقصى لمحاولات الدخول الخاطئة — انتظر قرابة ساعة ثم حاول مجدداً."
                )
                "60301024031920530" -> return Triple(
                    IspErrorKind.BAD_CREDS,
                    "Landline number not registered on WE. Make sure you included the governorate code.",
                    "رقم الأرضي غير مسجل على WE — تأكد من كتابة كود المحافظة بشكل صحيح."
                )
                "60301024031920531" -> return Triple(
                    IspErrorKind.ERROR,
                    "This WE internet line is currently inactive.",
                    "حالة خط الإنترنت هذا غير نشطة حالياً على WE."
                )
                "60301025072100004" -> return Triple(
                    IspErrorKind.CAPTCHA_WRONG,
                    "Verification code is incorrect or expired. Refresh the image and try again.",
                    "رمز التحقق غير صحيح أو منتهي — حدّث الصورة وحاول مرة أخرى."
                )
            }

            val msg = extractHeaderMessage(root)
            val low = msg.lowercase()
            return when {
                listOf("maximum number", "too many", "try again after", "الحد الأقصى").any { it in low } -> Triple(
                    IspErrorKind.BLOCKED,
                    "WE temporarily blocked login attempts ($msg). Wait about an hour and retry.",
                    "أوقفت WE المحاولات مؤقتاً ($msg) — حاول بعد ساعة."
                )
                listOf("captcha", "verification code", "verify code", "image code", "imgcode", "check code").any { it in low } -> Triple(
                    IspErrorKind.CAPTCHA_WRONG,
                    "Verification code did not match. Enter the code from the refreshed image.",
                    "رمز التحقق غير صحيح — اكتب الرمز من الصورة الجديدة."
                )
                listOf("password", "incorrect", "invalid", "wrong", "not exist", "does not match").any { it in low } -> Triple(
                    IspErrorKind.BAD_CREDS,
                    "Incorrect landline or password ($msg).",
                    "رقم الأرضي أو كلمة السر غير صحيحة ($msg)."
                )
                else -> Triple(
                    IspErrorKind.ERROR,
                    "WE login failed: $msg",
                    "فشل تسجيل الدخول من WE: $msg"
                )
            }
        }

        fun parseBalanceJson(root: JsonObject): Double? {
            val list = root.obj("body").arr("balanceInfo")
            val first = list.firstOrNull() as? JsonObject ?: return null
            val raw = first.dbl("totalAmount") ?: return null
            return round2(raw / 10000.0)
        }

        /**
         * Best-effort parser for WE `getAssociatedLines` response to detect the voice landline (WE Ardy)
         * sharing the home internet line and surface active vs due/suspended status.
         */
        fun parseAssociatedLandlineJson(root: JsonObject, homeLandline: String): WeLandlineInfo? {
            val bodyElem = root["body"] ?: return null
            val rawList: List<JsonObject> = when (bodyElem) {
                is JsonArray -> bodyElem.mapNotNull { it as? JsonObject }
                is JsonObject -> {
                    val nested = listOf("associatedLines", "lineList", "subscriberList", "lines", "list", "accounts")
                        .firstNotNullOfOrNull { key -> (bodyElem[key] as? JsonArray)?.takeIf { it.isNotEmpty() } }
                    nested?.mapNotNull { it as? JsonObject } ?: emptyList()
                }
                else -> emptyList()
            }
            if (rawList.isEmpty()) return null

            val cleanHome = homeLandline.filter(Char::isDigit)
            val strippedHome = cleanHome.trimStart('0')

            val match = rawList.firstOrNull { item ->
                val svcType = (
                    item.str("serviceType") + " " +
                        item.str("numberServiceType") + " " +
                        item.str("type") + " " +
                        item.str("lineType") + " " +
                        item.str("productName")
                    ).uppercase()
                val rawNum = item.str("serviceNumber")
                    .ifBlank { item.str("msisdn") }
                    .ifBlank { item.str("acctId") }
                    .ifBlank { item.str("number") }
                val isFbb = rawNum.startsWith("FBB", ignoreCase = true) ||
                    "FBB" in svcType || "ADSL" in svcType || "VDSL" in svcType || "BROADBAND" in svcType
                if (isFbb) return@firstOrNull false

                val isLandlineType = listOf("FIXED", "VOICE", "ARDY", "LANDLINE", "PSTN", "FL").any { it in svcType }
                val itemDigits = rawNum.filter(Char::isDigit)
                val matchesHomeDigits = strippedHome.isNotEmpty() && itemDigits.endsWith(strippedHome)
                isLandlineType || matchesHomeDigits
            } ?: return null

            val rawNum = match.str("serviceNumber")
                .ifBlank { match.str("msisdn") }
                .ifBlank { match.str("number") }
                .ifBlank { homeLandline }
            val normalizedNum = normalizeLandline(rawNum) ?: cleanHome
            val statusRaw = match.str("status")
                .ifBlank { match.str("subscriberStatus") }
                .ifBlank { match.str("lineStatus") }
                .ifBlank { match.str("state") }
            val statusLow = statusRaw.lowercase()

            val dueAmount = match.dbl("unpaidAmount")
                ?: match.dbl("dueAmount")
                ?: match.dbl("billAmount")
                ?: match.dbl("openAmount")
            val balance = match.dbl("balance")?.let { if (it > 10000.0) round2(it / 10000.0) else round2(it) }

            val isSuspended = listOf("suspend", "bar", "inactive", "disconnect", "freeze", "overdue", "unpaid", "stop")
                .any { it in statusLow }
            val hasDueBill = isSuspended || (dueAmount != null && dueAmount > 0.0)

            return WeLandlineInfo(
                number = normalizedNum,
                maskedNumber = maskLandline(normalizedNum),
                statusLabel = statusRaw.ifBlank { if (hasDueBill) "Due" else "Active" },
                isActive = !isSuspended,
                hasUnpaidBill = hasDueBill,
                balanceEgp = balance
            )
        }

        fun parseOfferingsJson(root: JsonObject): WeOfferMeta {
            val list = root.obj("body").arr("offeringList").mapNotNull { it as? JsonObject }
            if (list.isEmpty()) return WeOfferMeta()

            var main = list.firstOrNull { it.bool("main") == true }
            var mainId = main?.let { it.str("mainOfferingId").ifBlank { it.str("offerId") } }.orEmpty()
            if (mainId.isBlank()) {
                mainId = list.firstNotNullOfOrNull { it.str("mainOfferingId").takeIf { s -> s.isNotBlank() } }.orEmpty()
            }
            if (main == null && mainId.isNotBlank()) {
                main = list.firstOrNull { it.str("offerId") == mainId }
            }
            if (main == null) {
                main = list.first()
                mainId = main.str("mainOfferingId").ifBlank { main.str("offerId") }
            }

            var planDownMbps: Double? = null
            var planUpMbps: Double? = null
            main.arr("property").mapNotNull { it as? JsonObject }.forEach { prop ->
                val pid = prop.str("id").uppercase()
                val pval = prop.dbl("value")
                if (pid == "C_O_DOWNLOAD_RATE_NORMAL" && pval != null && pval > 0.0) {
                    planDownMbps = round1(pval / 1024.0)
                } else if (pid == "C_O_UPLOAD_RATE_NORMAL" && pval != null && pval > 0.0) {
                    planUpMbps = round1(pval / 1024.0)
                }
            }

            var renewalEgp = 0.0
            list.forEach { offer ->
                val isMainOrAddon = (offer.bool("main") == true) || (offer.bool("addOn") == true)
                val renewable = offer.bool("renewable") != false
                val oneTime = offer.arr("property").mapNotNull { it as? JsonObject }.any { p ->
                    p.str("id") == "C_O_One_Time_Quota" && p.str("value").equals("Y", ignoreCase = true)
                }
                val price = offer.dbl("price")
                if (isMainOrAddon && renewable && !oneTime && price != null && price > 0.0) {
                    renewalEgp += price / 10000.0
                }
            }

            val renewInfo = main.obj("offeringRenewInfo")
            val renewsMs = parseEpochMillis(main.dbl("renewalDate") ?: renewInfo.dbl("offerRenewDate"))
            val subMs = parseEpochMillis(main.dbl("subscriptionDate") ?: renewInfo.dbl("offerSubscriptionDate"))
            val remDays = main.dbl("remainingDaysForRenewal")?.toInt()

            return WeOfferMeta(
                mainOfferId = mainId,
                offerAr = main.str("offerArName"),
                offerEn = main.str("offerEnName").ifBlank { main.str("offeringName") },
                planDownMbps = planDownMbps,
                planUpMbps = planUpMbps,
                renewalEgp = if (renewalEgp > 0.0) round2(renewalEgp) else null,
                remainingDaysHint = remDays,
                renewsMillis = renewsMs,
                subscribedMillis = subMs
            )
        }

        /**
         * Parses WE's `queryFreeUnit` JSON response, supporting both the 2026 nested
         * `freeUnitBeanDetailList` multi-bundle schema and the flat legacy layout.
         */
        fun parseFreeUnitsJson(
            root: JsonObject,
            offerMeta: WeOfferMeta = WeOfferMeta(),
            balanceEgp: Double? = null,
            ownerName: String = "",
            maskedNumber: String = "",
            nowMillis: Long = System.currentTimeMillis()
        ): IspQuotaSnapshot? {
            val bodyList = root["body"] as? JsonArray ?: return null
            if (bodyList.isEmpty()) return null

            val bundles = mutableListOf<IspQuotaBundle>()
            var primaryEffectiveMs = 0L
            var primaryExpireMs = 0L

            bodyList.mapNotNull { it as? JsonObject }.forEach { group ->
                val details = group["freeUnitBeanDetailList"] as? JsonArray
                if (details != null && details.isNotEmpty()) {
                    val groupUnit = group.str("measureUnit").ifBlank { group.str("measureUnitName") }
                    val groupName = group.str("offeringName")
                        .ifBlank { group.str("freeUnitTypeName") }
                        .ifBlank { group.str("freeUnitName") }

                    details.mapNotNull { it as? JsonObject }.forEach { det ->
                        val totRaw = det.dbl("initialAmount") ?: return@forEach
                        val remRaw = det.dbl("currentAmount") ?: return@forEach
                        val unitLabel = det.str("measureUnitName")
                            .ifBlank { det.str("measureUnit") }
                            .ifBlank { det.str("unitName") }
                            .ifBlank { groupUnit }
                        val (isData, totGb) = unitToGb(totRaw, unitLabel)
                        val (_, remGb) = unitToGb(remRaw, unitLabel)
                        if (!isData || totGb <= 0.0) return@forEach

                        val isMain = isMainQuotaDetail(det)
                        val bName = det.str("offeringName")
                            .ifBlank { det.str("freeUnitTypeName") }
                            .ifBlank { if (!isMain) det.str("originType") else "" }
                            .ifBlank { groupName }
                            .ifBlank { if (isMain || bundles.isEmpty()) "Main Quota" else "Extra Quota" }

                        val clampedRem = remGb.coerceIn(0.0, totGb)
                        val usedGb = (totGb - clampedRem).coerceAtLeast(0.0)
                        val effMs = parseEpochMillis(det.dbl("effectiveTime"))
                        val expMs = parseEpochMillis(det.dbl("expireTime"))

                        if (isMain && primaryExpireMs == 0L && expMs > 0L) {
                            primaryExpireMs = expMs
                            if (effMs > 0L) primaryEffectiveMs = effMs
                        }

                        bundles.add(
                            IspQuotaBundle(
                                name = bName,
                                isMain = isMain,
                                totalGb = round2(totGb),
                                usedGb = round2(usedGb),
                                remainingGb = round2(clampedRem),
                                expiresMillis = expMs
                            )
                        )
                    }
                } else {
                    val totRaw = group.dbl("total")
                    val remRaw = group.dbl("remain")
                    val usedRaw = group.dbl("used")
                    if (totRaw != null && totRaw > 0.0 && (remRaw != null || usedRaw != null)) {
                        val remVal = (remRaw ?: (totRaw - (usedRaw ?: 0.0))).coerceIn(0.0, totRaw)
                        val usedVal = (usedRaw ?: (totRaw - remVal)).coerceAtLeast(0.0)
                        val isMain = bundles.isEmpty()
                        val effMs = parseEpochMillis(group.dbl("effectiveTime"))
                        val expMs = parseEpochMillis(group.dbl("expireTime"))
                        if (isMain && primaryExpireMs == 0L && expMs > 0L) {
                            primaryExpireMs = expMs
                            if (effMs > 0L) primaryEffectiveMs = effMs
                        }
                        bundles.add(
                            IspQuotaBundle(
                                name = group.str("offerName").ifBlank { group.str("offeringName") }.ifBlank { "WE Plan" },
                                isMain = isMain,
                                totalGb = round2(totRaw),
                                usedGb = round2(usedVal),
                                remainingGb = round2(remVal),
                                expiresMillis = expMs
                            )
                        )
                    }
                }
            }

            if (bundles.isEmpty()) return null

            val normalizedBundles = if (bundles.none { it.isMain }) {
                bundles.mapIndexed { idx, b -> if (idx == 0) b.copy(isMain = true) else b }
            } else {
                bundles
            }.sortedWith(compareByDescending<IspQuotaBundle> { it.isMain }.thenByDescending { it.totalGb })

            val mainBundle = normalizedBundles.first()
            val totalAll = round2(normalizedBundles.sumOf { it.totalGb })
            val remainAll = round2(normalizedBundles.sumOf { it.remainingGb })
            val usedAll = round2((totalAll - remainAll).coerceAtLeast(0.0))

            val expiresMs = when {
                mainBundle.expiresMillis > 0L -> mainBundle.expiresMillis
                primaryExpireMs > 0L -> primaryExpireMs
                offerMeta.renewsMillis > 0L -> offerMeta.renewsMillis
                else -> 0L
            }
            val effectiveMs = when {
                primaryEffectiveMs > 0L -> primaryEffectiveMs
                offerMeta.subscribedMillis > 0L -> offerMeta.subscribedMillis
                else -> 0L
            }

            return IspQuotaSnapshot(
                provider = IspProviderType.WE_EGYPT,
                maskedNumber = maskedNumber,
                ownerName = ownerName,
                planNameAr = offerMeta.offerAr.ifBlank { mainBundle.name },
                planNameEn = offerMeta.offerEn.ifBlank { mainBundle.name },
                totalGb = totalAll,
                usedGb = usedAll,
                remainingGb = remainAll,
                balanceEgp = balanceEgp,
                renewalCostEgp = offerMeta.renewalEgp,
                planDownMbps = offerMeta.planDownMbps,
                planUpMbps = offerMeta.planUpMbps,
                effectiveMillis = effectiveMs,
                expiresMillis = expiresMs,
                remainingDaysHint = offerMeta.remainingDaysHint,
                bundles = normalizedBundles,
                syncedAtMillis = nowMillis
            )
        }

        internal fun unitToGb(amount: Double, unitLabel: String): Pair<Boolean, Double> =
            when (unitLabel.trim().uppercase()) {
                "GB", "1109", "" -> true to amount
                "MB", "1108" -> true to (amount / 1024.0)
                "KB", "1107" -> true to (amount / (1024.0 * 1024.0))
                "BYTES", "BYTE", "1106" -> true to (amount / (1024.0 * 1024.0 * 1024.0))
                "TB", "1110" -> true to (amount * 1024.0)
                else -> false to amount
            }

        private fun isMainQuotaDetail(detail: JsonObject): Boolean {
            val origin = detail.str("originType").lowercase()
            if (origin.isNotEmpty()) {
                return "main quota" in origin || "main bundle" in origin
            }
            return "_primary_" in detail.str("itemCode").lowercase()
        }

        private fun extractOwnerName(body: JsonObject, landline: String): String {
            val cust = body.obj("customer")
            for (k in listOf("custName", "customerName", "name")) {
                val v = cust.str(k)
                if (v.isNotBlank() && v.filter(Char::isDigit) != landline) return v
            }
            val joined = listOf("firstName", "middleName", "lastName")
                .map { body.str(it) }
                .filter(String::isNotBlank)
                .joinToString(" ")
            if (joined.isNotBlank()) return joined
            for (k in listOf("custName", "customerName", "acctName", "accountName", "subscriberName")) {
                val v = body.str(k)
                if (v.isNotBlank() && v.filter(Char::isDigit) != landline) return v
            }
            return ""
        }

        private fun parseEpochMillis(raw: Double?): Long {
            if (raw == null || raw <= 0.0) return 0L
            val ms = if (raw < 10_000_000_000.0) (raw * 1000.0).toLong() else raw.toLong()
            // Reject far-future sentinel timestamps (e.g. year 2099)
            return if (ms > 3_786_825_600_000L) 0L else ms
        }

        private fun round1(v: Double): Double = round(v * 10.0) / 10.0
        private fun round2(v: Double): Double = round(v * 100.0) / 100.0

        private fun JsonObject.obj(key: String): JsonObject =
            (this[key] as? JsonObject) ?: JsonObject(emptyMap())

        private fun JsonObject.arr(key: String): JsonArray =
            (this[key] as? JsonArray) ?: JsonArray(emptyList())

        private fun JsonObject.str(key: String): String =
            (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

        private fun JsonObject.dbl(key: String): Double? {
            val prim = this[key] as? JsonPrimitive ?: return null
            if (prim.contentOrNull == "true" || prim.contentOrNull == "false") return null
            return prim.doubleOrNull ?: prim.contentOrNull?.trim()?.toDoubleOrNull()
        }

        private fun JsonObject.bool(key: String): Boolean? {
            val prim = this[key] as? JsonPrimitive ?: return null
            val content = prim.contentOrNull?.trim()?.lowercase() ?: return null
            return when (content) {
                "true", "1", "y", "yes" -> true
                "false", "0", "n", "no" -> false
                else -> null
            }
        }
    }
}
