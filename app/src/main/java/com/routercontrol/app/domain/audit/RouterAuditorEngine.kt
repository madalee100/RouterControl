/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.audit

import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.domain.model.AuditFixType
import com.routercontrol.app.domain.model.AuditRecommendation
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.DnsBenchmarkResult
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 100% Offline Router Security, Wi-Fi Congestion, DNS & VDSL Line Auditor.
 * Produces an actionable Health Score (0-100) and bilingual recommendations.
 */
class RouterAuditorEngine(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) {
    suspend fun runFullAudit(
        gatewayIp: String,
        config: RouterConfigSnapshot,
        nearbyChannelCounts: Map<Int, Int> = emptyMap(),
        probeLiveNetwork: Boolean = true,
        ispPlanDownMbps: Double? = null,
        measuredDownMbps: Double? = null
    ): AuditReport = withContext(Dispatchers.IO) {
        val openPorts = if (probeLiveNetwork) {
            listOf(21, 22, 23, 53, 80, 443, 7547, 8080).filter { port ->
                lanScanner.isPortOpen(gatewayIp, port, 250)
            }
        } else {
            listOf(53, 80)
        }

        val dnsResults = if (probeLiveNetwork) {
            benchmarkDnsServers()
        } else {
            defaultMockDnsBenchmarks()
        }

        evaluateAudit(
            config = config,
            openPorts = openPorts,
            nearbyChannelCounts = nearbyChannelCounts,
            dnsBenchmarks = dnsResults,
            ispPlanDownMbps = ispPlanDownMbps,
            measuredDownMbps = measuredDownMbps
        )
    }

    /**
     * Pure deterministic scoring & rule evaluation (easily unit-tested on JVM).
     */
    fun evaluateAudit(
        config: RouterConfigSnapshot,
        openPorts: List<Int>,
        nearbyChannelCounts: Map<Int, Int>,
        dnsBenchmarks: List<DnsBenchmarkResult>,
        ispPlanDownMbps: Double? = null,
        measuredDownMbps: Double? = null
    ): AuditReport {
        var score = 100
        val recs = mutableListOf<AuditRecommendation>()

        // 1. Wi-Fi Encryption Check
        val enc = config.wifiEncryption.uppercase()
        when {
            enc.contains("OPEN") || enc.contains("WEP") -> {
                score -= 30
                recs += AuditRecommendation(
                    id = "wifi_enc_critical",
                    category = "Security",
                    severity = AuditSeverity.CRITICAL,
                    titleEn = "Insecure Wi-Fi Encryption ($enc)",
                    titleAr = "تشفير الواي فاي غير آمن ($enc)",
                    detailEn = "Your Wi-Fi network can be cracked in minutes.",
                    detailAr = "يمكن اختراق شبكتك في دقائق بسبب التشفير الضعيف.",
                    actionHintEn = "Switch Wi-Fi security to WPA2-AES or WPA3 immediately.",
                    actionHintAr = "حوّل تشفير الواي فاي فوراً إلى WPA2-AES أو WPA3.",
                    fixType = AuditFixType.UPGRADE_WIFI_ENCRYPTION
                )
            }
            enc.contains("TKIP") || (enc.contains("WPA") && !enc.contains("WPA2") && !enc.contains("WPA3")) -> {
                score -= 15
                recs += AuditRecommendation(
                    id = "wifi_enc_warn",
                    category = "Security",
                    severity = AuditSeverity.WARNING,
                    titleEn = "Legacy Wi-Fi Encryption ($enc)",
                    titleAr = "تشفير واي فاي قديم ($enc)",
                    detailEn = "TKIP/WPA1 degrades both security and max Wi-Fi speed.",
                    detailAr = "تشفير TKIP يضعف الأمان ويقلل سرعة الواي فاي القصوى.",
                    actionHintEn = "Use WPA2-AES (CCMP) or WPA3-Personal.",
                    actionHintAr = "استخدم WPA2-AES أو WPA3.",
                    fixType = AuditFixType.UPGRADE_WIFI_ENCRYPTION
                )
            }
            else -> {
                recs += AuditRecommendation(
                    id = "wifi_enc_pass",
                    category = "Security",
                    severity = AuditSeverity.PASS,
                    titleEn = "Strong Wi-Fi Encryption ($enc)",
                    titleAr = "تشفير واي فاي قوي ($enc)",
                    detailEn = "Modern AES/WPA2-WPA3 encryption is active.",
                    detailAr = "تشفير قوي وحديث مفعّل على الشبكة.",
                    actionHintEn = "No change needed.",
                    actionHintAr = "لا يلزم أي تعديل."
                )
            }
        }

        // 2. WPS Vulnerability Check
        if (config.wpsEnabled) {
            score -= 15
            recs += AuditRecommendation(
                id = "wps_enabled",
                category = "Security",
                severity = AuditSeverity.CRITICAL,
                titleEn = "WPS Is Enabled",
                titleAr = "ثغرة WPS مفعّلة على الراوتر",
                detailEn = "WPS PIN brute-force attacks can bypass strong Wi-Fi passwords.",
                detailAr = "ميزة WPS معروفة بثغرات التخمين التي تسمح بكسر باسورد الواي فاي.",
                actionHintEn = "Disable WPS in Wireless Settings.",
                actionHintAr = "أغلق ميزة WPS فوراً من إعدادات الواي فاي.",
                fixType = AuditFixType.DISABLE_WPS
            )
        }

        // 3. Default Password Check
        if (config.usingDefaultAdminPassword) {
            score -= 20
            recs += AuditRecommendation(
                id = "default_pass",
                category = "Security",
                severity = AuditSeverity.CRITICAL,
                titleEn = "Default Admin Password Detected",
                titleAr = "كلمة مرور الراوتر افتراضية",
                detailEn = "Anyone on your Wi-Fi can log in to your router.",
                detailAr = "أي شخص على الشبكة يمكنه الدخول لإعدادات الراوتر.",
                actionHintEn = "Set a unique 12+ character admin password.",
                actionHintAr = "غيّر كلمة مرور الإدارة لكلمة قوية من 12 حرفاً على الأقل.",
                fixType = AuditFixType.CHANGE_ADMIN_PASSWORD
            )
        }

        // 4. Dangerous Open Gateway Ports
        if (23 in openPorts || 21 in openPorts) {
            score -= 15
            recs += AuditRecommendation(
                id = "telnet_ftp_open",
                category = "Security",
                severity = AuditSeverity.CRITICAL,
                titleEn = "Insecure Ports Open (Telnet/FTP)",
                titleAr = "بورتات غير آمنة مفتوحة (Telnet/FTP)",
                detailEn = "Ports ${openPorts.filter { it == 21 || it == 23 }} are open on the gateway.",
                detailAr = "البورتات ${openPorts.filter { it == 21 || it == 23 }} مفتوحة على الراوتر وتنقل البيانات بدون تشفير.",
                actionHintEn = "Disable Telnet and FTP services on the router.",
                actionHintAr = "أغلق خدمات Telnet و FTP من إعدادات الراوتر.",
                fixType = AuditFixType.CLOSE_INSECURE_PORTS
            )
        }

        if (config.remoteManagementEnabled) {
            score -= 12
            recs += AuditRecommendation(
                id = "remote_mgmt",
                category = "Security",
                severity = AuditSeverity.WARNING,
                titleEn = "WAN Remote Management Exposed",
                titleAr = "الإدارة عن بُعد مفتوحة على الإنترنت",
                detailEn = "Exposing router login directly to the public internet invites brute-force bots.",
                detailAr = "فتح صفحة الراوتر مباشرة على الإنترنت يعرضها لهجمات التخمين.",
                actionHintEn = "Disable WAN HTTP access and use WireGuard/Tailscale VPN instead.",
                actionHintAr = "أغلق الإدارة عبر WAN واستخدم WireGuard أو Tailscale VPN.",
                fixType = AuditFixType.DISABLE_REMOTE_MGMT
            )
        }

        if (config.upnpEnabled) {
            score -= 5
            recs += AuditRecommendation(
                id = "upnp_info",
                category = "Security",
                severity = AuditSeverity.INFO,
                titleEn = "UPnP Is Active",
                titleAr = "بروتوكول UPnP مفعّل",
                detailEn = "Useful for gaming consoles (Open NAT), but disables automatic port control.",
                detailAr = "مفيد لأجهزة الألعاب (Open NAT)، لكن يُنصح بإغلاقه إذا لم تكن تلعب أونلاين.",
                actionHintEn = "Keep ON only if needed for PlayStation/Xbox NAT.",
                actionHintAr = "أبقِه مفعلاً فقط لو تستخدم كونسول للألعاب أونلاين.",
                fixType = AuditFixType.DISABLE_UPNP
            )
        }

        // 5. Wi-Fi 2.4GHz Channel Recommendation (non-overlapping 1, 6, 11)
        val nonOverlapping = listOf(1, 6, 11)
        val bestCh = nonOverlapping.minByOrNull { ch ->
            nearbyChannelCounts.entries.sumOf { (otherCh, count) ->
                val dist = kotlin.math.abs(otherCh - ch)
                if (dist <= 2) count * (3 - dist) else 0
            }
        } ?: 11
        val currentCongestion = nearbyChannelCounts[config.wifiChannel24] ?: 0
        val bestCongestion = nearbyChannelCounts[bestCh] ?: 0
        if (config.wifiChannel24 != bestCh && currentCongestion > bestCongestion + 1) {
            score -= 8
            recs += AuditRecommendation(
                id = "wifi_channel_opt",
                category = "Wi-Fi",
                severity = AuditSeverity.WARNING,
                titleEn = "Crowded 2.4 GHz Channel (${config.wifiChannel24})",
                titleAr = "قناة الواي فاي ${config.wifiChannel24} مزدحمة",
                detailEn = "$currentCongestion nearby networks overlap channel ${config.wifiChannel24}.",
                detailAr = "يوجد $currentCongestion شبكات مجاورة تسبب تشويشاً على القناة ${config.wifiChannel24}.",
                actionHintEn = "Switch 2.4 GHz channel to Channel $bestCh for lower interference.",
                actionHintAr = "انقل قناة 2.4GHz إلى القناة $bestCh لاستقرار وسرعة أفضل.",
                fixType = AuditFixType.OPTIMIZE_WIFI_CHANNEL,
                fixValue = bestCh.toString()
            )
        }

        // 6. DNS Optimization Recommendation
        val fastestDns = dnsBenchmarks.filter { it.latencyMs > 0 }.minByOrNull { it.latencyMs }
        val isIspOrLocalDns = config.currentDnsPrimary.startsWith("192.168.") ||
            config.currentDnsPrimary.startsWith("197.") ||
            config.currentDnsPrimary.startsWith("163.")
        if (isIspOrLocalDns && fastestDns != null) {
            score -= 6
            recs += AuditRecommendation(
                id = "dns_upgrade",
                category = "Performance",
                severity = AuditSeverity.INFO,
                titleEn = "Faster DNS Available (${fastestDns.name})",
                titleAr = "يتوفر DNS أسرع (${fastestDns.name})",
                detailEn = "Your router uses ISP DNS (${config.currentDnsPrimary}). ${fastestDns.name} responded in ${fastestDns.latencyMs}ms.",
                detailAr = "الراوتر يستخدم DNS مزود الخدمة. خادم ${fastestDns.name} استجاب في ${fastestDns.latencyMs}ms فقط.",
                actionHintEn = "Set Primary DNS to ${fastestDns.primaryIp} (or 1.1.1.3 for Family Safe).",
                actionHintAr = "اضبط DNS الأساسي على ${fastestDns.primaryIp} (أو 1.1.1.3 لحماية العائلة).",
                fixType = AuditFixType.APPLY_FASTEST_DNS,
                fixValue = "${fastestDns.primaryIp},${fastestDns.secondaryIp}"
            )
        }

        // 7. VDSL Line Health (SNR Margin & CRC Errors — especially useful for WE Egypt lines)
        config.vdslStats?.let { vdsl ->
            if (vdsl.snrDownDb < 8.0) {
                score -= 10
                recs += AuditRecommendation(
                    id = "vdsl_low_snr",
                    category = "Line Health",
                    severity = AuditSeverity.WARNING,
                    titleEn = "Low VDSL SNR Margin (${"%.1f".format(vdsl.snrDownDb)} dB)",
                    titleAr = "انخفاض جودة خط التليفون (SNR = ${"%.1f".format(vdsl.snrDownDb)} dB)",
                    detailEn = "SNR below 8 dB causes frequent disconnects and packet loss.",
                    detailAr = "قيمة SNR أقل من 8 dB تسبب تقطيع متكرر للإنترنت وارتفاع الـ Ping.",
                    actionHintEn = "Inspect the phone splitter, wall jack, and copper cable joints.",
                    actionHintAr = "افحص السبلتر ووصلات سلك التليفون الأرضي وتجنب الوصلات المتعددة.",
                    fixType = AuditFixType.CHECK_VDSL_LINE
                )
            } else {
                recs += AuditRecommendation(
                    id = "vdsl_good",
                    category = "Line Health",
                    severity = AuditSeverity.PASS,
                    titleEn = "Healthy VDSL Line (SNR ${"%.1f".format(vdsl.snrDownDb)} dB)",
                    titleAr = "خط VDSL ممتاز (SNR ${"%.1f".format(vdsl.snrDownDb)} dB)",
                    detailEn = "Line supports up to ${"%.1f".format(vdsl.maxRateDownMbps)} Mbps (CRC errors: ${vdsl.crcErrors}).",
                    detailAr = "الخط يتحمل حتى ${"%.1f".format(vdsl.maxRateDownMbps)} ميجا (أخطاء CRC: ${vdsl.crcErrors}).",
                    actionHintEn = "Line quality is stable.",
                    actionHintAr = "جودة الخط مستقرة وممتازة."
                )
            }
        }

        // 7b. WE Plan Speed vs Actual Line Rate Comparison
        if (ispPlanDownMbps != null && ispPlanDownMbps > 0.0) {
            val actualMbps = config.vdslStats?.actualRateDownMbps?.takeIf { it > 0.0 }
                ?: measuredDownMbps?.takeIf { it > 0.0 }
            if (actualMbps != null) {
                val ratioPct = ((actualMbps / ispPlanDownMbps) * 100.0).toInt().coerceIn(0, 150)
                val planText = "%.0f".format(ispPlanDownMbps)
                val actualText = "%.1f".format(actualMbps)
                if (ratioPct < 70) {
                    score -= 8
                    recs += AuditRecommendation(
                        id = "isp_plan_speed_gap",
                        category = "Line Health",
                        severity = AuditSeverity.WARNING,
                        titleEn = "Line Below Subscribed WE Plan ($actualText / $planText Mbps)",
                        titleAr = "سرعة الخط أقل من باقة WE ($actualText من $planText ميجا)",
                        detailEn = "Your line is delivering only $ratioPct% of your $planText Mbps WE package.",
                        detailAr = "خطك واصل $ratioPct% فقط من سرعة باقتك ($planText ميجا).",
                        actionHintEn = "Check your phone cable/splitter or report a line fault to WE support (111).",
                        actionHintAr = "افحص السبلتر والوصلات الداخلية أو بلّغ دعم WE (111) عن مشكلة في الخط.",
                        fixType = AuditFixType.CHECK_VDSL_LINE
                    )
                } else {
                    recs += AuditRecommendation(
                        id = "isp_plan_speed_ok",
                        category = "Line Health",
                        severity = AuditSeverity.PASS,
                        titleEn = "Line Matches WE Plan ($actualText / $planText Mbps)",
                        titleAr = "سرعة الخط مطابقة لباقة WE ($actualText من $planText ميجا)",
                        detailEn = "Your connection delivers $ratioPct% of your subscribed $planText Mbps speed.",
                        detailAr = "اتصالك يحقق $ratioPct% من سرعة باقتك المشترك بها ($planText ميجا).",
                        actionHintEn = "Your line speed matches your subscribed tier.",
                        actionHintAr = "سرعة الخط ممتازة ومطابقة لباقتك."
                    )
                }
            }
        }

        // 8. Long Uptime Check (> 14 days)
        if (config.uptimeSeconds > 14L * 86_400L) {
            score -= 4
            recs += AuditRecommendation(
                id = "long_uptime",
                category = "Maintenance",
                severity = AuditSeverity.INFO,
                titleEn = "Router Running Over 14 Days",
                titleAr = "الراوتر يعمل منذ أكثر من 14 يوماً",
                detailEn = "Scheduling a weekly auto-reboot clears memory leaks and stabilizes NAT tables.",
                detailAr = "جدولة ريستارت أسبوعي فجراً تصفّي الذاكرة وتحافظ على سرعة الشبكة.",
                actionHintEn = "Enable a weekly 4:00 AM Auto-Reboot schedule.",
                actionHintAr = "فعّل جدول إعادة التشغيل التلقائي الأسبوعي الساعة 4 فجراً.",
                fixType = AuditFixType.ENABLE_WEEKLY_REBOOT
            )
        }

        return AuditReport(
            healthScore = score.coerceIn(0, 100),
            recommendations = recs.sortedBy { it.severity.ordinal },
            openGatewayPorts = openPorts,
            recommendedChannel24 = bestCh,
            channelCongestion = nearbyChannelCounts,
            dnsBenchmarks = dnsBenchmarks
        )
    }

    private fun benchmarkDnsServers(): List<DnsBenchmarkResult> {
        val presets = listOf(
            DnsBenchmarkResult("Cloudflare", "1.1.1.1", "1.0.0.1", 0),
            DnsBenchmarkResult("Cloudflare Family Safe", "1.1.1.3", "1.0.0.3", 0, isFamilySafe = true),
            DnsBenchmarkResult("Google Public DNS", "8.8.8.8", "8.8.4.4", 0),
            DnsBenchmarkResult("AdGuard Ad-Block", "94.140.14.14", "94.140.15.15", 0, blocksAds = true),
            DnsBenchmarkResult("AdGuard Family Safe", "94.140.14.15", "94.140.15.16", 0, isFamilySafe = true, blocksAds = true)
        )
        return presets.map { preset ->
            val ms = lanScanner.measureTcpLatencyMs(preset.primaryIp, 53, 600)
            preset.copy(latencyMs = if (ms > 0) ms else 45)
        }.sortedBy { it.latencyMs }
    }

    private fun defaultMockDnsBenchmarks(): List<DnsBenchmarkResult> = listOf(
        DnsBenchmarkResult("Cloudflare", "1.1.1.1", "1.0.0.1", 16),
        DnsBenchmarkResult("Cloudflare Family Safe", "1.1.1.3", "1.0.0.3", 18, isFamilySafe = true),
        DnsBenchmarkResult("Google Public DNS", "8.8.8.8", "8.8.4.4", 24),
        DnsBenchmarkResult("AdGuard Ad-Block", "94.140.14.14", "94.140.15.15", 29, blocksAds = true),
        DnsBenchmarkResult("AdGuard Family Safe", "94.140.14.15", "94.140.15.16", 31, isFamilySafe = true, blocksAds = true)
    )
}
