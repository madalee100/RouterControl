/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain

import com.routercontrol.app.core.network.PlaceMatchEngine
import com.routercontrol.app.core.network.PlaceMatchOutcome
import com.routercontrol.app.domain.model.IgnoredNetworkEntry
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterFingerprint
import com.routercontrol.app.domain.model.RouterProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceMatchEngineTest {

    private val homeProfile = RouterProfile(
        id = 1L,
        name = "Home",
        gatewayIp = "192.168.100.1",
        driverType = RouterDriverType.WE_HUAWEI,
        wifiSsid = "Mada_Home",
        tlsCertSha256 = "aaaa1111bbbb2222cccc3333dddd4444",
        ssdpUuid = "uuid-home-0001",
        knownBssids = listOf("C8:63:F1:11:22:30"),
        knownSsids = listOf("Mada_Home"),
        isActive = true
    )

    private val parentsProfile = RouterProfile(
        id = 2L,
        name = "Parents House",
        gatewayIp = "192.168.1.1",
        driverType = RouterDriverType.WE_ZTE,
        wifiSsid = "Family_WiFi",
        ssdpUuid = "uuid-parents-0002",
        knownBssids = listOf("D4:6E:0E:AA:BB:10"),
        knownSsids = listOf("Family_WiFi"),
        isActive = false
    )

    @Test
    fun mobileDataAndPhoneHotspotsAreNotApplicable() {
        val cellular = RouterFingerprint(isOnWifi = false)
        assertEquals(
            PlaceMatchOutcome.NotApplicable,
            PlaceMatchEngine.evaluate(cellular, homeProfile, listOf(homeProfile))
        )

        val androidHotspot = RouterFingerprint(
            gatewayIp = "192.168.43.1",
            ssid = "MyPhone",
            bssid = "AA:BB:CC:DD:EE:FF",
            isOnWifi = true
        )
        assertEquals(
            PlaceMatchOutcome.NotApplicable,
            PlaceMatchEngine.evaluate(androidHotspot, homeProfile, listOf(homeProfile))
        )

        val iosHotspot = RouterFingerprint(
            gatewayIp = "172.20.10.1",
            ssid = "iPhone",
            bssid = "AA:BB:CC:DD:EE:01",
            isOnWifi = true
        )
        assertEquals(
            PlaceMatchOutcome.NotApplicable,
            PlaceMatchEngine.evaluate(iosHotspot, homeProfile, listOf(homeProfile))
        )
    }

    @Test
    fun roamingTo5GhzOnSameRouterMatchesActiveAndLearnsBssid() {
        // Same 5-octet prefix (C8:63:F1:11:22:34 vs :30) + same gateway
        val fiveGhz = RouterFingerprint(
            gatewayIp = "192.168.100.1",
            ssid = "Mada_Home_5G",
            bssid = "C8:63:F1:11:22:34",
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(fiveGhz, homeProfile, listOf(homeProfile, parentsProfile))
        assertEquals(PlaceMatchOutcome.MatchedActive(shouldLearnSignals = true), outcome)
    }

    @Test
    fun roamingToDifferentVendorAccessPointInsideSameHomeMatchesByTlsCertAndLearnsBssid() {
        // Connected to a TP-Link AP with a totally different BSSID, but main router TLS cert matches
        val viaSecondaryAp = RouterFingerprint(
            gatewayIp = "192.168.100.1",
            ssid = "Room_AP",
            bssid = "50:C7:BF:99:88:77",
            tlsCertSha256 = homeProfile.tlsCertSha256,
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(viaSecondaryAp, homeProfile, listOf(homeProfile, parentsProfile))
        assertEquals(PlaceMatchOutcome.MatchedActive(shouldLearnSignals = true), outcome)
    }

    @Test
    fun differentHouseWithSameGatewayIpAndSameSsidIsDetectedAsNewRouter() {
        // Another WE router also using 192.168.100.1 and even the same SSID, but different TLS cert & BSSID
        val strangerRouter = RouterFingerprint(
            gatewayIp = "192.168.100.1",
            ssid = "Mada_Home",
            bssid = "10:20:30:40:50:60",
            tlsCertSha256 = "99998888777766665555444433332222",
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(strangerRouter, homeProfile, listOf(homeProfile, parentsProfile))
        assertEquals(PlaceMatchOutcome.NewRouter, outcome)
    }

    @Test
    fun differentHouseWithSame19216811AndNoTlsCertIsStillDetectedAsNewRouter() {
        val strangerZte = RouterFingerprint(
            gatewayIp = "192.168.1.1",
            ssid = "WE_998877",
            bssid = "A4:2B:B0:11:22:33",
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(strangerZte, parentsProfile, listOf(homeProfile, parentsProfile))
        assertEquals(PlaceMatchOutcome.NewRouter, outcome)
    }

    @Test
    fun arrivingAtSavedSecondHomeReturnsMatchedOtherSoUserCanDecide() {
        val atParents = RouterFingerprint(
            gatewayIp = "192.168.1.1",
            ssid = "Family_WiFi",
            bssid = "D4:6E:0E:AA:BB:10",
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(atParents, homeProfile, listOf(homeProfile, parentsProfile))
        assertEquals(PlaceMatchOutcome.MatchedOther(parentsProfile), outcome)
    }

    @Test
    fun ignoredCafeNetworkReturnsIgnoredOutcome() {
        val cafe = IgnoredNetworkEntry(
            id = 5L,
            label = "Coffee Shop",
            gatewayIp = "10.0.0.1",
            ssid = "Starbucks_WiFi",
            bssid = "60:38:E0:12:34:56"
        )
        val atCafe = RouterFingerprint(
            gatewayIp = "10.0.0.1",
            ssid = "Starbucks_WiFi",
            bssid = "60:38:E0:12:34:56",
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(
            fingerprint = atCafe,
            activeProfile = homeProfile,
            allProfiles = listOf(homeProfile, parentsProfile),
            ignoredNetworks = listOf(cafe)
        )
        assertEquals(PlaceMatchOutcome.Ignored(cafe), outcome)
    }

    @Test
    fun legacyProfileWithoutHardwareFingerprintMatchesOnceToSeedItself() {
        val legacyHome = RouterProfile(
            id = 1L,
            name = "Home Router",
            gatewayIp = "192.168.100.1",
            wifiSsid = "Mada_Home",
            isActive = true
        )
        val fp = RouterFingerprint(
            gatewayIp = "192.168.100.1",
            ssid = "Mada_Home",
            bssid = "C8:63:F1:11:22:30",
            tlsCertSha256 = "abcd1234",
            isOnWifi = true
        )
        val outcome = PlaceMatchEngine.evaluate(fp, legacyHome, listOf(legacyHome))
        assertEquals(PlaceMatchOutcome.MatchedActive(shouldLearnSignals = true), outcome)

        val merged = PlaceMatchEngine.mergeFingerprintIntoProfile(legacyHome, fp, nowMillis = 1000L)
        assertTrue(merged.hasHardwareFingerprint)
        assertEquals("abcd1234", merged.tlsCertSha256)
        assertTrue("C8:63:F1:11:22:30" in merged.knownBssids)
        assertFalse(PlaceMatchEngine.isGenericSsid(merged.wifiSsid))
    }
}
