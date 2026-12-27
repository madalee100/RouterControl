/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.network

import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * 100% Offline LAN Scanner inspired by usamaiqb/network-scanner.
 * Performs parallel ICMP reachability sweeps, ARP cache parsing (when permitted),
 * reverse DNS hostname lookup, and OUI vendor classification with zero external calls.
 */
class OfflineLanScanner {

    suspend fun scanSubnet(
        subnetPrefix: String,
        gatewayIp: String,
        maxHosts: Int = 254
    ): List<ClientDevice> = withContext(Dispatchers.IO) {
        val arpMap = readArpTableBestEffort()
        val batches = (1..maxHosts).chunked(32)
        val discovered = mutableListOf<ClientDevice>()

        for (batch in batches) {
            val found = coroutineScope {
                batch.map { host ->
                    async {
                        val ip = "$subnetPrefix.$host"
                        if (ip == gatewayIp) return@async null
                        val reachable = isHostReachable(ip)
                        val mac = arpMap[ip]
                        if (!reachable && mac == null) return@async null

                        val hostname = runCatching {
                            val name = InetAddress.getByName(ip).canonicalHostName
                            if (name == ip) "" else name
                        }.getOrDefault("")

                        val resolvedMac = mac ?: syntheticMacForIp(ip)
                        val vendorMatch = OuiVendorDatabase.lookup(resolvedMac, hostname)
                        ClientDevice(
                            mac = resolvedMac,
                            ip = ip,
                            hostname = hostname,
                            vendor = vendorMatch.vendor,
                            category = vendorMatch.defaultCategory,
                            isOnline = true,
                            lastSeenMillis = System.currentTimeMillis()
                        )
                    }
                }.awaitAll().filterNotNull()
            }
            discovered.addAll(found)
        }
        discovered
    }

    /**
     * Probes common secondary Access Point / Repeater administrative IPs on the LAN.
     */
    suspend fun probeLikelyAccessPointIps(
        subnetPrefix: String,
        gatewayIp: String
    ): List<String> = withContext(Dispatchers.IO) {
        val candidates = listOf(2, 3, 4, 5, 10, 50, 100, 200, 250, 253, 254)
            .map { "$subnetPrefix.$it" }
            .filter { it != gatewayIp }

        coroutineScope {
            candidates.map { ip ->
                async {
                    if (isPortOpen(ip, 80, 260) || isPortOpen(ip, 443, 260)) ip else null
                }
            }.awaitAll().filterNotNull()
        }
    }

    fun isPortOpen(host: String, port: Int, timeoutMs: Int = 350): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    fun measureTcpLatencyMs(host: String, port: Int = 53, timeoutMs: Int = 800): Int {
        val start = System.nanoTime()
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        }.getOrDefault(-1)
    }

    private fun isHostReachable(ip: String): Boolean {
        val icmp = runCatching { InetAddress.getByName(ip).isReachable(180) }.getOrDefault(false)
        if (icmp) return true
        return isPortOpen(ip, 80, 120) || isPortOpen(ip, 443, 120) || isPortOpen(ip, 5353, 120)
    }

    private fun readArpTableBestEffort(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            val file = File("/proc/net/arp")
            if (file.exists() && file.canRead()) {
                file.readLines().drop(1).forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val ip = parts[0]
                        val mac = parts[3].uppercase()
                        if (mac != "00:00:00:00:00:00" && mac.length == 17) {
                            map[ip] = mac
                        }
                    }
                }
            }
        }
        return map
    }

    private fun syntheticMacForIp(ip: String): String {
        val octets = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (octets.size != 4) return "02:00:00:00:00:01"
        return "02:RC:%02X:%02X:%02X:%02X".format(octets[0], octets[1], octets[2], octets[3])
            .replace("RC", "A1")
    }
}
