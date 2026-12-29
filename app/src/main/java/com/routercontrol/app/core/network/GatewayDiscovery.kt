/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address

data class DiscoveredGateway(
    val gatewayIp: String,
    val localIp: String,
    val subnetPrefix: String,
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val linkSpeedMbps: Int,
    val frequencyMhz: Int,
    val isOnWifi: Boolean
)

class GatewayDiscovery(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun discover(): DiscoveredGateway {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val activeNetwork = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(activeNetwork)
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isLocalLan = isWifi || isEthernet

        if (!isLocalLan) {
            return DiscoveredGateway(
                gatewayIp = "192.168.1.1",
                localIp = "",
                subnetPrefix = "",
                ssid = "",
                bssid = "",
                rssiDbm = -127,
                linkSpeedMbps = 0,
                frequencyMhz = 0,
                isOnWifi = false
            )
        }

        val linkProps = cm.getLinkProperties(activeNetwork)

        val localV4 = linkProps?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress.orEmpty()

        val gatewayV4 = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: if (localV4.isNotBlank()) deriveGatewayFromLocalIp(localV4) else "192.168.1.1"

        val wifiInfo: WifiInfo? = if (isWifi) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    (caps?.transportInfo as? WifiInfo) ?: @Suppress("DEPRECATION") wm.connectionInfo
                } else {
                    @Suppress("DEPRECATION")
                    wm.connectionInfo
                }
            }.getOrNull()
        } else {
            null
        }
        val rawSsid = wifiInfo?.ssid?.trim('"').orEmpty()
        val ssid = if (rawSsid == "<unknown ssid>" || rawSsid.isBlank()) "Wi-Fi Network" else rawSsid
        val bssid = wifiInfo?.bssid.orEmpty()
        val rssi = wifiInfo?.rssi ?: -60
        val linkSpeed = wifiInfo?.linkSpeed ?: 150
        val freq = wifiInfo?.frequency ?: 2437

        val subnet = if (localV4.isNotBlank()) localV4.substringBeforeLast('.', "") else ""

        return DiscoveredGateway(
            gatewayIp = gatewayV4,
            localIp = localV4,
            subnetPrefix = subnet,
            ssid = ssid,
            bssid = bssid,
            rssiDbm = rssi,
            linkSpeedMbps = linkSpeed,
            frequencyMhz = freq,
            isOnWifi = isLocalLan
        )
    }

    @SuppressLint("MissingPermission")
    fun getWifiScanResults(): List<ScanResult> {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        return runCatching {
            @Suppress("DEPRECATION")
            wm.startScan()
            wm.scanResults ?: emptyList()
        }.getOrDefault(emptyList())
    }

    companion object {
        fun deriveGatewayFromLocalIp(localIp: String): String {
            val parts = localIp.split(".")
            return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}.1" else "192.168.1.1"
        }

        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 1
        }
    }
}
