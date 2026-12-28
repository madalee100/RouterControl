/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.network

import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory

/**
 * Canonical device identity & deduplication engine.
 *
 * Prevents a single physical device from appearing multiple times in the Connected Devices
 * list when its DHCP IP address changes, when routers return both stale Offline and active
 * Online entries for the same device, or when Android LAN scanning produces synthetic
 * IP-derived MACs (`02:A1:...`) alongside real hardware MACs.
 */
object DeviceDeduplicator {

    private val GENERIC_DISPLAY_NAMES = setOf(
        "iphone", "ipad", "apple iphone / ipad", "android", "windows pc",
        "network printer", "wi-fi device", "ethernet device", "smart tv",
        "samsung smart tv", "google cast device", "unknown device",
        "unknown vendor", "this phone", "pc", "laptop", "tv", "receiver",
        "router", "esp", "espressif", "tuya"
    )

    private val GENERIC_VENDORS = setOf(
        "", "unknown", "unknown vendor", "wi-fi device", "ethernet device"
    )

    private val GENERIC_BANDS = setOf(
        "", "wi-fi", "lan / wi-fi", "2.4 / 5 ghz"
    )

    fun normalizeMac(raw: String): String =
        raw.trim().replace("-", ":").uppercase()

    fun isValidIp(ip: String): Boolean {
        val trimmed = ip.trim()
        return trimmed.isNotBlank() && trimmed != "0.0.0.0" && trimmed != "255.255.255.255"
    }

    /**
     * Returns the lower 3 hardware octets (`XX:YY:ZZ`) of a real MAC address.
     * Used to recognize WDS / range-extender / repeater MAC-proxy translation where the AP
     * rewrites the first 3 OUI bytes while preserving the client's last 3 bytes.
     */
    fun macSuffix(rawMac: String): String {
        val norm = normalizeMac(rawMac)
        if (OfflineLanScanner.isSyntheticMac(norm)) return ""
        val parts = norm.split(":")
        if (parts.size != 6 || parts.any { it.length != 2 || it.toIntOrNull(16) == null }) return ""
        val suffix = parts.drop(3).joinToString(":")
        if (suffix == "00:00:00" || suffix == "FF:FF:FF") return ""
        return suffix
    }

    /**
     * Returns true if [rawMac] is a real (non-synthetic) locally-administered / randomized Wi-Fi MAC
     * (IEEE 802 bit 1 of the first octet set), such as Android/iOS Private Wi-Fi Addresses generated
     * per SSID when a phone roams between a main router and an access point.
     */
    fun isRandomizedMac(rawMac: String): Boolean {
        val norm = normalizeMac(rawMac)
        if (OfflineLanScanner.isSyntheticMac(norm)) return false
        val firstOctet = norm.substringBefore(':').toIntOrNull(16) ?: return false
        return (firstOctet and 0x02) != 0
    }

    /**
     * Returns true only when [name] is specific enough to identify a single device across an
     * IP change (e.g. `DESKTOP-MADA`, `Mohamed-iPhone`, `Galaxy-S24-Ultra`), excluding generic
     * vendor/category labels (`iPhone`, `Windows PC`, `Wi-Fi Device`, `android-xxxx`).
     */
    fun isSpecificHostname(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.length < 4) return false
        if (!LanNameResolver.isMeaningfulHostname(trimmed)) return false
        if (LanNameResolver.isGenericDhcpPlaceholder(trimmed)) return false
        return trimmed.lowercase() !in GENERIC_DISPLAY_NAMES
    }

    /**
     * Filters passive LAN-sweep discoveries against authoritative router/AP device tables.
     *
     * When the main router or an AP returned real hardware MACs, synthetic-MAC (`02:A1:...`)
     * LAN-sweep entries for IPs not reported as Online by the router are dropped so phantom
     * or disconnected IPs never appear as "MAC: Hidden by Android" / "New" devices.
     * Matching Online IPs are kept solely to enrich hostnames/vendors during deduplication.
     */
    fun filterLanSweepAgainstRouter(
        routerDevices: List<ClientDevice>,
        lanSweepDevices: List<ClientDevice>
    ): List<ClientDevice> {
        if (lanSweepDevices.isEmpty()) return emptyList()
        val hasAuthoritativeRouter = routerDevices.any { !OfflineLanScanner.isSyntheticMac(it.mac) }
        if (!hasAuthoritativeRouter) return lanSweepDevices

        val onlineRouterIps = routerDevices
            .filter { it.isOnline && isValidIp(it.ip) }
            .map { it.ip.trim() }
            .toSet()
        val offlineRouterIps = routerDevices
            .filter { !it.isOnline && isValidIp(it.ip) }
            .map { it.ip.trim() }
            .toSet()
        val offlineRouterMacs = routerDevices
            .filter { !it.isOnline }
            .map { normalizeMac(it.mac) }
            .toSet()

        return lanSweepDevices.filter { dev ->
            val ip = dev.ip.trim()
            val normMac = normalizeMac(dev.mac)
            if (OfflineLanScanner.isSyntheticMac(normMac)) {
                ip in onlineRouterIps
            } else {
                normMac !in offlineRouterMacs && ip !in offlineRouterIps
            }
        }
    }

    /**
     * Deduplicates [devices] in three safe passes for a unified Router + Access Points network:
     * 1. Exact normalized MAC match (collapses same-MAC entries with old & new IPs).
     * 2. Exact valid IP match (collapses synthetic+real MACs, AP MAC-proxy translations, or stale
     *    Offline leases sharing an IP with an active Online device).
     * 3. Roaming identity match across different IPs/MACs: collapses synthetic ghosts, stale Offline
     *    leases, WDS/repeater MAC-proxy pairs (identical last 3 MAC octets), and Private/Randomized
     *    Wi-Fi MAC pairs sharing the same specific device hostname when roaming between Router & AP.
     */
    fun deduplicate(devices: List<ClientDevice>): List<ClientDevice> {
        if (devices.isEmpty()) return emptyList()

        // Pass 1: Deduplicate by normalized MAC address
        val byMac = LinkedHashMap<String, ClientDevice>()
        for (raw in devices) {
            val normalized = raw.copy(
                mac = normalizeMac(raw.mac),
                ip = raw.ip.trim()
            )
            val existing = byMac[normalized.mac]
            byMac[normalized.mac] = if (existing == null) normalized else mergeDevices(existing, normalized)
        }

        // Pass 2: Deduplicate conflicting entries that claim the exact same valid IP
        val afterIpPass = mutableListOf<ClientDevice>()
        val indexByIp = HashMap<String, Int>()
        for (dev in byMac.values) {
            if (!isValidIp(dev.ip)) {
                afterIpPass.add(dev)
                continue
            }
            val existingIdx = indexByIp[dev.ip]
            if (existingIdx == null) {
                indexByIp[dev.ip] = afterIpPass.size
                afterIpPass.add(dev)
            } else {
                val existing = afterIpPass[existingIdx]
                val eitherSynthetic = OfflineLanScanner.isSyntheticMac(existing.mac) ||
                    OfflineLanScanner.isSyntheticMac(dev.mac)
                when {
                    // Synthetic + real (or two synthetics) on the same IP are the same host
                    eitherSynthetic -> {
                        afterIpPass[existingIdx] = mergeDevices(existing, dev)
                    }
                    // One Online + one stale Offline on the same IP: keep the active Online host
                    existing.isOnline != dev.isOnline -> {
                        val online = if (dev.isOnline) dev else existing
                        val offline = if (dev.isOnline) existing else dev
                        val sameIdentity = sharesRoamingIdentity(online, offline)
                        afterIpPass[existingIdx] = if (sameIdentity) {
                            mergeDevices(online, offline)
                        } else {
                            online
                        }
                    }
                    // Both Offline on the same IP: keep the newer/richer entry
                    !existing.isOnline && !dev.isOnline -> {
                        afterIpPass[existingIdx] = if (sharesRoamingIdentity(existing, dev)) {
                            mergeDevices(existing, dev)
                        } else {
                            pickPrimary(existing, dev)
                        }
                    }
                    // Both Online with distinct real MACs on the same IP (bridge/AP proxy/roam case)
                    else -> {
                        if (sharesRoamingIdentity(existing, dev)) {
                            afterIpPass[existingIdx] = mergeDevices(existing, dev)
                        } else {
                            afterIpPass.add(dev)
                        }
                    }
                }
            }
        }

        // Pass 3: Collapse devices that roamed across Router <-> AP or changed IP
        val result = mutableListOf<ClientDevice>()
        for (dev in afterIpPass) {
            val matchIdx = result.indexOfFirst { existing ->
                canCollapseAcrossDifferentIps(existing, dev)
            }
            if (matchIdx >= 0) {
                result[matchIdx] = mergeDevices(result[matchIdx], dev)
            } else {
                result.add(dev)
            }
        }
        return result
    }

    /**
     * Merges two records representing the same physical device, keeping the active/real-MAC
     * entry's IP and status while preserving the best hostname, customName, vendor, and flags.
     */
    fun mergeDevices(a: ClientDevice, b: ClientDevice): ClientDevice {
        val primary = pickPrimary(a, b)
        val secondary = if (primary === a) b else a

        val bestIp = when {
            primary.isOnline && isValidIp(primary.ip) -> primary.ip
            secondary.isOnline && isValidIp(secondary.ip) -> secondary.ip
            isValidIp(primary.ip) -> primary.ip
            else -> secondary.ip
        }

        val mergedSignal = when {
            primary.isOnline && primary.signalDbm != null -> primary.signalDbm
            secondary.isOnline && secondary.signalDbm != null -> secondary.signalDbm
            primary.signalDbm != null && secondary.signalDbm != null -> maxOf(primary.signalDbm, secondary.signalDbm)
            else -> primary.signalDbm ?: secondary.signalDbm
        }

        val mergedApBssid = when {
            primary.isOnline && !secondary.isOnline -> primary.connectedApBssid
            secondary.isOnline && !primary.isOnline -> secondary.connectedApBssid
            else -> primary.connectedApBssid ?: secondary.connectedApBssid
        }

        val mergedIsBlocked = primary.isBlocked || secondary.isBlocked
        val mergedBlockedUntil = when {
            !mergedIsBlocked -> null
            // A permanent block (isBlocked == true, blockedUntilMillis == null) takes priority over a timed pause
            (primary.isBlocked && primary.blockedUntilMillis == null) ||
                (secondary.isBlocked && secondary.blockedUntilMillis == null) -> null
            else -> listOfNotNull(primary.blockedUntilMillis, secondary.blockedUntilMillis).maxOrNull()
        }

        return primary.copy(
            mac = normalizeMac(primary.mac),
            ip = bestIp,
            hostname = pickBestHostname(primary.hostname, secondary.hostname),
            customName = primary.customName.ifBlank { secondary.customName },
            vendor = pickBestVendor(primary.vendor, secondary.vendor),
            category = if (primary.category != DeviceCategory.UNKNOWN) primary.category else secondary.category,
            band = pickBestBand(primary.band, secondary.band),
            signalDbm = mergedSignal,
            connectedApBssid = mergedApBssid,
            downloadMbps = maxOf(primary.downloadMbps, secondary.downloadMbps),
            uploadMbps = maxOf(primary.uploadMbps, secondary.uploadMbps),
            totalConsumedGb = maxOf(primary.totalConsumedGb, secondary.totalConsumedGb),
            isOnline = primary.isOnline || secondary.isOnline,
            isTrusted = primary.isTrusted || secondary.isTrusted,
            isBlocked = mergedIsBlocked,
            parentalGroup = primary.parentalGroup ?: secondary.parentalGroup,
            blockedUntilMillis = mergedBlockedUntil,
            customIcon = primary.customIcon ?: secondary.customIcon,
            lastSeenMillis = maxOf(primary.lastSeenMillis, secondary.lastSeenMillis)
        )
    }

    fun isMacProxyMatch(a: ClientDevice, b: ClientDevice): Boolean {
        val sufA = macSuffix(a.mac)
        if (sufA.isBlank()) return false
        val sufB = macSuffix(b.mac)
        if (sufA != sufB) return false
        return !hasConflictingSpecificIdentity(a, b)
    }

    fun sharesRoamingIdentity(a: ClientDevice, b: ClientDevice): Boolean =
        sharesSpecificIdentity(a, b) || isMacProxyMatch(a, b)

    private fun hasConflictingSpecificIdentity(a: ClientDevice, b: ClientDevice): Boolean {
        val customA = a.customName.trim()
        val customB = b.customName.trim()
        if (customA.isNotBlank() && customB.isNotBlank() && !customA.equals(customB, ignoreCase = true)) {
            return true
        }
        val hostA = a.hostname.trim()
        val hostB = b.hostname.trim()
        if (isSpecificHostname(hostA) && isSpecificHostname(hostB) && !hostA.equals(hostB, ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun canCollapseAcrossDifferentIps(a: ClientDevice, b: ClientDevice): Boolean {
        if (!sharesRoamingIdentity(a, b)) return false
        val eitherSynthetic = OfflineLanScanner.isSyntheticMac(a.mac) ||
            OfflineLanScanner.isSyntheticMac(b.mac)
        if (eitherSynthetic) return true
        // Repeater / WDS MAC-proxy translation: same hardware last-3 octets
        if (isMacProxyMatch(a, b)) return true
        // Stale Offline lease left behind after the device roamed to another node or renewed IP
        if (a.isOnline != b.isOnline) return true
        // Phone using Private/Randomized Wi-Fi MACs actively roaming between different nodes (Main Router <-> AP)
        if (sharesSpecificIdentity(a, b) &&
            (isRandomizedMac(a.mac) || isRandomizedMac(b.mac)) &&
            !a.connectedApBssid.equals(b.connectedApBssid, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun sharesSpecificIdentity(a: ClientDevice, b: ClientDevice): Boolean {
        val customA = a.customName.trim()
        val customB = b.customName.trim()
        if (customA.isNotBlank() && customA.equals(customB, ignoreCase = true)) {
            return true
        }
        val hostA = a.hostname.trim()
        val hostB = b.hostname.trim()
        return isSpecificHostname(hostA) && hostA.equals(hostB, ignoreCase = true)
    }

    private fun pickPrimary(a: ClientDevice, b: ClientDevice): ClientDevice {
        val aReal = !OfflineLanScanner.isSyntheticMac(a.mac)
        val bReal = !OfflineLanScanner.isSyntheticMac(b.mac)
        if (aReal != bReal) return if (aReal) a else b

        if (a.isOnline != b.isOnline) return if (a.isOnline) a else b

        val aValidIp = isValidIp(a.ip)
        val bValidIp = isValidIp(b.ip)
        if (aValidIp != bValidIp) return if (aValidIp) a else b

        if (a.lastSeenMillis != b.lastSeenMillis) {
            return if (a.lastSeenMillis >= b.lastSeenMillis) a else b
        }

        val aScore = richnessScore(a)
        val bScore = richnessScore(b)
        return if (aScore >= bScore) a else b
    }

    private fun richnessScore(d: ClientDevice): Int {
        var score = 0
        if (d.customName.isNotBlank()) score += 4
        if (isSpecificHostname(d.hostname)) score += 3
        else if (LanNameResolver.isMeaningfulHostname(d.hostname)) score += 1
        if (d.vendor.trim().lowercase() !in GENERIC_VENDORS) score += 2
        if (d.category != DeviceCategory.UNKNOWN) score += 1
        if (d.band.trim().lowercase() !in GENERIC_BANDS) score += 1
        return score
    }

    private fun pickBestHostname(primary: String, secondary: String): String = when {
        isSpecificHostname(primary) -> primary
        isSpecificHostname(secondary) -> secondary
        LanNameResolver.isMeaningfulHostname(primary) -> primary
        LanNameResolver.isMeaningfulHostname(secondary) -> secondary
        else -> primary.ifBlank { secondary }
    }

    private fun pickBestVendor(primary: String, secondary: String): String = when {
        primary.trim().lowercase() !in GENERIC_VENDORS -> primary
        secondary.trim().lowercase() !in GENERIC_VENDORS -> secondary
        else -> primary.ifBlank { secondary }
    }

    private fun pickBestBand(primary: String, secondary: String): String = when {
        primary.contains("guest", ignoreCase = true) && primary.count { it == '•' } >= secondary.count { it == '•' } -> primary
        secondary.contains("guest", ignoreCase = true) && secondary.count { it == '•' } >= primary.count { it == '•' } -> secondary
        primary.contains("guest", ignoreCase = true) -> primary
        secondary.contains("guest", ignoreCase = true) -> secondary
        primary.contains('•') && !secondary.contains('•') -> primary
        secondary.contains('•') && !primary.contains('•') -> secondary
        primary.trim().lowercase() !in GENERIC_BANDS -> primary
        secondary.trim().lowercase() !in GENERIC_BANDS -> secondary
        else -> primary.ifBlank { secondary }
    }
}
