/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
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
