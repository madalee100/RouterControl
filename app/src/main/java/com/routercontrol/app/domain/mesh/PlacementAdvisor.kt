/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.mesh

import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.PlacementVerdict

data class PlacementEvaluation(
    val verdict: PlacementVerdict,
    val scorePercent: Int,
    val adviceEn: String,
    val adviceAr: String
)

/**
 * Scientific Wi-Fi Access Point & Mesh Node Placement Advisor.
 * Evaluates backhaul RSSI (dBm) between the Main Router and each AP:
 *  - -55 to -67 dBm: Optimal Sweet Spot for wireless backhaul + max coverage
 *  - > -50 dBm: Very close to main router (can move slightly further to widen coverage)
 *  - -68 to -75 dBm: Too far — recommend moving 2-4m closer to main router
 *  - < -75 dBm: Critically weak — recommend moving halfway or wiring Ethernet backhaul
 */
object PlacementAdvisor {

    fun evaluateSignal(
        rssiDbm: Int,
        backhaulType: String = "Wireless",
        mainChannel: Int? = null,
        apChannel: Int? = null
    ): PlacementEvaluation {
        if (backhaulType.equals("Ethernet", ignoreCase = true)) {
            val channelNoteEn = if (mainChannel != null && apChannel != null && mainChannel == apChannel && apChannel <= 14) {
                " Tip: Separate AP channel from main router ($mainChannel -> ${suggestNonOverlapping(mainChannel)}) to reduce interference."
            } else {
                ""
            }
            val channelNoteAr = if (mainChannel != null && apChannel != null && mainChannel == apChannel && apChannel <= 14) {
                " نصيحة: غيّر قناة الـ AP عن قناة الراوتر ($mainChannel ← ${suggestNonOverlapping(mainChannel)}) لتقليل التداخل."
            } else {
                ""
            }
            return PlacementEvaluation(
                verdict = PlacementVerdict.OPTIMAL_SWEET_SPOT,
                scorePercent = 98,
                adviceEn = "Wired Ethernet backhaul detected — full speed and zero signal loss.$channelNoteEn",
                adviceAr = "الـ Access Point متصلة بكابل Ethernet — أعلى ثبات وسرعة بدون فقد إشارة.$channelNoteAr"
            )
        }

        return when {
            rssiDbm > -50 -> PlacementEvaluation(
                verdict = PlacementVerdict.TOO_CLOSE_CAN_EXPAND,
                scorePercent = 82,
                adviceEn = "Very strong signal ($rssiDbm dBm). This AP is very close to the main router — you can move it 3–5 meters further toward dead zones to widen coverage.",
                adviceAr = "الإشارة قوية جداً ($rssiDbm dBm) — الـ Access Point قريبة جداً من الراوتر الرئيسي، يمكنك إبعادها 3 إلى 5 أمتار لتغطية مساحة أكبر."
            )

            rssiDbm in -67..-50 -> PlacementEvaluation(
                verdict = PlacementVerdict.OPTIMAL_SWEET_SPOT,
                scorePercent = 96,
                adviceEn = "Optimal Sweet Spot ($rssiDbm dBm)! Ideal balance between high backhaul speed and wide room coverage.",
                adviceAr = "المكان المثالي (Sweet Spot: $rssiDbm dBm)! أفضل توازن بين سرعة الربط واتساع التغطية."
            )

            rssiDbm in -75..-68 -> PlacementEvaluation(
                verdict = PlacementVerdict.TOO_FAR_MOVE_CLOSER,
                scorePercent = 58,
                adviceEn = "AP is slightly far from the main router ($rssiDbm dBm). Move it 2–4 meters closer or away from thick concrete walls for higher speed.",
                adviceAr = "الـ Access Point بعيدة نسبياً عن الراوتر ($rssiDbm dBm). يُنصح بتقريبها 2 إلى 4 أمتار أو إبعادها عن الحوائط السميكة لتحسين السرعة."
            )

            else -> PlacementEvaluation(
                verdict = PlacementVerdict.VERY_WEAK_USE_ETHERNET,
                scorePercent = 28,
                adviceEn = "Critically weak link ($rssiDbm dBm)! Move the AP halfway toward the main router immediately, or connect it via an Ethernet cable.",
                adviceAr = "الإشارة الواصلة للـ Access Point ضعيفة جداً ($rssiDbm dBm)! قرّبها فوراً لمنتصف المسافة بين الراوتر والغرفة، أو وصّلها بكابل LAN."
            )
        }
    }

    fun enrichAccessPoint(ap: AccessPointNode, mainRouterChannel: Int = 6): AccessPointNode {
        val eval = evaluateSignal(ap.rssiDbm, ap.backhaulType, mainRouterChannel, ap.channel)
        return ap.copy(
            placementVerdict = eval.verdict,
            placementAdviceEn = eval.adviceEn,
            placementAdviceAr = eval.adviceAr
        )
    }

    fun suggestNonOverlapping(currentChannel: Int): Int = when (currentChannel) {
        in 1..3 -> 6
        in 4..8 -> 11
        else -> 1
    }
}

/**
 * Pure, unit-testable Access Point cache sanitizer and LAN candidate filter.
 * Prevents legacy Wi-Fi-scan neighbor entries or non-AP LAN devices (Smart TVs, IoT plugs)
 * from polluting the Access Points list on startup or across scans.
 */
object AccessPointSanitizer {

    private val NON_AP_CATEGORIES = setOf(
        com.routercontrol.app.domain.model.DeviceCategory.SMART_TV,
        com.routercontrol.app.domain.model.DeviceCategory.STREAMING_BOX,
        com.routercontrol.app.domain.model.DeviceCategory.PHONE,
        com.routercontrol.app.domain.model.DeviceCategory.CONSOLE,
        com.routercontrol.app.domain.model.DeviceCategory.PRINTER,
        com.routercontrol.app.domain.model.DeviceCategory.IOT
    )

    private val AP_HOSTNAME_REGEX = Regex(
        """(?i)\b(re\d{3}[a-z]?|tl-w[ar]\d+|archer|deco|mercusys|extender|repeater|ap|mikrotik|openwrt|mesh)\b"""
    )

    fun isLikelyNetworkingVendor(vendor: String): Boolean {
        val v = vendor.lowercase()
        if (v.contains("tapo") || v.contains("kasa")) return false
        return v.contains("tp-link") || v.contains("tplink") || v.contains("mercusys") ||
            v.contains("huawei") || v.contains("zte") || v.contains("d-link") ||
            v.contains("ubiquiti") || v.contains("mikrotik") || v.contains("linksys") ||
            v.contains("netgear") || v.contains("tenda") || v.contains("asus") ||
            v.contains("totolink")
    }

    fun isCandidateLanDeviceForAp(dev: com.routercontrol.app.domain.model.ClientDevice): Boolean {
        if (dev.category in NON_AP_CATEGORIES) return false
        return dev.category == com.routercontrol.app.domain.model.DeviceCategory.ACCESS_POINT ||
            isLikelyNetworkingVendor(dev.vendor) ||
            AP_HOSTNAME_REGEX.containsMatchIn("${dev.hostname} ${dev.customName}")
    }

    fun hasUserState(ap: AccessPointNode): Boolean =
        ap.isAuthenticated ||
            ap.useMainRouterCredentials ||
            ap.encryptedPassword.isNotBlank() ||
            ap.customName.isNotBlank() ||
            !ap.customIcon.isNullOrBlank()

    fun isLikelyLegacyNeighborOrJunk(
        ap: AccessPointNode,
        subnetPrefix: String,
        gatewayIp: String
    ): Boolean {
        val ip = ap.ipAddress.trim()
        if (ip.isBlank() || ip == gatewayIp) return true
        if (subnetPrefix.isNotBlank() && !ip.startsWith("$subnetPrefix.")) return true
        if (hasUserState(ap)) return false
        val isGenericDriver = ap.driverType == com.routercontrol.app.domain.model.RouterDriverType.GENERIC ||
            ap.driverType == com.routercontrol.app.domain.model.RouterDriverType.AUTO
        val looksLikeLegacyWifiScanRow = isGenericDriver &&
            ap.ssid.isNotBlank() &&
            ap.name.equals(ap.ssid, ignoreCase = true)
        val looksLikePlaceholder = isGenericDriver && ap.name.startsWith("Access Point (", ignoreCase = true)
        return looksLikeLegacyWifiScanRow || looksLikePlaceholder
    }

    fun selectionPriority(ap: AccessPointNode): Int {
        var score = 0
        if (ap.customName.isNotBlank()) score += 16
        if (!ap.customIcon.isNullOrBlank()) score += 8
        if (ap.isAuthenticated) score += 8
        if (ap.encryptedPassword.isNotBlank() || ap.useMainRouterCredentials) score += 4
        if (ap.driverType != com.routercontrol.app.domain.model.RouterDriverType.GENERIC &&
            ap.driverType != com.routercontrol.app.domain.model.RouterDriverType.AUTO
        ) score += 2
        if (ap.isOnline) score += 1
        return score
    }

    fun selectBestExistingMatch(
        ip: String,
        realMac: String?,
        saved: List<AccessPointNode>
    ): AccessPointNode? {
        val cleanIp = ip.trim()
        val normMac = realMac?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val syntheticBssid = "AP:${cleanIp.replace('.', ':')}"
        return saved.filter { cand ->
            val candIp = cand.ipAddress.trim()
            val candBssid = cand.bssid.trim().uppercase()
            (normMac != null && candBssid == normMac) ||
                candIp == cleanIp ||
                candBssid == syntheticBssid
        }.maxByOrNull { selectionPriority(it) }
    }

    fun sanitizeCachedAccessPoints(
        saved: List<AccessPointNode>,
        subnetPrefix: String,
        gatewayIp: String
    ): List<AccessPointNode> {
        val filtered = saved.filterNot { isLikelyLegacyNeighborOrJunk(it, subnetPrefix, gatewayIp) }
        val byIp = LinkedHashMap<String, AccessPointNode>()
        filtered.sortedByDescending { selectionPriority(it) }.forEach { ap ->
            val key = ap.ipAddress.trim()
            if (key.isNotBlank() && key !in byIp) {
                byIp[key] = ap
            }
        }
        val byBssid = LinkedHashMap<String, AccessPointNode>()
        byIp.values.forEach { ap ->
            val bssidKey = ap.bssid.trim().uppercase()
            if (bssidKey.isBlank() || bssidKey.startsWith("AP:") || bssidKey !in byBssid) {
                byBssid[bssidKey.ifBlank { ap.ipAddress }] = ap
            }
        }
        return byBssid.values.toList()
    }
}

