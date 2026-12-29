/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain

import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.smarthome.CloudRelayCommand
import com.routercontrol.app.core.smarthome.CloudRelayEnvelope
import com.routercontrol.app.core.smarthome.GoogleAppFlipVerifier
import com.routercontrol.app.core.smarthome.RelayDeviceInfo
import com.routercontrol.app.core.smarthome.RelayPairingPayload
import com.routercontrol.app.core.smarthome.SmartHomeCapabilityResolver
import com.routercontrol.app.core.smarthome.SmartHomeDeviceRole
import com.routercontrol.app.core.smarthome.SmartHomeExposurePrefs
import com.routercontrol.app.core.smarthome.SmartHomeUiState
import com.routercontrol.app.data.drivers.generic.GenericRouterDriver
import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.mikrotik.MikroTikDriver
import com.routercontrol.app.data.drivers.openwrt.OpenWrtDriver
import com.routercontrol.app.data.drivers.tplink.TpLinkDriver
import com.routercontrol.app.data.drivers.zte.WeZteDriver
import com.routercontrol.app.domain.model.RouterDriverType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartHomeCloudBridgeTest {

    @Test
    fun defaultDeviceRole_isController_zeroBackgroundOnPrimaryPhone() {
        val state = SmartHomeUiState()
        assertEquals(SmartHomeDeviceRole.CONTROLLER, state.deviceRole)
        assertFalse(state.isThisDeviceActiveRelay)
    }

    @Test
    fun capabilityResolver_huaweiOntHG8145V5_hidesUnsupportedMainWifiAndFakeQos() {
        val driver = WeHuaweiDriver(OfflineLanScanner())
        val ontCaps = SmartHomeCapabilityResolver.resolveForDriver(driver, gatewayIpHint = "192.168.100.1")

        assertTrue(ontCaps.canReboot)
        assertTrue(ontCaps.canManageGuestWifi)
        assertTrue(ontCaps.canToggleFamilyShield)
        assertTrue(ontCaps.canQueryLiveGuestStatus)
        assertTrue(ontCaps.canRunSpeedTest)
        assertFalse("Huawei ONT should not falsely advertise main Wi-Fi toggle", ontCaps.canToggleMainWifi)
        assertFalse("Huawei driver should not advertise fake QoS", ontCaps.canApplySmartModes)
    }

    @Test
    fun capabilityResolver_allSixDrivers_matchHonestHardwareSupport() {
        val scanner = OfflineLanScanner()

        val huaweiVdsl = SmartHomeCapabilityResolver.resolveHardwareCapabilities(
            RouterDriverType.WE_HUAWEI,
            WeHuaweiDriver(scanner).capabilities,
            isHuaweiOnt = false
        )
        assertTrue(huaweiVdsl.canToggleMainWifi)
        assertTrue(huaweiVdsl.canManageGuestWifi)
        assertTrue(huaweiVdsl.canToggleFamilyShield)

        val zte = SmartHomeCapabilityResolver.resolveForDriver(WeZteDriver(scanner))
        assertTrue(zte.canReboot)
        assertTrue(zte.canManageGuestWifi)
        assertTrue(zte.canToggleFamilyShield)
        assertFalse(zte.canApplySmartModes)

        val tplink = SmartHomeCapabilityResolver.resolveForDriver(TpLinkDriver(scanner))
        assertTrue(tplink.canReboot)
        assertTrue(tplink.canManageGuestWifi)
        assertTrue(tplink.canApplySmartModes)
        assertFalse(tplink.canToggleFamilyShield)

        val openwrt = SmartHomeCapabilityResolver.resolveForDriver(OpenWrtDriver(scanner))
        assertTrue(openwrt.canReboot)
        assertTrue(openwrt.canManageGuestWifi)
        assertTrue(openwrt.canToggleFamilyShield)

        val mikrotik = SmartHomeCapabilityResolver.resolveForDriver(MikroTikDriver(scanner))
        assertTrue(mikrotik.canReboot)
        assertTrue(mikrotik.canToggleFamilyShield)
        assertFalse(mikrotik.canToggleMainWifi)
        assertFalse(mikrotik.canManageGuestWifi)

        val generic = SmartHomeCapabilityResolver.resolveForDriver(GenericRouterDriver(scanner))
        assertFalse(generic.canReboot)
        assertFalse(generic.canManageGuestWifi)
        assertFalse(generic.canToggleFamilyShield)
        assertTrue(generic.canRunSpeedTest)
    }

    @Test
    fun exposurePrefs_filtersHardwareCapabilitiesStrictly() {
        val hw = SmartHomeCapabilityResolver.resolveHardwareCapabilities(
            RouterDriverType.WE_HUAWEI,
            WeHuaweiDriver(OfflineLanScanner()).capabilities,
            isHuaweiOnt = true
        )
        val filtered = SmartHomeCapabilityResolver.applyExposurePrefs(
            hw,
            SmartHomeExposurePrefs(
                exposeReboot = false,
                exposeGuestWifi = true,
                exposeFamilyShield = false,
                exposeMainWifi = true, // hardware doesn't support it on ONT -> must stay false
                exposeSpeedTest = true
            )
        )
        assertFalse(filtered.canReboot)
        assertTrue(filtered.canManageGuestWifi)
        assertFalse(filtered.canToggleFamilyShield)
        assertFalse(filtered.canToggleMainWifi)
        assertTrue(filtered.canRunSpeedTest)
    }

    @Test
    fun pairingPayload_uriAndJsonRoundTrip_worksAndRejectsMalformed() {
        val original = RelayPairingPayload(
            bridgeUrl = "https://router-control.example.workers.dev",
            homeId = "h_1234abcd",
            pairingToken = "ABCD2345",
            hubName = "Redmi Note 7"
        )
        val uri = original.toUriString()
        val parsedUri = RelayPairingPayload.parse(uri)
        assertNotNull(parsedUri)
        assertEquals(original.bridgeUrl, parsedUri!!.bridgeUrl)
        assertEquals(original.homeId, parsedUri.homeId)
        assertEquals(original.pairingToken, parsedUri.pairingToken)
        assertEquals(original.hubName, parsedUri.hubName)

        val parsedJson = RelayPairingPayload.parse(
            """{"bridgeUrl":"https://b.workers.dev","homeId":"h_99","pairingToken":"XYZ98765","hubName":"Old Hub"}"""
        )
        assertNotNull(parsedJson)
        assertEquals("h_99", parsedJson!!.homeId)

        assertNull(RelayPairingPayload.parse("not-a-valid-code"))
        assertNull(RelayPairingPayload.parse("routercontrol://pair?b=onlyurl"))
    }

    @Test
    fun relayEnvelope_roundTripsCommandsAndActiveRelaySelection() {
        val env = CloudRelayEnvelope(
            type = "COMMAND",
            command = CloudRelayCommand(
                commandId = "cmd_1",
                source = "google_home",
                action = "SET_GUEST_WIFI",
                enabled = true
            )
        )
        val encoded = SmartHomeCapabilityResolver.encodeEnvelope(env)
        val decoded = SmartHomeCapabilityResolver.decodeEnvelope(encoded)
        assertNotNull(decoded)
        assertEquals("COMMAND", decoded!!.type)
        assertEquals("SET_GUEST_WIFI", decoded.command?.action)
        assertEquals(true, decoded.command?.enabled)

        val uiState = SmartHomeUiState(
            deviceRole = SmartHomeDeviceRole.CONTROLLER,
            thisDeviceId = "primary-phone",
            registeredRelays = listOf(
                RelayDeviceInfo(
                    deviceId = "redmi-note-7",
                    deviceName = "Redmi Note 7",
                    role = SmartHomeDeviceRole.HOME_RELAY_HUB.name,
                    isOnline = true,
                    isActivePrimary = true
                ),
                RelayDeviceInfo(
                    deviceId = "primary-phone",
                    deviceName = "Primary Phone",
                    role = SmartHomeDeviceRole.CONTROLLER.name,
                    isOnline = false,
                    isActivePrimary = false
                )
            )
        )
        assertEquals("redmi-note-7", uiState.activeRelay?.deviceId)
        assertFalse(uiState.isThisDeviceActiveRelay)
    }

    @Test
    fun googleAppFlipVerifier_parsesSha256AndRecognizesOfficialPackages() {
        assertTrue(GoogleAppFlipVerifier.isKnownCallerPackage("com.google.android.apps.chromecast.app"))
        assertTrue(GoogleAppFlipVerifier.isKnownCallerPackage("com.google.android.googlequicksearchbox"))
        assertFalse(GoogleAppFlipVerifier.isKnownCallerPackage("com.evil.spoof"))
        val bytes = GoogleAppFlipVerifier.hexToBytes("3D:7A:12:FF")
        assertEquals(4, bytes.size)
        assertEquals(0x3D.toByte(), bytes[0])
        assertEquals(0xFF.toByte(), bytes[3])
    }

    @Test
    fun normalizeCloudBridgeUrl_upgradesRemoteHttpToHttpsAndKeepsLocalDevHttp() {
        assertEquals(
            "https://router-control-cloud-bridge.example.workers.dev",
            SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(
                "http://router-control-cloud-bridge.example.workers.dev/"
            )
        )
        assertEquals(
            "https://router-control-cloud-bridge.example.workers.dev",
            SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(
                "HTTP://router-control-cloud-bridge.example.workers.dev///"
            )
        )
        assertEquals(
            "https://router-control-cloud-bridge.example.workers.dev",
            SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(
                "router-control-cloud-bridge.example.workers.dev"
            )
        )
        assertEquals(
            "http://192.168.1.50:8787",
            SmartHomeCapabilityResolver.normalizeCloudBridgeUrl("http://192.168.1.50:8787/")
        )
        assertEquals(
            "http://localhost:8787",
            SmartHomeCapabilityResolver.normalizeCloudBridgeUrl("http://localhost:8787")
        )
        assertEquals("", SmartHomeCapabilityResolver.normalizeCloudBridgeUrl("   "))

        val upgradedPair = RelayPairingPayload.parse(
            "routercontrol://pair?b=http%3A%2F%2Fmy.workers.dev%2F&h=h_1&t=ABCD1234&n=Hub"
        )
        assertNotNull(upgradedPair)
        assertEquals("https://my.workers.dev", upgradedPair!!.bridgeUrl)
    }

    @Test
    fun guestWifiClient_isGuestWifiAndDeduplicatorPreservesTag() {
        val plain = com.routercontrol.app.domain.model.ClientDevice(
            mac = "AA:BB:CC:11:22:33",
            ip = "192.168.100.25",
            band = "2.4 GHz",
            isOnline = true
        )
        val guest = plain.copy(band = "2.4 GHz • Guest")

        assertFalse(plain.isGuestWifi)
        assertTrue(guest.isGuestWifi)

        val merged = com.routercontrol.app.core.network.DeviceDeduplicator.deduplicate(listOf(plain, guest))
        assertEquals(1, merged.size)
        assertTrue(merged.first().isGuestWifi)
        assertEquals("2.4 GHz • Guest", merged.first().band)
    }

    @Test
    fun guestWifiStateSync_validationAndBackwardCompatibility() {
        // SSID sanitization (trim, strip newlines, clamp to 32 chars, fallback on blank)
        assertEquals("Home_Guest", SmartHomeCapabilityResolver.sanitizeGuestSsid("  Home_Guest\r\n  "))
        assertEquals("FallbackNet", SmartHomeCapabilityResolver.sanitizeGuestSsid("   ", fallback = "FallbackNet"))
        assertEquals(32, SmartHomeCapabilityResolver.sanitizeGuestSsid("A".repeat(40)).length)

        // WPA2-PSK password validation (8..63 chars, no CR/LF)
        assertEquals("Guest2027!", SmartHomeCapabilityResolver.validateGuestPassword("  Guest2027!  "))
        assertNull(SmartHomeCapabilityResolver.validateGuestPassword("short7"))
        assertNull(SmartHomeCapabilityResolver.validateGuestPassword("A".repeat(64)))
        assertNull(SmartHomeCapabilityResolver.validateGuestPassword("Pass\n12345"))
        assertNull(SmartHomeCapabilityResolver.validateGuestPassword(null))

        // SYNC_GUEST_STATE command + snapshot round-trip with password & client isolation
        val env = CloudRelayEnvelope(
            type = "COMMAND",
            command = CloudRelayCommand(
                commandId = "gsync_1",
                source = "controller",
                action = "SYNC_GUEST_STATE",
                enabled = true,
                ssid = "MADA_Guest",
                password = "Strong#Pass99",
                clientIsolation = true
            ),
            state = com.routercontrol.app.core.smarthome.RouterLiveStateSnapshot(
                guestWifiEnabled = true,
                guestSsid = "MADA_Guest",
                guestPassword = "Strong#Pass99",
                guestClientIsolation = true
            )
        )
        val decoded = SmartHomeCapabilityResolver.decodeEnvelope(SmartHomeCapabilityResolver.encodeEnvelope(env))
        assertNotNull(decoded)
        assertEquals("SYNC_GUEST_STATE", decoded!!.command?.action)
        assertEquals("Strong#Pass99", decoded.command?.password)
        assertEquals("Strong#Pass99", decoded.state?.guestPassword)
        assertEquals(true, decoded.state?.guestClientIsolation)

        // Legacy snapshot JSON without guestPassword / guestClientIsolation deserializes safely
        val legacyJson = """{"type":"STATE_PUSH","state":{"online":true,"guestWifiEnabled":true,"guestSsid":"Old_Guest"}}"""
        val legacy = SmartHomeCapabilityResolver.decodeEnvelope(legacyJson)
        assertNotNull(legacy)
        assertEquals(true, legacy!!.state?.guestWifiEnabled)
        assertEquals("Old_Guest", legacy.state?.guestSsid)
        assertEquals("", legacy.state?.guestPassword)
        assertEquals(true, legacy.state?.guestClientIsolation)
    }
}
