/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers

import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DriverCapabilities
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.SmartModeType

data class RouterCredentials(
    val baseUrl: String,
    val username: String,
    val password: String
)

data class DriverActionResult(
    val success: Boolean,
    val message: String = "",
    val fallbackRequired: Boolean = false
)

/**
 * Unified Router & Access Point Driver Contract.
 * Every vendor implementation declares exact capabilities so the UI and
 * automation engines cleanly use native APIs or activate graceful offline fallbacks.
 */
interface RouterDriver {
    val type: RouterDriverType
    val capabilities: DriverCapabilities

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
    suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult

    suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult

    suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = DriverActionResult(
        success = false,
        message = "Manual DNS setup required ($primaryDns / $secondaryDns)",
        fallbackRequired = true
    )
}
