/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.smarthome

import com.routercontrol.app.data.drivers.RouterDriver
import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.domain.model.DriverCapabilities
import com.routercontrol.app.domain.model.RouterDriverType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Determines how THIS device participates in Cloud-to-Cloud Smart Home (Google Home & Alexa).
 *
 * - [CONTROLLER] (DEFAULT): Primary phone mode. Runs ZERO background services, ZERO WebSockets,
 *   and ZERO Wi-Fi locks for Smart Home. Used strictly to manage relays, pick which dedicated
 *   device acts as the Active Relay, configure exposed router features, and link Google Home / Alexa.
 * - [HOME_RELAY_HUB]: Dedicated 24/7 Home Hub mode (e.g., an old Redmi Note 7 on home Wi-Fi).
 *   Maintains an outbound encrypted WebSocket to the Cloud Bridge and executes router commands
 *   locally over LAN using Android Keystore encrypted router credentials.
 */
@Serializable
enum class SmartHomeDeviceRole {
    CONTROLLER,
    HOME_RELAY_HUB
}

@Serializable
data class SmartHomeCapabilitySet(
    val canReboot: Boolean = false,
    val canManageGuestWifi: Boolean = false,
    val canToggleMainWifi: Boolean = false,
    val canToggleFamilyShield: Boolean = false,
    val canApplySmartModes: Boolean = false,
    val canRunSpeedTest: Boolean = true,
    val canReadConnectedDevices: Boolean = true,
    val canQueryLiveGuestStatus: Boolean = false
)

@Serializable
data class SmartHomeExposurePrefs(
    val exposeReboot: Boolean = true,
    val exposeGuestWifi: Boolean = true,
    val exposeFamilyShield: Boolean = true,
    val exposeMainWifi: Boolean = false,
    val exposeSmartModes: Boolean = false,
    val exposeSpeedTest: Boolean = true,
    val requireRebootConfirmation: Boolean = true,
    val rebootPin: String = ""
)

@Serializable
data class RouterLiveStateSnapshot(
    val online: Boolean = true,
    val routerModel: String = "Home Router",
    val driverType: String = RouterDriverType.GENERIC.name,
    val mainWifiEnabled: Boolean = true,
    val mainSsid: String = "",
    val guestWifiEnabled: Boolean = false,
    val guestSsid: String = "",
    val guestPassword: String = "",
    val guestClientIsolation: Boolean = true,
    val familyShieldEnabled: Boolean = false,
    val activeMode: String = "NORMAL",
    val connectedDevicesCount: Int = 0,
    val lastDownloadMbps: Double = 0.0,
    val lastUploadMbps: Double = 0.0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class RelayDeviceInfo(
    val deviceId: String,
    val deviceName: String,
    val model: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val role: String = SmartHomeDeviceRole.HOME_RELAY_HUB.name,
    val isOnline: Boolean = false,
    val isActivePrimary: Boolean = false,
    val batteryPercent: Int = -1,
    val isCharging: Boolean = false,
    val batteryTempC: Double = 0.0,
    val lastSeenMs: Long = 0L,
    val routerModel: String = "",
    val driverType: String = RouterDriverType.GENERIC.name,
    val capabilities: SmartHomeCapabilitySet = SmartHomeCapabilitySet(),
    val requireRebootConfirmation: Boolean = true
)

@Serializable
data class RelayPairingPayload(
    val bridgeUrl: String,
    val homeId: String,
    val pairingToken: String,
    val hubName: String = "Home Hub"
) {
    fun toUriString(): String {
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val normalized = SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(bridgeUrl)
        return "routercontrol://pair?b=${enc(normalized)}&h=${enc(homeId)}&t=${enc(pairingToken)}&n=${enc(hubName)}"
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): RelayPairingPayload? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            if (trimmed.startsWith("{")) {
                return runCatching { json.decodeFromString<RelayPairingPayload>(trimmed) }
                    .getOrNull()
                    ?.takeIf { it.bridgeUrl.isNotBlank() && it.homeId.isNotBlank() && it.pairingToken.isNotBlank() }
                    ?.let { it.copy(bridgeUrl = SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(it.bridgeUrl)) }
            }
            if (trimmed.startsWith("routercontrol://pair", ignoreCase = true)) {
                val query = trimmed.substringAfter("?", "")
                if (query.isBlank()) return null
                val params = query.split("&").mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null
                    else URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                        URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                }.toMap()
                val b = SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(params["b"].orEmpty())
                val h = params["h"].orEmpty()
                val t = params["t"].orEmpty()
                val n = params["n"].orEmpty().ifBlank { "Home Hub" }
                if (b.isNotBlank() && h.isNotBlank() && t.isNotBlank()) {
                    return RelayPairingPayload(bridgeUrl = b, homeId = h, pairingToken = t, hubName = n)
                }
            }
            return null
        }
    }
}

@Serializable
data class CloudRelayCommand(
    val commandId: String,
    val source: String = "cloud", // "google_home", "alexa", "controller"
    val action: String,           // "SYNC", "QUERY", "SYNC_GUEST_STATE", "REBOOT", "SET_GUEST_WIFI", "SET_MAIN_WIFI", "SET_FAMILY_SHIELD", "SET_SMART_MODE", "RUN_SPEED_TEST", "PING"
    val enabled: Boolean? = null,
    val mode: String? = null,
    val pin: String? = null,
    val confirmed: Boolean = false,
    val ssid: String? = null,
    val password: String? = null,
    val clientIsolation: Boolean? = null
)

@Serializable
data class CloudRelayCommandResult(
    val commandId: String,
    val ok: Boolean,
    val errorCode: String? = null, // "deviceOffline", "functionNotSupported", "challengeNeeded", "pinIncorrect", "authFailure", "transientError"
    val message: String = "",
    val state: RouterLiveStateSnapshot? = null,
    val capabilities: SmartHomeCapabilitySet? = null
)

@Serializable
data class CloudRelayEnvelope(
    val type: String, // "HELLO", "HELLO_ACK", "STATE_PUSH", "COMMAND", "COMMAND_RESULT", "PING", "PONG", "ACTIVE_STATUS"
    val device: RelayDeviceInfo? = null,
    val state: RouterLiveStateSnapshot? = null,
    val command: CloudRelayCommand? = null,
    val result: CloudRelayCommandResult? = null,
    val isActivePrimary: Boolean? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class RelayConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class SmartHomeUiState(
    val deviceRole: SmartHomeDeviceRole = SmartHomeDeviceRole.CONTROLLER,
    val thisDeviceId: String = "",
    val thisDeviceName: String = "",
    val bridgeUrl: String = "",
    val homeId: String = "",
    val isPaired: Boolean = false,
    val connectionState: RelayConnectionState = RelayConnectionState.IDLE,
    val connectionMessage: String = "",
    val lastHeartbeatMs: Long = 0L,
    val lastCommandSummary: String = "",
    val hubBatteryPercent: Int = -1,
    val hubIsCharging: Boolean = false,
    val hubBatteryTempC: Double = 0.0,
    val registeredRelays: List<RelayDeviceInfo> = emptyList(),
    val effectiveCapabilities: SmartHomeCapabilitySet = SmartHomeCapabilitySet(),
    val exposurePrefs: SmartHomeExposurePrefs = SmartHomeExposurePrefs(),
    val googleLinked: Boolean = false,
    val alexaLinked: Boolean = false,
    val isRefreshingRelays: Boolean = false,
    val pairingQrPayload: String = ""
) {
    val activeRelay: RelayDeviceInfo?
        get() = registeredRelays.firstOrNull { it.isActivePrimary }
            ?: registeredRelays.firstOrNull { it.isOnline }

    val isThisDeviceActiveRelay: Boolean
        get() = deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB &&
            (registeredRelays.firstOrNull { it.deviceId == thisDeviceId }?.isActivePrimary == true)
}

/**
 * Computes honest, hardware-accurate Smart Home capabilities for a router driver so
 * Google Home and Amazon Alexa only expose controls that truly execute on the router.
 */
object SmartHomeCapabilityResolver {

    val protocolJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun resolveHardwareCapabilities(
        driverType: RouterDriverType,
        driverCapabilities: DriverCapabilities,
        isHuaweiOnt: Boolean = false
    ): SmartHomeCapabilitySet {
        if (driverType == RouterDriverType.GENERIC || driverType == RouterDriverType.AUTO) {
            return SmartHomeCapabilitySet(
                canReboot = false,
                canManageGuestWifi = false,
                canToggleMainWifi = false,
                canToggleFamilyShield = false,
                canApplySmartModes = false,
                canRunSpeedTest = true,
                canReadConnectedDevices = driverCapabilities.canListDevices,
                canQueryLiveGuestStatus = false
            )
        }

        // Huawei GPON ONTs (e.g., WE HG8145V5) do not expose a safe native main-Wi-Fi kill switch
        // without risking WebView fallback; keep main Wi-Fi toggle strictly off on ONT firmware.
        val realMainWifiToggle = driverCapabilities.canToggleWifi &&
            !(driverType == RouterDriverType.WE_HUAWEI && isHuaweiOnt)

        return SmartHomeCapabilitySet(
            canReboot = driverCapabilities.canReboot,
            canManageGuestWifi = driverCapabilities.canManageGuestWifi,
            canToggleMainWifi = realMainWifiToggle,
            canToggleFamilyShield = driverCapabilities.canSetDns,
            canApplySmartModes = driverCapabilities.hasRealQos,
            canRunSpeedTest = true,
            canReadConnectedDevices = driverCapabilities.canListDevices,
            canQueryLiveGuestStatus = driverCapabilities.canQueryLiveGuestStatus
        )
    }

    fun resolveForDriver(driver: RouterDriver, gatewayIpHint: String = ""): SmartHomeCapabilitySet {
        val isHuaweiOnt = (driver as? WeHuaweiDriver)?.isHuaweiOntDetected == true ||
            (driver.type == RouterDriverType.WE_HUAWEI && gatewayIpHint.trim() == "192.168.100.1")
        return resolveHardwareCapabilities(
            driverType = driver.type,
            driverCapabilities = driver.capabilities,
            isHuaweiOnt = isHuaweiOnt
        )
    }

    fun applyExposurePrefs(
        hardware: SmartHomeCapabilitySet,
        prefs: SmartHomeExposurePrefs
    ): SmartHomeCapabilitySet = SmartHomeCapabilitySet(
        canReboot = hardware.canReboot && prefs.exposeReboot,
        canManageGuestWifi = hardware.canManageGuestWifi && prefs.exposeGuestWifi,
        canToggleMainWifi = hardware.canToggleMainWifi && prefs.exposeMainWifi,
        canToggleFamilyShield = hardware.canToggleFamilyShield && prefs.exposeFamilyShield,
        canApplySmartModes = hardware.canApplySmartModes && prefs.exposeSmartModes,
        canRunSpeedTest = hardware.canRunSpeedTest && prefs.exposeSpeedTest,
        canReadConnectedDevices = hardware.canReadConnectedDevices,
        canQueryLiveGuestStatus = hardware.canQueryLiveGuestStatus
    )

    /**
     * Normalizes a Cloud Bridge base URL: trims trailing slashes, adds `https://` when omitted,
     * and automatically upgrades `http://` to `https://` for all non-local hosts (e.g. `workers.dev`)
     * so Google Home, Alexa, and WebSocket (`wss://`) always receive secure HTTPS endpoints.
     */
    fun normalizeCloudBridgeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://", ignoreCase = true) ->
                "https://" + trimmed.substring(8).trimEnd('/')
            trimmed.startsWith("http://", ignoreCase = true) -> {
                val rest = trimmed.substring(7).trimEnd('/')
                val host = rest.substringBefore('/').substringBefore(':').lowercase()
                val isLocalDevHost = host == "localhost" ||
                    host == "127.0.0.1" ||
                    host.startsWith("10.") ||
                    host.startsWith("192.168.") ||
                    Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host)
                if (isLocalDevHost) "http://$rest" else "https://$rest"
            }
            else -> "https://$trimmed"
        }
    }

    /**
     * Sanitizes a Guest Wi-Fi SSID (strips control characters, trims, clamps to IEEE 802.11 32-char limit).
     */
    fun sanitizeGuestSsid(raw: String?, fallback: String = "Home_Guest"): String {
        val cleaned = raw.orEmpty()
            .replace("\r", "")
            .replace("\n", "")
            .trim()
            .take(32)
        return cleaned.ifBlank { fallback.ifBlank { "Home_Guest" } }
    }

    /**
     * Validates a WPA2-PSK Guest Wi-Fi password (8..63 characters, no control line breaks).
     * Returns the trimmed password if valid, or null if invalid/blank.
     */
    fun validateGuestPassword(raw: String?): String? {
        if (raw == null) return null
        if (raw.contains('\r') || raw.contains('\n')) return null
        val trimmed = raw.trim()
        return trimmed.takeIf { it.length in 8..63 }
    }

    fun encodeEnvelope(envelope: CloudRelayEnvelope): String = protocolJson.encodeToString(envelope)

    fun decodeEnvelope(raw: String): CloudRelayEnvelope? =
        runCatching { protocolJson.decodeFromString<CloudRelayEnvelope>(raw) }.getOrNull()
}
