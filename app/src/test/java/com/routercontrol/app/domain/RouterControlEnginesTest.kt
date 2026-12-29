/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain

import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.network.LanNameResolver
import com.routercontrol.app.core.network.OuiVendorDatabase
import com.routercontrol.app.core.remote.LocalRemoteAutoSwitcher
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.core.updater.GitHubReleaseUpdater
import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.openwrt.OpenWrtDriver
import com.routercontrol.app.data.drivers.tplink.TpLinkDriver
import com.routercontrol.app.data.drivers.zte.WeZteDriver
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.backup.EncryptedBackupManager
import com.routercontrol.app.domain.backup.RouterBackupPayload
import com.routercontrol.app.domain.guest.GuestPasswordStrength
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.mesh.AccessPointSanitizer
import com.routercontrol.app.domain.mesh.PlacementAdvisor
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.AuditFixType
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.domain.model.DnsBenchmarkResult
import com.routercontrol.app.domain.model.PlacementVerdict
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.VdslLineStats
import com.routercontrol.app.domain.modes.SmartModesEngine
import com.routercontrol.app.domain.monitor.AnomalyDetector
import com.routercontrol.app.domain.parental.AdultContentShieldEngine
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import com.routercontrol.app.domain.toolkit.NetworkToolkitEngine
import com.routercontrol.app.ui.webview.isPrivateLanHost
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

        // Driver Parsers (Huawei, ZTE, TP-Link, OpenWrt) & OUI Lookup
        val huaweiHosts = WeHuaweiDriver.parseHuaweiHostInfo("""[{"MACAddress":"C8:63:F1:AA:BB:CC","IPAddress":"192.168.1.5","HostName":"PS5","Active":true}]""")
        assertEquals(1, huaweiHosts.size)
        assertEquals(DeviceCategory.CONSOLE, huaweiHosts.first().category)

        val zteHosts = WeZteDriver.parseZteLanDevicesXml("<Instance><ParaName>MacAddr</ParaName><ParaValue>48:44:F7:11:22:33</ParaValue><ParaName>IpAddr</ParaName><ParaValue>192.168.1.8</ParaValue><ParaName>AliasName</ParaName><ParaValue>SamsungTV</ParaValue></Instance>", isWifi = true)
        assertEquals(1, zteHosts.size)
        assertEquals(DeviceCategory.SMART_TV, zteHosts.first().category)
        assertEquals("SamsungTV", zteHosts.first().hostname)

        val tpLinkHosts = TpLinkDriver.parseTpLinkOnlineHosts("""{"hosts_info":{"online_host":[{"mac":"F0-18-98-11-22-33","ip":"192.168.0.105","hostname":"MADA-iPhone"}]}}""")
        assertEquals(1, tpLinkHosts.size)
        assertEquals("F0:18:98:11:22:33", tpLinkHosts.first().mac)
        assertEquals("MADA-iPhone", tpLinkHosts.first().hostname)

        val openWrtHosts = OpenWrtDriver.parseDhcpLeases("1700000000 f0:18:98:11:22:33 192.168.1.33 iPhone-MADA 01:f0")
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

    @Test
    fun privateLanHostValidation_acceptsOnlyRfc1918AndRejectsExternalHosts() {
        assertTrue(isPrivateLanHost("192.168.1.1"))
        assertTrue(isPrivateLanHost("10.0.0.1"))
        assertTrue(isPrivateLanHost("172.16.0.1"))
        assertTrue(isPrivateLanHost("172.31.255.254"))
        assertTrue(isPrivateLanHost("localhost"))
        assertFalse(isPrivateLanHost("172.32.0.1"))
        assertFalse(isPrivateLanHost("192.168.1.1.evil.com"))
        assertFalse(isPrivateLanHost("google.com"))
        assertFalse(isPrivateLanHost(null))
        assertFalse(isPrivateLanHost(""))
    }

    @Test
    fun lanNameResolver_parsesMdnsNbnsSsdpSamsungAndChromecast() {
        // 1. mDNS reverse PTR query builder
        val query = LanNameResolver.buildReversePtrDnsQuery("192.168.1.25")
        assertNotNull(query)
        assertTrue(query!!.size > 20)

        // Build a synthetic mDNS PTR response answering "MADA-Test-Phone.local"
        val ptrResp = byteArrayOf(
            0x00, 0x00, 0x84.toByte(), 0x00, // ID, Flags (Response)
            0x00, 0x00, 0x00, 0x01,          // QD=0, AN=1
            0x00, 0x00, 0x00, 0x00,          // NS=0, AR=0
            0x00,                            // Empty root owner name
            0x00, 0x0C, 0x00, 0x01,          // Type PTR, Class IN
            0x00, 0x00, 0x00, 0x78,          // TTL
            0x00, 0x17,                      // RDLENGTH = 23
            15, 'M'.code.toByte(), 'A'.code.toByte(), 'D'.code.toByte(), 'A'.code.toByte(),
            '-'.code.toByte(), 'T'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(),
            't'.code.toByte(), '-'.code.toByte(), 'P'.code.toByte(), 'h'.code.toByte(),
            'o'.code.toByte(), 'n'.code.toByte(), 'e'.code.toByte(),
            5, 'l'.code.toByte(), 'o'.code.toByte(), 'c'.code.toByte(), 'a'.code.toByte(), 'l'.code.toByte(),
            0x00
        )
        assertEquals("MADA-Test-Phone", LanNameResolver.parsePtrResponseHostname(ptrResp, ptrResp.size))

        // 2. NetBIOS NBNS Node Status response (hostname + real MAC)
        val nbns = ByteArray(57 + 18 + 6)
        nbns[56] = 1 // 1 name entry
        val pcName = "DESKTOP-MADA   ".toByteArray(Charsets.US_ASCII)
        System.arraycopy(pcName, 0, nbns, 57, 15)
        nbns[57 + 15] = 0x00 // Workstation suffix
        nbns[57 + 16] = 0x04 // Unique (non-group)
        nbns[57 + 17] = 0x00
        val macBytes = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0x11, 0x22, 0x33)
        System.arraycopy(macBytes, 0, nbns, 57 + 18, 6)
        val parsedNbns = LanNameResolver.parseNbnsNodeStatusResponse(nbns, nbns.size)
        assertNotNull(parsedNbns)
        assertEquals("DESKTOP-MADA", parsedNbns!!.hostname)
        assertEquals("AA:BB:CC:11:22:33", parsedNbns.realMac)

        // 3. SSDP XML parser
        val ssdpXml = "<root><device><friendlyName>Living Room LG TV</friendlyName><manufacturer>LG Electronics</manufacturer><modelName>OLED55C3</modelName></device></root>"
        val parsedSsdp = LanNameResolver.parseSsdpXml(ssdpXml)
        assertNotNull(parsedSsdp)
        assertEquals("Living Room LG TV", parsedSsdp!!.hostname)
        assertEquals(DeviceCategory.SMART_TV, parsedSsdp.categoryHint)

        // 4. Samsung Smart TV JSON parser
        val samsung = LanNameResolver.parseSamsungTvInfo("""{"name":"[TV] Samsung QLED","device":{"wifiMac":"48:44:F7:AA:BB:CC"}}""")
        assertNotNull(samsung)
        assertEquals("[TV] Samsung QLED", samsung!!.hostname)
        assertEquals("48:44:F7:AA:BB:CC", samsung.realMac)

        // 5. Chromecast JSON parser
        val cast = LanNameResolver.parseChromecastInfo("""{"name":"Bedroom TV","mac_address":"54:60:09:11:22:33"}""")
        assertNotNull(cast)
        assertEquals("Bedroom TV", cast!!.hostname)
        assertEquals("54:60:09:11:22:33", cast.realMac)
    }

    @Test
    fun huaweiHg8145v5OntParsers_unescapeHexAndExtractDevicesAndTokens() {
        // UTF-8 BOM + random token from /asp/GetRandCount.asp
        assertEquals("a1b2c3d4e5f60718293a4b5c6d7e8f90", WeHuaweiDriver.cleanOntToken("\uFEFFa1b2c3d4e5f60718293a4b5c6d7e8f90\r\n"))

        // hwonttoken extraction from /html/ssmp/reset/reset.asp and id="onttoken" from /index.asp
        val resetHtml = """<input type="hidden" name="onttoken" id="hwonttoken" value="9f8e7d6c5b4a3210fedcba9876543210">"""
        assertEquals("9f8e7d6c5b4a3210fedcba9876543210", WeHuaweiDriver.extractOntPageToken(resetHtml))
        val indexHtml = """<input type="hidden" id="onttoken" value="0123456789abcdef0123456789abcdef">"""
        assertEquals("0123456789abcdef0123456789abcdef", WeHuaweiDriver.extractOntPageToken(indexHtml))
        val reversedNameHtml = """<input type="hidden" value="abcdef0123456789abcdef0123456789" name="onttoken">"""
        assertEquals("abcdef0123456789abcdef0123456789", WeHuaweiDriver.extractOntPageToken(reversedNameHtml))

        // Reboot-triggered TCP/TLS connection drops on Huawei ONTs
        assertTrue(WeHuaweiDriver.isRebootConnectionDrop(java.io.EOFException("unexpected end of stream")))
        assertTrue(WeHuaweiDriver.isRebootConnectionDrop(java.net.SocketException("Software caused connection abort")))
        assertTrue(WeHuaweiDriver.isRebootConnectionDrop(java.net.SocketTimeoutException("timeout")))
        assertTrue(WeHuaweiDriver.isRebootConnectionDrop(javax.net.ssl.SSLException("Connection closed by peer")))
        assertFalse(WeHuaweiDriver.isRebootConnectionDrop(IllegalArgumentException("bad url")))

        // Hex-escaped USERDevice() array from /html/bbsp/common/GetLanUserDevInfo.asp
        val ontAsp = """
            var UserDevices = new Array(
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.1","192.168.100.5","48\x3a44\x3aF7\x3a11\x3a22\x3a33","SSID\x2d5","802.11","WIFI","Online","2026\x2d12\x2d27","1","Samsung\x2dTV\x2dLiving","TV",""),
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.2","192.168.100.8","F0\x3a18\x3a98\x3aAA\x3aBB\x3aCC","SSID\x2d1","802.11","WIFI","Online","2026\x2d12\x2d27","1","MADA\x2diPhone","Phone",""),
                null
            );
        """.trimIndent()
        val parsed = WeHuaweiDriver.parseHuaweiOntUserDevices(ontAsp)
        assertEquals(2, parsed.size)
        assertEquals("48:44:F7:11:22:33", parsed[0].mac)
        assertEquals("Samsung-TV-Living", parsed[0].hostname)
        assertEquals("5 GHz", parsed[0].band)
        assertEquals(DeviceCategory.SMART_TV, parsed[0].category)

        assertEquals("F0:18:98:AA:BB:CC", parsed[1].mac)
        assertEquals("MADA-iPhone", parsed[1].hostname)
        assertEquals("Apple", parsed[1].vendor)
    }

    @Test
    fun huaweiOntParser_neverUsesUptimeDurationAsHostname_andMergesAliasAndDhcp() {
        val realWorldAsp = """
            var UserDevices = new Array(
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.1","192\x2e168\x2e100\x2e54","04\x3a17\x3ab6\x3a66\x3a3a\x3a85","LAN1","DHCP","","Online","ETH","0\x3a2","","1","0","",""),
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.2","192\x2e168\x2e100\x2e72","60\x3a83\x3ae7\x3ad5\x3aaf\x3ae6","SSID1","DHCP","","Online","WIFI","0\x3a1","","1","0","",""),
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.3","192\x2e168\x2e100\x2e78","2c\x3a19\x3a5c\x3a7e\x3a50\x3a42","SSID1","DHCP","","Online","WIFI","0\x3a1","","1","0","","Mom\x2dRedmi"),
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.4","192\x2e168\x2e100\x2e55","ac\x3aa7\x3af1\x3af1\x3a41\x3aae","SSID1","DHCP","","Online","WIFI","91\x3a30","P100","1","0","",""),
                null
            );
        """.trimIndent()

        val dhcpAsp = """
            var UserDhcpInfos = new Array(
                new DHCPInfo("InternetGatewayDevice.LANDevice.1.LANHostConfigManagement.DHCPConditionalServingPool.1","LivingRoomBox","192\x2e168\x2e100\x2e54","04\x3a17\x3ab6\x3a66\x3a3a\x3a85","3600",""),
                null
            );
        """.trimIndent()

        val dhcpMap = WeHuaweiDriver.parseHuaweiOntDhcpHostnames(dhcpAsp)
        assertEquals("LivingRoomBox", dhcpMap["04:17:B6:66:3A:85"])

        val devices = WeHuaweiDriver.parseHuaweiOntUserDevices(realWorldAsp, dhcpMap)
        assertEquals(4, devices.size)

        // Merged DHCP name instead of "0:2"
        assertEquals("LivingRoomBox", devices[0].hostname)
        assertEquals("Ethernet", devices[0].band)
        assertEquals("Smart Innovation", devices[0].vendor)

        // Blank HostName + blank DHCP must stay "" (NOT "0:1") so LAN discovery / OUI label takes over
        assertEquals("", devices[1].hostname)
        assertEquals("TP-Link", devices[1].vendor)
        assertEquals("TP-Link (192.168.100.72)", devices[1].displayLabel)

        // UserDevAlias at index 13 wins over empty HostName and ignores "0:1"
        assertEquals("Mom-Redmi", devices[2].hostname)
        assertEquals("Xiaomi", devices[2].vendor)
        assertEquals(DeviceCategory.PHONE, devices[2].category)

        // Real HostName "P100" classified as TP-Link Tapo IoT plug
        assertEquals("P100", devices[3].hostname)
        assertEquals("TP-Link Tapo", devices[3].vendor)
        assertEquals(DeviceCategory.IOT, devices[3].category)

        // Hostname validator checks
        assertFalse(LanNameResolver.isMeaningfulHostname("0:1"))
        assertFalse(LanNameResolver.isMeaningfulHostname("0:2"))
        assertFalse(LanNameResolver.isMeaningfulHostname("91:30"))
        assertFalse(LanNameResolver.isMeaningfulHostname("1:02:03"))
        assertFalse(LanNameResolver.isMeaningfulHostname("--"))
        assertFalse(LanNameResolver.isMeaningfulHostname("Online"))
        assertFalse(LanNameResolver.isMeaningfulHostname("WIFI"))
        assertFalse(LanNameResolver.isMeaningfulHostname("ETH"))
        assertTrue(LanNameResolver.isMeaningfulHostname("P100"))
        assertTrue(LanNameResolver.isMeaningfulHostname("LG Smart Dish Washer"))
        assertTrue(LanNameResolver.isGenericDhcpPlaceholder("android-9f3c2a1b"))
        assertFalse(LanNameResolver.isGenericDhcpPlaceholder("P100"))
    }

    @Test
    fun deviceDeduplicator_collapsesIpChangesAndPreservesDistinctOnlineDevices() {
        // 1. Same real MAC with old Offline IP and new Online IP -> single Online entry with new IP & merged customName
        val sameMacIpChanged = listOf(
            ClientDevice(
                mac = "aa-bb-cc-11-22-33",
                ip = "192.168.1.5",
                hostname = "Forever-Box",
                customName = "Living Receiver",
                isOnline = false,
                isTrusted = true
            ),
            ClientDevice(
                mac = "AA:BB:CC:11:22:33",
                ip = "192.168.1.24",
                hostname = "",
                isOnline = true
            )
        )
        val mergedSameMac = DeviceDeduplicator.deduplicate(sameMacIpChanged)
        assertEquals(1, mergedSameMac.size)
        assertEquals("AA:BB:CC:11:22:33", mergedSameMac[0].mac)
        assertEquals("192.168.1.24", mergedSameMac[0].ip)
        assertTrue(mergedSameMac[0].isOnline)
        assertTrue(mergedSameMac[0].isTrusted)
        assertEquals("Living Receiver", mergedSameMac[0].customName)
        assertEquals("Forever-Box", mergedSameMac[0].hostname)

        // 2. Synthetic MAC + Real MAC on the same IP -> single Real MAC entry
        val syntheticAndReal = listOf(
            ClientDevice(mac = "02:A1:C0:A8:01:0A", ip = "192.168.1.10", hostname = "Bedroom-TV", customName = "TV"),
            ClientDevice(mac = "48:44:F7:11:22:33", ip = "192.168.1.10", hostname = "", vendor = "Samsung")
        )
        val mergedSynth = DeviceDeduplicator.deduplicate(syntheticAndReal)
        assertEquals(1, mergedSynth.size)
        assertEquals("48:44:F7:11:22:33", mergedSynth[0].mac)
        assertEquals("TV", mergedSynth[0].customName)
        assertEquals("Samsung", mergedSynth[0].vendor)

        // 3. Device changed IP with randomized MAC leaving Offline ghost + Online new IP with same specific hostname
        val offlineAndOnlineSameHost = listOf(
            ClientDevice(mac = "12:34:56:78:9A:01", ip = "192.168.1.15", hostname = "MADA-Galaxy-S24", isOnline = false, customName = "My Phone"),
            ClientDevice(mac = "12:34:56:78:9A:02", ip = "192.168.1.42", hostname = "MADA-Galaxy-S24", isOnline = true)
        )
        val mergedRand = DeviceDeduplicator.deduplicate(offlineAndOnlineSameHost)
        assertEquals(1, mergedRand.size)
        assertEquals("12:34:56:78:9A:02", mergedRand[0].mac)
        assertEquals("192.168.1.42", mergedRand[0].ip)
        assertEquals("My Phone", mergedRand[0].customName)

        // 4. Two simultaneously Online devices with distinct real MACs and different IPs must NEVER be collapsed
        val twoDistinctOnline = listOf(
            ClientDevice(mac = "AA:11:22:33:44:01", ip = "192.168.1.20", hostname = "Galaxy-A54", isOnline = true),
            ClientDevice(mac = "AA:11:22:33:44:02", ip = "192.168.1.21", hostname = "Galaxy-A54", isOnline = true)
        )
        assertEquals(2, DeviceDeduplicator.deduplicate(twoDistinctOnline).size)
    }

    @Test
    fun huaweiParsers_deduplicateDeviceWhenIpChangesFromOfflineToOnline() {
        val ontWithOldAndNewIp = """
            var UserDevices = new Array(
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.1","192\x2e168\x2e100\x2e12","04\x3a17\x3ab6\x3a66\x3a3a\x3a85","LAN1","DHCP","","Offline","ETH","0\x3a1","ReceiverBox","1","0","",""),
                new USERDevice("InternetGatewayDevice.LANDevice.1.X_HW_UserDev.2","192\x2e168\x2e100\x2e58","04\x3a17\x3ab6\x3a66\x3a3a\x3a85","LAN1","DHCP","","Online","ETH","0\x3a5","","1","0","",""),
                null
            );
        """.trimIndent()
        val ontParsed = WeHuaweiDriver.parseHuaweiOntUserDevices(ontWithOldAndNewIp)
        assertEquals(1, ontParsed.size)
        assertEquals("192.168.100.58", ontParsed[0].ip)
        assertTrue(ontParsed[0].isOnline)
        assertEquals("ReceiverBox", ontParsed[0].hostname)

        val vdslDuplicateJson = """
            [
                {"MACAddress":"C8:63:F1:AA:BB:CC","IPAddress":"192.168.1.5","HostName":"PS5","Active":false},
                {"MACAddress":"c8-63-f1-aa-bb-cc","IPAddress":"192.168.1.19","HostName":"","Active":true}
            ]
        """.trimIndent()
        val vdslParsed = WeHuaweiDriver.parseHuaweiHostInfo(vdslDuplicateJson)
        assertEquals(1, vdslParsed.size)
        assertEquals("C8:63:F1:AA:BB:CC", vdslParsed[0].mac)
        assertEquals("192.168.1.19", vdslParsed[0].ip)
        assertEquals("PS5", vdslParsed[0].hostname)
        assertTrue(vdslParsed[0].isOnline)
    }

    @Test
    fun adultContentShield_flagsNeedsDeviceRefreshOnToggle() {
        val shield = AdultContentShieldEngine()
        val toggledOff = shield.buildState(
            enabled = false,
            provider = FamilyShieldProvider.ADGUARD_FAMILY,
            appliedNatively = true,
            needsDeviceRefresh = true
        )
        assertFalse(toggledOff.isEnabled)
        assertTrue(toggledOff.needsDeviceRefresh)
        assertEquals("1.1.1.1", toggledOff.activePrimaryDns)
        assertEquals("1.0.0.1", toggledOff.activeSecondaryDns)
    }

    @Test
    fun timedPause_calculatesRemainingMinutes_andDeduplicatorPreservesTimer() {
        val now = 1_000_000L
        val paused = ClientDevice(
            mac = "AA:BB:CC:DD:EE:01",
            ip = "192.168.1.30",
            isBlocked = true,
            blockedUntilMillis = now + 25 * 60_000L
        )
        assertTrue(paused.isTimedPause)
        assertEquals(25, paused.remainingPauseMinutes(now))
        assertEquals(0, paused.remainingPauseMinutes(now + 26 * 60_000L))

        val duplicateUnblocked = ClientDevice(
            mac = "aa-bb-cc-dd-ee-01",
            ip = "192.168.1.45",
            isBlocked = false,
            isOnline = true
        )
        val merged = DeviceDeduplicator.deduplicate(listOf(paused, duplicateUnblocked))
        assertEquals(1, merged.size)
        assertTrue(merged[0].isBlocked)
        assertEquals(now + 25 * 60_000L, merged[0].blockedUntilMillis)

        // Permanent block overrides timed pause
        val permBlocked = paused.copy(ip = "192.168.1.50", blockedUntilMillis = null)
        val mergedPerm = DeviceDeduplicator.deduplicate(listOf(paused, permBlocked))
        assertEquals(1, mergedPerm.size)
        assertTrue(mergedPerm[0].isBlocked)
        assertEquals(null, mergedPerm[0].blockedUntilMillis)
    }

    @Test
    fun anomalyDetector_detectsNewlyConnectedDevicesAfterBaseline() {
        val detector = AnomalyDetector()
        val dev1 = ClientDevice(mac = "AA:00:00:00:00:01", ip = "192.168.1.10", isOnline = true, isTrusted = true)
        val dev2 = ClientDevice(mac = "AA:00:00:00:00:02", ip = "192.168.1.11", isOnline = true, isTrusted = true)
        val devBlocked = ClientDevice(mac = "AA:00:00:00:00:03", ip = "192.168.1.12", isOnline = true, isBlocked = true)

        // First scan sets baseline -> no spam
        assertTrue(detector.detectNewlyConnectedDevices(emptySet(), listOf(dev1, dev2), hasBaseline = false).isEmpty())

        // Subsequent scan detects newly connected unblocked device only
        val joined = detector.detectNewlyConnectedDevices(
            previouslyOnlineMacs = setOf(dev1.mac),
            currentDevices = listOf(dev1, dev2, devBlocked),
            hasBaseline = true
        )
        assertEquals(1, joined.size)
        assertEquals(dev2.mac, joined[0].mac)
    }

    @Test
    fun huaweiOntMacFilterParser_findsMatchingDomainsForUnblock() {
        val html = """
            var MacFilter = new Array(
                new stMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.1","SSID-1","aa:bb:cc:11:22:33"),
                new stMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.2","SSID-5","DE:AD:BE:EF:00:01"),
                new stMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.3","SSID-5","AA-BB-CC-11-22-33"),
                null
            );
        """.trimIndent()
        val domains = WeHuaweiDriver.parseHuaweiOntMacFilterDomains(html, "AA:BB:CC:11:22:33")
        assertEquals(
            listOf(
                "InternetGatewayDevice.X_HW_Security.WLANMacFilter.1",
                "InternetGatewayDevice.X_HW_Security.WLANMacFilter.3"
            ),
            domains
        )
    }

    @Test
    fun networkStatusSummary_computesRebootProgressAcrossPhases() {
        val idle = com.routercontrol.app.domain.model.NetworkStatusSummary()
        assertEquals(0f, idle.rebootProgress, 0.001f)

        val sending = idle.copy(
            isReconnectingAfterReboot = true,
            rebootPhase = com.routercontrol.app.domain.model.NetworkStatusSummary.REBOOT_PHASE_SENDING
        )
        assertEquals(0.08f, sending.rebootProgress, 0.001f)

        val halfway = idle.copy(
            isReconnectingAfterReboot = true,
            rebootElapsedSeconds = 38,
            rebootExpectedSeconds = 76,
            rebootPhase = com.routercontrol.app.domain.model.NetworkStatusSummary.REBOOT_PHASE_REBOOTING
        )
        assertEquals(0.5f, halfway.rebootProgress, 0.01f)

        val reconnected = idle.copy(
            isReconnectingAfterReboot = true,
            rebootElapsedSeconds = 42,
            rebootPhase = com.routercontrol.app.domain.model.NetworkStatusSummary.REBOOT_PHASE_RECONNECTED
        )
        assertEquals(1f, reconnected.rebootProgress, 0.001f)
    }

    @Test
    fun huaweiOntMacFilterPageParser_extractsEnableFlagModeSsidsAndRules() {
        val disabledWifiHtml = """
            <script>
            var enableFilter = '0';
            var Mode = '0';
            var SsidList = new Array(
                new stSsidBandInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","2.4G"),
                new stSsidBandInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","5G"),
                null
            );
            var MacFilter = new Array(
                new stMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.1","SSID-1","KidsTablet","48\x3a44\x3aF7\x3a11\x3a22\x3a33"),
                null
            );
            </script>
            <input type="hidden" name="onttoken" id="hwonttoken" value="abcdef0123456789abcdef0123456789">
        """.trimIndent()

        val state = WeHuaweiDriver.parseHuaweiOntMacFilterPage(disabledWifiHtml)
        assertTrue(state.hasStateVars)
        assertFalse(state.enabled)
        assertFalse(state.isWhitelistMode)
        assertEquals("0", state.modeRaw)
        assertEquals("abcdef0123456789abcdef0123456789", state.token)
        assertEquals(listOf("SSID-1", "SSID-5"), state.ssids)
        assertEquals(1, state.entries.size)
        assertEquals("48:44:F7:11:22:33", state.entries[0].mac)
        assertEquals("SSID-1", state.entries[0].ssid)

        // Wired/LAN macfilter.asp with 2-arg stMacFilter and whitelist detection
        val lanWhitelistHtml = """
            var enableFilter = '1';
            var Mode = '1';
            var MacFilter = new Array(
                new stMacFilter("InternetGatewayDevice.X_HW_Security.MacFilter.1","04:17:b6:66:3a:85"),
                null
            );
        """.trimIndent()
        val lanState = WeHuaweiDriver.parseHuaweiOntMacFilterPage(lanWhitelistHtml)
        assertTrue(lanState.hasStateVars)
        assertTrue(lanState.enabled)
        assertTrue(lanState.isWhitelistMode)
        assertEquals(1, lanState.entries.size)
        assertEquals("04:17:B6:66:3A:85", lanState.entries[0].mac)
        assertEquals("", lanState.entries[0].ssid)

        // Ensure unrelated JS assignments (e.g. mode = 1) never override var Mode = '0'
        val jsNoiseHtml = """
            var enableFilter = '0';
            var Mode = '0';
            function ChangeMode() { if (mode == 1) { FilterMode = 1; } }
        """.trimIndent()
        val noiseState = WeHuaweiDriver.parseHuaweiOntMacFilterPage(jsNoiseHtml)
        assertFalse(noiseState.enabled)
        assertFalse(noiseState.isWhitelistMode)
        assertTrue(noiseState.isConfirmedBlacklist)
        assertEquals("0", noiseState.modeRaw)

        // Ensure enableWlanMacFilter, stWMacFilter, and unquoted Mode=1 are parsed cleanly,
        // and unknown/empty modeRaw is NEVER treated as confirmed blacklist!
        val altWlanHtml = """
            var enableWlanMacFilter = '1';
            var Mode = 1;
            var MacFilter = new Array(
                new stWMacFilter("InternetGatewayDevice.X_HW_Security.WLANMacFilter.1","SSID1","Phone","E2:56:00:98:AA:BB"),
                null
            );
        """.trimIndent()
        val altState = WeHuaweiDriver.parseHuaweiOntMacFilterPage(altWlanHtml)
        assertTrue(altState.hasStateVars)
        assertTrue(altState.enabled)
        assertTrue(altState.isWhitelistMode)
        assertFalse(altState.isConfirmedBlacklist)
        assertEquals(1, altState.entries.size)
        assertEquals("E2:56:00:98:AA:BB", altState.entries[0].mac)
        assertEquals("SSID-1", altState.entries[0].ssid)

        val unknownModeState = WeHuaweiDriver.parseHuaweiOntMacFilterPage("var enableFilter = '0';")
        assertTrue(unknownModeState.hasStateVars)
        assertFalse(unknownModeState.isWhitelistMode)
        assertFalse(unknownModeState.isConfirmedBlacklist)

        // Newer Huawei ONT firmware (HG8145X6 / DN8245V-56): per-SSID stAttachConf without global var Mode + hex escapes
        val attachBlacklistHtml = """
            var enableFilter = '0';
            var AttachConf = new Array(
                new stAttachConf("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e1\x2eX_HW_AttachConf","0"),
                new stAttachConf("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e5\x2eX_HW_AttachConf","0"),
                null
            );
            var MacFilter = new Array(
                new stMacFilter("InternetGatewayDevice\x2eX_HW_Security\x2eWLANMacFilter\x2e1","SSID\x2d5","Phone","E2\x3a56\x3a00\x3a98\x3aAA\x3aBB"),
                null
            );
        """.trimIndent()
        val attachState = WeHuaweiDriver.parseHuaweiOntMacFilterPage(attachBlacklistHtml)
        assertTrue(attachState.isConfirmedBlacklist)
        assertFalse(attachState.isWhitelistMode)
        assertEquals(listOf("SSID-1", "SSID-5"), attachState.ssids)
        assertEquals(2, attachState.attachConfPolicies.size)
        assertEquals("SSID-5", attachState.entries[0].ssid)
        assertEquals("E2:56:00:98:AA:BB", attachState.entries[0].mac)

        // Mixed stAttachConf (SSID-5 in Whitelist "1") MUST override global var Mode='0' for safety
        val attachWhitelistHtml = """
            var enableFilter = '0';
            var Mode = '0';
            var AttachConf = new Array(
                new stAttachConf("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1.X_HW_AttachConf","0"),
                new stAttachConf("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5.X_HW_AttachConf","1"),
                null
            );
        """.trimIndent()
        val attachWhiteState = WeHuaweiDriver.parseHuaweiOntMacFilterPage(attachWhitelistHtml)
        assertTrue(attachWhiteState.isWhitelistMode)
        assertFalse(attachWhiteState.isConfirmedBlacklist)
    }

    @Test
    fun huaweiOntAssociatedWifiAndWlanListParsers_extractActiveSsidsAndPrivateMacs() {
        val assocAsp = """
            var StaList = new Array(
                new stAssociatedDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e5\x2eAssociatedDevice\x2e1","e2\x3a56\x3a00\x3a98\x3aaa\x3abb","3700","-","866","-48"),
                new stAssociatedDevice("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1.AssociatedDevice.1","C8:63:F1:11:22:33","60","-","72","-65"),
                null
            );
        """.trimIndent()
        val assoc = WeHuaweiDriver.parseHuaweiOntAssociatedDevices(assocAsp)
        assertEquals("SSID-5", assoc["E2:56:00:98:AA:BB"])
        assertEquals("SSID-1", assoc["C8:63:F1:11:22:33"])

        val wlanListAsp = """
            var IspWlan = new Array(new stIspWlan("InternetGatewayDevice.LANDevice.1.X_HW_ISP_WLAN.1","2"), null);
            var WlanList = new Array(
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","ath0","Home_2.4G","1"),
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.2","ath1","WE_Hotspot","1"),
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","ath4","Home_5G","1"),
                null
            );
        """.trimIndent()
        assertEquals(listOf("SSID-1", "SSID-5"), WeHuaweiDriver.parseHuaweiOntWlanListSsids(wlanListAsp))

        assertTrue(WeHuaweiDriver.isLocallyAdministeredMac("E2:56:00:98:AA:BB"))
        assertFalse(WeHuaweiDriver.isLocallyAdministeredMac("C8:63:F1:11:22:33"))
    }

    @Test
    fun huaweiVdslMacFilterParser_findsMatchingRouterControlRules() {
        val vdslJson = """while(1); /*[{"ID":"7","RuleName":"rcblock-AABBCC112233","Enable":1,"Devices":[{"MACAddress":"AA:BB:CC:11:22:33"}]},{"ID":"9","RuleName":"OtherRule","Enable":1,"Devices":[{"MACAddress":"AA:BB:CC:11:22:33"}]}]*/"""
        val ids = WeHuaweiDriver.parseHuaweiVdslMacFilterRuleIds(vdslJson, "aa-bb-cc-11-22-33")
        assertEquals(listOf("7"), ids)
    }

    @Test
    fun gameMode_requiresOnlineConsole_showsName_andRefusesOfflinePausedOrMissing() {
        val engine = SmartModesEngine()

        // 1. Custom-named PS5 (even with unknown vendor OUI) & Arabic name detected; Epson/Philips NOT falsely detected
        val customPs5 = ClientDevice(mac = "AA:11:22:33:44:55", ip = "192.168.100.30", customName = "PS5", isOnline = true)
        val arabicPs = ClientDevice(mac = "AA:11:22:33:44:56", ip = "192.168.100.31", customName = "بلايستيشن 5", isOnline = true)
        val epson = ClientDevice(mac = "AA:11:22:33:44:57", ip = "192.168.100.32", hostname = "Epson-Printer", isOnline = true)
        val philips = ClientDevice(mac = "AA:11:22:33:44:58", ip = "192.168.100.33", hostname = "Philips-Hue", isOnline = true)
        assertTrue(customPs5.isGamingConsole)
        assertTrue(arabicPs.isGamingConsole)
        assertFalse(epson.isGamingConsole)
        assertFalse(philips.isGamingConsole)

        // 2. Online console activates Game Mode and surfaces console name
        val activeState = engine.activateMode(SmartModeType.GAME, listOf(epson, customPs5))
        assertEquals(SmartModeType.GAME, activeState.activeMode)
        assertFalse(activeState.activationError)
        assertFalse(activeState.isTargetOffline)
        assertEquals("PS5", activeState.targetDeviceName)
        assertTrue(activeState.statusNoteEn.contains("PS5"))
        assertTrue(activeState.statusNoteAr.contains("PS5"))

        // 3. Offline console refuses Game Mode and tells user it is turned off
        val offlinePs5 = customPs5.copy(isOnline = false)
        val offlineState = engine.activateMode(SmartModeType.GAME, listOf(epson, offlinePs5))
        assertEquals(SmartModeType.NORMAL, offlineState.activeMode)
        assertTrue(offlineState.activationError)
        assertTrue(offlineState.isTargetOffline)
        assertEquals("PS5", offlineState.targetDeviceName)
        assertTrue(offlineState.statusNoteAr.contains("مقفول"))

        // 4. Paused/blocked console refuses Game Mode
        val pausedPs5 = customPs5.copy(isOnline = true, isBlocked = true)
        val pausedState = engine.activateMode(SmartModeType.GAME, listOf(pausedPs5))
        assertEquals(SmartModeType.NORMAL, pausedState.activeMode)
        assertTrue(pausedState.activationError)
        assertFalse(pausedState.isTargetOffline)
        assertEquals("PS5", pausedState.targetDeviceName)

        // 5. No console found refuses Game Mode
        val noneState = engine.activateMode(SmartModeType.GAME, listOf(epson, philips))
        assertEquals(SmartModeType.NORMAL, noneState.activeMode)
        assertTrue(noneState.activationError)
        assertFalse(noneState.isTargetOffline)
        assertEquals(null, noneState.targetDeviceName)
        assertTrue(noneState.statusNoteAr.contains("لم يتم العثور"))
    }

    @Test
    fun deviceDeduplicator_unifiesRouterAndAccessPointRoamingDevices() {
        // 1. Repeater/Extender WDS MAC-proxy translation: first 3 OUI bytes rewritten, last 3 bytes identical
        val onMainRouterOffline = ClientDevice(
            mac = "AA:BB:CC:11:22:33",
            ip = "192.168.100.15",
            hostname = "Galaxy-A54",
            customName = "موبايل أحمد",
            isOnline = false,
            isTrusted = true,
            parentalGroup = "Kids",
            connectedApBssid = null
        )
        val onAccessPointOnline = ClientDevice(
            mac = "D8:07:B6:11:22:33",
            ip = "192.168.100.42",
            hostname = "",
            isOnline = true,
            isTrusted = false,
            connectedApBssid = "C0:25:E9:AA:BB:CC"
        )
        val proxyMerged = DeviceDeduplicator.deduplicate(listOf(onMainRouterOffline, onAccessPointOnline))
        assertEquals(1, proxyMerged.size)
        assertTrue(proxyMerged[0].isOnline)
        assertEquals("موبايل أحمد", proxyMerged[0].customName)
        assertTrue(proxyMerged[0].isTrusted)
        assertEquals("Kids", proxyMerged[0].parentalGroup)
        assertEquals("C0:25:E9:AA:BB:CC", proxyMerged[0].connectedApBssid)

        // 2. Phone roaming Router SSID <-> AP SSID with two different Private/Randomized MACs & same specific hostname
        val routerRandomMac = ClientDevice(
            mac = "E2:56:00:98:AA:BB",
            ip = "192.168.100.20",
            hostname = "MADA-S24-Ultra",
            customName = "تليفوني",
            isOnline = true,
            isTrusted = true,
            lastSeenMillis = 1000L
        )
        val apRandomMac = ClientDevice(
            mac = "DA:11:22:33:44:55",
            ip = "192.168.100.55",
            hostname = "MADA-S24-Ultra",
            isOnline = true,
            isTrusted = false,
            connectedApBssid = "C0:25:E9:AA:BB:CC",
            lastSeenMillis = 2000L
        )
        val roamMerged = DeviceDeduplicator.deduplicate(listOf(routerRandomMac, apRandomMac))
        assertEquals(1, roamMerged.size)
        assertEquals("تليفوني", roamMerged[0].customName)
        assertTrue(roamMerged[0].isTrusted)
        assertEquals("C0:25:E9:AA:BB:CC", roamMerged[0].connectedApBssid)

        // 3. Roaming back from AP (offline) to Main Router (online) clears stale AP BSSID
        val backOnRouter = ClientDevice(
            mac = "AA:BB:CC:11:22:33",
            ip = "192.168.100.15",
            hostname = "Galaxy-A54",
            isOnline = true,
            connectedApBssid = null
        )
        val staleOnAp = onAccessPointOnline.copy(isOnline = false)
        val backMerged = DeviceDeduplicator.deduplicate(listOf(staleOnAp, backOnRouter))
        assertEquals(1, backMerged.size)
        assertEquals(null, backMerged[0].connectedApBssid)

        // 4. Safety: two genuinely different devices with generic names or conflicting specific hostnames NEVER collapse
        val phone1 = ClientDevice(mac = "E2:11:22:33:44:55", ip = "192.168.100.60", hostname = "iPhone", isOnline = true)
        val phone2 = ClientDevice(mac = "E6:66:77:88:99:00", ip = "192.168.100.61", hostname = "iPhone", isOnline = true)
        assertEquals(2, DeviceDeduplicator.deduplicate(listOf(phone1, phone2)).size)

        val conflict1 = ClientDevice(mac = "AA:BB:CC:99:88:77", ip = "192.168.100.70", hostname = "Ahmed-Laptop", isOnline = true)
        val conflict2 = ClientDevice(mac = "D8:07:B6:99:88:77", ip = "192.168.100.71", hostname = "Sara-Laptop", isOnline = true)
        assertEquals(2, DeviceDeduplicator.deduplicate(listOf(conflict1, conflict2)).size)
    }

    @Test
    fun monthlyQuotaTracker_rollsOverOnRenewalDate_andHandlesRouterRebootCounterReset() {
        val tracker = MonthlyQuotaTracker()
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 15, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val may15 = cal.timeInMillis
        val qInitial = QuotaState(
            monthlyCapGb = 250.0,
            consumedGb = 50.0,
            renewalDayOfMonth = 20,
            lastRouterRxBytes = 0L,
            lastRouterTxBytes = 0L
        )

        // First WAN snapshot establishes baseline without adding historical bytes
        val q1 = tracker.applyRouterWanReading(qInitial, rxBytes = 10L * 1024 * 1024 * 1024, txBytes = 0L, nowMillis = may15)
        assertEquals(50.0, q1.consumedGb, 0.01)

        // Next snapshot adds 2 GB delta
        val q2 = tracker.applyRouterWanReading(q1, rxBytes = 12L * 1024 * 1024 * 1024, txBytes = 0L, nowMillis = may15 + 3600_000L)
        assertEquals(52.0, q2.consumedGb, 0.01)

        // Router reboots (counter drops from 12 GB to 1.5 GB) -> adds 1.5 GB instead of going negative
        val q3 = tracker.applyRouterWanReading(q2, rxBytes = (1.5 * 1024 * 1024 * 1024).toLong(), txBytes = 0L, nowMillis = may15 + 7200_000L)
        assertEquals(53.5, q3.consumedGb, 0.05)

        // Crossing renewal date (May 20) auto-resets consumedGb to 0 and archives last cycle
        val may20 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, 0, 5, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val (qReset, didReset) = tracker.rollOverCycleIfDue(q3, nowMillis = may20)
        assertTrue(didReset)
        assertEquals(0.0, qReset.consumedGb, 0.001)
        assertEquals(53.5, qReset.archivedLastCycleGb, 0.05)
    }

    @Test
    fun auditorEngine_populatesOneClickFixTypes_andPrivateMacDetectionWorks() {
        val auditor = RouterAuditorEngine()
        val cfg = RouterConfigSnapshot(
            wifiEncryption = "WPA2-AES",
            wpsEnabled = true,
            upnpEnabled = true,
            wifiChannel24 = 6,
            currentDnsPrimary = "192.168.1.1",
            uptimeSeconds = 20L * 86_400L
        )
        val report = auditor.evaluateAudit(
            config = cfg,
            openPorts = listOf(80),
            nearbyChannelCounts = mapOf(1 to 1, 6 to 7, 11 to 0),
            dnsBenchmarks = listOf(
                com.routercontrol.app.domain.model.DnsBenchmarkResult("Cloudflare", "1.1.1.1", "1.0.0.1", 12)
            )
        )
        assertEquals(
            com.routercontrol.app.domain.model.AuditFixType.DISABLE_WPS,
            report.recommendations.first { it.id == "wps_enabled" }.fixType
        )
        assertEquals(
            com.routercontrol.app.domain.model.AuditFixType.OPTIMIZE_WIFI_CHANNEL,
            report.recommendations.first { it.id == "wifi_channel_opt" }.fixType
        )
        assertEquals("11", report.recommendations.first { it.id == "wifi_channel_opt" }.fixValue)
        assertEquals(
            com.routercontrol.app.domain.model.AuditFixType.APPLY_FASTEST_DNS,
            report.recommendations.first { it.id == "dns_upgrade" }.fixType
        )

        // Private / randomized MAC detection
        assertTrue(OuiVendorDatabase.isRandomizedMac("E2:56:00:98:AA:BB"))
        assertFalse(OuiVendorDatabase.isRandomizedMac("F0:18:98:11:22:33"))
        assertEquals("Private MAC", OuiVendorDatabase.lookup("E2:56:00:98:AA:BB").vendor)

        // Huawei WAN byte parsers
        val (vRx, vTx) = WeHuaweiDriver.parseHuaweiVdslWanBytes("""{"TotalDownload":"5368709120","TotalUpload":"1073741824"}""")
        assertEquals(5368709120L, vRx)
        assertEquals(1073741824L, vTx)
        val (oRx, oTx) = WeHuaweiDriver.parseHuaweiOntWanBytes("""var wan = { BytesReceived: "2048", BytesSent: "512" };""")
        assertEquals(2048L, oRx)
        assertEquals(512L, oTx)
    }

    @Test
    fun deviceDeduplicator_dropsPhantomProtectedMacsWhenRouterIsAuthoritative() {
        val routerDevices = listOf(
            ClientDevice(mac = "48:44:F7:11:22:33", ip = "192.168.100.10", hostname = "", isOnline = true),
            ClientDevice(mac = "F0:18:98:AA:BB:CC", ip = "192.168.100.74", hostname = "Old-Phone", isOnline = false)
        )
        val lanSweep = listOf(
            // Matches Online router IP -> kept for hostname enrichment only
            ClientDevice(mac = "02:A1:C0:A8:64:0A", ip = "192.168.100.10", hostname = "Living-TV", isOnline = true),
            // Matches Offline router IP -> MUST be dropped (never resurrect disconnected device)
            ClientDevice(mac = "02:A1:C0:A8:64:4A", ip = "192.168.100.74", hostname = "", isOnline = true),
            // Phantom IP not on router -> MUST be dropped (no "MAC: Hidden by Android" ghost!)
            ClientDevice(mac = "02:A1:C0:A8:64:4B", ip = "192.168.100.75", hostname = "", isOnline = true),
            // Real hardware MAC found on LAN for a live host -> kept
            ClientDevice(mac = "AA:BB:CC:11:22:33", ip = "192.168.100.80", hostname = "Desktop-PC", isOnline = true)
        )

        val filtered = DeviceDeduplicator.filterLanSweepAgainstRouter(routerDevices, lanSweep)
        assertEquals(2, filtered.size)
        assertTrue(filtered.any { it.ip == "192.168.100.10" })
        assertTrue(filtered.any { it.mac == "AA:BB:CC:11:22:33" })
        assertFalse(filtered.any { it.ip == "192.168.100.74" })
        assertFalse(filtered.any { it.ip == "192.168.100.75" })

        val merged = DeviceDeduplicator.deduplicate(routerDevices + filtered)
        val tv = merged.first { it.ip == "192.168.100.10" }
        assertEquals("48:44:F7:11:22:33", tv.mac)
        assertEquals("Living-TV", tv.hostname)
        assertFalse(merged.any { it.mac.startsWith("02:A1:") })

        // Generic offline mode (no real router MACs): keep full LAN sweep
        val genericFiltered = DeviceDeduplicator.filterLanSweepAgainstRouter(emptyList(), lanSweep)
        assertEquals(lanSweep.size, genericFiltered.size)
    }

    @Test
    fun huaweiOntParsers_parseGuestWifiWlanEntriesDhcpRssiAndEthWlanTrafficCounters() {
        // 1. Dedicated WlanGuestWifi.asp parsing
        val guestHtml = """
            <script>
            var GuestWifiArr = new Array(
                new stGuestWifi("InternetGatewayDevice.LANDevice.1.X_HW_GuestWifi.1","2","1","60"),
                null
            );
            </script>
            <input type="hidden" name="onttoken" id="hwonttoken" value="11223344556677889900aabbccddeeff">
        """.trimIndent()
        val guestState = WeHuaweiDriver.parseHuaweiOntGuestWifiPage(guestHtml)
        assertTrue(guestState.hasGuestSupport)
        assertTrue(guestState.enabled)
        assertEquals("InternetGatewayDevice.LANDevice.1.X_HW_GuestWifi.1", guestState.guestDomain)
        assertEquals(2, guestState.wlanIndex)
        assertEquals("11223344556677889900aabbccddeeff", guestState.token)

        // 2. wlan_list.asp entries + ISP hotspot exclusion
        val wlanList = """
            var IspWlan = new Array(new stIspWlan("InternetGatewayDevice.LANDevice.1.X_HW_ISP_WLAN.1","2"), null);
            var WlanList = new Array(
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","ath0","Home_2.4G","1"),
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.2","ath1","WE_Hotspot","1"),
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.3","ath2","Home_Guest","1"),
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","ath4","Home_5G","1"),
                null
            );
        """.trimIndent()
        val entries = WeHuaweiDriver.parseHuaweiOntWlanEntries(wlanList)
        assertEquals(4, entries.size)
        assertEquals("Home_Guest", entries.first { it.index == 3 }.ssid)
        assertTrue(entries.first { it.index == 3 }.enabled)
        assertEquals(setOf(2), WeHuaweiDriver.parseHuaweiOntIspWlanIndices(wlanList))

        // 3. ethinfo.asp + wlaninfo.asp cumulative byte counter parsing (dynamic constructor inspection)
        val ethAsp = """
            <script>
            function stStats(domain, rxBytes, rxPackets, txBytes, txPackets) {
                this.domain = domain;
                this.rxBytes = rxBytes;
                this.txBytes = txBytes;
            }
            var Stats = new Array(
                new stStats("InternetGatewayDevice.LANDevice.1.LANEthernetInterfaceConfig.1.Stats","1000000000","5000","5000000000","25000"),
                new stStats("InternetGatewayDevice.LANDevice.1.LANEthernetInterfaceConfig.2.Stats","250000000","1200","750000000","3800"),
                null
            );
            </script>
        """.trimIndent()
        val (ethRx, ethTx) = WeHuaweiDriver.parseHuaweiOntInterfaceStats(ethAsp)
        assertEquals(1_250_000_000L, ethRx)
        assertEquals(5_750_000_000L, ethTx)

        val wlanAsp = """
            <script>
            function stPacketInfo(domain, totalBytesSent, totalPacketsSent, totalBytesReceived, totalPacketsReceived) {
                this.domain = domain;
            }
            var PacketInfo = new Array(
                new stPacketInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1.Stats","8000000000","40000","2000000000","15000"),
                new stPacketInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5.Stats","12000000000","60000","3000000000","20000"),
                null
            );
            </script>
        """.trimIndent()
        val (wlanRx, wlanTx) = WeHuaweiDriver.parseHuaweiOntInterfaceStats(wlanAsp)
        assertEquals(5_000_000_000L, wlanRx)
        assertEquals(20_000_000_000L, wlanTx)

        // 4. DHCP full entries + Associated Wi-Fi RSSI parsing
        val dhcpAsp = """
            new DHCPInfo("InternetGatewayDevice.LANDevice.1.LANHostConfigManagement.DHCPConditionalServingPool.1","Galaxy-S24","192\x2e168\x2e100\x2e63","e2\x3a56\x3a00\x3a98\x3aaa\x3abb","3600","")
        """.trimIndent()
        val dhcpEntries = WeHuaweiDriver.parseHuaweiOntDhcpEntries(dhcpAsp)
        assertEquals(1, dhcpEntries.size)
        assertEquals("E2:56:00:98:AA:BB", dhcpEntries[0].mac)
        assertEquals("192.168.100.63", dhcpEntries[0].ip)
        assertEquals("Galaxy-S24", dhcpEntries[0].hostname)

        val assocAsp = """
            new stAssociatedDevice("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5.AssociatedDevice.1","e2\x3a56\x3a00\x3a98\x3aaa\x3abb","3700","-","866","-48")
        """.trimIndent()
        val assocDetails = WeHuaweiDriver.parseHuaweiOntAssociatedDetails(assocAsp)
        assertEquals("SSID-5", assocDetails["E2:56:00:98:AA:BB"]?.ssid)
        assertEquals(-48, assocDetails["E2:56:00:98:AA:BB"]?.rssiDbm)

        // 5. First quota sync with 0 GB baseline seeds immediately from router traffic counter
        val tracker = MonthlyQuotaTracker()
        val fresh = QuotaState(monthlyCapGb = 250.0, consumedGb = 0.0, renewalDayOfMonth = 1)
        val synced = tracker.applyRouterWanReading(
            current = fresh,
            rxBytes = 10L * 1024 * 1024 * 1024,
            txBytes = 2L * 1024 * 1024 * 1024
        )
        assertEquals(12.0, synced.consumedGb, 0.01)
    }

    @Test
    fun huaweiOntWlanBasicRadioParser_andManualGuestMode_workAccurately() {
        val wlanBasicHtml = """
            <script>
            var WlanArr = new Array(
                new stWlan("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e1","ath0","1","WE_A8C715","1","32","1","WPAand11i","","","","","TKIPandAESEncryption","PSKAuthentication","AESEncryption","PSKAuthentication","TKIPandAESEncryption","PSKAuthentication","3600","","","","","InternetGatewayDevice.LANDevice.1.WiFi.Radio.1"),
                new stWlan("InternetGatewayDevice.LANDevice.1.WLANConfiguration.2","ath1","1","Home_Guest","1","32","1","11i","","","","","","","AESEncryption","PSKAuthentication","","","3600","","","","","InternetGatewayDevice.LANDevice.1.WiFi.Radio.1"),
                new stWlan("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","ath4","1","WE_A8C715_5G","1","32","1","11i","","","","","","","AESEncryption","PSKAuthentication","","","3600","","","","","InternetGatewayDevice.LANDevice.1.WiFi.Radio.2"),
                null
            );
            var wpaPskKey = new Array(
                new stPreSharedKey("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1.PreSharedKey.1","MainPass123",""),
                new stPreSharedKey("InternetGatewayDevice.LANDevice.1.WLANConfiguration.2.PreSharedKey.1","Guest2027!",""),
                null
            );
            </script>
        """.trimIndent()

        val radios = WeHuaweiDriver.parseHuaweiOntWlanRadios(wlanBasicHtml)
        assertEquals(3, radios.size)
        assertEquals("WE_A8C715", radios[0].ssid)
        assertEquals("2.4G", radios[0].band)
        assertEquals("WPAand11i", radios[0].beaconType)
        assertEquals("TKIPandAESEncryption", radios[0].encModes)
        assertEquals("MainPass123", radios[0].password)

        assertEquals(2, radios[1].index)
        assertEquals("Home_Guest", radios[1].ssid)
        assertTrue(radios[1].enabled)
        assertEquals("11i", radios[1].beaconType)
        assertEquals("AESEncryption", radios[1].encModes)
        assertEquals("Guest2027!", radios[1].password)

        assertEquals(5, radios[2].index)
        assertEquals("5G", radios[2].band)

        // ErrCode extractor
        assertEquals("0x0", WeHuaweiDriver.extractOntErrCode("""var ErrCode = "0x0";"""))
        assertEquals("0x1", WeHuaweiDriver.extractOntErrCode("""ErrCode = "0x1""""))
        assertEquals(null, WeHuaweiDriver.extractOntErrCode("<html>ok</html>"))

        // Manual Guest Wi-Fi ON/OFF (no timer, no speed cap)
        val guestMgr = TimedGuestWifiManager()
        val manual = guestMgr.startSession(ssid = "Home_Guest", password = "Guest2027!", durationMinutes = 0, clientIsolation = true, maxSpeedMbps = 0)
        assertTrue(manual.isEnabled)
        assertEquals(0, manual.durationMinutes)
        assertEquals(0, manual.maxSpeedMbps)
        assertEquals(0L, manual.expiresAtMillis)
        assertEquals("WIFI:T:WPA;S:Home_Guest;P:Guest2027!;;", manual.wifiQrPayload())
    }

    @Test
    fun guestWifi_generatesComplexRouterSafePasswordAndEvaluatesStrength() {
        val guestMgr = TimedGuestWifiManager()
        repeat(10) {
            val generated = guestMgr.generateStrongPassword()
            assertEquals(14, generated.length)
            assertTrue(generated.any { it.isUpperCase() })
            assertTrue(generated.any { it.isLowerCase() })
            assertTrue(generated.any { it.isDigit() })
            assertTrue(generated.any { it in "@#$!*-_?" })
            assertFalse(generated.any { it in ";:\\\"'&" })
            assertEquals(GuestPasswordStrength.STRONG, guestMgr.evaluatePasswordStrength(generated))
        }
        assertEquals(GuestPasswordStrength.WEAK, guestMgr.evaluatePasswordStrength("short"))
        assertEquals(GuestPasswordStrength.WEAK, guestMgr.evaluatePasswordStrength("12345678"))
        assertEquals(GuestPasswordStrength.MEDIUM, guestMgr.evaluatePasswordStrength("Guest1234"))
        assertEquals(GuestPasswordStrength.STRONG, guestMgr.evaluatePasswordStrength("Guest#2027!Ab"))
    }

    @Test
    fun huaweiOntMergeWlanRadios_includesGuestSsidFromWlanListWhenWlanBasicIsPartial() {
        val partialWlanBasicHtml = """
            <script>
            var WlanArr = new Array(
                new stWlan("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","ath0","1","WE_Main","1","32","1","11i","","","","","","","AESEncryption","PSKAuthentication","","","3600","","","","","InternetGatewayDevice.LANDevice.1.WiFi.Radio.1"),
                null
            );
            var wpaPskKey = new Array(
                new stPreSharedKey("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1.PreSharedKey.1","MainPass123",""),
                null
            );
            </script>
        """.trimIndent()
        val wlanListHtml = """
            var WlanList = new Array(
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","ath0","WE_Main","1"),
                new stWlanInfo("InternetGatewayDevice.LANDevice.1.WLANConfiguration.2","ath1","Home_Guest","1"),
                null
            );
        """.trimIndent()

        val merged = WeHuaweiDriver.mergeOntWlanRadios(partialWlanBasicHtml, wlanListHtml)
        assertEquals(2, merged.size)
        assertEquals("MainPass123", merged.first { it.index == 1 }.password)
        val guest = merged.first { it.index == 2 }
        assertEquals("Home_Guest", guest.ssid)
        assertTrue(guest.enabled)
        assertEquals("2.4G", guest.band)
    }

    @Test
    fun huaweiOntWlanEntries_parsesSingleQuotedAndWifiVariants() {
        val raw = """
            var WlanArr = new Array(
                new stWlanWifi('InternetGatewayDevice.LANDevice.1.WLANConfiguration.1','ath0','1','MainNet'),
                new stWlanInfo('InternetGatewayDevice.LANDevice.1.WLANConfiguration.2','ath1','Home_Guest','1'),
                new stWlanData("InternetGatewayDevice.LANDevice.1.WLANConfiguration.3","ath2","0","Old_Guest"),
                null
            );
        """.trimIndent()
        val entries = WeHuaweiDriver.parseHuaweiOntWlanEntries(raw)
        assertEquals(3, entries.size)
        assertEquals("MainNet", entries[0].ssid)
        assertTrue(entries[0].enabled)
        assertEquals("Home_Guest", entries[1].ssid)
        assertTrue(entries[1].enabled)
        assertEquals("Old_Guest", entries[2].ssid)
        assertFalse(entries[2].enabled)
    }

    @Test
    fun deviceReconciler_neverStampsOldCachedNamesOntoRecycledIpsAndPrunesStaleRows() {
        val now = 1_750_000_000_000L
        val tenDaysAgo = now - 10L * 24 * 60 * 60 * 1000L
        val twoHoursAgo = now - 2L * 60 * 60 * 1000L

        val knownCache = listOf(
            // Old stale cached device that previously held 192.168.100.15
            ClientDevice(
                mac = "AA:11:22:33:44:55",
                ip = "192.168.100.15",
                hostname = "Old-Room-TV",
                customName = "Old TV",
                vendor = "Samsung Smart TV",
                category = DeviceCategory.SMART_TV,
                isOnline = false,
                isTrusted = true,
                lastSeenMillis = tenDaysAgo
            ),
            // Stale synthetic LAN-sweep ghost on 192.168.100.20 from 10 days ago
            ClientDevice(
                mac = "02:A1:C0:A8:64:14",
                ip = "192.168.100.20",
                hostname = "Ghost-Laptop",
                customName = "Wrong Old Name",
                vendor = "Intel PC",
                isOnline = false,
                lastSeenMillis = tenDaysAgo
            ),
            // Legitimate known device that reconnected with an updated live hostname
            ClientDevice(
                mac = "F0:18:98:AA:BB:CC",
                ip = "192.168.100.30",
                hostname = "Old-iPhone-Name",
                customName = "Mada Phone",
                customIcon = "phone",
                vendor = "Apple",
                isOnline = false,
                isTrusted = true,
                lastSeenMillis = twoHoursAgo
            ),
            // Expired un-customized offline guest device (should be pruned)
            ClientDevice(
                mac = "E2:99:88:77:66:55",
                ip = "192.168.100.99",
                hostname = "Guest-Phone",
                isOnline = false,
                isTrusted = false,
                lastSeenMillis = tenDaysAgo
            )
        )

        val liveScan = listOf(
            // Brand new Xiaomi phone gets recycled DHCP IP 192.168.100.15
            ClientDevice(
                mac = "28:6C:07:11:22:33",
                ip = "192.168.100.15",
                hostname = "Redmi-Note-13",
                vendor = "Xiaomi",
                category = DeviceCategory.PHONE,
                isOnline = true,
                lastSeenMillis = now
            ),
            // Different real device gets 192.168.100.20 (must NOT inherit stale synthetic "Wrong Old Name")
            ClientDevice(
                mac = "48:44:F7:55:66:77",
                ip = "192.168.100.20",
                hostname = "Living-QLED",
                vendor = "Samsung Smart TV",
                category = DeviceCategory.SMART_TV,
                isOnline = true,
                lastSeenMillis = now
            ),
            // Existing known MAC reconnects with a fresh live hostname
            ClientDevice(
                mac = "F0:18:98:AA:BB:CC",
                ip = "192.168.100.31",
                hostname = "Mada-iPhone-16",
                vendor = "Apple",
                category = DeviceCategory.PHONE,
                isOnline = true,
                lastSeenMillis = now
            )
        )

        val res = DeviceDeduplicator.reconcileWithKnownDevices(
            fetchedDevices = liveScan,
            knownDevices = knownCache,
            hasAuthoritativeRouterDevices = true,
            nowMillis = now
        )

        assertEquals(3, res.mergedDevices.size)

        val newPhone = res.mergedDevices.first { it.mac == "28:6C:07:11:22:33" }
        assertEquals("", newPhone.customName)
        assertEquals("Redmi-Note-13", newPhone.hostname)

        val newTv = res.mergedDevices.first { it.mac == "48:44:F7:55:66:77" }
        assertEquals("", newTv.customName)
        assertEquals("Living-QLED", newTv.hostname)

        val knownPhone = res.mergedDevices.first { it.mac == "F0:18:98:AA:BB:CC" }
        assertEquals("Mada Phone", knownPhone.customName)
        assertEquals("phone", knownPhone.customIcon)
        assertEquals("Mada-iPhone-16", knownPhone.hostname) // fresh live hostname wins over stale cache
        assertEquals("192.168.100.31", knownPhone.ip)

        // Synthetic ghost and expired un-customized offline device marked for deletion
        assertTrue("02:A1:C0:A8:64:14" in res.obsoleteMacsToDelete)
        assertTrue("E2:99:88:77:66:55" in res.obsoleteMacsToDelete)
        // Trusted customized offline TV is preserved, while its recycled IP is cleared via staleIpsToClear
        assertFalse("AA:11:22:33:44:55" in res.obsoleteMacsToDelete)
        assertEquals("28:6C:07:11:22:33", res.staleIpsToClear["192.168.100.15"])
    }

    @Test
    fun deviceDeduplicator_dropsStaleArpMacOnOnlineRouterIpAndRejectsGenericBrandNames() {
        val routerOnline = listOf(
            ClientDevice(mac = "28:6C:07:11:22:33", ip = "192.168.100.15", hostname = "New-Phone", isOnline = true)
        )
        val lanSweepWithStaleArp = listOf(
            // Stale ARP cache claiming 192.168.100.15 still belongs to an old Samsung TV MAC
            ClientDevice(mac = "48:44:F7:AA:BB:CC", ip = "192.168.100.15", hostname = "Old-TV", isOnline = true)
        )
        val filtered = DeviceDeduplicator.filterLanSweepAgainstRouter(routerOnline, lanSweepWithStaleArp)
        assertTrue(filtered.isEmpty())

        // Generic brand/device labels must never be treated as unique specific hostnames
        assertFalse(DeviceDeduplicator.isSpecificHostname("LG webOS Smart TV"))
        assertFalse(DeviceDeduplicator.isSpecificHostname("Samsung"))
        assertFalse(DeviceDeduplicator.isSpecificHostname("Redmi"))
        assertFalse(DeviceDeduplicator.isSpecificHostname("Sony PlayStation"))
        assertTrue(DeviceDeduplicator.isSpecificHostname("MADA-Galaxy-S24"))
    }

    @Test
    fun accessPointSanitizer_purgesLegacyNeighborsAndNonApDevices_andPreservesCustomNameAndIcon() {
        val cached = listOf(
            // Legacy neighbor Wi-Fi scan entry (GENERIC + name == ssid, no creds)
            AccessPointNode(
                id = 1,
                name = "EXT",
                ssid = "EXT",
                bssid = "AA:BB:CC:11:22:33",
                ipAddress = "192.168.100.2",
                driverType = RouterDriverType.GENERIC,
                rssiDbm = -84
            ),
            // Legacy placeholder entry
            AccessPointNode(
                id = 2,
                name = "Access Point (192.168.100.3)",
                ssid = "",
                bssid = "AP:192:168:100:3",
                ipAddress = "192.168.100.3",
                driverType = RouterDriverType.GENERIC
            ),
            // Real verified TP-Link AP with user custom name & icon on .2 (same IP as legacy neighbor row 1!)
            AccessPointNode(
                id = 3,
                name = "TP-Link RE315",
                bssid = "C0:25:E9:44:55:66",
                ipAddress = "192.168.100.2",
                driverType = RouterDriverType.TP_LINK,
                isAuthenticated = true,
                customName = "Master Bedroom",
                customIcon = "bedroom"
            ),
            // Out-of-subnet stale AP from another router
            AccessPointNode(
                id = 4,
                name = "Office AP",
                bssid = "14:CC:20:AA:BB:CC",
                ipAddress = "192.168.1.5",
                driverType = RouterDriverType.TP_LINK
            )
        )

        val sanitized = AccessPointSanitizer.sanitizeCachedAccessPoints(
            saved = cached,
            subnetPrefix = "192.168.100",
            gatewayIp = "192.168.100.1"
        )
        assertEquals(1, sanitized.size)
        assertEquals(3L, sanitized[0].id)
        assertEquals("Master Bedroom", sanitized[0].displayLabel)
        assertEquals("bedroom", sanitized[0].customIcon)

        // Non-AP LAN devices (Smart TVs, Tapo smart plugs, Phones) must never be AP candidates
        val smartTv = ClientDevice(mac = "48:44:F7:11:22:33", ip = "192.168.100.40", hostname = "TV Master Room", vendor = "Samsung Smart TV", category = DeviceCategory.SMART_TV)
        val tapoPlug = ClientDevice(mac = "AC:A7:F1:F1:41:AE", ip = "192.168.100.55", hostname = "P100", vendor = "TP-Link Tapo", category = DeviceCategory.IOT)
        val re315 = ClientDevice(mac = "C0:25:E9:44:55:66", ip = "192.168.100.2", hostname = "RE315", vendor = "TP-Link", category = DeviceCategory.ACCESS_POINT)
        assertFalse(AccessPointSanitizer.isCandidateLanDeviceForAp(smartTv))
        assertFalse(AccessPointSanitizer.isCandidateLanDeviceForAp(tapoPlug))
        assertFalse(AccessPointSanitizer.isLikelyNetworkingVendor("TP-Link Tapo"))
        assertTrue(AccessPointSanitizer.isCandidateLanDeviceForAp(re315))
    }

    @Test
    fun offlineLanScanner_rejectsNonPrivateOrMalformedSubnetPrefixes() {
        assertTrue(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("192.168.1"))
        assertTrue(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("192.168.100"))
        assertTrue(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("10.0.0"))
        assertTrue(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("172.16.0"))
        assertTrue(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("172.31.255"))

        assertFalse(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix(""))
        assertFalse(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("100.64.1"))
        assertFalse(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("8.8.8"))
        assertFalse(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("172.15.0"))
        assertFalse(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("172.32.0"))
        assertFalse(com.routercontrol.app.core.network.OfflineLanScanner.isPrivateLanSubnetPrefix("myrouter.duckdns"))
    }

    @Test
    fun genericRouterDriver_skipsLanScanWhenAllowLanFallbackIsFalse() = kotlinx.coroutines.test.runTest {
        val driver = com.routercontrol.app.data.drivers.generic.GenericRouterDriver()
        val creds = com.routercontrol.app.data.drivers.RouterCredentials(
            baseUrl = "http://192.168.1.1",
            username = "admin",
            password = "",
            allowLanFallback = false
        )
        val devices = driver.getConnectedDevices(creds)
        assertTrue(devices.isEmpty())
    }

    @Test
    fun anomalyDetector_detectNewUnknownDevices_skipsBaselineFloodAndSyntheticFallbackNoise() {
        val detector = AnomalyDetector()
        val synth1 = ClientDevice(mac = "02:A1:C0:A8:01:A9", ip = "192.168.1.169", vendor = "Wi-Fi Device")
        val realKnown = ClientDevice(mac = "AA:BB:CC:11:22:33", ip = "192.168.1.10", hostname = "Pixel")
        val realIntruder = ClientDevice(mac = "DD:EE:FF:44:55:66", ip = "192.168.1.50", hostname = "Unknown-Phone")

        // First launch baseline (empty knownMacs / hasKnownBaseline = false): NEVER flood alerts
        assertTrue(
            detector.detectNewUnknownDevices(
                knownMacs = emptySet(),
                currentDevices = listOf(synth1, realKnown, realIntruder),
                hasKnownBaseline = false
            ).isEmpty()
        )

        // After baseline with real router history: real intruder alerts, synthetic fallback does NOT
        val alerted = detector.detectNewUnknownDevices(
            knownMacs = setOf("AA:BB:CC:11:22:33"),
            currentDevices = listOf(realKnown, synth1, realIntruder),
            hasKnownBaseline = true,
            ignoreSyntheticMacs = true
        )
        assertEquals(listOf("DD:EE:FF:44:55:66"), alerted.map { it.mac })

        // Generic LAN-only mode (no real MAC history): new synthetic IP after baseline still alerts
        val genericAlerted = detector.detectNewUnknownDevices(
            knownMacs = setOf("02:A1:C0:A8:01:65"),
            currentDevices = listOf(synth1),
            hasKnownBaseline = true,
            ignoreSyntheticMacs = false
        )
        assertEquals(listOf("02:A1:C0:A8:01:A9"), genericAlerted.map { it.mac })
    }

    @Test
    fun notificationHelper_formatsDeviceBodyWithoutDuplicateIpOrSyntheticMac() {
        assertEquals(
            "Wi-Fi Device • 192.168.1.169",
            com.routercontrol.app.core.notifications.NotificationHelper.formatUnknownDeviceBody(
                deviceName = "Wi-Fi Device (192.168.1.169)",
                ip = "192.168.1.169",
                mac = "02:A1:C0:A8:01:A9"
            )
        )
        assertEquals(
            "Samsung (192.168.1.22 • AA:BB:CC:DD:EE:FF)",
            com.routercontrol.app.core.notifications.NotificationHelper.formatUnknownDeviceBody(
                deviceName = "Samsung (192.168.1.22)",
                ip = "192.168.1.22",
                mac = "AA:BB:CC:DD:EE:FF"
            )
        )
        assertEquals(
            "Galaxy S24 (192.168.1.22 • AA:BB:CC:DD:EE:FF)",
            com.routercontrol.app.core.notifications.NotificationHelper.formatUnknownDeviceBody(
                deviceName = "Galaxy S24",
                ip = "192.168.1.22",
                mac = "aa:bb:cc:dd:ee:ff"
            )
        )
        assertEquals(
            "Wi-Fi Device",
            com.routercontrol.app.core.notifications.NotificationHelper.stripDuplicateIpSuffix(
                "Wi-Fi Device (192.168.1.169)",
                "192.168.1.169"
            )
        )
    }

    @Test
    fun deviceDeduplicator_findPollutedCacheMacsToPrune_cleansSyntheticAndWrongSubnetWithoutTouchingTrustedOrCustomized() {
        val fakeCellular1 = ClientDevice(mac = "02:A1:C0:A8:01:64", ip = "192.168.1.100", vendor = "Wi-Fi Device", isTrusted = false)
        val fakeCellular2 = ClientDevice(mac = "02:A1:C0:A8:01:65", ip = "192.168.1.101", vendor = "Wi-Fi Device", isTrusted = false)
        val trustedSynthetic = ClientDevice(mac = "02:A1:C0:A8:01:10", ip = "192.168.1.10", vendor = "Wi-Fi Device", isTrusted = true)
        val customizedSynthetic = ClientDevice(mac = "02:A1:C0:A8:01:11", ip = "192.168.1.11", customName = "My TV", isTrusted = false)
        val blockedSynthetic = ClientDevice(mac = "02:A1:C0:A8:01:12", ip = "192.168.1.12", isBlocked = true, isTrusted = false)
        val wrongSubnetUntrusted = ClientDevice(mac = "AA:BB:CC:11:22:33", ip = "192.168.1.50", isTrusted = false)
        val homeRealUntrusted = ClientDevice(mac = "DD:EE:FF:44:55:66", ip = "192.168.100.20", isTrusted = false)

        val pruned = DeviceDeduplicator.findPollutedCacheMacsToPrune(
            knownDevices = listOf(
                fakeCellular1,
                fakeCellular2,
                trustedSynthetic,
                customizedSynthetic,
                blockedSynthetic,
                wrongSubnetUntrusted,
                homeRealUntrusted
            ),
            activeSubnetPrefix = "192.168.100"
        )

        assertTrue(fakeCellular1.mac in pruned)
        assertTrue(fakeCellular2.mac in pruned)
        assertTrue(wrongSubnetUntrusted.mac in pruned)
        assertFalse(trustedSynthetic.mac in pruned)
        assertFalse(customizedSynthetic.mac in pruned)
        assertFalse(blockedSynthetic.mac in pruned)
        assertFalse(homeRealUntrusted.mac in pruned)
    }

    @Test
    fun deviceIconAndCategoryInference_handlesNetworkSwitchesAndRealDevicesAccurately() {
        // Network switch like switch0baaca must NEVER be misclassified as a gaming console
        assertFalse(ClientDevice.matchesConsoleName("switch0baaca"))
        assertTrue(ClientDevice.matchesConsoleName("Nintendo Switch"))
        assertTrue(ClientDevice.matchesConsoleName("PS5 Pro"))

        val switchLookup = OuiVendorDatabase.lookup("AA:BB:CC:0B:AA:CA", "switch0baaca")
        assertEquals(DeviceCategory.ACCESS_POINT, switchLookup.defaultCategory)

        assertEquals(
            "router",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:0B:AA:CA", ip = "192.168.1.2", hostname = "switch0baaca", category = DeviceCategory.CONSOLE)
            )
        )
        assertEquals(
            "console",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:33", ip = "192.168.1.25", hostname = "Nintendo-Switch")
            )
        )
        assertEquals(
            "tablet",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:34", ip = "192.168.1.26", hostname = "Mada-iPad", vendor = "Apple", category = DeviceCategory.PHONE)
            )
        )
        assertEquals(
            "watch",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:35", ip = "192.168.1.27", hostname = "Apple-Watch", vendor = "Apple", category = DeviceCategory.PHONE)
            )
        )
        assertEquals(
            "cctv",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:36", ip = "192.168.1.28", hostname = "Tapo-C200", vendor = "TP-Link Tapo", category = DeviceCategory.IOT)
            )
        )
        assertEquals(
            "smart_plug",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:37", ip = "192.168.1.29", hostname = "Tapo-P100", vendor = "TP-Link Tapo", category = DeviceCategory.IOT)
            )
        )
        assertEquals(
            "desktop",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:38", ip = "192.168.1.30", hostname = "iMac-Office", vendor = "Apple", category = DeviceCategory.LAPTOP)
            )
        )
        assertEquals(
            "phone",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "AA:BB:CC:11:22:39", ip = "192.168.1.10", hostname = "Android_9C644XWU")
            )
        )
        assertEquals(
            "generic",
            com.routercontrol.app.ui.devices.inferAutoIconKey(
                ClientDevice(mac = "02:A1:C0:A8:01:64", ip = "192.168.1.100", vendor = "Wi-Fi Device")
            )
        )
    }

    @Test
    fun huaweiOnt_parseWifiChannel24_handlesConstructorAndKeyValueFormats() {
        val advAsp = """
            function stWlan(domain, name, enable, X_HW_RFBand, AutoChannelEnable, Channel, X_HW_HT20) {
                this.domain = domain;
            }
            var Wlan = new Array(
                new stWlan("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","ath0","1","2.4GHz","0","11","0"),
                new stWlan("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","ath4","1","5GHz","0","36","3"),
                null
            );
        """.trimIndent()
        assertEquals(11, WeHuaweiDriver.parseHuaweiOntWifiChannel24(advAsp))

        val autoChannelWithCurrent = """
            var AutoChannelEnable = '1';
            var Channel = '0';
            var X_HW_CurrentChannel = '1';
        """.trimIndent()
        assertEquals(1, WeHuaweiDriver.parseHuaweiOntWifiChannel24(autoChannelWithCurrent))

        assertEquals(null, WeHuaweiDriver.parseHuaweiOntWifiChannel24("<html>empty</html>"))
    }

    @Test
    fun huaweiOnt_parseDhcpDns_handlesJsHexInputsAndArrays() {
        val hexEscaped = """var DNSServers = "8\x2e8\x2e8\x2e8\x2c8\x2e8\x2e4\x2e4";"""
        assertEquals("8.8.8.8" to "8.8.4.4", WeHuaweiDriver.parseHuaweiOntDhcpDns(hexEscaped))

        val inputsHtml = """
            <input id="dnsMainPri" type="text" value="1.1.1.1" />
            <input id="dnsMainSec" type="text" value="1.0.0.1" />
        """.trimIndent()
        assertEquals("1.1.1.1" to "1.0.0.1", WeHuaweiDriver.parseHuaweiOntDhcpDns(inputsHtml))

        val stDhcpHtml = """
            var MainDhcpRange = new Array(new stDhcp("InternetGatewayDevice.LANDevice.1.LANHostConfigManagement","1","192.168.100.2","192.168.100.254","8.8.8.8,1.1.1.1"), null);
        """.trimIndent()
        assertEquals("8.8.8.8" to "1.1.1.1", WeHuaweiDriver.parseHuaweiOntDhcpDns(stDhcpHtml))

        assertEquals(null, WeHuaweiDriver.parseHuaweiOntDhcpDns("<html>no dns here</html>"))
    }

    @Test
    fun dnsBenchmark_packetValidationAndSelectionWorkAccurately() {
        val packet = RouterAuditorEngine.buildDnsQueryPacket("example.com", 0x1234)
        assertEquals(0x12, packet[0].toInt() and 0xFF)
        assertEquals(0x34, packet[1].toInt() and 0xFF)
        assertEquals(0x01, packet[2].toInt() and 0xFF) // RD=1
        assertEquals(0x01, packet[5].toInt() and 0xFF) // QDCOUNT=1
        assertEquals(7, packet[12].toInt() and 0xFF) // "example"

        val goodResp = byteArrayOf(0x12, 0x34, 0x81.toByte(), 0x80.toByte(), 0, 1, 0, 1, 0, 0, 0, 0)
        val wrongId = byteArrayOf(0x99.toByte(), 0x34, 0x81.toByte(), 0x80.toByte(), 0, 1, 0, 1, 0, 0, 0, 0)
        val servFail = byteArrayOf(0x12, 0x34, 0x81.toByte(), 0x82.toByte(), 0, 1, 0, 0, 0, 0, 0, 0)
        val notResponse = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0)
        assertTrue(RouterAuditorEngine.isValidDnsResponse(goodResp, goodResp.size, 0x1234))
        assertFalse(RouterAuditorEngine.isValidDnsResponse(wrongId, wrongId.size, 0x1234))
        assertFalse(RouterAuditorEngine.isValidDnsResponse(servFail, servFail.size, 0x1234))
        assertFalse(RouterAuditorEngine.isValidDnsResponse(notResponse, notResponse.size, 0x1234))

        val benchmarks = listOf(
            DnsBenchmarkResult("Dead Server", "9.9.9.9", "", -1),
            DnsBenchmarkResult("AdGuard Ad-Block", "94.140.14.14", "94.140.15.15", 10, blocksAds = true),
            DnsBenchmarkResult("Cloudflare Family Safe", "1.1.1.3", "1.0.0.3", 12, isFamilySafe = true),
            DnsBenchmarkResult("Google Public DNS", "8.8.8.8", "8.8.4.4", 15),
            DnsBenchmarkResult("Cloudflare", "1.1.1.1", "1.0.0.1", 22),
            DnsBenchmarkResult("Current DNS", "192.168.100.1", "", 40)
        )
        val winner = RouterAuditorEngine.pickFastestStandardDns(benchmarks, excludePrimaryIp = "192.168.100.1")
        assertEquals("8.8.8.8", winner?.primaryIp)

        val engine = RouterAuditorEngine()
        val config = RouterConfigSnapshot(currentDnsPrimary = "192.168.100.1")
        val reportUpgrade = engine.evaluateAudit(config, listOf(53, 80), emptyMap(), benchmarks)
        val dnsRec = reportUpgrade.recommendations.firstOrNull { it.fixType == AuditFixType.APPLY_FASTEST_DNS }
        assertTrue(dnsRec != null && dnsRec.fixValue == "8.8.8.8,8.8.4.4")
        assertTrue(dnsRec!!.detailEn.contains("15ms vs 40ms"))

        // If current DNS is already faster than public DNS, do not recommend switching to a slower one
        val fasterLocal = benchmarks.map {
            if (it.name == "Current DNS") it.copy(latencyMs = 12) else it
        }
        val reportNoUpgrade = engine.evaluateAudit(config, listOf(53, 80), emptyMap(), fasterLocal)
        assertTrue(reportNoUpgrade.recommendations.none { it.fixType == AuditFixType.APPLY_FASTEST_DNS })
    }
}
