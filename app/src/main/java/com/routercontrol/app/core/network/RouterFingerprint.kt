/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.network

import android.annotation.SuppressLint
import com.routercontrol.app.data.drivers.RouterDriverRegistry
import com.routercontrol.app.data.drivers.RouterHttpClientFactory
import com.routercontrol.app.domain.model.IgnoredNetworkEntry
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterFingerprint
import com.routercontrol.app.domain.model.RouterProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Collects a local, unauthenticated hardware fingerprint of the connected LAN router.
 *
 * Works without root on Android 8–15 and NEVER sends router credentials:
 * - Wi-Fi BSSID + SSID + Gateway IP + Subnet via [GatewayDiscovery]
 * - Router TLS leaf certificate SHA-256 (for HTTPS gateways such as Huawei ONT 192.168.100.1)
 * - Router UPnP/SSDP USN UUID (unicast UDP 1900 to gateway IP)
 * - Opportunistic Gateway LAN MAC from `/proc/net/arp` (Android 8–9)
 */
class RouterFingerprintCollector(
    private val gatewayDiscovery: GatewayDiscovery,
    private val driverRegistry: RouterDriverRegistry
) {

    suspend fun collect(
        gateway: DiscoveredGateway? = null,
        probeDriverBrand: Boolean = false
    ): RouterFingerprint = withContext(Dispatchers.IO) {
        val gw = gateway ?: gatewayDiscovery.discover()
        if (!gw.isOnWifi || gw.gatewayIp.isBlank()) {
            return@withContext RouterFingerprint(isOnWifi = false)
        }

        val normBssid = PlaceMatchEngine.normalizeMac(gw.bssid)
        val cleanSsid = gw.ssid.trim()
        val gatewayIp = gw.gatewayIp.trim()

        // Skip active network probes on known mobile hotspots or non-LAN gateways
        if (PlaceMatchEngine.isHotspotOrNonManageable(gatewayIp, cleanSsid, gw.isOnWifi)) {
            return@withContext RouterFingerprint(
                gatewayIp = gatewayIp,
                subnetPrefix = gw.subnetPrefix,
                ssid = cleanSsid,
                bssid = normBssid,
                isOnWifi = true
            )
        }

        coroutineScope {
            val tlsDeferred = async { probeLocalGatewayTlsCertSha256(gatewayIp) }
            val ssdpDeferred = async { probeGatewaySsdpUuid(gatewayIp) }
            val arpDeferred = async { readGatewayArpMac(gatewayIp) }
            val driverDeferred = async {
                if (probeDriverBrand) {
                    runCatching { driverRegistry.autoDetect(gatewayIp, preferredUseHttps = false) }.getOrNull()
                } else {
                    null
                }
            }

            val detected = driverDeferred.await()
            RouterFingerprint(
                gatewayIp = gatewayIp,
                subnetPrefix = gw.subnetPrefix,
                ssid = cleanSsid,
                bssid = normBssid,
                gatewayMac = arpDeferred.await(),
                tlsCertSha256 = tlsDeferred.await(),
                ssdpUuid = ssdpDeferred.await(),
                isOnWifi = true,
                detectedDriver = detected?.driver?.type ?: RouterDriverType.AUTO,
                detectedUseHttps = detected?.useHttps ?: false
            )
        }
    }

    /**
     * Performs a read-only TLS handshake to port 443 of a private-LAN gateway to hash its
     * leaf certificate. Never sends HTTP requests or credentials.
     */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private fun probeLocalGatewayTlsCertSha256(gatewayIp: String): String {
        if (!RouterHttpClientFactory.isPrivateLanHost(gatewayIp)) return ""
        return runCatching {
            val trustAnyLocal = arrayOf<TrustManager>(
                object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                }
            )
            val ctx = SSLContext.getInstance("TLS").apply {
                init(null, trustAnyLocal, SecureRandom())
            }
            (ctx.socketFactory.createSocket() as SSLSocket).use { socket ->
                socket.connect(InetSocketAddress(gatewayIp, 443), 1_200)
                socket.soTimeout = 1_200
                socket.startHandshake()
                val leaf = socket.session.peerCertificates.firstOrNull() ?: return@runCatching ""
                val digest = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                digest.joinToString("") { "%02x".format(Locale.US, it) }
            }
        }.getOrDefault("")
    }

    /**
     * Sends a single unicast SSDP M-SEARCH directly to the gateway IP to read its stable
     * UPnP device UUID (survives roaming across secondary Access Points).
     */
    private fun probeGatewaySsdpUuid(gatewayIp: String): String {
        if (!RouterHttpClientFactory.isPrivateLanHost(gatewayIp)) return ""
        return runCatching {
            val query = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 1\r\n" +
                    "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)
            val target = InetAddress.getByName(gatewayIp)
            DatagramSocket().use { socket ->
                socket.soTimeout = 650
                socket.send(DatagramPacket(query, query.size, target, 1900))
                val buf = ByteArray(2048)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                PlaceMatchEngine.extractSsdpUuid(text)
            }
        }.getOrDefault("")
    }

    private fun readGatewayArpMac(gatewayIp: String): String = runCatching {
        val arp = File("/proc/net/arp")
        if (!arp.canRead()) return@runCatching ""
        arp.useLines { lines ->
            lines.drop(1).firstNotNullOfOrNull { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size >= 4 && parts[0] == gatewayIp) {
                    PlaceMatchEngine.normalizeMac(parts[3]).takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }.orEmpty()
        }
    }.getOrDefault("")
}

sealed class PlaceMatchOutcome {
    /** Mobile data, phone hotspot, or no manageable LAN gateway. */
    data object NotApplicable : PlaceMatchOutcome()

    /** Matches the currently active Place. [shouldLearnSignals] is true when new AP/cert info can be merged. */
    data class MatchedActive(val shouldLearnSignals: Boolean) : PlaceMatchOutcome()

    /** Matches a DIFFERENT saved Place — prompt the user before switching. */
    data class MatchedOther(val profile: RouterProfile) : PlaceMatchOutcome()

    /** Matches a network the user explicitly chose to ignore (e.g. café / office). */
    data class Ignored(val entry: IgnoredNetworkEntry) : PlaceMatchOutcome()

    /** Unknown router — NEVER send saved credentials; prompt the user. */
    data object NewRouter : PlaceMatchOutcome()
}

/**
 * Pure-Kotlin, deterministic fingerprint scorer that identifies whether the current LAN
 * matches the active Place, another saved Place, an ignored network, or a brand-new router.
 */
object PlaceMatchEngine {

    private val MAC_REGEX = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
    private val INVALID_MACS = setOf("00:00:00:00:00:00", "02:00:00:00:00:00", "FF:FF:FF:FF:FF:FF")
    private val HOTSPOT_GATEWAYS = setOf(
        "192.168.43.1",   // Android mobile hotspot
        "172.20.10.1",    // iOS Personal Hotspot
        "192.168.49.1",   // Wi-Fi Direct / P2P group
        "192.168.42.129"  // Android USB tethering
    )
    private val GENERIC_SSIDS = setOf("", "wi-fi network", "<unknown ssid>", "unknown ssid")

    fun normalizeMac(raw: String?): String {
        val cleaned = raw.orEmpty().trim().replace('-', ':').uppercase(Locale.US)
        if (!MAC_REGEX.matches(cleaned) || cleaned in INVALID_MACS) return ""
        return cleaned
    }

    /** First 5 octets (`AA:BB:CC:DD:EE`) used to recognize 2.4 GHz & 5 GHz radios on the same device. */
    fun fiveOctetPrefix(mac: String): String {
        val norm = normalizeMac(mac)
        if (norm.isBlank()) return ""
        // Do not group locally-administered / randomized MACs by prefix
        val firstByte = norm.substring(0, 2).toIntOrNull(16) ?: return ""
        if ((firstByte and 0x02) != 0) return ""
        return norm.substring(0, 14)
    }

    fun isGenericSsid(ssid: String?): Boolean =
        ssid.orEmpty().trim().lowercase(Locale.US) in GENERIC_SSIDS

    fun isHotspotOrNonManageable(gatewayIp: String, ssid: String, isOnWifi: Boolean): Boolean {
        if (!isOnWifi) return true
        val gw = gatewayIp.trim()
        if (gw.isBlank() || gw in HOTSPOT_GATEWAYS) return true
        if (!RouterHttpClientFactory.isPrivateLanHost(gw)) return true
        val lowerSsid = ssid.trim().lowercase(Locale.US)
        if (lowerSsid.contains("iphone") && gw.startsWith("172.20.10.")) return true
        return false
    }

    fun extractSsdpUuid(ssdpResponse: String): String {
        if (ssdpResponse.isBlank()) return ""
        val match = Regex("""uuid:([A-Za-z0-9\-]+)""", RegexOption.IGNORE_CASE).find(ssdpResponse)
        return match?.groupValues?.getOrNull(1)?.lowercase(Locale.US).orEmpty()
    }

    fun evaluate(
        fingerprint: RouterFingerprint,
        activeProfile: RouterProfile,
        allProfiles: List<RouterProfile>,
        knownBssidsByProfileId: Map<Long, Set<String>> = emptyMap(),
        ignoredNetworks: List<IgnoredNetworkEntry> = emptyList()
    ): PlaceMatchOutcome {
        if (isHotspotOrNonManageable(fingerprint.gatewayIp, fingerprint.ssid, fingerprint.isOnWifi)) {
            return PlaceMatchOutcome.NotApplicable
        }

        val candidates = if (allProfiles.any { it.id == activeProfile.id }) {
            allProfiles
        } else {
            listOf(activeProfile) + allProfiles
        }

        // 1. Score every saved Place
        var bestProfile: RouterProfile? = null
        var bestScore = Int.MIN_VALUE
        for (profile in candidates) {
            val extraBssids = knownBssidsByProfileId[profile.id].orEmpty()
            val score = scoreProfile(fingerprint, profile, extraBssids)
            if (score > bestScore || (score == bestScore && profile.id == activeProfile.id)) {
                bestScore = score
                bestProfile = profile
            }
        }

        if (bestProfile != null && bestScore >= MATCH_THRESHOLD) {
            return if (bestProfile.id == activeProfile.id) {
                val extraBssids = knownBssidsByProfileId[bestProfile.id].orEmpty()
                PlaceMatchOutcome.MatchedActive(shouldLearnSignals = hasNewSignalsToLearn(fingerprint, bestProfile, extraBssids))
            } else {
                PlaceMatchOutcome.MatchedOther(bestProfile)
            }
        }

        // 2. Check ignored networks (café, office, friend's Wi-Fi)
        val ignoredMatch = ignoredNetworks.firstOrNull { matchesIgnored(fingerprint, it) }
        if (ignoredMatch != null) {
            return PlaceMatchOutcome.Ignored(ignoredMatch)
        }

        // 3. No saved Place and not ignored -> brand-new router!
        return PlaceMatchOutcome.NewRouter
    }

    private const val MATCH_THRESHOLD = 60

    internal fun scoreProfile(
        fp: RouterFingerprint,
        profile: RouterProfile,
        extraProfileBssids: Set<String>
    ): Int {
        // Hard identity conflict checks: if BOTH sides have a strong hardware ID and they disagree,
        // this is definitely a different router (even if gateway IP & SSID match).
        if (fp.tlsCertSha256.isNotBlank() && profile.tlsCertSha256.isNotBlank() &&
            !fp.tlsCertSha256.equals(profile.tlsCertSha256, ignoreCase = true)
        ) {
            return -200
        }
        if (fp.ssdpUuid.isNotBlank() && profile.ssdpUuid.isNotBlank() &&
            !fp.ssdpUuid.equals(profile.ssdpUuid, ignoreCase = true)
        ) {
            return -200
        }
        val fpGwMac = normalizeMac(fp.gatewayMac)
        val profGwMac = normalizeMac(profile.gatewayMac)
        if (fpGwMac.isNotBlank() && profGwMac.isNotBlank() && fpGwMac != profGwMac) {
            return -200
        }

        var score = 0
        var hasStrongMatch = false

        // Strong router-level hardware identities (survive roaming across Access Points)
        if (fp.tlsCertSha256.isNotBlank() && profile.tlsCertSha256.isNotBlank() &&
            fp.tlsCertSha256.equals(profile.tlsCertSha256, ignoreCase = true)
        ) {
            score += 120
            hasStrongMatch = true
        }
        if (fp.ssdpUuid.isNotBlank() && profile.ssdpUuid.isNotBlank() &&
            fp.ssdpUuid.equals(profile.ssdpUuid, ignoreCase = true)
        ) {
            score += 110
            hasStrongMatch = true
        }
        if (fpGwMac.isNotBlank() && profGwMac.isNotBlank() && fpGwMac == profGwMac) {
            score += 110
            hasStrongMatch = true
        }

        val allKnownBssids = (profile.knownBssids + extraProfileBssids)
            .map { normalizeMac(it) }
            .filter { it.isNotBlank() }
            .toSet()

        val fpBssid = normalizeMac(fp.bssid)
        val sameGateway = fp.gatewayIp.isNotBlank() && fp.gatewayIp.equals(profile.gatewayIp, ignoreCase = true)

        if (fpBssid.isNotBlank() && allKnownBssids.isNotEmpty()) {
            if (fpBssid in allKnownBssids) {
                score += 85
                hasStrongMatch = true
            } else {
                val fpPrefix = fiveOctetPrefix(fpBssid)
                if (fpPrefix.isNotBlank() && sameGateway &&
                    allKnownBssids.any { fiveOctetPrefix(it) == fpPrefix }
                ) {
                    // Dual-band radio on the same physical router/AP (e.g., 2.4 GHz <-> 5 GHz)
                    score += 70
                    hasStrongMatch = true
                }
            }
        }

        // Supporting signals (never sufficient on their own once a hardware fingerprint exists)
        val knownSsids = (profile.knownSsids + profile.wifiSsid)
            .map { it.trim() }
            .filter { !isGenericSsid(it) }
            .toSet()
        val ssidMatches = !isGenericSsid(fp.ssid) &&
            knownSsids.any { it.equals(fp.ssid.trim(), ignoreCase = true) }

        if (sameGateway) score += 20
        if (ssidMatches) score += 20

        // Legacy upgrade grace: an existing profile migrated from v2.0.x has NO hardware fingerprint yet.
        // Match it once if its gateway matches and SSID either matches or wasn't stored/readable,
        // so we seamlessly learn its real fingerprint after login instead of triggering a false alarm.
        val profileHasAnyHardwareId = profile.hasHardwareFingerprint || allKnownBssids.isNotEmpty()
        if (!profileHasAnyHardwareId && sameGateway) {
            val ssidCompatible = knownSsids.isEmpty() || isGenericSsid(fp.ssid) || ssidMatches
            if (ssidCompatible) {
                return 65
            }
        }

        return if (hasStrongMatch) score else score.coerceAtMost(40)
    }

    internal fun matchesIgnored(fp: RouterFingerprint, entry: IgnoredNetworkEntry): Boolean {
        if (fp.tlsCertSha256.isNotBlank() && entry.tlsCertSha256.isNotBlank() &&
            fp.tlsCertSha256.equals(entry.tlsCertSha256, ignoreCase = true)
        ) {
            return true
        }
        if (fp.ssdpUuid.isNotBlank() && entry.ssdpUuid.isNotBlank() &&
            fp.ssdpUuid.equals(entry.ssdpUuid, ignoreCase = true)
        ) {
            return true
        }
        val fpBssid = normalizeMac(fp.bssid)
        val entryBssid = normalizeMac(entry.bssid)
        if (fpBssid.isNotBlank() && entryBssid.isNotBlank() && fpBssid == entryBssid) {
            return true
        }
        val fpGwMac = normalizeMac(fp.gatewayMac)
        val entryGwMac = normalizeMac(entry.gatewayMac)
        if (fpGwMac.isNotBlank() && entryGwMac.isNotBlank() && fpGwMac == entryGwMac) {
            return true
        }
        if (!isGenericSsid(fp.ssid) && !isGenericSsid(entry.ssid) &&
            fp.ssid.equals(entry.ssid, ignoreCase = true) &&
            fp.gatewayIp.equals(entry.gatewayIp, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun hasNewSignalsToLearn(
        fp: RouterFingerprint,
        profile: RouterProfile,
        extraBssids: Set<String>
    ): Boolean {
        if (fp.tlsCertSha256.isNotBlank() && profile.tlsCertSha256.isBlank()) return true
        if (fp.ssdpUuid.isNotBlank() && profile.ssdpUuid.isBlank()) return true
        val fpGwMac = normalizeMac(fp.gatewayMac)
        if (fpGwMac.isNotBlank() && normalizeMac(profile.gatewayMac).isBlank()) return true
        val fpBssid = normalizeMac(fp.bssid)
        if (fpBssid.isNotBlank()) {
            val existing = (profile.knownBssids + extraBssids).map { normalizeMac(it) }.toSet()
            if (fpBssid !in existing) return true
        }
        if (!isGenericSsid(fp.ssid)) {
            val existingSsids = (profile.knownSsids + profile.wifiSsid).map { it.lowercase(Locale.US) }.toSet()
            if (fp.ssid.trim().lowercase(Locale.US) !in existingSsids) return true
        }
        return false
    }

    /** Merges newly observed hardware signals into an existing [RouterProfile] (e.g., new AP BSSID). */
    fun mergeFingerprintIntoProfile(
        profile: RouterProfile,
        fp: RouterFingerprint,
        nowMillis: Long = System.currentTimeMillis()
    ): RouterProfile {
        val normBssid = normalizeMac(fp.bssid)
        val updatedBssids = (profile.knownBssids + listOfNotNull(normBssid.takeIf { it.isNotBlank() }))
            .map { normalizeMac(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .takeLast(24)

        val cleanSsid = fp.ssid.trim().takeIf { !isGenericSsid(it) }
        val updatedSsids = (profile.knownSsids + listOfNotNull(profile.wifiSsid.takeIf { !isGenericSsid(it) }, cleanSsid))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .takeLast(12)

        return profile.copy(
            wifiSsid = cleanSsid ?: profile.wifiSsid,
            tlsCertSha256 = fp.tlsCertSha256.ifBlank { profile.tlsCertSha256 },
            ssdpUuid = fp.ssdpUuid.ifBlank { profile.ssdpUuid },
            gatewayMac = normalizeMac(fp.gatewayMac).ifBlank { profile.gatewayMac },
            knownBssids = updatedBssids,
            knownSsids = updatedSsids,
            subnetPrefix = fp.subnetPrefix.ifBlank { profile.subnetPrefix },
            lastSeenMillis = nowMillis
        )
    }
}
