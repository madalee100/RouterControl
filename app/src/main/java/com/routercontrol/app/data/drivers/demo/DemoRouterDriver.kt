/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.demo

import com.routercontrol.app.data.drivers.DriverActionResult
import com.routercontrol.app.data.drivers.RouterCredentials
import com.routercontrol.app.data.drivers.RouterDriver
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.domain.model.DriverCapabilities
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.VdslLineStats
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-featured Offline Simulation Driver so users can explore, demo, and verify
 * every single feature (PS5 Game Mode, 4K TV Streaming Mode, Multi-AP Radar,
 * Timed Guest Wi-Fi, Quota, Audit, Reboot, Schedules, Alexa Bridge) immediately on first launch.
 */
class DemoRouterDriver : RouterDriver {

    override val type: RouterDriverType = RouterDriverType.DEMO

    override val capabilities: DriverCapabilities = DriverCapabilities(
        canListDevices = true,
        canBlockDevice = true,
        canReboot = true,
        canReadPerDeviceSpeed = true,
        canReadWanStats = true,
        canReadVdslLine = true,
        canToggleWifi = true,
        canManageGuestWifi = true,
        canApplyQos = true,
        canSyncNativeSchedule = true
    )

    private var wifiEnabled = true
    private var guestEnabled = false
    private var activeMode = SmartModeType.NORMAL
    private var dnsPrimary = "197.199.253.253"
    private var dnsSecondary = "197.199.253.243"
    private var tick = 0
    private var totalRxBytes = 112_400_000_000L

    private val simulatedDevices = mutableListOf(
        ClientDevice(
            mac = "C8:63:F1:44:2A:10",
            ip = "192.168.1.14",
            hostname = "PS5-LivingRoom",
            customName = "PlayStation 5",
            vendor = "Sony PlayStation",
            category = DeviceCategory.CONSOLE,
            isOnline = true,
            isTrusted = true,
            downloadMbps = 12.4,
            uploadMbps = 3.1,
            totalConsumedGb = 46.8,
            signalDbm = -48,
            band = "5 GHz"
        ),
        ClientDevice(
            mac = "48:44:F7:91:BC:05",
            ip = "192.168.1.22",
            hostname = "Samsung-QLED-4K",
            customName = "Living Room 4K TV",
            vendor = "Samsung Smart TV",
            category = DeviceCategory.SMART_TV,
            isOnline = true,
            isTrusted = true,
            downloadMbps = 18.6,
            uploadMbps = 0.8,
            totalConsumedGb = 34.2,
            signalDbm = -54,
            band = "5 GHz"
        ),
        ClientDevice(
            mac = "F0:18:98:21:9E:77",
            ip = "192.168.1.31",
            hostname = "Mohamed-Phone",
            customName = "Mohamed's Phone",
            vendor = "Apple",
            category = DeviceCategory.PHONE,
            isOnline = true,
            isTrusted = true,
            downloadMbps = 4.2,
            uploadMbps = 1.1,
            totalConsumedGb = 12.5,
            signalDbm = -45,
            band = "5 GHz"
        ),
        ClientDevice(
            mac = "A4:C4:94:55:18:FE",
            ip = "192.168.1.40",
            hostname = "Workstation-PC",
            customName = "Work Laptop",
            vendor = "Intel PC",
            category = DeviceCategory.LAPTOP,
            isOnline = true,
            isTrusted = true,
            downloadMbps = 6.8,
            uploadMbps = 2.4,
            totalConsumedGb = 14.1,
            signalDbm = -51,
            band = "5 GHz"
        ),
        ClientDevice(
            mac = "64:CC:2E:88:1F:33",
            ip = "192.168.1.52",
            hostname = "Kids-Tablet",
            customName = "Kids Tablet",
            vendor = "Xiaomi",
            category = DeviceCategory.PHONE,
            isOnline = true,
            isTrusted = true,
            downloadMbps = 3.5,
            uploadMbps = 0.4,
            totalConsumedGb = 4.8,
            signalDbm = -64,
            band = "2.4 GHz",
            parentalGroup = "Kids"
        ),
        ClientDevice(
            mac = "78:11:DC:AA:91:0F",
            ip = "192.168.1.89",
            hostname = "Unknown-Android",
            customName = "",
            vendor = "Xiaomi",
            category = DeviceCategory.PHONE,
            isOnline = true,
            isTrusted = false,
            downloadMbps = 27.9,
            uploadMbps = 1.9,
            totalConsumedGb = 3.6,
            signalDbm = -72,
            band = "2.4 GHz"
        )
    )

    override suspend fun probe(baseUrl: String): Boolean = true

    override suspend fun login(credentials: RouterCredentials): DriverActionResult =
        DriverActionResult(true, "Demo Simulation Driver active")

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> {
        tick++
        return simulatedDevices.mapIndexed { idx, dev ->
            if (dev.isBlocked) {
                dev.copy(downloadMbps = 0.0, uploadMbps = 0.0)
            } else {
                val wave = 1.0 + 0.25 * sin((tick + idx) * 0.7)
                dev.copy(
                    downloadMbps = (dev.downloadMbps * wave).coerceAtLeast(0.2),
                    uploadMbps = (dev.uploadMbps * wave).coerceAtLeast(0.1),
                    lastSeenMillis = System.currentTimeMillis()
                )
            }
        }
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult {
        val idx = simulatedDevices.indexOfFirst { it.mac.equals(mac, ignoreCase = true) }
        if (idx >= 0) {
            simulatedDevices[idx] = simulatedDevices[idx].copy(isBlocked = true, downloadMbps = 0.0, uploadMbps = 0.0)
        }
        return DriverActionResult(true, "Disconnected $mac (Demo)")
    }

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult {
        val idx = simulatedDevices.indexOfFirst { it.mac.equals(mac, ignoreCase = true) }
        if (idx >= 0) {
            simulatedDevices[idx] = simulatedDevices[idx].copy(isBlocked = false, downloadMbps = 3.2)
        }
        return DriverActionResult(true, "Reconnected $mac (Demo)")
    }

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult =
        DriverActionResult(true, "Simulated router reboot started")

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot {
        tick++
        val activeDown = simulatedDevices.filter { !it.isBlocked }.sumOf { it.downloadMbps }
        val activeUp = simulatedDevices.filter { !it.isBlocked }.sumOf { it.uploadMbps }
        val factor = 0.88 + Random.nextDouble(0.0, 0.24)
        val down = (activeDown * factor).coerceIn(1.0, 120.0)
        val up = (activeUp * factor).coerceIn(0.4, 30.0)
        totalRxBytes += (down * 125_000).toLong()

        val basePing = when (activeMode) {
            SmartModeType.GAME -> 14
            SmartModeType.STREAMING -> 20
            SmartModeType.DOWNLOADING -> 34
            SmartModeType.BROWSING -> 18
            SmartModeType.NORMAL -> 24
        }
        return BandwidthSnapshot(
            downloadMbps = down,
            uploadMbps = up,
            pingMs = basePing + Random.nextInt(-2, 4),
            jitterMs = if (activeMode == SmartModeType.GAME) 1 else Random.nextInt(2, 6),
            packetLossPercent = if (activeMode == SmartModeType.GAME) 0.0 else 0.1,
            wanRxBytesTotal = totalRxBytes,
            wanTxBytesTotal = totalRxBytes / 6
        )
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot {
        return RouterConfigSnapshot(
            modelName = "WE Huawei DN8245V (Demo)",
            firmwareVersion = "V5R019C20S115",
            uptimeSeconds = 452_100L, // ~5.2 days
            cpuUsagePercent = 28,
            ramUsagePercent = 54,
            wifiEncryption = "WPA2-AES",
            wpsEnabled = true, // Intentionally enabled so Audit flags it!
            upnpEnabled = true,
            remoteManagementEnabled = false,
            usingDefaultAdminPassword = false,
            currentDnsPrimary = dnsPrimary,
            currentDnsSecondary = dnsSecondary,
            wifiChannel24 = 6,
            wifiChannel5 = 36,
            wifiEnabled = wifiEnabled,
            guestWifiEnabled = guestEnabled,
            vdslStats = VdslLineStats(
                snrDownDb = 11.4,
                snrUpDb = 14.8,
                attenuationDownDb = 16.2,
                attenuationUpDb = 7.9,
                maxRateDownMbps = 82.4,
                actualRateDownMbps = 70.0,
                crcErrors = 4
            )
        )
    }

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult {
        wifiEnabled = enabled
        return DriverActionResult(true, "Demo Wi-Fi ${if (enabled) "ON" else "OFF"}")
    }

    override suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult {
        guestEnabled = enabled
        return DriverActionResult(true, "Demo Guest Wi-Fi '$ssid' ${if (enabled) "enabled" else "disabled"}")
    }

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult {
        activeMode = mode
        return DriverActionResult(true, "Demo QoS switched to $mode")
    }

    override suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult {
        dnsPrimary = primaryDns
        dnsSecondary = secondaryDns
        return DriverActionResult(true, "Demo Router DNS updated to $primaryDns / $secondaryDns")
    }
}
