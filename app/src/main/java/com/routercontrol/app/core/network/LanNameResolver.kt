/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.network

import android.content.Context
import android.net.wifi.WifiManager
import com.routercontrol.app.domain.model.DeviceCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceListener

data class ResolvedLanIdentity(
    val hostname: String = "",
    val realMac: String? = null,
    val vendorHint: String = "",
    val categoryHint: DeviceCategory? = null
)

/**
 * 100% Offline Multi-Protocol LAN Name & Hardware Identity Resolver.
 * Works on Android 10–15 even when /proc/net/arp is restricted by SELinux:
 *  1. Unicast mDNS reverse PTR query (UDP 5353) — discovers iPhone, iPad, Mac, Android, Smart TV, PC .local names
 *  2. NetBIOS NBNS Node Status (UDP 137) — discovers Windows PC/Laptop/Xbox/Samba hostnames AND real MAC address
 *  3. SSDP / UPnP M-SEARCH (UDP 1900) — discovers Smart TVs, Consoles, Routers, APs, Printers friendly names
 *  4. Local Smart Device HTTP/Port Fingerprinting (Samsung TV :8001, Chromecast :8008, Apple lockdownd :62078, SMB :445, Printer :9100/:631, Web UI :80)
 */
object LanNameResolver {

    /**
     * Multicast Bonjour / mDNS service discovery using JmDNS.
     * Accurately identifies iPhones, iPads, Macs, Android phones, Smart TVs,
     * Chromecasts, Printers, Windows SMB shares, HomeKit accessories, and IoT hubs.
     */
    suspend fun discoverJmdnsDevices(
        localIp: String,
        context: Context? = null,
        listenWindowMs: Long = 1400L
    ): Map<String, ResolvedLanIdentity> = withContext(Dispatchers.IO) {
        if (localIp.isBlank() || localIp == "0.0.0.0") return@withContext emptyMap()
        val found = ConcurrentHashMap<String, ResolvedLanIdentity>()
        val wifiMgr = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifiMgr?.createMulticastLock("rc_jmdns_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        var jmdns: JmDNS? = null
        try {
            val addr = InetAddress.getByName(localIp)
            jmdns = runCatching { JmDNS.create(addr, "RouterControl") }.getOrNull() ?: return@withContext emptyMap()

            val serviceTypes = listOf(
                "_airplay._tcp.local." to DeviceCategory.SMART_TV,
                "_googlecast._tcp.local." to DeviceCategory.STREAMING_BOX,
                "_companion-link._tcp.local." to DeviceCategory.PHONE,
                "_device-info._tcp.local." to null,
                "_printer._tcp.local." to DeviceCategory.PRINTER,
                "_ipp._tcp.local." to DeviceCategory.PRINTER,
                "_smb._tcp.local." to DeviceCategory.LAPTOP,
                "_hap._tcp.local." to DeviceCategory.IOT,
                "_spotify-connect._tcp.local." to null,
                "_http._tcp.local." to null
            )

            serviceTypes.forEach { (svcType, defaultCat) ->
                val listener = object : ServiceListener {
                    override fun serviceAdded(event: ServiceEvent) {
                        runCatching { jmdns.requestServiceInfo(event.type, event.name, 600) }
                    }

                    override fun serviceRemoved(event: ServiceEvent) {}

                    override fun serviceResolved(event: ServiceEvent) {
                        val info = event.info ?: return
                        val ip = info.inet4Addresses.firstOrNull()?.hostAddress ?: return
                        val friendlyFromTxt = listOfNotNull(
                            info.getPropertyString("fn"),
                            info.getPropertyString("n"),
                            info.getPropertyString("md"),
                            info.getPropertyString("model")
                        ).firstOrNull { isMeaningfulHostname(it) }.orEmpty()
                        val rawName = friendlyFromTxt
                            .ifBlank { info.name.orEmpty() }
                            .ifBlank { info.server?.removeSuffix(".")?.removeSuffix(".local").orEmpty() }
                            .trim()
                        if (!isMeaningfulHostname(rawName)) return

                        val vendorHint = listOfNotNull(
                            info.getPropertyString("manufacturer"),
                            info.getPropertyString("vendor"),
                            info.getPropertyString("model")
                        ).firstOrNull { it.isNotBlank() }.orEmpty().ifBlank {
                            when {
                                svcType.contains("airplay") || svcType.contains("companion-link") -> "Apple"
                                svcType.contains("googlecast") -> "Google Chromecast"
                                svcType.contains("smb") -> "Windows / Samba PC"
                                else -> ""
                            }
                        }

                        val macProp = listOfNotNull(
                            info.getPropertyString("deviceid"),
                            info.getPropertyString("mac"),
                            info.getPropertyString("id")
                        ).firstOrNull { MAC_ADDR_REGEX.matches(it.trim()) }
                            ?.let { DeviceDeduplicator.normalizeMac(it) }

                        val prev = found[ip]
                        // Prefer entries with a cleaner friendly name or hardware MAC
                        if (prev == null || (prev.realMac == null && macProp != null) ||
                            (isGenericDhcpPlaceholder(prev.hostname) && !isGenericDhcpPlaceholder(rawName))
                        ) {
                            found[ip] = ResolvedLanIdentity(
                                hostname = rawName.take(48),
                                realMac = macProp ?: prev?.realMac,
                                vendorHint = vendorHint.ifBlank { prev?.vendorHint.orEmpty() },
                                categoryHint = defaultCat ?: prev?.categoryHint
                            )
                        }
                    }
                }
                runCatching { jmdns.addServiceListener(svcType, listener) }
            }

            delay(listenWindowMs)
        } finally {
            runCatching { jmdns?.close() }
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
        found.toMap()
    }

    /**
     * Performs a quick LAN-wide SSDP M-SEARCH (100% offline multicast) to harvest
     * friendly names and vendors of Smart TVs, Consoles, Routers, APs, and Media devices.
     */
    suspend fun discoverSsdpDevices(listenWindowMs: Long = 750L): Map<String, ResolvedLanIdentity> =
        withContext(Dispatchers.IO) {
            val locationByIp = mutableMapOf<String, String>()
            runCatching {
                DatagramSocket().use { socket ->
                    socket.soTimeout = 250
                    val query = (
                        "M-SEARCH * HTTP/1.1\r\n" +
                            "HOST: 239.255.255.250:1900\r\n" +
                            "MAN: \"ssdp:discover\"\r\n" +
                            "MX: 1\r\n" +
                            "ST: ssdp:all\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                    val group = InetAddress.getByName("239.255.255.250")
                    socket.send(DatagramPacket(query, query.size, group, 1900))

                    val buf = ByteArray(2048)
                    val deadline = System.currentTimeMillis() + listenWindowMs
                    while (System.currentTimeMillis() < deadline) {
                        val packet = DatagramPacket(buf, buf.size)
                        val received = runCatching {
                            socket.receive(packet)
                            true
                        }.getOrDefault(false)
                        if (!received) continue
                        val senderIp = packet.address?.hostAddress ?: continue
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val loc = Regex("""(?im)^LOCATION:\s*(https?://\S+)""")
                            .find(text)?.groupValues?.getOrNull(1)?.trim()
                        if (!loc.isNullOrBlank() && senderIp !in locationByIp) {
                            locationByIp[senderIp] = loc
                        }
                    }
                }
            }

            if (locationByIp.isEmpty()) return@withContext emptyMap()

            coroutineScope {
                locationByIp.entries.map { (ip, locUrl) ->
                    async {
                        val parsed = fetchLocalText(locUrl, timeoutMs = 450)?.let { parseSsdpXml(it) }
                        if (parsed != null && parsed.hostname.isNotBlank()) ip to parsed else null
                    }
                }.awaitAll().filterNotNull().toMap()
            }
        }

    /**
     * Resolves a single live LAN IP's real hostname, MAC (when available via NBNS/TV/Cast),
     * vendor hint, and device category using purely local offline protocols.
     */
    suspend fun resolveHost(
        ip: String,
        ssdpHit: ResolvedLanIdentity? = null
    ): ResolvedLanIdentity = withContext(Dispatchers.IO) {
        coroutineScope {
            val mdnsDeferred = async { queryUnicastMdnsPtr(ip, timeoutMs = 350) }
            val nbnsDeferred = async { queryNetBiosNodeStatus(ip, timeoutMs = 350) }
            val smartProbeDeferred = async { probeSmartPortsAndHttp(ip) }
            val rdnsDeferred = async {
                runCatching {
                    val name = InetAddress.getByName(ip).canonicalHostName
                    if (name == ip || name.isBlank()) "" else name.removeSuffix(".local").removeSuffix(".lan")
                }.getOrDefault("")
            }

            val mdnsName = mdnsDeferred.await()
            val nbns = nbnsDeferred.await()
            val smart = smartProbeDeferred.await()
            val rdnsName = rdnsDeferred.await()

            val bestName = listOfNotNull(
                ssdpHit?.hostname?.takeIf { it.isNotBlank() },
                smart?.hostname?.takeIf { it.isNotBlank() },
                mdnsName.takeIf { it.isNotBlank() },
                nbns?.hostname?.takeIf { it.isNotBlank() },
                rdnsName.takeIf { it.isNotBlank() }
            ).firstOrNull().orEmpty()

            val bestMac = smart?.realMac ?: nbns?.realMac ?: ssdpHit?.realMac
            val bestVendor = listOfNotNull(
                ssdpHit?.vendorHint?.takeIf { it.isNotBlank() },
                smart?.vendorHint?.takeIf { it.isNotBlank() },
                nbns?.vendorHint?.takeIf { it.isNotBlank() }
            ).firstOrNull().orEmpty()
            val bestCategory = smart?.categoryHint ?: ssdpHit?.categoryHint ?: nbns?.categoryHint

            ResolvedLanIdentity(
                hostname = bestName,
                realMac = bestMac,
                vendorHint = bestVendor,
                categoryHint = bestCategory
            )
        }
    }

    /**
     * Sends a unicast mDNS PTR query (`<d>.<c>.<b>.<a>.in-addr.arpa`) directly to UDP 5353.
     * Supported by iOS, macOS, Android, Windows 10/11, Linux/Avahi, Smart TVs, and Printers.
     */
    fun queryUnicastMdnsPtr(ip: String, timeoutMs: Int = 350): String {
        val query = buildReversePtrDnsQuery(ip) ?: return ""
        return runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val addr = InetAddress.getByName(ip)
                socket.send(DatagramPacket(query, query.size, addr, 5353))
                val buf = ByteArray(1024)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                parsePtrResponseHostname(resp.data, resp.length)
            }
        }.getOrDefault("")
    }

    /**
     * Sends a NetBIOS NBNS Node Status Request to UDP 137.
     * Returns both the device's NetBIOS hostname AND real 6-byte hardware MAC address.
     */
    fun queryNetBiosNodeStatus(ip: String, timeoutMs: Int = 350): ResolvedLanIdentity? {
        return runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val req = buildNbnsNodeStatusRequest()
                val addr = InetAddress.getByName(ip)
                socket.send(DatagramPacket(req, req.size, addr, 137))
                val buf = ByteArray(1024)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                parseNbnsNodeStatusResponse(resp.data, resp.length)
            }
        }.getOrNull()
    }

    private fun probeSmartPortsAndHttp(ip: String): ResolvedLanIdentity? {
        // 1. Samsung Smart TV API (:8001)
        if (isTcpOpen(ip, 8001, 140)) {
            val json = fetchLocalText("http://$ip:8001/api/v2/", 350)
            if (!json.isNullOrBlank()) {
                val parsed = parseSamsungTvInfo(json)
                if (parsed != null) return parsed
            }
            return ResolvedLanIdentity(hostname = "Samsung Smart TV", vendorHint = "Samsung Smart TV", categoryHint = DeviceCategory.SMART_TV)
        }

        // 2. Chromecast / Google TV / Android TV (:8008)
        if (isTcpOpen(ip, 8008, 140)) {
            val json = fetchLocalText("http://$ip:8008/setup/eureka_info", 350)
            if (!json.isNullOrBlank()) {
                val parsed = parseChromecastInfo(json)
                if (parsed != null) return parsed
            }
            return ResolvedLanIdentity(hostname = "Google Cast / Smart TV", vendorHint = "Google Chromecast", categoryHint = DeviceCategory.STREAMING_BOX)
        }

        // 3. Apple iPhone / iPad lockdownd (:62078)
        if (isTcpOpen(ip, 62078, 140)) {
            return ResolvedLanIdentity(hostname = "", vendorHint = "Apple", categoryHint = DeviceCategory.PHONE)
        }

        // 4. Network Printer (:9100 or :631)
        if (isTcpOpen(ip, 9100, 120) || isTcpOpen(ip, 631, 120)) {
            val title = fetchHttpTitle(ip, 80)
            return ResolvedLanIdentity(
                hostname = title.ifBlank { "Network Printer" },
                vendorHint = "Printer",
                categoryHint = DeviceCategory.PRINTER
            )
        }

        // 5. LG webOS Smart TV (:3000 / :3001)
        if (isTcpOpen(ip, 3000, 110) || isTcpOpen(ip, 3001, 110)) {
            return ResolvedLanIdentity(hostname = "LG webOS Smart TV", vendorHint = "LG Electronics", categoryHint = DeviceCategory.SMART_TV)
        }

        // 6. Roku Streaming Device (:8060)
        if (isTcpOpen(ip, 8060, 120)) {
            val xml = fetchLocalText("http://$ip:8060/query/device-info", 320)
            if (!xml.isNullOrBlank()) {
                val model = extractXmlTag(xml, "model-name").ifBlank { extractXmlTag(xml, "friendly-device-name") }
                if (model.isNotBlank()) {
                    return ResolvedLanIdentity(hostname = model, vendorHint = "Roku", categoryHint = DeviceCategory.STREAMING_BOX)
                }
            }
            return ResolvedLanIdentity(hostname = "Roku Player", vendorHint = "Roku", categoryHint = DeviceCategory.STREAMING_BOX)
        }

        // 7. Sony PlayStation Remote Play (:9295)
        if (isTcpOpen(ip, 9295, 110)) {
            return ResolvedLanIdentity(hostname = "Sony PlayStation", vendorHint = "Sony PlayStation", categoryHint = DeviceCategory.CONSOLE)
        }

        // 8. IP Camera / RTSP Stream (:554)
        if (isTcpOpen(ip, 554, 110)) {
            val title = fetchHttpTitle(ip, 80)
            return ResolvedLanIdentity(
                hostname = title.ifBlank { "IP Camera" },
                vendorHint = "Camera / IoT",
                categoryHint = DeviceCategory.IOT
            )
        }

        // 9. Windows PC / SMB (:445 or :3389)
        if (isTcpOpen(ip, 445, 120) || isTcpOpen(ip, 3389, 120)) {
            return ResolvedLanIdentity(hostname = "", vendorHint = "Windows PC", categoryHint = DeviceCategory.LAPTOP)
        }

        // 10. Local Web Interface (:80) — APs, Cameras, IoT, Routers
        if (isTcpOpen(ip, 80, 120)) {
            val title = fetchHttpTitle(ip, 80)
            if (title.isNotBlank()) {
                return ResolvedLanIdentity(hostname = title)
            }
        }
        return null
    }

    private fun isTcpOpen(ip: String, port: Int, timeoutMs: Int): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        }
    }.getOrDefault(false)

    private fun fetchHttpTitle(ip: String, port: Int): String {
        val html = fetchLocalText("http://$ip:$port/", 300) ?: return ""
        val raw = Regex("""(?is)<title[^>]*>(.*?)</title>""").find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val cleaned = raw.replace(Regex("""\s+"""), " ").take(42)
        val lower = cleaned.lowercase()
        if (cleaned.isBlank() || lower in setOf("index", "login", "home", "welcome", "404 not found", "403 forbidden", "401 unauthorized", "error", "document")) {
            return ""
        }
        return cleaned
    }

    private fun fetchLocalText(urlStr: String, timeoutMs: Int): String? = runCatching {
        val url = URL(urlStr)
        val host = url.host
        if (!isPrivateIpv4(host)) return@runCatching null
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(8192)
                val n = reader.read(buf)
                if (n > 0) String(buf, 0, n) else ""
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun isPrivateIpv4(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val parts = host.split(".")
        if (parts.size != 4) return false
        val o = parts.map { it.toIntOrNull() ?: return false }
        if (o.any { it !in 0..255 }) return false
        return o[0] == 10 || (o[0] == 192 && o[1] == 168) || (o[0] == 172 && o[1] in 16..31)
    }

    // =========================================================================
    // Pure Protocol Builders & Parsers (Unit-Testable)
    // =========================================================================

    fun buildReversePtrDnsQuery(ipv4: String): ByteArray? {
        val octets = ipv4.trim().split(".")
        if (octets.size != 4 || octets.any { it.toIntOrNull() !in 0..255 }) return null
        val labels = listOf(octets[3], octets[2], octets[1], octets[0], "in-addr", "arpa")
        val out = ByteArrayOutputStream()
        // DNS Header: ID=0x0000, Flags=0x0000, QDCOUNT=1, AN/NS/AR=0
        out.write(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        for (label in labels) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00) // root terminator
        // QTYPE = PTR (0x000C), QCLASS = IN + unicast-response bit (0x8001)
        out.write(byteArrayOf(0x00, 0x0C, 0x80.toByte(), 0x01))
        return out.toByteArray()
    }

    fun parsePtrResponseHostname(packet: ByteArray, length: Int): String {
        if (length < 12) return ""
        val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
        val anCount = ((packet[6].toInt() and 0xFF) shl 8) or (packet[7].toInt() and 0xFF)
        if (anCount <= 0) return ""

        var offset = 12
        repeat(qdCount) {
            offset = skipDnsName(packet, length, offset)
            offset += 4 // QTYPE + QCLASS
            if (offset > length) return ""
        }

        repeat(anCount) {
            if (offset >= length) return ""
            offset = skipDnsName(packet, length, offset)
            if (offset + 10 > length) return ""
            val type = ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)
            val rdLength = ((packet[offset + 8].toInt() and 0xFF) shl 8) or (packet[offset + 9].toInt() and 0xFF)
            offset += 10
            if (offset + rdLength > length) return ""
            if (type == 12) { // PTR
                val name = readDnsName(packet, length, offset)
                val clean = name.trimEnd('.').removeSuffix(".local").removeSuffix(".lan").trim()
                if (clean.isNotBlank()) return clean
            }
            offset += rdLength
        }
        return ""
    }

    private fun skipDnsName(packet: ByteArray, length: Int, start: Int): Int {
        var idx = start
        var safety = 0
        while (idx < length && safety++ < 64) {
            val len = packet[idx].toInt() and 0xFF
            if (len == 0) return idx + 1
            if ((len and 0xC0) == 0xC0) return idx + 2
            idx += 1 + len
        }
        return length
    }

    private fun readDnsName(packet: ByteArray, length: Int, start: Int): String {
        val parts = mutableListOf<String>()
        var idx = start
        var jumps = 0
        while (idx < length && jumps < 16) {
            val len = packet[idx].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) == 0xC0) {
                if (idx + 1 >= length) break
                val ptr = ((len and 0x3F) shl 8) or (packet[idx + 1].toInt() and 0xFF)
                idx = ptr
                jumps++
                continue
            }
            if (idx + 1 + len > length) break
            parts += String(packet, idx + 1, len, Charsets.UTF_8)
            idx += 1 + len
        }
        return parts.joinToString(".")
    }

    fun buildNbnsNodeStatusRequest(): ByteArray = byteArrayOf(
        0xA2.toByte(), 0x48, // Transaction ID
        0x00, 0x00,          // Flags
        0x00, 0x01,          // Questions = 1
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
        0x20,                // Encoded NBNS wildcard "*" (32 bytes)
        0x43, 0x4B, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
        0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
        0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
        0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
        0x00,                // Terminator
        0x00, 0x21,          // Type NBSTAT
        0x00, 0x01           // Class IN
    )

    fun parseNbnsNodeStatusResponse(packet: ByteArray, length: Int): ResolvedLanIdentity? {
        if (length < 57) return null
        val numNames = packet[56].toInt() and 0xFF
        val tableStart = 57
        val tableEnd = tableStart + numNames * 18
        if (tableEnd > length) return null

        var hostname = ""
        for (i in 0 until numNames) {
            val base = tableStart + i * 18
            val name = String(packet, base, 15, Charsets.US_ASCII).trim()
            val suffix = packet[base + 15].toInt() and 0xFF
            val flags = ((packet[base + 16].toInt() and 0xFF) shl 8) or (packet[base + 17].toInt() and 0xFF)
            val isGroup = (flags and 0x8000) != 0
            if (!isGroup && (suffix == 0x00 || suffix == 0x20) && name.isNotBlank() && !name.startsWith("IS~")) {
                hostname = name
                if (suffix == 0x00) break
            }
        }

        val mac = if (tableEnd + 6 <= length) {
            val macBytes = (0 until 6).map { packet[tableEnd + it].toInt() and 0xFF }
            if (macBytes.any { it != 0 }) {
                macBytes.joinToString(":") { "%02X".format(it) }
            } else {
                null
            }
        } else {
            null
        }

        if (hostname.isBlank() && mac == null) return null
        return ResolvedLanIdentity(hostname = hostname, realMac = mac)
    }

    fun parseSsdpXml(xml: String): ResolvedLanIdentity? {
        val friendly = extractXmlTag(xml, "friendlyName")
        val manufacturer = extractXmlTag(xml, "manufacturer")
        val model = extractXmlTag(xml, "modelName")
        val display = friendly.ifBlank { model }
        if (display.isBlank()) return null

        val combined = "$display $manufacturer $model".lowercase()
        val category = when {
            combined.contains("tv") || combined.contains("bravia") || combined.contains("webos") -> DeviceCategory.SMART_TV
            combined.contains("playstation") || combined.contains("xbox") -> DeviceCategory.CONSOLE
            combined.contains("chromecast") || combined.contains("roku") || combined.contains("fire") -> DeviceCategory.STREAMING_BOX
            combined.contains("printer") || combined.contains("deskjet") || combined.contains("laserjet") -> DeviceCategory.PRINTER
            combined.contains("router") || combined.contains("gateway") || combined.contains("access point") -> DeviceCategory.ACCESS_POINT
            else -> null
        }
        return ResolvedLanIdentity(
            hostname = display,
            vendorHint = manufacturer,
            categoryHint = category
        )
    }

    fun parseSamsungTvInfo(json: String): ResolvedLanIdentity? {
        val name = Regex(""""name"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val mac = Regex(""""wifiMac"\s*:\s*"([0-9A-Fa-f:]{17})"""").find(json)?.groupValues?.getOrNull(1)?.uppercase()
        if (name.isBlank() && mac == null) return null
        return ResolvedLanIdentity(
            hostname = name.ifBlank { "Samsung Smart TV" },
            realMac = mac,
            vendorHint = "Samsung Smart TV",
            categoryHint = DeviceCategory.SMART_TV
        )
    }

    fun parseChromecastInfo(json: String): ResolvedLanIdentity? {
        val name = Regex(""""name"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val mac = Regex(""""mac_address"\s*:\s*"([0-9A-Fa-f:]{17})"""").find(json)?.groupValues?.getOrNull(1)?.uppercase()
        if (name.isBlank() && mac == null) return null
        return ResolvedLanIdentity(
            hostname = name.ifBlank { "Google Cast Device" },
            realMac = mac,
            vendorHint = "Google Chromecast",
            categoryHint = DeviceCategory.STREAMING_BOX
        )
    }

    private fun extractXmlTag(xml: String, tag: String): String =
        Regex("""(?is)<$tag[^>]*>(.*?)</$tag>""")
            .find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()

    private val MAC_ADDR_REGEX = Regex("""^[0-9A-Fa-f]{2}([:\-][0-9A-Fa-f]{2}){5}$""")
    private val IPV4_ADDR_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val DURATION_REGEX = Regex("""^\d+:\d+(:\d+)?$""")
    private val DATE_PREFIX_REGEX = Regex("""^\d{4}[-/]\d{2}[-/]\d{2}""")
    private val DIGITS_ONLY_REGEX = Regex("""^\d+$""")
    private val IGNORED_HOSTNAMES = setOf(
        "", "null", "none", "n/a", "na", "--", "-", "*", "unknown",
        "online", "offline", "active", "inactive", "wifi", "wlan", "eth", "ethernet",
        "auto", "static", "dhcp", "802.11", "802.11b/g/n", "802.11a/n/ac", "802.11ax",
        "true", "false", "0", "1", "2", "localhost"
    )

    /**
     * Returns true only if [candidate] looks like a real device hostname/alias rather than
     * router metadata such as uptime durations ("0:1", "0:2"), status tokens, MACs, or IPs.
     */
    fun isMeaningfulHostname(candidate: String): Boolean {
        val trimmed = candidate.trim()
        val low = trimmed.lowercase()
        if (low in IGNORED_HOSTNAMES) return false
        if (MAC_ADDR_REGEX.matches(trimmed)) return false
        if (IPV4_ADDR_REGEX.matches(trimmed)) return false
        if (trimmed.contains("::")) return false
        if (DURATION_REGEX.matches(trimmed)) return false
        if (DATE_PREFIX_REGEX.containsMatchIn(trimmed)) return false
        if (DIGITS_ONLY_REGEX.matches(trimmed)) return false
        if (trimmed.startsWith("InternetGatewayDevice", ignoreCase = true)) return false
        if (trimmed.startsWith("SSID", ignoreCase = true) && trimmed.length <= 8) return false
        if (trimmed.startsWith("LAN", ignoreCase = true) && trimmed.length <= 6) return false
        return true
    }

    /**
     * Returns true for opaque DHCP placeholder names (e.g. "android-9f3c2a1b") that should be
     * upgraded when mDNS, NetBIOS, or SSDP provides a friendlier name.
     */
    fun isGenericDhcpPlaceholder(name: String): Boolean {
        val low = name.trim().lowercase()
        return Regex("""^android-[0-9a-f]{6,}$""").matches(low) ||
            Regex("""^dhcp-[0-9.\-]+$""").matches(low) ||
            Regex("""^wlan\d*$""").matches(low)
    }
}
