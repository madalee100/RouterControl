/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.smarthome

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Serializable
data class CreateHomeRequest(
    val deviceId: String,
    val deviceName: String,
    val model: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val role: String,
    val routerModel: String = "",
    val driverType: String = "GENERIC",
    val capabilities: SmartHomeCapabilitySet = SmartHomeCapabilitySet(),
    val requireRebootConfirmation: Boolean = true
)

@Serializable
data class CreateHomeResponse(
    val homeId: String,
    val deviceId: String,
    val deviceToken: String,
    val pairingToken: String,
    val pairingExpiresAtMs: Long = 0L,
    val activeRelayId: String? = null
)

@Serializable
data class PairDeviceRequest(
    val pairingToken: String,
    val deviceId: String,
    val deviceName: String,
    val model: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val role: String,
    val routerModel: String = "",
    val driverType: String = "GENERIC",
    val capabilities: SmartHomeCapabilitySet = SmartHomeCapabilitySet(),
    val requireRebootConfirmation: Boolean = true
)

@Serializable
data class PairDeviceResponse(
    val homeId: String,
    val deviceId: String,
    val deviceToken: String,
    val activeRelayId: String? = null,
    val relays: List<RelayDeviceInfo> = emptyList()
)

@Serializable
data class PairingCodeResponse(
    val homeId: String,
    val pairingToken: String,
    val pairingExpiresAtMs: Long = 0L
)

@Serializable
data class RelaysListResponse(
    val homeId: String,
    val activeRelayId: String? = null,
    val googleLinked: Boolean = false,
    val alexaLinked: Boolean = false,
    val relays: List<RelayDeviceInfo> = emptyList(),
    val lastState: RouterLiveStateSnapshot? = null
)

@Serializable
data class UpdateSelfRequest(
    val role: String,
    val deviceName: String,
    val routerModel: String = "",
    val driverType: String = "GENERIC",
    val capabilities: SmartHomeCapabilitySet = SmartHomeCapabilitySet(),
    val requireRebootConfirmation: Boolean = true
)

@Serializable
data class SetActiveRelayRequest(
    val deviceId: String
)

@Serializable
data class SetActiveRelayResponse(
    val activeRelayId: String? = null,
    val relays: List<RelayDeviceInfo> = emptyList()
)

@Serializable
data class AppFlipCodeRequest(
    val homeId: String,
    val clientId: String,
    val redirectUri: String = "",
    val provider: String = "google"
)

@Serializable
data class AppFlipCodeResponse(
    val code: String
)

/**
 * HTTPS REST + Outbound WebSocket client for the Router Control Cloud-to-Cloud Bridge.
 *
 * - In CONTROLLER mode (Primary Phone): only performs on-demand REST calls when the user
 *   opens the Smart Home screen or triggers a test/switch action. Never opens a WebSocket.
 * - In HOME_RELAY_HUB mode (Dedicated Old Phone, e.g. Redmi Note 7): opens an outbound WSS
 *   connection managed exclusively by [com.routercontrol.app.service.SmartHomeRelayService].
 */
class SmartHomeBridgeClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    suspend fun checkHealth(bridgeUrl: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val req = Request.Builder().url("$base/health").get().build()
            httpClient.newCall(req).execute().use { resp ->
                resp.isSuccessful && (resp.body?.string().orEmpty().contains("Router Control"))
            }
        }
    }

    suspend fun createHome(bridgeUrl: String, payload: CreateHomeRequest): Result<CreateHomeResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = normalizeBaseUrl(bridgeUrl)
                val body = json.encodeToString(payload).toRequestBody(jsonMedia)
                val req = Request.Builder().url("$base/api/homes/create").post(body).build()
                httpClient.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Bridge HTTP ${resp.code}: $text")
                    json.decodeFromString<CreateHomeResponse>(text)
                }
            }
        }

    suspend fun pairDevice(
        bridgeUrl: String,
        homeId: String,
        payload: PairDeviceRequest
    ): Result<PairDeviceResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val body = json.encodeToString(payload).toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/pair")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Pair failed (HTTP ${resp.code}): $text")
                json.decodeFromString<PairDeviceResponse>(text)
            }
        }
    }

    suspend fun generatePairingCode(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String
    ): Result<PairingCodeResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/pairing-code")
                .header("Authorization", "Bearer $deviceToken")
                .post("{}".toRequestBody(jsonMedia))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Pairing code failed (HTTP ${resp.code}): $text")
                json.decodeFromString<PairingCodeResponse>(text)
            }
        }
    }

    suspend fun listRelays(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String
    ): Result<RelaysListResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/relays")
                .header("Authorization", "Bearer $deviceToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("List relays failed (HTTP ${resp.code}): $text")
                json.decodeFromString<RelaysListResponse>(text)
            }
        }
    }

    suspend fun updateSelf(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String,
        payload: UpdateSelfRequest
    ): Result<SetActiveRelayResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val body = json.encodeToString(payload).toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/relays/self")
                .header("Authorization", "Bearer $deviceToken")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Update role failed (HTTP ${resp.code}): $text")
                json.decodeFromString<SetActiveRelayResponse>(text)
            }
        }
    }

    suspend fun setActiveRelay(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String,
        targetDeviceId: String
    ): Result<SetActiveRelayResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val body = json.encodeToString(SetActiveRelayRequest(targetDeviceId)).toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/relays/active")
                .header("Authorization", "Bearer $deviceToken")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Set active relay failed (HTTP ${resp.code}): $text")
                json.decodeFromString<SetActiveRelayResponse>(text)
            }
        }
    }

    suspend fun revokeRelay(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String,
        targetDeviceId: String
    ): Result<SetActiveRelayResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/relays/${URLEncoder.encode(targetDeviceId, "UTF-8")}")
                .header("Authorization", "Bearer $deviceToken")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Revoke failed (HTTP ${resp.code}): $text")
                json.decodeFromString<SetActiveRelayResponse>(text)
            }
        }
    }

    suspend fun sendControllerCommand(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String,
        command: CloudRelayCommand
    ): Result<CloudRelayCommandResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val body = json.encodeToString(command).toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$base/api/homes/${URLEncoder.encode(homeId, "UTF-8")}/command")
                .header("Authorization", "Bearer $deviceToken")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                json.decodeFromString<CloudRelayCommandResult>(text)
            }
        }
    }

    suspend fun requestAppFlipAuthCode(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String,
        clientId: String,
        redirectUri: String = "",
        provider: String = "google"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(bridgeUrl)
            val body = json.encodeToString(
                AppFlipCodeRequest(
                    homeId = homeId,
                    clientId = clientId,
                    redirectUri = redirectUri,
                    provider = provider
                )
            ).toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("$base/oauth/app-flip-code")
                .header("Authorization", "Bearer $deviceToken")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("App Flip code failed (HTTP ${resp.code}): $text")
                json.decodeFromString<AppFlipCodeResponse>(text).code
            }
        }
    }

    /**
     * Opens an outbound encrypted WebSocket to the Cloud Bridge.
     * Must ONLY be called by [com.routercontrol.app.service.SmartHomeRelayService] when
     * this device is explicitly configured as [SmartHomeDeviceRole.HOME_RELAY_HUB].
     */
    fun openRelayWebSocket(
        bridgeUrl: String,
        homeId: String,
        deviceToken: String,
        onOpen: (WebSocket) -> Unit,
        onEnvelope: (WebSocket, CloudRelayEnvelope) -> Unit,
        onClosed: (reason: String) -> Unit,
        onFailure: (error: String) -> Unit
    ): WebSocket {
        val base = normalizeBaseUrl(bridgeUrl)
        val wsBase = when {
            base.startsWith("https://", ignoreCase = true) -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://", ignoreCase = true) -> "ws://" + base.removePrefix("http://")
            else -> "wss://$base"
        }
        val wsUrl = "$wsBase/ws/relay?homeId=${URLEncoder.encode(homeId, "UTF-8")}&token=${URLEncoder.encode(deviceToken, "UTF-8")}"
        val req = Request.Builder().url(wsUrl).build()

        return httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onOpen(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                SmartHomeCapabilityResolver.decodeEnvelope(text)?.let { env ->
                    onEnvelope(webSocket, env)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onClosed(reason.ifBlank { "Closed ($code)" })
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = response?.let { "HTTP ${it.code}: ${t.message}" } ?: (t.message ?: "Connection failed")
                onFailure(msg)
            }
        })
    }
}
