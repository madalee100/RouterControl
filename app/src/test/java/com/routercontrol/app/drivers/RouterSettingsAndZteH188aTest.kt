/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.drivers

import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.zte.WeZteDriver
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.model.AuditFixType
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class RouterSettingsAndZteH188aTest {

    @Test
    fun globalDnsCatalogContainsValidIpv4Entries() {
        val presets = RouterAuditorEngine.GLOBAL_DNS_PRESETS
        assertTrue(presets.size >= 10)
        assertTrue(presets.any { it.primaryIp == "1.1.1.1" })
        assertTrue(presets.any { it.primaryIp == "8.8.8.8" })
        assertTrue(presets.any { it.primaryIp == "9.9.9.9" })
        assertTrue(presets.any { it.isFamilySafe })
        assertTrue(presets.any { it.blocksAds })
        presets.forEach { preset ->
            assertTrue("Invalid primary IP: ${preset.primaryIp}", RouterAuditorEngine.isValidIpv4(preset.primaryIp))
            assertTrue("Invalid secondary IP: ${preset.secondaryIp}", RouterAuditorEngine.isValidIpv4(preset.secondaryIp))
        }
        assertFalse(RouterAuditorEngine.isValidIpv4("999.1.1.1"))
        assertFalse(RouterAuditorEngine.isValidIpv4("1.1.1"))
        assertFalse(RouterAuditorEngine.isValidIpv4("abc.def.ghi.jkl"))
    }

    @Test
    fun channelRecommendersPickLeastCrowdedNonOverlappingChannels() {
        val counts24 = mapOf(1 to 5, 2 to 2, 6 to 4, 11 to 0)
        assertEquals(11, RouterAuditorEngine.recommendBestChannel24(counts24))
        assertEquals(6, RouterAuditorEngine.recommendBestChannel24(mapOf(1 to 4, 6 to 0, 11 to 5)))
        // Tie preserves current channel
        assertEquals(1, RouterAuditorEngine.recommendBestChannel24(emptyMap(), currentChannel = 1))

        val counts5 = mapOf(36 to 4, 40 to 3, 44 to 0, 48 to 2)
        assertEquals(44, RouterAuditorEngine.recommendBestChannel5(counts5))
        assertEquals(149, RouterAuditorEngine.recommendBestChannel5(mapOf(36 to 2, 40 to 2, 44 to 2, 48 to 2)))
        assertEquals(48, RouterAuditorEngine.recommendBestChannel5(emptyMap(), currentChannel = 48))
    }

    @Test
    fun wifiSsidAndPasswordValidationFollowsRouterSafeRules() {
        assertNull(RouterAuditorEngine.validateWifiSsid("Home_5G"))
        assertEquals("empty", RouterAuditorEngine.validateWifiSsid("   "))
        assertEquals("too_long", RouterAuditorEngine.validateWifiSsid("A".repeat(33)))
        assertEquals("invalid_chars", RouterAuditorEngine.validateWifiSsid("Bad\nSSID"))

        assertNull(RouterAuditorEngine.validateWifiPassword("Str0ng@Pass#2026"))
        assertEquals("too_short", RouterAuditorEngine.validateWifiPassword("1234567"))
        assertEquals("too_long", RouterAuditorEngine.validateWifiPassword("a".repeat(64)))
        assertEquals("invalid_chars", RouterAuditorEngine.validateWifiPassword("pass;word1"))
        assertEquals("invalid_chars", RouterAuditorEngine.validateWifiPassword("باسورد12345"))
    }

    @Test
    fun huaweiOntChannel5ParserReadsWlanConfiguration5() {
        val html = """
            function stWlanAdv(domain, Enable, Channel, AutoChannelEnable) { this.domain = domain; }
            var advList = new Array(
                new stWlanAdv("InternetGatewayDevice.LANDevice.1.WLANConfiguration.1","1","6","0"),
                new stWlanAdv("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","1","149","0"),
                null
            );
        """.trimIndent()
        assertEquals(149, WeHuaweiDriver.parseHuaweiOntWifiChannel5(html))

        val autoHtml = """
            function stWlanAdv(domain, Enable, Channel, AutoChannelEnable) { this.domain = domain; }
            new stWlanAdv("InternetGatewayDevice.LANDevice.1.WLANConfiguration.5","1","36","1")
        """.trimIndent()
        assertEquals(0, WeHuaweiDriver.parseHuaweiOntWifiChannel5(autoHtml))
    }

    @Test
    fun huaweiOntDhcpMainstDnsParserReadsMainDnsColumn() {
        val html = """
            function dhcpmainst(domain,enable,startip,endip,leasetime,l2relayenable,HGWstartip,HGWendip,STBstartip,STBendip,Camerastartip,Cameraendip,Computerstartip,Computerendip,Phonestartip,Phoneendip,MainDNS,X_HW_Option125Enable,TftpServerEnable,TftpServerAddr) {}
            var MainDhcpRange = new Array(
                new dhcpmainst("InternetGatewayDevice.LANDevice.1.LANHostConfigManagement","1","192\x2e168\x2e100\x2e2","192\x2e168\x2e100\x2e254","86400","1","","","","","","","","","","","8\x2e8\x2e8\x2e8\x2c8\x2e8\x2e4\x2e4","0","0",""),
                null
            );
        """.trimIndent()
        val dns = WeHuaweiDriver.parseHuaweiOntDhcpDns(html)
        assertNotNull(dns)
        assertEquals("8.8.8.8", dns!!.first)
        assertEquals("8.8.4.4", dns.second)
    }

    @Test
    fun zteH188aLoginEntryAndHexTokenParsingWorks() {
        val json = """{"lockingTime":0,"loginErrMsg":"","sess_token":"abc\x2fdef\x3d1","login_need_refresh":1}"""
        val info = WeZteDriver.parseLoginEntryJson(json)
        assertEquals("abc/def=1", info.sessToken)
        assertEquals(0, info.lockingTime)
        assertEquals("", info.loginErrMsg)
        assertTrue(info.needRefresh)

        val locked = WeZteDriver.parseLoginEntryJson("""{"lockingTime":60,"loginErrMsg":"Too many errors","sess_token":""}""")
        assertEquals(60, locked.lockingTime)

        val jsToken = """var _sessionTmpToken = "\x31\x32\x33\x41";"""
        assertEquals("123A", WeZteDriver.extractSessionToken(jsToken))
    }

    @Test
    fun zteH188aSessionTimeoutAndWriteAcceptedChecksAreStrict() {
        assertTrue(WeZteDriver.isZteSessionTimeout("<ajax_response_xml_root><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"))
        // Must not mistake a hostname containing "SessionTimeout" for an error
        assertFalse(WeZteDriver.isZteSessionTimeout("<Instance><ParaName>HostName</ParaName><ParaValue>SessionTimeout-pc</ParaValue></Instance>"))

        assertTrue(WeZteDriver.isZteWriteAccepted("<ajax_response_xml_root><IF_ERRORSTR>SUCC</IF_ERRORSTR></ajax_response_xml_root>"))
        assertFalse(WeZteDriver.isZteWriteAccepted("<ajax_response_xml_root><IF_ERRORSTR>FAIL</IF_ERRORSTR></ajax_response_xml_root>"))
        assertFalse(WeZteDriver.isZteWriteAccepted("""{"login_entry":1}"""))
        // Missing result status must not be treated as success
        assertFalse(WeZteDriver.isZteWriteAccepted("<html>ok</html>"))

        val reason = WeZteDriver.describeZteWriteFailure(
            "wlan_wlansssidconf_lua.lua",
            200,
            "<ajax_response_xml_root><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"
        )
        assertTrue(reason.contains("wlan_wlansssidconf_lua.lua"))
        assertTrue(reason.contains("HTTP 200"))
        assertTrue(reason.contains("IF_ERRORSTR=SessionTimeout"))
    }

    @Test
    fun zteH288aVerifiedWlanSsidConfShapeParsesApAndPskInstances() {
        val ssidXml = """
            <ajax_response_xml_root><IF_ERRORSTR>SUCC</IF_ERRORSTR>
            <OBJ_WLANAP_ID>
              <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP1</ParaValue>
                <ParaName>ESSID</ParaName><ParaValue>We2.4</ParaValue>
                <ParaName>WLANViewName</ParaName><ParaValue>DEV.WIFI.RD1</ParaValue>
                <ParaName>BeaconType</ParaName><ParaValue>11i</ParaValue>
              </Instance>
              <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP5</ParaValue>
                <ParaName>ESSID</ParaName><ParaValue>We5G</ParaValue>
                <ParaName>WLANViewName</ParaName><ParaValue>DEV.WIFI.RD2</ParaValue>
              </Instance>
            </OBJ_WLANAP_ID>
            <OBJ_WLANPSK_ID>
              <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP1.PSK1</ParaValue>
                <ParaName>KeyPassphrase</ParaName><ParaValue>Pass24_123</ParaValue></Instance>
              <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP5.PSK1</ParaValue>
                <ParaName>KeyPassphrase</ParaName><ParaValue>Pass5G_456</ParaValue></Instance>
            </OBJ_WLANPSK_ID>
            <OBJ_WLANSETTING_ID>
              <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.RD1</ParaValue>
                <ParaName>Channel</ParaName><ParaValue>11</ParaValue></Instance>
              <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.RD2</ParaValue>
                <ParaName>Channel</ParaName><ParaValue>44</ParaValue></Instance>
            </OBJ_WLANSETTING_ID>
            </ajax_response_xml_root>
        """.trimIndent()
        val wifi = WeZteDriver.parseZteWifiSettings("", ssidXml)
        assertNotNull(wifi)
        assertEquals("We2.4", wifi!!.radio24.ssid)
        assertEquals("Pass24_123", wifi.radio24.password)
        assertEquals(11, wifi.radio24.channel)
        assertEquals("We5G", wifi.radio5.ssid)
        assertEquals("Pass5G_456", wifi.radio5.password)
        assertEquals(44, wifi.radio5.channel)
    }

    @Test
    fun zteH188aRebootCheckHeaderSupportsPlainAndRsa2048() {
        val body = "IF_ACTION=Restart&Btn_restart=&_sessionTOKEN=test123"
        val plain = WeZteDriver.buildZteRebootCheckHeader(body, encrypted = false)
        val rsa = WeZteDriver.buildZteRebootCheckHeader(body, encrypted = true)

        assertEquals(64, plain.length)
        assertTrue(plain.all { it in '0'..'9' || it in 'a'..'f' })
        assertNotEquals(plain, rsa)
        // RSA-2048 ciphertext is 256 bytes -> 344 Base64 chars
        assertEquals(256, Base64.getDecoder().decode(rsa).size)
    }

    @Test
    fun zteH188aStatusAndDslStatsAndWifiSettingsParseCleanly() {
        val statusXml = """
            <OBJ_DEVINFO_ID><Instance>
                <ParaName>ModelName</ParaName><ParaValue>ZXHN H188A V6.0</ParaValue>
                <ParaName>SoftwareVer</ParaName><ParaValue>V6.0.10P3N3_TE</ParaValue>
                <ParaName>HardwareVer</ParaName><ParaValue>V6.0.10</ParaValue>
            </Instance></OBJ_DEVINFO_ID>
            <OBJ_POWERONTIME_ID><Instance>
                <ParaName>PowerOnTime</ParaName><ParaValue>86400</ParaValue>
            </Instance></OBJ_POWERONTIME_ID>
            <OBJ_CPUMEMUSAGE_ID><Instance>
                <ParaName>CpuUsage1</ParaName><ParaValue>18</ParaValue>
                <ParaName>MemUsage</ParaName><ParaValue>44</ParaValue>
            </Instance></OBJ_CPUMEMUSAGE_ID>
        """.trimIndent()
        val status = WeZteDriver.parseZteStatusXml(statusXml)
        assertEquals("ZXHN H188A V6.0", status.modelName)
        assertEquals("V6.0.10P3N3_TE", status.firmwareVersion)
        assertEquals(86400L, status.uptimeSeconds)
        assertEquals(18, status.cpuUsagePercent)
        assertEquals(44, status.ramUsagePercent)

        val dslXml = """
            <OBJ_DSLINTERFACE_ID><Instance>
                <ParaName>Downstream_noise_margin</ParaName><ParaValue>125</ParaValue>
                <ParaName>Upstream_noise_margin</ParaName><ParaValue>140</ParaValue>
                <ParaName>Downstream_attenuation</ParaName><ParaValue>95</ParaValue>
                <ParaName>Upstream_attenuation</ParaName><ParaValue>60</ParaValue>
                <ParaName>Downstream_max_rate</ParaName><ParaValue>72000</ParaValue>
                <ParaName>Downstream_current_rate</ParaName><ParaValue>35000</ParaValue>
                <ParaName>Downstream_crc_errors</ParaName><ParaValue>3</ParaValue>
            </Instance></OBJ_DSLINTERFACE_ID>
        """.trimIndent()
        val dsl = WeZteDriver.parseZteDslStats(dslXml)
        assertNotNull(dsl)
        assertEquals(12.5, dsl!!.snrDownDb, 0.01)
        assertEquals(14.0, dsl.snrUpDb, 0.01)
        assertEquals(72.0, dsl.maxRateDownMbps, 0.01)
        assertEquals(35.0, dsl.actualRateDownMbps, 0.01)
        assertEquals(3, dsl.crcErrors)

        val ssidXml = """
            <Instance>
                <ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP1</ParaValue>
                <ParaName>ESSID</ParaName><ParaValue>Home24</ParaValue>
                <ParaName>KeyPassphrase</ParaName><ParaValue>Pass24_123</ParaValue>
            </Instance>
            <Instance>
                <ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP5</ParaValue>
                <ParaName>ESSID</ParaName><ParaValue>Home5G</ParaValue>
                <ParaName>KeyPassphrase</ParaName><ParaValue>Pass5G_456</ParaValue>
            </Instance>
        """.trimIndent()
        val basicXml = """
            <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.RD1</ParaValue><ParaName>Channel</ParaName><ParaValue>11</ParaValue></Instance>
            <Instance><ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.RD2</ParaValue><ParaName>Channel</ParaName><ParaValue>44</ParaValue></Instance>
        """.trimIndent()
        val wifi = WeZteDriver.parseZteWifiSettings(basicXml, ssidXml)
        assertNotNull(wifi)
        assertEquals("Home24", wifi!!.radio24.ssid)
        assertEquals("Pass24_123", wifi.radio24.password)
        assertEquals(11, wifi.radio24.channel)
        assertEquals("Home5G", wifi.radio5.ssid)
        assertEquals("Pass5G_456", wifi.radio5.password)
        assertEquals(44, wifi.radio5.channel)
    }

    @Test
    fun zteH188aDeviceXmlFiltersInactiveAndDetectsBands() {
        val xml = """
            <OBJ_ACCESSDEV_ID>
                <Instance>
                    <ParaName>Active</ParaName><ParaValue>1</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>AA:BB:CC:11:22:33</ParaValue>
                    <ParaName>IPAddress</ParaName><ParaValue>192.168.1.20</ParaValue>
                    <ParaName>HostName</ParaName><ParaValue>iPhone</ParaValue>
                    <ParaName>Port</ParaName><ParaValue>SSID5</ParaValue>
                </Instance>
                <Instance>
                    <ParaName>Active</ParaName><ParaValue>0</ParaValue>
                    <ParaName>MACAddress</ParaName><ParaValue>AA:BB:CC:99:88:77</ParaValue>
                    <ParaName>IPAddress</ParaName><ParaValue>192.168.1.21</ParaValue>
                    <ParaName>HostName</ParaName><ParaValue>OldLaptop</ParaValue>
                </Instance>
            </OBJ_ACCESSDEV_ID>
        """.trimIndent()
        val devices = WeZteDriver.parseZteLanDevicesXml(xml, isWifi = true)
        assertEquals(1, devices.size)
        assertEquals("5 GHz", devices[0].band)
        assertEquals("iPhone", devices[0].hostname)
    }

    @Test
    fun auditorEngine_doesNotFalseFlagUnknownOrDisabledUpnp() {
        val auditor = RouterAuditorEngine()

        // Default unknown UPnP (null) must NOT warn or penalize score
        val unknownReport = auditor.evaluateAudit(
            config = RouterConfigSnapshot(wifiEncryption = "WPA2-AES"),
            openPorts = listOf(53, 80, 443),
            nearbyChannelCounts = emptyMap(),
            dnsBenchmarks = emptyList()
        )
        assertEquals(100, unknownReport.healthScore)
        assertFalse(unknownReport.recommendations.any { it.id == "upnp_info" })
        assertFalse(unknownReport.recommendations.any { it.id == "upnp_disabled" })

        // Explicitly disabled UPnP emits PASS and keeps score 100
        val offReport = auditor.evaluateAudit(
            config = RouterConfigSnapshot(wifiEncryption = "WPA2-AES", upnpEnabled = false),
            openPorts = listOf(80),
            nearbyChannelCounts = emptyMap(),
            dnsBenchmarks = emptyList()
        )
        assertEquals(100, offReport.healthScore)
        val passRec = offReport.recommendations.firstOrNull { it.id == "upnp_disabled" }
        assertNotNull(passRec)
        assertEquals(AuditSeverity.PASS, passRec!!.severity)

        // Explicitly active UPnP shows optional INFO tip without lowering security score
        val onReport = auditor.evaluateAudit(
            config = RouterConfigSnapshot(wifiEncryption = "WPA2-AES", upnpEnabled = true),
            openPorts = listOf(80),
            nearbyChannelCounts = emptyMap(),
            dnsBenchmarks = emptyList()
        )
        assertEquals(100, onReport.healthScore)
        assertTrue(onReport.recommendations.any { it.id == "upnp_info" && it.fixType == AuditFixType.DISABLE_UPNP })
    }

    @Test
    fun auditorEngine_evaluates5GhzEncryptionWpsAndChannelCongestion() {
        val auditor = RouterAuditorEngine()
        val config = RouterConfigSnapshot(
            wifiEncryption = "WPA2-AES",
            wifiEncryption5 = "WPA-TKIP",
            wpsEnabled = false,
            wpsEnabled5 = true,
            upnpEnabled = false,
            wifiChannel24 = 6,
            wifiChannel5 = 36,
            autoChannel5 = false
        )
        val report = auditor.evaluateAudit(
            config = config,
            openPorts = listOf(80),
            nearbyChannelCounts = emptyMap(),
            nearbyChannelCounts5 = mapOf(36 to 4, 40 to 2, 44 to 0),
            dnsBenchmarks = emptyList()
        )
        // 5 GHz encryption warning flagged separately from strong 2.4 GHz
        assertTrue(report.recommendations.any { it.id == "wifi_enc_pass" && it.titleEn.contains("2.4 GHz") })
        assertTrue(report.recommendations.any { it.id == "wifi_enc_warn_5" && it.titleEn.contains("5 GHz") })
        // 5 GHz WPS flagged with band name
        assertTrue(report.recommendations.any { it.id == "wps_enabled" && it.titleEn.contains("5 GHz") })
        // 5 GHz channel congestion flagged with 1-click fix to channel 44
        val ch5Rec = report.recommendations.firstOrNull { it.id == "wifi_channel_opt_5" }
        assertNotNull(ch5Rec)
        assertEquals(AuditFixType.OPTIMIZE_WIFI_CHANNEL_5, ch5Rec!!.fixType)
        assertEquals("44", ch5Rec.fixValue)
        assertEquals(44, report.recommendedChannel5)
        // 100 - 15 (TKIP 5G) - 15 (WPS 5G) = 70 (optional ch 36 tip does not lower score)
        assertEquals(70, report.healthScore)
    }

    @Test
    fun auditorEngine_excludesOwnRouterAndRegisteredApsFromChannelScans() {
        val ownBssids = setOf("aa:bb:cc:11:22:33", "dd:ee:ff:44:55:66", "11:22:33:44:55:77")
        val ownSsids = setOf("mainhome", "ap_upstairs", "ap_living")

        // Main router matched by BSSID or SSID
        assertTrue(RouterAuditorEngine.isOwnNetworkScan("AA:BB:CC:11:22:33", "Other", ownBssids, ownSsids))
        assertTrue(RouterAuditorEngine.isOwnNetworkScan("99:99:99:99:99:99", "MainHome", ownBssids, ownSsids))

        // Registered APs with different SSIDs are excluded
        assertTrue(RouterAuditorEngine.isOwnNetworkScan("DD:EE:FF:44:55:66", "AP_Upstairs", ownBssids, ownSsids))
        assertTrue(RouterAuditorEngine.isOwnNetworkScan("22:33:44:55:66:88", "AP_Living", ownBssids, ownSsids))

        // External neighbor network is kept
        assertFalse(RouterAuditorEngine.isOwnNetworkScan("55:66:77:88:99:00", "Neighbor_WiFi", ownBssids, ownSsids))

        // Placeholder MACs and unknown SSIDs never cause false exclusions
        assertFalse(
            RouterAuditorEngine.isOwnNetworkScan(
                "02:00:00:00:00:00",
                "<unknown ssid>",
                setOf("02:00:00:00:00:00"),
                setOf("<unknown ssid>")
            )
        )
    }

    @Test
    fun auditorEngine_optionalNonSecurityRecommendationsKeepScoreAt100() {
        val auditor = RouterAuditorEngine()
        val config = RouterConfigSnapshot(
            wifiEncryption = "WPA2-AES",
            upnpEnabled = true,
            wifiChannel24 = 6,
            wifiChannel5 = 36,
            autoChannel24 = false,
            autoChannel5 = false,
            currentDnsPrimary = "192.168.1.1",
            uptimeSeconds = 20L * 86_400L,
            vdslStats = com.routercontrol.app.domain.model.VdslLineStats(
                snrDownDb = 6.0,
                snrUpDb = 7.0,
                attenuationDownDb = 20.0,
                maxRateDownMbps = 30.0,
                actualRateDownMbps = 18.0,
                crcErrors = 120
            )
        )
        val report = auditor.evaluateAudit(
            config = config,
            openPorts = listOf(53, 80, 443),
            nearbyChannelCounts = mapOf(6 to 4, 11 to 0),
            nearbyChannelCounts5 = mapOf(36 to 4, 44 to 0),
            dnsBenchmarks = listOf(
                com.routercontrol.app.domain.model.DnsBenchmarkResult("Cloudflare", "1.1.1.1", "1.0.0.1", 10),
                com.routercontrol.app.domain.model.DnsBenchmarkResult("Current DNS", "192.168.1.1", "", 40)
            ),
            ispPlanDownMbps = 70.0
        )
        assertEquals(100, report.healthScore)
        assertTrue(report.recommendations.any { it.id == "upnp_info" })
        assertTrue(report.recommendations.any { it.id == "wifi_channel_opt" })
        assertTrue(report.recommendations.any { it.id == "wifi_channel_opt_5" })
        assertTrue(report.recommendations.any { it.id == "dns_upgrade" })
        assertTrue(report.recommendations.any { it.id == "vdsl_low_snr" })
        assertTrue(report.recommendations.any { it.id == "isp_plan_speed_gap" })
        assertTrue(report.recommendations.any { it.id == "long_uptime" })
    }

    @Test
    fun zteH188aUpnpAndDualBandEncryptionParsersWorkStrictly() {
        val upnpOffXml = """
            <OBJ_UPNPCONFIG_ID><Instance>
                <ParaName>EnableUPnP</ParaName><ParaValue>0</ParaValue>
            </Instance></OBJ_UPNPCONFIG_ID>
        """.trimIndent()
        assertEquals(false, WeZteDriver.parseZteUpnpEnabled(upnpOffXml))

        val upnpOnXml = """
            <OBJ_UPNP_ID><Instance>
                <ParaName>Enable</ParaName><ParaValue>1</ParaValue>
            </Instance></OBJ_UPNP_ID>
        """.trimIndent()
        assertEquals(true, WeZteDriver.parseZteUpnpEnabled(upnpOnXml))

        // Unrelated <Enable> tag without UPnP context must return null
        assertNull(WeZteDriver.parseZteUpnpEnabled("<OBJ_DHCP_ID><Instance><ParaName>Enable</ParaName><ParaValue>1</ParaValue></Instance></OBJ_DHCP_ID>"))
        assertNull(WeZteDriver.parseZteUpnpEnabled("<ajax_response_xml_root><IF_ERRORSTR>SessionTimeout</IF_ERRORSTR></ajax_response_xml_root>"))
        assertNull(WeZteDriver.parseZteUpnpEnabled(""))

        val ssidXml = """
            <Instance>
                <ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP1</ParaValue>
                <ParaName>BeaconType</ParaName><ParaValue>11i</ParaValue>
                <ParaName>WPAEncryptType</ParaName><ParaValue>AESEncryption</ParaValue>
            </Instance>
            <Instance>
                <ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.AP5</ParaValue>
                <ParaName>BeaconType</ParaName><ParaValue>WPAand11i</ParaValue>
                <ParaName>WPAEncryptType</ParaName><ParaValue>TKIPandAESEncryption</ParaValue>
            </Instance>
        """.trimIndent()
        val (enc24, enc5) = WeZteDriver.parseZteBandEncryptions(ssidXml)
        assertEquals("WPA2-AES", enc24)
        assertEquals("WPA2-TKIP/AES", enc5)
    }

    @Test
    fun zteH188aMacFilterInstIdLookupMatchesNormalizedMac() {
        val xml = """
            <ajax_response_xml_root><IF_ERRORSTR>SUCC</IF_ERRORSTR>
            <OBJ_WLANMACFILTER_ID>
              <Instance>
                <ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.MACFilter1</ParaValue>
                <ParaName>MACAddress</ParaName><ParaValue>aa-bb-cc-11-22-33</ParaValue>
              </Instance>
              <Instance>
                <ParaName>_InstID</ParaName><ParaValue>DEV.WIFI.MACFilter2</ParaValue>
                <ParaName>MacAddr</ParaName><ParaValue>DD:EE:FF:44:55:66</ParaValue>
              </Instance>
            </OBJ_WLANMACFILTER_ID>
            </ajax_response_xml_root>
        """.trimIndent()
        assertEquals("DEV.WIFI.MACFilter1", WeZteDriver.findZteMacFilterInstId(xml, "AA:BB:CC:11:22:33"))
        assertEquals("DEV.WIFI.MACFilter2", WeZteDriver.findZteMacFilterInstId(xml, "dd:ee:ff:44:55:66"))
        assertNull(WeZteDriver.findZteMacFilterInstId(xml, "00:11:22:33:44:55"))
    }
}
