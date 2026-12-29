/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.network

import android.content.Context
import com.routercontrol.app.domain.model.DeviceCategory
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

/**
 * 100% Offline IEEE OUI (MA-L 24-bit, MA-M 28-bit, MA-S 36-bit) vendor database
 * & automatic device classifier.
 *
 * Loads 59,000+ official IEEE manufacturer prefixes from `assets/oui_db.txt`
 * (generated from Wireshark's manuf registry) with zero runtime network calls.
 */
object OuiVendorDatabase {

    data class VendorMatch(
        val vendor: String,
        val defaultCategory: DeviceCategory,
        val isRandomizedMac: Boolean = false
    )

    @Volatile
    private var extendedDbLoaded: Boolean = false
    private val extendedOui36 = ConcurrentHashMap<String, String>()
    private val extendedOui28 = ConcurrentHashMap<String, String>()
    private val extendedOui24 = ConcurrentHashMap<String, String>()

    /**
     * Loads the bundled offline IEEE OUI registry from assets once on a background thread.
     */
    fun loadFromAssets(context: Context) {
        if (extendedDbLoaded) return
        synchronized(this) {
            if (extendedDbLoaded) return
            runCatching {
                context.assets.open("oui_db.txt").use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 64 * 1024).useLines { lines ->
                        lines.forEach { line ->
                            val tab = line.indexOf('\t')
                            if (tab <= 0) return@forEach
                            val hex = line.substring(0, tab).trim().uppercase()
                            val name = line.substring(tab + 1).trim()
                            if (name.isEmpty()) return@forEach
                            when (hex.length) {
                                9 -> extendedOui36[hex] = name
                                7 -> extendedOui28[hex] = name
                                6 -> extendedOui24[hex] = name
                            }
                        }
                    }
                }
                extendedDbLoaded = true
            }
        }
    }

    /**
     * Allows unit tests or alternate loaders to verify extended lookup counts.
     */
    fun loadedPrefixCount(): Int =
        extendedOui24.size + extendedOui28.size + extendedOui36.size

    fun isRandomizedMac(mac: String): Boolean {
        val norm = mac.uppercase().replace("-", ":")
        if (norm.startsWith("02:A1:")) return false // synthetic scanner placeholder
        val firstOctet = norm.substringBefore(':').toIntOrNull(16) ?: return false
        return (firstOctet and 0x02) != 0
    }

    // High-priority curated map for exact category hints (Consoles, Smart TVs, APs, IoT, etc.)
    private val ouiMap: Map<String, VendorMatch> = mapOf(
        // Consoles (PlayStation 4/5, Xbox, Nintendo Switch, Steam Deck)
        "00:04:1F" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:13:15" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:15:C1" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:19:C5" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:1D:0D" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:24:8D" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:D9:D1" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "0C:FE:45" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "1C:98:C1" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "28:0D:FC" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "2C:CC:44" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "34:2F:BD" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "40:49:0F" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "4C:B9:9B" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "5C:96:56" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "6C:5D:3A" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "70:9E:29" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "78:C8:81" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "84:30:95" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "90:34:FC" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "A8:E3:EE" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "B0:05:94" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "BC:60:A7" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "C0:49:EF" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "C8:63:F1" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "D4:4B:5E" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "DC:0C:2D" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "E8:9E:B4" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "EC:0E:C4" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "F4:93:9F" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "F8:46:1C" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "FC:0F:E6" to VendorMatch("Sony PlayStation", DeviceCategory.CONSOLE),
        "00:50:F2" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "28:18:78" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "30:59:B7" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "50:1A:C5" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "58:82:A8" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "60:45:BD" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "7C:1E:52" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "7C:ED:8D" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "94:9A:A9" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "98:5F:D3" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "B4:AE:2B" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "C8:3F:26" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "C8:96:65" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "E4:98:D1" to VendorMatch("Microsoft Xbox", DeviceCategory.CONSOLE),
        "00:1B:EA" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "00:22:AA" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "04:03:D6" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "34:AF:2C" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "40:D2:8A" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "40:F4:07" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "58:2F:40" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "64:B5:C6" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "7C:BB:8A" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "98:41:5C" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "98:B6:E9" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "A4:C0:E1" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "B8:AE:6E" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "CC:FB:65" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "D8:6B:F7" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "E0:0C:7F" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "E8:4E:CE" to VendorMatch("Nintendo Switch", DeviceCategory.CONSOLE),
        "B8:27:EB" to VendorMatch("Raspberry Pi / Valve", DeviceCategory.CONSOLE),
        "E0:51:D8" to VendorMatch("Valve Steam Deck", DeviceCategory.CONSOLE),

        // Routers & Access Points
        "00:1E:10" to VendorMatch("Huawei", DeviceCategory.ACCESS_POINT),
        "00:25:9E" to VendorMatch("Huawei", DeviceCategory.ACCESS_POINT),
        "20:F3:A3" to VendorMatch("Huawei", DeviceCategory.ACCESS_POINT),
        "48:46:FB" to VendorMatch("Huawei", DeviceCategory.ACCESS_POINT),
        "70:72:3C" to VendorMatch("Huawei", DeviceCategory.ACCESS_POINT),
        "00:19:C6" to VendorMatch("ZTE", DeviceCategory.ACCESS_POINT),
        "00:22:93" to VendorMatch("ZTE", DeviceCategory.ACCESS_POINT),
        "34:4B:50" to VendorMatch("ZTE", DeviceCategory.ACCESS_POINT),
        "54:22:F8" to VendorMatch("ZTE", DeviceCategory.ACCESS_POINT),
        "C8:7B:5B" to VendorMatch("ZTE", DeviceCategory.ACCESS_POINT),
        "14:CC:20" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "50:C7:BF" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "74:DA:88" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "98:DA:C4" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "B0:BE:76" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "C0:06:C3" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "E8:94:F6" to VendorMatch("TP-Link", DeviceCategory.ACCESS_POINT),
        "C8:3A:35" to VendorMatch("Tenda", DeviceCategory.ACCESS_POINT),
        "04:95:E6" to VendorMatch("Tenda", DeviceCategory.ACCESS_POINT),
        "D4:CA:6D" to VendorMatch("MikroTik", DeviceCategory.ACCESS_POINT),
        "4C:5E:0C" to VendorMatch("MikroTik", DeviceCategory.ACCESS_POINT),
        "B8:69:F4" to VendorMatch("MikroTik", DeviceCategory.ACCESS_POINT),
        "18:E8:29" to VendorMatch("Ubiquiti UniFi", DeviceCategory.ACCESS_POINT),
        "74:83:C2" to VendorMatch("Ubiquiti UniFi", DeviceCategory.ACCESS_POINT),
        "FC:EC:DA" to VendorMatch("Ubiquiti UniFi", DeviceCategory.ACCESS_POINT),
        "00:1B:11" to VendorMatch("D-Link", DeviceCategory.ACCESS_POINT),
        "1C:7E:E5" to VendorMatch("D-Link", DeviceCategory.ACCESS_POINT),
        "2C:B0:5D" to VendorMatch("Netgear", DeviceCategory.ACCESS_POINT),
        "A4:2B:8C" to VendorMatch("Netgear", DeviceCategory.ACCESS_POINT),

        // Smart TVs & Streaming Boxes
        "00:16:6C" to VendorMatch("Samsung Smart TV", DeviceCategory.SMART_TV),
        "48:44:F7" to VendorMatch("Samsung Smart TV", DeviceCategory.SMART_TV),
        "78:BD:BC" to VendorMatch("Samsung Smart TV", DeviceCategory.SMART_TV),
        "00:E0:91" to VendorMatch("LG Smart TV", DeviceCategory.SMART_TV),
        "20:3D:BD" to VendorMatch("LG Smart TV", DeviceCategory.SMART_TV),
        "A8:23:FE" to VendorMatch("LG Smart TV", DeviceCategory.SMART_TV),
        "B4:E6:2A" to VendorMatch("LG Smart TV", DeviceCategory.SMART_TV),
        "AC:9B:0A" to VendorMatch("Sony Bravia TV", DeviceCategory.SMART_TV),
        "F0:F0:A4" to VendorMatch("Amazon Fire TV", DeviceCategory.STREAMING_BOX),
        "FC:65:DE" to VendorMatch("Amazon Echo / Fire TV", DeviceCategory.STREAMING_BOX),
        "54:60:09" to VendorMatch("Google Chromecast", DeviceCategory.STREAMING_BOX),
        "F4:F5:D8" to VendorMatch("Google Home / Nest", DeviceCategory.STREAMING_BOX),
        "D8:31:34" to VendorMatch("Roku Streaming", DeviceCategory.STREAMING_BOX),
        "00:04:4B" to VendorMatch("Nvidia Shield TV", DeviceCategory.STREAMING_BOX),

        // Phones, Laptops & IoT
        "00:1C:B3" to VendorMatch("Apple", DeviceCategory.PHONE),
        "28:CF:E9" to VendorMatch("Apple", DeviceCategory.PHONE),
        "3C:15:C2" to VendorMatch("Apple", DeviceCategory.LAPTOP),
        "7C:D1:C3" to VendorMatch("Apple", DeviceCategory.PHONE),
        "A4:83:E7" to VendorMatch("Apple", DeviceCategory.LAPTOP),
        "F0:18:98" to VendorMatch("Apple", DeviceCategory.PHONE),
        "34:23:BA" to VendorMatch("Samsung", DeviceCategory.PHONE),
        "84:25:DB" to VendorMatch("Samsung", DeviceCategory.PHONE),
        "BC:14:85" to VendorMatch("Samsung", DeviceCategory.PHONE),
        "28:6C:07" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "64:CC:2E" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "78:11:DC" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "AC:C1:EE" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "94:65:2D" to VendorMatch("OnePlus", DeviceCategory.PHONE),
        "3C:5A:B4" to VendorMatch("Google Pixel", DeviceCategory.PHONE),
        "00:1E:65" to VendorMatch("Intel PC", DeviceCategory.LAPTOP),
        "3C:A9:F4" to VendorMatch("Intel PC", DeviceCategory.LAPTOP),
        "A4:C4:94" to VendorMatch("Intel PC", DeviceCategory.LAPTOP),
        "00:E0:4C" to VendorMatch("Realtek PC", DeviceCategory.LAPTOP),
        "04:D4:C4" to VendorMatch("ASUS", DeviceCategory.LAPTOP),
        "18:31:BF" to VendorMatch("ASUS", DeviceCategory.LAPTOP),
        "54:E1:AD" to VendorMatch("Lenovo", DeviceCategory.LAPTOP),
        "34:17:EB" to VendorMatch("Dell", DeviceCategory.LAPTOP),
        "3C:D9:2B" to VendorMatch("HP", DeviceCategory.LAPTOP),
        "00:1A:79" to VendorMatch("IoT Device", DeviceCategory.IOT),
        "24:6F:28" to VendorMatch("Espressif IoT", DeviceCategory.IOT),
        "5C:CF:7F" to VendorMatch("Espressif IoT", DeviceCategory.IOT),
        "60:83:E7" to VendorMatch("TP-Link", DeviceCategory.UNKNOWN),
        "AC:A7:F1" to VendorMatch("TP-Link", DeviceCategory.UNKNOWN),
        "B0:19:21" to VendorMatch("TP-Link", DeviceCategory.UNKNOWN),
        "B0:A7:B9" to VendorMatch("TP-Link", DeviceCategory.UNKNOWN),
        "2C:19:5C" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "28:D1:27" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "24:CF:24" to VendorMatch("Xiaomi", DeviceCategory.PHONE),
        "04:17:B6" to VendorMatch("Smart Innovation", DeviceCategory.IOT)
    )

    private val TAPO_MODEL_REGEX = Regex("""^(?:tapo[-_\s]?)?(p100|p105|p110|p115|p125|p300|l510|l530|l535|l610|l630|c100|c110|c200|c210|c220|c310|c320|c420|h100|h200)(?:[^a-z0-9]|$)""")

    private fun lookupExtendedVendor(mac: String): String? {
        val hex = mac.uppercase().replace(":", "").replace("-", "")
        if (hex.length < 6) return null
        if (hex.length >= 9) extendedOui36[hex.substring(0, 9)]?.let { return it }
        if (hex.length >= 7) extendedOui28[hex.substring(0, 7)]?.let { return it }
        return extendedOui24[hex.substring(0, 6)]
    }

    private fun inferCategoryFromVendor(vendorName: String): DeviceCategory {
        val v = vendorName.lowercase()
        return when {
            v.contains("sony interactive") || v.contains("playstation") || v.contains("nintendo") -> DeviceCategory.CONSOLE
            v.contains("espressif") || v.contains("tuya") || v.contains("sonoff") ||
                v.contains("itead") || v.contains("shelly") || v.contains("allterco") ||
                v.contains("aqara") || v.contains("signify") || v.contains("philips lighting") ||
                v.contains("hikvision") || v.contains("dahua") || v.contains("wyze") ||
                v.contains("ring") || v.contains("blink") || v.contains("broadlink") ||
                v.contains("smart innovation") -> DeviceCategory.IOT
            v.contains("epson") || v.contains("canon") || v.contains("brother") ||
                v.contains("hewlett packard") && v.contains("print") -> DeviceCategory.PRINTER
            v.contains("roku") || v.contains("chromecast") || v.contains("fire tv") -> DeviceCategory.STREAMING_BOX
            v.contains("ubiquiti") || v.contains("mikrotik") || v.contains("routerboard") ||
                v.contains("netgear") || v.contains("d-link") || v.contains("tenda") ||
                v.contains("mercusys") || v.contains("zyxel") || v.contains("linksys") ||
                v.contains("cisco") || v.contains("aruba") -> DeviceCategory.ACCESS_POINT
            v.contains("dell") || v.contains("lenovo") || v.contains("intel corporate") ||
                v.contains("hewlett") || v.contains("hp inc") || v.contains("acer") ||
                v.contains("gigabyte") || v.contains("micro-star") || v.contains("realtek") -> DeviceCategory.LAPTOP
            v.contains("apple") || v.contains("xiaomi") || v.contains("oppo") ||
                v.contains("vivo") || v.contains("realme") || v.contains("oneplus") ||
                v.contains("honor") || v.contains("motorola") || v.contains("infinix") ||
                v.contains("tecno") || v.contains("nothing") || v.contains("samsung") -> DeviceCategory.PHONE
            else -> DeviceCategory.UNKNOWN
        }
    }

    fun lookup(mac: String, hostname: String = ""): VendorMatch {
        val normalized = mac.uppercase().replace("-", ":")
        val prefix = normalized.take(8)
        val exact = ouiMap[prefix]
        val extendedName = if (exact == null) lookupExtendedVendor(normalized) else null
        val randomized = exact == null && extendedName == null && isRandomizedMac(normalized)
        val hostLower = hostname.lowercase()
        val isTapo = hostLower.contains("tapo") || hostLower.contains("kasa") || TAPO_MODEL_REGEX.containsMatchIn(hostLower)
        val isLgAppliance = hostLower.contains("lg smart") || hostLower.contains("thinq") ||
            hostLower.contains("dish wash") || hostLower.contains("washer") || hostLower.contains("fridge")

        val isNetworkSwitch = Regex("""^switch[0-9a-f]{4,}$|(?:^|[-_\s])(?:poe|managed|cisco|netgear|network)[-_ ]?switch""").containsMatchIn(hostLower)
        val isSmartSwitch = hostLower.contains("smart switch") || hostLower.contains("light switch") ||
            hostLower.contains("wall switch") || hostLower.contains("relay switch")

        val refinedCategory = when {
            hostLower.contains("ps5") || hostLower.contains("ps4") || hostLower.contains("ps3") ||
                hostLower.contains("playstation") || hostLower.contains("xbox") ||
                hostLower.contains("nintendo") ||
                hostLower.contains("steamdeck") || hostLower.contains("steam deck") ||
                hostLower.contains("rog ally") || hostLower.contains("legion go") ||
                hostLower.contains("بلايستيشن") || hostLower.contains("بلاي ستيشن") ||
                hostLower.contains("بلاى ستيشن") || hostLower.contains("اكس بوكس") ||
                hostLower.contains("إكس بوكس") || hostLower.contains("نينتندو") ||
                hostLower.contains("كونسول") -> DeviceCategory.CONSOLE
            hostLower.contains("tv") || hostLower.contains("bravia") ||
                hostLower.contains("webos") || hostLower.contains("tizen") -> DeviceCategory.SMART_TV
            hostLower.contains("chromecast") || hostLower.contains("apple-tv") ||
                hostLower.contains("appletv") || hostLower.contains("firetv") ||
                hostLower.contains("mibox") || hostLower.contains("shield") ||
                hostLower.contains("roku") -> DeviceCategory.STREAMING_BOX
            isTapo || isLgAppliance || isSmartSwitch || hostLower.contains("esp_") ||
                hostLower.contains("tuya") || hostLower.contains("shelly") ||
                hostLower.contains("sonoff") || hostLower.contains("camera") ||
                hostLower.contains("cam-") -> DeviceCategory.IOT
            isNetworkSwitch || hostLower.contains("repeater") || hostLower.contains("extender") ||
                hostLower.contains("-ap") || hostLower.contains("mesh") ||
                hostLower.contains("unifi") -> DeviceCategory.ACCESS_POINT
            hostLower.contains("macbook") || hostLower.contains("imac") ||
                hostLower.contains("desktop") || hostLower.contains("laptop") ||
                hostLower.contains("thinkpad") || hostLower.contains("surface") ||
                hostLower.contains("pc") -> DeviceCategory.LAPTOP
            hostLower.contains("iphone") || hostLower.contains("ipad") ||
                hostLower.contains("galaxy") || hostLower.contains("redmi") ||
                hostLower.contains("poco") || hostLower.contains("pixel") ||
                hostLower.contains("oneplus") || hostLower.contains("oppo") ||
                hostLower.contains("realme") || hostLower.contains("infinix") ||
                hostLower.contains("tecno") || hostLower.contains("android") -> DeviceCategory.PHONE
            hostLower.contains("printer") || hostLower.contains("epson") ||
                hostLower.contains("canon") || hostLower.contains("laserjet") ||
                hostLower.contains("deskjet") -> DeviceCategory.PRINTER
            exact != null -> exact.defaultCategory
            extendedName != null -> inferCategoryFromVendor(extendedName)
            else -> DeviceCategory.UNKNOWN
        }

        val vendor = when {
            isTapo && (exact == null || exact.vendor == "TP-Link") -> "TP-Link Tapo"
            exact != null -> exact.vendor
            extendedName != null -> extendedName
            isLgAppliance || hostLower.startsWith("lg ") || hostLower.contains("webos") -> "LG"
            hostLower.contains("iphone") || hostLower.contains("ipad") || hostLower.contains("mac") -> "Apple"
            hostLower.contains("galaxy") || hostLower.contains("samsung") -> "Samsung"
            hostLower.contains("ps5") || hostLower.contains("ps4") -> "Sony PlayStation"
            hostLower.contains("xbox") -> "Microsoft Xbox"
            hostLower.contains("nintendo") -> "Nintendo"
            hostLower.contains("redmi") || hostLower.contains("xiaomi") || hostLower.contains("poco") -> "Xiaomi"
            hostLower.contains("oneplus") -> "OnePlus"
            hostLower.contains("oppo") -> "OPPO"
            hostLower.contains("realme") -> "Realme"
            hostLower.contains("infinix") -> "Infinix"
            randomized -> "Private MAC"
            else -> "Unknown Vendor"
        }

        return VendorMatch(
            vendor = vendor,
            defaultCategory = refinedCategory,
            isRandomizedMac = randomized
        )
    }
}
