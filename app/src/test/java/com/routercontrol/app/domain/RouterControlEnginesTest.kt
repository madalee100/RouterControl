/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain

import com.routercontrol.app.core.network.OuiVendorDatabase
import com.routercontrol.app.core.remote.LocalRemoteAutoSwitcher
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.core.updater.GitHubReleaseUpdater
import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.openwrt.OpenWrtDriver
import com.routercontrol.app.data.drivers.zte.WeZteDriver
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.backup.EncryptedBackupManager
import com.routercontrol.app.domain.backup.RouterBackupPayload
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.mesh.PlacementAdvisor
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.domain.model.PlacementVerdict
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.VdslLineStats
import com.routercontrol.app.domain.modes.SmartModesEngine
import com.routercontrol.app.domain.monitor.AnomalyDetector
import com.routercontrol.app.domain.parental.AdultContentShieldEngine
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import com.routercontrol.app.domain.toolkit.NetworkToolkitEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterControlEnginesTest {

    @Test
    fun gitHubUpdater_semverComparison_worksAccurately() {
        assertTrue(GitHubReleaseUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(GitHubReleaseUpdater.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(GitHubReleaseUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubReleaseUpdater.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun placementAdvisor_identifiesSweetSpotAndTooFar() {
        val sweet = PlacementAdvisor.evaluateSignal(-61, "Wireless")
        assertEquals(PlacementVerdict.OPTIMAL_SWEET_SPOT, sweet.verdict)

        val tooFar = PlacementAdvisor.evaluateSignal(-72, "Wireless")
        assertEquals(PlacementVerdict.TOO_FAR_MOVE_CLOSER, tooFar.verdict)

        val critical = PlacementAdvisor.evaluateSignal(-82, "Wireless")
        assertEquals(PlacementVerdict.VERY_WEAK_USE_ETHERNET, critical.verdict)

        val tooClose = PlacementAdvisor.evaluateSignal(-42, "Wireless")
        assertEquals(PlacementVerdict.TOO_CLOSE_CAN_EXPAND, tooClose.verdict)
    }

    @Test
    fun smartModesEngine_autoDetectsConsoleAndSmartTvAndDownloadAutoExit() {
        val engine = SmartModesEngine()
        val devices = listOf(
            ClientDevice(mac = "C8:63:F1:11:22:33", ip = "192.168.1.10", hostname = "PS5-Pro", category = DeviceCategory.CONSOLE, downloadMbps = 5.0),
            ClientDevice(mac = "48:44:F7:11:22:33", ip = "192.168.1.20", hostname = "Samsung-TV", category = DeviceCategory.SMART_TV, downloadMbps = 15.0)
        )

        val game = engine.activateMode(SmartModeType.GAME, devices)
        assertEquals("C8:63:F1:11:22:33", game.targetDeviceMac)

        val streaming = engine.activateMode(SmartModeType.STREAMING, devices)
        assertEquals("48:44:F7:11:22:33", streaming.targetDeviceMac)

        val downloading = engine.activateMode(SmartModeType.DOWNLOADING, devices)
        assertFalse(engine.shouldAutoExitDownloading(downloading, 1.0))
        assertFalse(engine.shouldAutoExitDownloading(downloading, 0.5))
        assertTrue(engine.shouldAutoExitDownloading(downloading, 0.2))
    }

    @Test
    fun auditorEngine_flagsWpsTelnetAndLowSnr() {
        val auditor = RouterAuditorEngine()
        val config = RouterConfigSnapshot(
            wifiEncryption = "WPA2-AES",
            wpsEnabled = true,
            usingDefaultAdminPassword = true,
            wifiChannel24 = 6,
            vdslStats = VdslLineStats(6.2, 12.0, 22.0, 9.0, 45.0, 30.0, 12)
        )
        val report = auditor.evaluateAudit(
            config = config,
            openPorts = listOf(23, 80),
            nearbyChannelCounts = mapOf(1 to 1, 6 to 6, 11 to 0),
            dnsBenchmarks = emptyList()
        )
        assertTrue(report.healthScore < 60)
        assertEquals(11, report.recommendedChannel24)
        assertTrue(report.recommendations.any { it.id == "wps_enabled" })
        assertTrue(report.recommendations.any { it.id == "telnet_ftp_open" })
        assertTrue(report.recommendations.any { it.id == "vdsl_low_snr" })
    }

    @Test
    fun anomalyDetector_triggersAfterConsecutiveHighSpeedSamples() {
        val detector = AnomalyDetector(requiredConsecutiveHits = 2)
        val hog = ClientDevice(mac = "AA:BB:CC:DD:EE:FF", ip = "192.168.1.99", downloadMbps = 40.0, uploadMbps = 2.0)

        assertTrue(detector.evaluateDevices(listOf(hog), thresholdMbps = 25.0, nowMillis = 1000L).isEmpty())
        val alerts = detector.evaluateDevices(listOf(hog), thresholdMbps = 25.0, nowMillis = 5000L)
        assertEquals(1, alerts.size)
        assertEquals("AA:BB:CC:DD:EE:FF", alerts.first().device.mac)
    }

    @Test
    fun guestWifiAndQuotaAndWolAndBackupAndDrivers_workEndToEnd() {
        // Timed Guest Wi-Fi QR & Extend
        val guestMgr = TimedGuestWifiManager()
        val session = guestMgr.startSession("MyGuest", "Pass1234", 60, true, 15, nowMillis = 10_000L)
        assertEquals("WIFI:T:WPA;S:MyGuest;P:Pass1234;;", session.wifiQrPayload())
        val extended = guestMgr.extendSession(session, 30, nowMillis = 10_000L)
        assertEquals(90, extended.durationMinutes)

        // Monthly Quota 75% alert
        val quotaMgr = MonthlyQuotaTracker()
        val q0 = QuotaState(monthlyCapGb = 100.0, consumedGb = 70.0)
        val q1 = quotaMgr.updateUsage(q0, 10.0, dayOfCycle = 10)
        assertEquals(75, quotaMgr.checkThresholdAlert(q0.usagePercent, q1))

        // Wake-on-LAN Magic Packet format (6x 0xFF + 16x MAC = 102 bytes)
        val wol = NetworkToolkitEngine.buildWolMagicPacket("AA:BB:CC:DD:EE:FF")
        assertEquals(102, wol.size)
        assertEquals(0xFF.toByte(), wol[0])
        assertEquals(0xAA.toByte(), wol[6])

        // Encrypted Backup AES-256-GCM Round-trip
        val backupMgr = EncryptedBackupManager()
        val payload = RouterBackupPayload(
            profiles = listOf(RouterProfile(name = "Home", gatewayIp = "192.168.1.1")),
            accessPoints = emptyList(),
            devices = emptyList(),
            schedules = emptyList()
        )
        val encrypted = backupMgr.encryptBackup(payload, "StrongPass2026!")
        assertTrue(encrypted.startsWith("RCBK1:"))
        val restored = backupMgr.decryptBackup(encrypted, "StrongPass2026!")
        assertEquals("Home", restored.profiles.first().name)

        // Remote Auto Switcher HTTPS enforcement
        val switcher = LocalRemoteAutoSwitcher()
        assertNotNull(switcher.validateHttpsDdns("http://home.duckdns.org:80"))
        val profile = RouterProfile(
            gatewayIp = "192.168.1.1",
            wifiSsid = "HomeWiFi",
            remoteMode = RemoteAccessMode.VPN_TUNNEL,
            remoteEndpoint = "100.64.0.1"
        )
        val remote = switcher.resolveEndpoint(profile, "OfficeWiFi", isOnWifi = true, isLocalGatewayReachable = false)
        assertTrue(remote.isRemote)

        // Driver Parsers (Huawei, ZTE, OpenWrt) & OUI Lookup
        val huaweiHosts = WeHuaweiDriver.parseHuaweiHostInfo("""[{"MACAddress":"C8:63:F1:AA:BB:CC","IPAddress":"192.168.1.5","HostName":"PS5","Active":true}]""")
        assertEquals(1, huaweiHosts.size)
        assertEquals(DeviceCategory.CONSOLE, huaweiHosts.first().category)

        val zteHosts = WeZteDriver.parseZteLanDevicesXml("<Instance><ParaName>MACAddress</ParaName><ParaValue>48:44:F7:11:22:33</ParaValue><ParaName>IPAddress</ParaName><ParaValue>192.168.1.8</ParaValue><ParaName>HostName</ParaName><ParaValue>SamsungTV</ParaValue></Instance>")
        assertEquals(1, zteHosts.size)
        assertEquals(DeviceCategory.SMART_TV, zteHosts.first().category)

        val openWrtHosts = OpenWrtDriver.parseDhcpLeases("1700000000 f0:18:98:11:22:33 192.168.1.33 iPhone-Mohamed 01:f0")
        assertEquals(1, openWrtHosts.size)
        assertEquals("Apple", OuiVendorDatabase.lookup("F0:18:98:11:22:33").vendor)
    }

    @Test
    fun adultContentShield_resolvesFamilyDnsAndRestoresStandardDns() {
        val shield = AdultContentShieldEngine()
        val (pOn, sOn) = shield.resolveDnsPair(true, FamilyShieldProvider.ADGUARD_FAMILY)
        assertEquals("94.140.14.15", pOn)
        assertEquals("94.140.15.16", sOn)

        val (pCf, sCf) = shield.resolveDnsPair(true, FamilyShieldProvider.CLOUDFLARE_FAMILY)
        assertEquals("1.1.1.3", pCf)
        assertEquals("1.0.0.3", sCf)

        val (pOff, sOff) = shield.resolveDnsPair(false, FamilyShieldProvider.ADGUARD_FAMILY)
        assertEquals("1.1.1.1", pOff)
        assertEquals("1.0.0.1", sOff)

        val state = shield.buildState(true, FamilyShieldProvider.CLEANBROWSING_FAMILY, appliedNatively = true)
        assertTrue(state.isEnabled)
        assertEquals("185.228.168.168", state.activePrimaryDns)
    }

    @Test
    fun passkeyCredentialHelper_formatsAndParsesRouterAccountIds() {
        val id = PasskeyCredentialHelper.formatAccountId("admin", "192.168.1.1")
        assertEquals("admin@192.168.1.1", id)
        val (user, host) = PasskeyCredentialHelper.parseAccountId(id)
        assertEquals("admin", user)
        assertEquals("192.168.1.1", host)
    }
}
