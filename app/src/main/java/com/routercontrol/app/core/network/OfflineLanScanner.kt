/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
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
 * 100% Offline LAN Scanner with Multi-Protocol Device Name Resolution.
 * Performs fast parallel ICMP/TCP reachability sweeps across the full /24 subnet,
 * ARP / `ip neigh` lookup (when permitted), plus mDNS PTR, NetBIOS NBNS, SSDP/UPnP,
 * and Smart TV/Cast/Apple/Printer port fingerprinting with zero external calls.
 */
class OfflineLanScanner {

    suspend fun scanSubnet(
        subnetPrefix: String,
        gatewayIp: String,
        maxHosts: Int = 254
    ): List<ClientDevice> = withContext(Dispatchers.IO) {
        if (!isPrivateLanSubnetPrefix(subnetPrefix)) return@withContext emptyList()
        coroutineScope {
            val arpDeferred = async { readArpTableBestEffort() }
            val ssdpDeferred = async { LanNameResolver.discoverSsdpDevices(listenWindowMs = 700L) }

            val arp = arpDeferred.await()
            val arpMap = arp.macByIp
            val liveIps = mutableListOf<String>()
            val batches = (1..maxHosts).chunked(64)

            for (batch in batches) {
                val found = batch.map { host ->
                    async {
                        val ip = "$subnetPrefix.$host"
                        if (ip == gatewayIp) return@async null
                        val reachable = isHostReachable(ip)
                        if (reachable) ip else null
                    }
                }.awaitAll().filterNotNull()
                liveIps.addAll(found)
            }

            val ssdpMap = ssdpDeferred.await()
            // Include any SSDP responder on this subnet that blocked ICMP/TCP
            val allIps = (liveIps + ssdpMap.keys.filter { it.startsWith("$subnetPrefix.") && it != gatewayIp })
                .distinct()

            val scanned = allIps.map { ip ->
                async {
                    val identity = LanNameResolver.resolveHost(ip, ssdpMap[ip])
                    val resolvedMac = identity.realMac
                        ?: arpMap[ip]
                        ?: syntheticMacForIp(ip)
                    val hostname = identity.hostname
                    val vendorMatch = OuiVendorDatabase.lookup(resolvedMac, hostname)
                    val vendor = when {
                        vendorMatch.vendor != "Unknown Vendor" -> vendorMatch.vendor
                        identity.vendorHint.isNotBlank() -> identity.vendorHint
                        else -> "Wi-Fi Device"
                    }
                    val category = when {
                        vendorMatch.defaultCategory != DeviceCategory.UNKNOWN -> vendorMatch.defaultCategory
                        identity.categoryHint != null -> identity.categoryHint
                        else -> DeviceCategory.UNKNOWN
                    }
                    val displayHost = hostname.ifBlank {
                        when {
                            identity.vendorHint == "Apple" && category == DeviceCategory.PHONE -> "Apple iPhone / iPad"
                            identity.vendorHint == "Windows PC" -> "Windows PC"
                            category == DeviceCategory.PRINTER -> "Network Printer"
                            else -> ""
                        }
                    }

                    ClientDevice(
                        mac = DeviceDeduplicator.normalizeMac(resolvedMac),
                        ip = ip,
                        hostname = displayHost,
                        vendor = vendor,
                        category = category,
                        band = "Wi-Fi",
                        isOnline = true,
                        lastSeenMillis = System.currentTimeMillis()
                    )
                }
            }.awaitAll()
            DeviceDeduplicator.deduplicate(scanned)
        }
    }

    /**
     * Enriches any device list (including router-API results with empty HostName fields)
     * with local device self-ID, SSDP, mDNS, NetBIOS, and smart-port names.
     */
    suspend fun enrichDevicesWithNames(
        devices: List<ClientDevice>,
        localIp: String,
        localDeviceName: String,
        context: android.content.Context? = null
    ): List<ClientDevice> = withContext(Dispatchers.IO) {
        if (devices.isEmpty()) return@withContext emptyList()
        val sanitized = devices.map { dev ->
            if (LanNameResolver.isMeaningfulHostname(dev.hostname)) dev else dev.copy(hostname = "")
        }
        val needsLookup = sanitized.filter {
            (it.hostname.isBlank() || LanNameResolver.isGenericDhcpPlaceholder(it.hostname)) && it.ip != localIp
        }
        val (ssdpMap, jmdnsMap) = if (needsLookup.isNotEmpty()) {
            coroutineScope {
                val ssdpDeferred = async { LanNameResolver.discoverSsdpDevices(listenWindowMs = 600L) }
                val jmdnsDeferred = async {
                    if (localIp.isNotBlank() && context != null) {
                        LanNameResolver.discoverJmdnsDevices(localIp, context, listenWindowMs = 1200L)
                    } else {
                        emptyMap()
                    }
                }
                ssdpDeferred.await() to jmdnsDeferred.await()
            }
        } else {
            emptyMap<String, ResolvedLanIdentity>() to emptyMap()
        }

        coroutineScope {
            sanitized.map { dev ->
                async {
                    if (localIp.isNotBlank() && dev.ip == localIp) {
                        val cleanedSelf = localDeviceName.trim().ifBlank { "This Phone" }
                        return@async dev.copy(
                            hostname = dev.hostname
                                .takeUnless { LanNameResolver.isGenericDhcpPlaceholder(it) }
                                .orEmpty()
                                .ifBlank { "$cleanedSelf (This Phone)" },
                            vendor = if (dev.vendor == "Unknown Vendor" || dev.vendor == "Wi-Fi Device") {
                                cleanedSelf.substringBefore(" ")
                            } else {
                                dev.vendor
                            },
                            category = DeviceCategory.PHONE,
                            isTrusted = true
                        )
                    }

                    val hasStrongName = dev.hostname.isNotBlank() && !LanNameResolver.isGenericDhcpPlaceholder(dev.hostname)
                    if (hasStrongName && !isSyntheticMac(dev.mac) && dev.vendor != "Unknown Vendor" && dev.vendor != "Private MAC") {
                        return@async dev
                    }

                    val jmdnsHit = jmdnsMap[dev.ip]
                    val ssdpHit = ssdpMap[dev.ip] ?: jmdnsHit
                    val identity = LanNameResolver.resolveHost(dev.ip, ssdpHit)
                    val upgradedMac = if (isSyntheticMac(dev.mac)) {
                        listOfNotNull(jmdnsHit?.realMac, identity.realMac).firstOrNull()?.uppercase() ?: dev.mac
                    } else {
                        dev.mac
                    }
                    val resolvedName = listOfNotNull(
                        jmdnsHit?.hostname?.takeIf { LanNameResolver.isMeaningfulHostname(it) && !LanNameResolver.isGenericDhcpPlaceholder(it) },
                        identity.hostname.takeIf { LanNameResolver.isMeaningfulHostname(it) }
                    ).firstOrNull().orEmpty()
                    val upgradedHost = when {
                        hasStrongName -> dev.hostname
                        resolvedName.isNotBlank() -> resolvedName
                        dev.hostname.isNotBlank() -> dev.hostname
                        (identity.vendorHint == "Apple" || jmdnsHit?.vendorHint == "Apple") &&
                            (identity.categoryHint == DeviceCategory.PHONE || jmdnsHit?.categoryHint == DeviceCategory.PHONE) -> "Apple iPhone / iPad"
                        identity.vendorHint == "Windows PC" -> "Windows PC"
                        else -> ""
                    }
                    val vendorMatch = OuiVendorDatabase.lookup(upgradedMac, upgradedHost)
                    val fallbackVendor = if (dev.band.equals("Ethernet", ignoreCase = true)) {
                        "Ethernet Device"
                    } else {
                        "Wi-Fi Device"
                    }
                    val upgradedVendor = when {
                        vendorMatch.vendor != "Unknown Vendor" && vendorMatch.vendor != "Private MAC" -> vendorMatch.vendor
                        jmdnsHit?.vendorHint?.isNotBlank() == true -> jmdnsHit.vendorHint
                        identity.vendorHint.isNotBlank() -> identity.vendorHint
                        vendorMatch.vendor == "Private MAC" -> "Private MAC"
                        dev.vendor != "Unknown Vendor" && dev.vendor != "Wi-Fi Device" && dev.vendor.isNotBlank() -> dev.vendor
                        else -> fallbackVendor
                    }
                    val upgradedCat = when {
                        dev.category != DeviceCategory.UNKNOWN -> dev.category
                        vendorMatch.defaultCategory != DeviceCategory.UNKNOWN -> vendorMatch.defaultCategory
                        jmdnsHit?.categoryHint != null -> jmdnsHit.categoryHint
                        identity.categoryHint != null -> identity.categoryHint
                        else -> DeviceCategory.UNKNOWN
                    }
                    dev.copy(
                        mac = DeviceDeduplicator.normalizeMac(upgradedMac),
                        hostname = upgradedHost,
                        vendor = upgradedVendor,
                        category = upgradedCat
                    )
                }
            }.awaitAll().let { DeviceDeduplicator.deduplicate(it) }
        }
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
        val icmp = runCatching { InetAddress.getByName(ip).isReachable(160) }.getOrDefault(false)
        if (icmp) return true
        return isPortOpen(ip, 80, 100) ||
            isPortOpen(ip, 443, 100) ||
            isPortOpen(ip, 62078, 100) ||
            isPortOpen(ip, 445, 100) ||
            isPortOpen(ip, 8008, 100) ||
            isPortOpen(ip, 8001, 100)
    }

    private data class ArpSnapshot(
        val macByIp: Map<String, String>,
        val reachableIps: Set<String>
    )

    private fun readArpTableBestEffort(): ArpSnapshot {
        val map = mutableMapOf<String, String>()
        val reachable = mutableSetOf<String>()
        runCatching {
            val file = File("/proc/net/arp")
            if (file.exists() && file.canRead()) {
                file.readLines().drop(1).forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val ip = parts[0]
                        val flags = parts[2]
                        val mac = DeviceDeduplicator.normalizeMac(parts[3])
                        // Ignore incomplete/expired ARP rows (flags == 0x0)
                        if (flags != "0x0" && mac != "00:00:00:00:00:00" && mac.length == 17) {
                            map[ip] = mac
                        }
                    }
                }
            }
        }
        if (map.isEmpty()) {
            runCatching {
                val ipBin = listOf("/system/bin/ip", "/sbin/ip").firstOrNull { File(it).canExecute() }
                    ?: return@runCatching
                val proc = ProcessBuilder(ipBin, "neigh", "show").redirectErrorStream(true).start()
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val parts = line.trim().split(Regex("\\s+"))
                        val lladdrIdx = parts.indexOf("lladdr")
                        if (lladdrIdx > 0 && lladdrIdx + 1 < parts.size) {
                            val ip = parts[0]
                            val mac = DeviceDeduplicator.normalizeMac(parts[lladdrIdx + 1])
                            val state = parts.lastOrNull()?.uppercase().orEmpty()
                            if (state == "FAILED" || state == "INCOMPLETE") return@forEach
                            if (mac != "00:00:00:00:00:00" && mac.length == 17) {
                                // Only actively REACHABLE entries are live; DELAY/PROBE/STALE can belong
                                // to a previously disconnected device whose DHCP IP was reassigned.
                                if (state == "REACHABLE") {
                                    map[ip] = mac
                                    reachable += ip
                                }
                            }
                        }
                    }
                }
                proc.destroy()
            }
        }
        return ArpSnapshot(macByIp = map, reachableIps = reachable)
    }

    private fun syntheticMacForIp(ip: String): String {
        val octets = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (octets.size != 4) return "02:A1:00:00:00:01"
        return "02:A1:%02X:%02X:%02X:%02X".format(octets[0], octets[1], octets[2], octets[3])
    }

    companion object {
        fun isSyntheticMac(mac: String): Boolean = mac.uppercase().startsWith("02:A1:")

        /**
         * Returns true only for valid 3-octet RFC1918 private LAN /24 prefixes
         * (`192.168.x`, `10.x.y`, `172.16..31.x`), rejecting blank strings, DDNS hostnames,
         * carrier CGNAT (`100.64.0.0/10`), and public IP ranges.
         */
        fun isPrivateLanSubnetPrefix(prefix: String): Boolean {
            val parts = prefix.trim().split(".")
            if (parts.size != 3) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            val (a, b, _) = octets
            return when {
                a == 192 && b == 168 -> true
                a == 10 -> true
                a == 172 && b in 16..31 -> true
                else -> false
            }
        }
    }
}
