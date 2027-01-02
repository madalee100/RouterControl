/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers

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

data class RouterCredentials(
    val baseUrl: String,
    val username: String,
    val password: String,
    val allowLanFallback: Boolean = true
)

data class DriverActionResult(
    val success: Boolean,
    val message: String = "",
    val fallbackRequired: Boolean = false,
    val qosLevel: QosEnforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
    val diagCode: String = "",
    val appliedOnRouter: Boolean = false,
    val ownedRules: List<RouterQosRuleRef> = emptyList()
)

data class GuestWifiRouterStatus(
    val enabled: Boolean,
    val ssid: String = "",
    val password: String = ""
)

/**
 * Unified Router & Access Point Driver Contract.
 * Every vendor implementation declares exact capabilities so the UI and
 * automation engines cleanly use native APIs or activate graceful offline fallbacks.
 */
interface RouterDriver {
    val type: RouterDriverType
    val capabilities: DriverCapabilities

    suspend fun renewWanIp(credentials: RouterCredentials): DriverActionResult =
        DriverActionResult(
            success = false,
            message = "Renew WAN IP is not supported by this router",
            fallbackRequired = false
        )

    /**
     * Fingerprints whether the target baseUrl matches this router vendor.
     */
    suspend fun probe(baseUrl: String): Boolean

    suspend fun login(credentials: RouterCredentials): DriverActionResult
    suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice>
    suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult
    suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult
    suspend fun reboot(credentials: RouterCredentials): DriverActionResult
    suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot
    suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot
    suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult
    suspend fun getGuestWifiStatus(credentials: RouterCredentials): GuestWifiRouterStatus? = null
    suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult

    /**
     * Strict read-only check of whether the connected router firmware safely exposes QoS controls.
     * Implementations MUST NOT perform any POST/PUT/DELETE/UCI-write calls inside this method.
     */
    suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        RouterQosProbeResult(
            supported = false,
            enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
            readOnlySafe = true,
            diagCode = "unsupported_model",
            messageEn = "Read-only monitoring mode — this driver does not expose verified hardware QoS rules.",
            messageAr = "وضع مراقبة آمن فقط — هذا الراوتر لا يوفر قواعد QoS مؤكدة للتطبيق."
        )

    suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult

    /**
     * Config-aware, firmware-safe QoS application.
     * Implementations MUST respect config.allowRouterWrites == false (dry-run / zero router writes).
     */
    suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?,
        config: SmartModeApplyConfig
    ): DriverActionResult {
        if (!config.allowRouterWrites) {
            return DriverActionResult(
                success = true,
                message = "Safe read-only mode active — no router settings were changed.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "safe_mode_off",
                appliedOnRouter = false
            )
        }
        return applySmartModeQos(credentials, mode, priorityMac)
    }

    /**
     * Removes ONLY rules previously created and tracked by RouterControl.
     * Never deletes pre-existing user rules or resets router-wide QoS configuration.
     */
    suspend fun clearSmartModeQos(
        credentials: RouterCredentials,
        ownedRules: List<RouterQosRuleRef> = emptyList()
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "No router QoS rules to remove.",
        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
        diagCode = "noop",
        appliedOnRouter = false
    )

    suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Manual DNS setup required ($primaryDns / $secondaryDns)",
        fallbackRequired = true
    )

    suspend fun setWpsEnabled(
        credentials: RouterCredentials,
        enabled: Boolean
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Open router admin page to disable WPS",
        fallbackRequired = true
    )

    suspend fun setWifiChannel(
        credentials: RouterCredentials,
        channel24: Int
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Open router admin page to set 2.4 GHz channel to ${if (channel24 == 0) "Auto" else channel24}",
        fallbackRequired = true
    )

    suspend fun setWifiChannel5(
        credentials: RouterCredentials,
        channel5: Int
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Open router admin page to set 5 GHz channel to ${if (channel5 == 0) "Auto" else channel5}",
        fallbackRequired = true
    )

    /**
     * Reads primary 2.4 GHz and 5 GHz Wi-Fi SSID, password, and channel settings from the router
     * when natively supported. Returns null if the driver does not expose a native read API.
     */
    suspend fun getMainWifiSettings(
        credentials: RouterCredentials
    ): RouterWifiSettings? = null

    /**
     * Updates the primary 2.4 GHz or 5 GHz Wi-Fi network name (SSID) and WPA2 password.
     * Defaults to WebView fallback when a driver does not support native Wi-Fi credential updates.
     */
    suspend fun setMainWifiCredentials(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Open router admin page to update ${if (is5Ghz) "5 GHz" else "2.4 GHz"} Wi-Fi name and password",
        fallbackRequired = true
    )

    suspend fun setUpnpEnabled(
        credentials: RouterCredentials,
        enabled: Boolean
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Open router admin page to toggle UPnP",
        fallbackRequired = true
    )

    suspend fun setRemoteManagementEnabled(
        credentials: RouterCredentials,
        enabled: Boolean
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Open router admin page to disable WAN remote management",
        fallbackRequired = true
    )
}
