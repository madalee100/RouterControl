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
import com.routercontrol.app.domain.model.DnsPresetCategory
import com.routercontrol.app.domain.model.GlobalDnsPreset
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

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
        nearbyChannelCounts5: Map<Int, Int> = emptyMap(),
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

        val resolvedConfig = if (config.upnpEnabled == null && probeLiveNetwork) {
            val probedUpnp = probeUpnpIgdActive(gatewayIp)
            if (probedUpnp != null) config.copy(upnpEnabled = probedUpnp) else config
        } else {
            config
        }

        val dnsResults = if (probeLiveNetwork) {
            benchmarkDnsServers(currentDnsPrimary = resolvedConfig.currentDnsPrimary)
        } else {
            defaultMockDnsBenchmarks()
        }

        evaluateAudit(
            config = resolvedConfig,
            openPorts = openPorts,
            nearbyChannelCounts = nearbyChannelCounts,
            nearbyChannelCounts5 = nearbyChannelCounts5,
            dnsBenchmarks = dnsResults,
            ispPlanDownMbps = ispPlanDownMbps,
            measuredDownMbps = measuredDownMbps
        )
    }

    /**
     * Sends a single unicast SSDP M-SEARCH for InternetGatewayDevice:1 directly to the gateway.
     * Returns `true` ONLY if the router affirmatively responds with an IGD service; otherwise `null`
     * (never assumes UPnP is active when silent or blocked).
     */
    internal fun probeUpnpIgdActive(gatewayIp: String, timeoutMs: Int = 550): Boolean? {
        if (!isValidIpv4(gatewayIp)) return null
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
                socket.soTimeout = timeoutMs
                socket.send(DatagramPacket(query, query.size, target, 1900))
                val buf = ByteArray(2048)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                val fromGateway = resp.address?.hostAddress == gatewayIp
                if (fromGateway && text.contains("InternetGatewayDevice", ignoreCase = true)) {
                    true
                } else {
                    null
                }
            }
        }.getOrNull()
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
        measuredDownMbps: Double? = null,
        nearbyChannelCounts5: Map<Int, Int> = emptyMap()
    ): AuditReport {
        var score = 100
        val recs = mutableListOf<AuditRecommendation>()

        // 1. Wi-Fi Encryption Check (2.4 GHz & 5 GHz)
        fun evaluateBandEncryption(encRaw: String, bandLabel: String?, idSuffix: String) {
            val enc = encRaw.uppercase()
            val bandEn = if (bandLabel != null) " ($bandLabel)" else ""
            val bandAr = if (bandLabel != null) " ($bandLabel)" else ""
            when {
                enc.contains("OPEN") || enc.contains("WEP") -> {
                    score -= 30
                    recs += AuditRecommendation(
                        id = "wifi_enc_critical$idSuffix",
                        category = "Security",
                        severity = AuditSeverity.CRITICAL,
                        titleEn = "Insecure Wi-Fi Encryption$bandEn ($enc)",
                        titleAr = "تشفير الواي فاي$bandAr غير آمن ($enc)",
                        detailEn = "Your Wi-Fi network$bandEn can be cracked in minutes.",
                        detailAr = "يمكن اختراق شبكتك$bandAr في دقائق بسبب التشفير الضعيف.",
                        actionHintEn = "Switch Wi-Fi security$bandEn to WPA2-AES or WPA3 immediately.",
                        actionHintAr = "حوّل تشفير الواي فاي$bandAr فوراً إلى WPA2-AES أو WPA3.",
                        fixType = AuditFixType.UPGRADE_WIFI_ENCRYPTION
                    )
                }
                enc.contains("TKIP") || (enc.contains("WPA") && !enc.contains("WPA2") && !enc.contains("WPA3")) -> {
                    score -= 15
                    recs += AuditRecommendation(
                        id = "wifi_enc_warn$idSuffix",
                        category = "Security",
                        severity = AuditSeverity.WARNING,
                        titleEn = "Legacy Wi-Fi Encryption$bandEn ($enc)",
                        titleAr = "تشفير واي فاي$bandAr قديم ($enc)",
                        detailEn = "TKIP/WPA1 degrades both security and max Wi-Fi speed$bandEn.",
                        detailAr = "تشفير TKIP يضعف الأمان ويقلل سرعة الواي فاي القصوى$bandAr.",
                        actionHintEn = "Use WPA2-AES (CCMP) or WPA3-Personal$bandEn.",
                        actionHintAr = "استخدم WPA2-AES أو WPA3$bandAr.",
                        fixType = AuditFixType.UPGRADE_WIFI_ENCRYPTION
                    )
                }
                else -> {
                    recs += AuditRecommendation(
                        id = "wifi_enc_pass$idSuffix",
                        category = "Security",
                        severity = AuditSeverity.PASS,
                        titleEn = "Strong Wi-Fi Encryption$bandEn ($enc)",
                        titleAr = "تشفير واي فاي$bandAr قوي ($enc)",
                        detailEn = "Modern AES/WPA2-WPA3 encryption is active$bandEn.",
                        detailAr = "تشفير قوي وحديث مفعّل على الشبكة$bandAr.",
                        actionHintEn = "No change needed.",
                        actionHintAr = "لا يلزم أي تعديل."
                    )
                }
            }
        }

        val hasEnc5 = !config.wifiEncryption5.isNullOrBlank()
        evaluateBandEncryption(config.wifiEncryption, if (hasEnc5) "2.4 GHz" else null, "")
        if (hasEnc5) {
            evaluateBandEncryption(config.wifiEncryption5.orEmpty(), "5 GHz", "_5")
        }

        // 2. WPS Vulnerability Check (2.4 GHz & 5 GHz)
        val wps24 = config.wpsEnabled
        val wps5 = config.wpsEnabled5 == true
        if (wps24 || wps5) {
            val wpsBandSuffix = when {
                wps24 && wps5 -> " (2.4 GHz & 5 GHz)"
                wps5 -> " (5 GHz)"
                config.wpsEnabled5 == false -> " (2.4 GHz)"
                else -> ""
            }
            score -= 15
            recs += AuditRecommendation(
                id = "wps_enabled",
                category = "Security",
                severity = AuditSeverity.CRITICAL,
                titleEn = "WPS Is Enabled$wpsBandSuffix",
                titleAr = "ثغرة WPS مفعّلة على الراوتر$wpsBandSuffix",
                detailEn = "WPS PIN brute-force attacks can bypass strong Wi-Fi passwords.",
                detailAr = "ميزة WPS معروفة بثغرات التخمين التي تسمح بكسر باسورد الواي فاي.",
                actionHintEn = "Disable WPS in Wireless Settings$wpsBandSuffix.",
                actionHintAr = "أغلق ميزة WPS فوراً من إعدادات الواي فاي$wpsBandSuffix.",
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

        when (config.upnpEnabled) {
            true -> {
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
            false -> {
                recs += AuditRecommendation(
                    id = "upnp_disabled",
                    category = "Security",
                    severity = AuditSeverity.PASS,
                    titleEn = "UPnP Is Disabled",
                    titleAr = "بروتوكول UPnP مغلق",
                    detailEn = "Automatic port forwarding is turned off on your router.",
                    detailAr = "ميزة فتح البورتات التلقائية (UPnP) مغلقة على الراوتر.",
                    actionHintEn = "No change needed.",
                    actionHintAr = "لا يلزم أي تعديل."
                )
            }
            null -> Unit // Unknown (router did not report UPnP and did not reply to SSDP IGD) — never fabricate a warning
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
        if (!config.autoChannel24 &&
            config.wifiChannel24 in 1..13 &&
            nearbyChannelCounts.isNotEmpty() &&
            config.wifiChannel24 != bestCh &&
            currentCongestion > bestCongestion + 1
        ) {
            recs += AuditRecommendation(
                id = "wifi_channel_opt",
                category = "Wi-Fi 2.4G",
                severity = AuditSeverity.WARNING,
                titleEn = "Crowded 2.4 GHz Channel (${config.wifiChannel24})",
                titleAr = "قناة 2.4 GHz رقم ${config.wifiChannel24} مزدحمة",
                detailEn = "$currentCongestion nearby networks overlap channel ${config.wifiChannel24}.",
                detailAr = "يوجد $currentCongestion شبكات مجاورة تسبب تشويشاً على القناة ${config.wifiChannel24}.",
                actionHintEn = "Switch 2.4 GHz channel to Channel $bestCh for lower interference.",
                actionHintAr = "انقل قناة 2.4 GHz إلى القناة $bestCh لاستقرار وسرعة أفضل.",
                fixType = AuditFixType.OPTIMIZE_WIFI_CHANNEL,
                fixValue = bestCh.toString()
            )
        }

        // 5b. Wi-Fi 5GHz Channel Recommendation (standard non-DFS 36–48, 149–165)
        val bestCh5 = recommendBestChannel5(
            nearbyChannelCounts5,
            currentChannel = config.wifiChannel5.takeIf { it in 36..165 }
        )
        val currentCongestion5 = nearbyChannelCounts5[config.wifiChannel5] ?: 0
        val bestCongestion5 = nearbyChannelCounts5[bestCh5] ?: 0
        if (!config.autoChannel5 &&
            config.wifiChannel5 in 36..165 &&
            nearbyChannelCounts5.isNotEmpty() &&
            config.wifiChannel5 != bestCh5 &&
            currentCongestion5 > bestCongestion5 + 1
        ) {
            recs += AuditRecommendation(
                id = "wifi_channel_opt_5",
                category = "Wi-Fi 5G",
                severity = AuditSeverity.WARNING,
                titleEn = "Crowded 5 GHz Channel (${config.wifiChannel5})",
                titleAr = "قناة 5 GHz رقم ${config.wifiChannel5} مزدحمة",
                detailEn = "$currentCongestion5 nearby networks share 5 GHz channel ${config.wifiChannel5}.",
                detailAr = "يوجد $currentCongestion5 شبكات مجاورة على قناة 5 GHz رقم ${config.wifiChannel5}.",
                actionHintEn = "Switch 5 GHz channel to Channel $bestCh5 for cleaner high-speed Wi-Fi.",
                actionHintAr = "انقل قناة 5 GHz إلى القناة $bestCh5 لأداء أسرع وأكثر استقراراً.",
                fixType = AuditFixType.OPTIMIZE_WIFI_CHANNEL_5,
                fixValue = bestCh5.toString()
            )
        }

        // 6. DNS Optimization Recommendation (pick fastest reachable standard DNS vs current DNS)
        val fastestDns = pickFastestStandardDns(dnsBenchmarks, excludePrimaryIp = config.currentDnsPrimary)
        val currentDnsLatency = dnsBenchmarks
            .firstOrNull { it.primaryIp == config.currentDnsPrimary && it.latencyMs > 0 }
            ?.latencyMs
        val isIspOrLocalDns = config.currentDnsPrimary.startsWith("192.168.") ||
            config.currentDnsPrimary.startsWith("197.") ||
            config.currentDnsPrimary.startsWith("163.")
        val isMeaningfullyFaster = currentDnsLatency == null ||
            (fastestDns != null && fastestDns.latencyMs + 2 < currentDnsLatency)
        if (isIspOrLocalDns && fastestDns != null && isMeaningfullyFaster) {
            val comparisonEn = if (currentDnsLatency != null) {
                " (${fastestDns.latencyMs}ms vs ${currentDnsLatency}ms)"
            } else {
                " (${fastestDns.latencyMs}ms)"
            }
            val comparisonAr = if (currentDnsLatency != null) {
                " (${fastestDns.latencyMs}ms مقابل ${currentDnsLatency}ms)"
            } else {
                " (${fastestDns.latencyMs}ms)"
            }
            recs += AuditRecommendation(
                id = "dns_upgrade",
                category = "Performance",
                severity = AuditSeverity.INFO,
                titleEn = "Faster DNS Available (${fastestDns.name})",
                titleAr = "يتوفر DNS أسرع (${fastestDns.name})",
                detailEn = "Tested live: ${fastestDns.name} responded fastest$comparisonEn vs your current DNS (${config.currentDnsPrimary}).",
                detailAr = "نتيجة الاختبار: خادم ${fastestDns.name} هو الأسرع$comparisonAr مقارنة بـ DNS الحالي (${config.currentDnsPrimary}).",
                actionHintEn = "Set Primary DNS to ${fastestDns.primaryIp} (or 1.1.1.3 for Family Safe).",
                actionHintAr = "اضبط DNS الأساسي على ${fastestDns.primaryIp} (أو 1.1.1.3 لحماية العائلة).",
                fixType = AuditFixType.APPLY_FASTEST_DNS,
                fixValue = "${fastestDns.primaryIp},${fastestDns.secondaryIp}"
            )
        }

        // 7. VDSL Line Health (SNR Margin & CRC Errors — especially useful for WE Egypt lines)
        config.vdslStats?.let { vdsl ->
            if (vdsl.snrDownDb < 8.0) {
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
            recommendedChannel5 = bestCh5,
            channelCongestion = nearbyChannelCounts,
            channelCongestion5 = nearbyChannelCounts5,
            dnsBenchmarks = dnsBenchmarks
        )
    }

    /**
     * Benchmarks major public DNS servers (and optionally the router's current DNS) in parallel
     * using 3 real RFC 1035 UDP:53 A-record queries per server (taking the median RTT).
     * Falls back to TCP:53 handshake if UDP:53 is blocked, and marks unreachable servers as `-1`
     * so a blocked/dead DNS can never be chosen as "fastest".
     */
    suspend fun benchmarkDnsServers(
        currentDnsPrimary: String? = null
    ): List<DnsBenchmarkResult> = withContext(Dispatchers.IO) {
        val basePresets = GLOBAL_DNS_PRESETS.map { p ->
            DnsBenchmarkResult(
                name = p.name,
                primaryIp = p.primaryIp,
                secondaryIp = p.secondaryIp,
                latencyMs = 0,
                isFamilySafe = p.isFamilySafe,
                blocksAds = p.blocksAds
            )
        }
        val cleanCurrent = currentDnsPrimary?.trim().orEmpty()
        val presets = if (isValidIpv4(cleanCurrent) && basePresets.none { it.primaryIp == cleanCurrent }) {
            basePresets + DnsBenchmarkResult("Current DNS", cleanCurrent, "", 0)
        } else {
            basePresets
        }

        val measured = coroutineScope {
            presets.map { preset ->
                async(Dispatchers.IO) {
                    val ms = measureDnsMedianLatencyMs(preset.primaryIp, port = 53, timeoutMs = 550)
                    preset.copy(latencyMs = ms)
                }
            }.awaitAll()
        }

        measured.sortedWith(
            compareBy<DnsBenchmarkResult> { it.latencyMs <= 0 }
                .thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE }
        )
    }

    internal fun measureDnsMedianLatencyMs(
        ip: String,
        port: Int = 53,
        timeoutMs: Int = 550,
        domains: List<String> = PROBE_DOMAINS
    ): Int {
        val samples = mutableListOf<Int>()
        for (domain in domains) {
            val rtt = probeUdpDnsQueryMs(ip, port, domain, timeoutMs)
            if (rtt > 0) samples += rtt
        }
        if (samples.isNotEmpty()) {
            val sorted = samples.sorted()
            return sorted[sorted.size / 2]
        }
        // Fallback to TCP:53 only when all UDP queries fail (e.g. restrictive networks)
        val tcpMs = lanScanner.measureTcpLatencyMs(ip, port, timeoutMs)
        return if (tcpMs > 0) tcpMs else -1
    }

    private fun probeUdpDnsQueryMs(ip: String, port: Int, domain: String, timeoutMs: Int): Int =
        runCatching {
            val txId = TX_ID_GEN.incrementAndGet() and 0xFFFF
            val query = buildDnsQueryPacket(domain, txId)
            val address = InetAddress.getByName(ip)
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val reqPacket = DatagramPacket(query, query.size, address, port)
                val respBuf = ByteArray(512)
                val respPacket = DatagramPacket(respBuf, respBuf.size)
                val startNs = System.nanoTime()
                socket.send(reqPacket)
                socket.receive(respPacket)
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                if (isValidDnsResponse(respBuf, respPacket.length, txId)) elapsedMs else -1
            }
        }.getOrDefault(-1)

    private fun defaultMockDnsBenchmarks(): List<DnsBenchmarkResult> = listOf(
        DnsBenchmarkResult("Cloudflare", "1.1.1.1", "1.0.0.1", 16),
        DnsBenchmarkResult("Cloudflare Family Safe", "1.1.1.3", "1.0.0.3", 18, isFamilySafe = true),
        DnsBenchmarkResult("Google Public DNS", "8.8.8.8", "8.8.4.4", 24),
        DnsBenchmarkResult("Quad9", "9.9.9.9", "149.112.112.112", 26),
        DnsBenchmarkResult("OpenDNS", "208.67.222.222", "208.67.220.220", 28),
        DnsBenchmarkResult("AdGuard Ad-Block", "94.140.14.14", "94.140.15.15", 29, blocksAds = true),
        DnsBenchmarkResult("AdGuard Family Safe", "94.140.14.15", "94.140.15.16", 31, isFamilySafe = true, blocksAds = true)
    )

    companion object {
        private val TX_ID_GEN = AtomicInteger(1)
        private val IPV4_REGEX = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
        private val PROBE_DOMAINS = listOf("example.com", "iana.org", "wikipedia.org")

        val CHANNELS_24: List<Int> = (1..13).toList()
        val NON_OVERLAPPING_CHANNELS_24: List<Int> = listOf(1, 6, 11)
        val CHANNELS_5_NON_DFS: List<Int> = listOf(36, 40, 44, 48, 149, 153, 157, 161, 165)

        /**
         * Curated global public DNS catalog covering speed, privacy, security, ad-blocking,
         * and family-safe filtering. Shared between the live benchmark engine and Router Settings UI.
         */
        val GLOBAL_DNS_PRESETS: List<GlobalDnsPreset> = listOf(
            GlobalDnsPreset(
                id = "cloudflare",
                name = "Cloudflare",
                primaryIp = "1.1.1.1",
                secondaryIp = "1.0.0.1",
                category = DnsPresetCategory.SPEED,
                tagEn = "Fastest & private",
                tagAr = "الأسرع والخصوصية"
            ),
            GlobalDnsPreset(
                id = "google",
                name = "Google Public DNS",
                primaryIp = "8.8.8.8",
                secondaryIp = "8.8.4.4",
                category = DnsPresetCategory.SPEED,
                tagEn = "Reliable global",
                tagAr = "عالمي ومستقر"
            ),
            GlobalDnsPreset(
                id = "quad9",
                name = "Quad9",
                primaryIp = "9.9.9.9",
                secondaryIp = "149.112.112.112",
                category = DnsPresetCategory.SECURITY,
                tagEn = "Blocks malware",
                tagAr = "حماية من البرمجيات الخبيثة"
            ),
            GlobalDnsPreset(
                id = "opendns",
                name = "OpenDNS",
                primaryIp = "208.67.222.222",
                secondaryIp = "208.67.220.220",
                category = DnsPresetCategory.PRIVACY,
                tagEn = "Reliable & safe",
                tagAr = "موثوق وآمن"
            ),
            GlobalDnsPreset(
                id = "controld",
                name = "Control D",
                primaryIp = "76.76.2.0",
                secondaryIp = "76.76.10.0",
                category = DnsPresetCategory.SPEED,
                tagEn = "Fast unfiltered",
                tagAr = "سريع بدون فلترة"
            ),
            GlobalDnsPreset(
                id = "nextdns",
                name = "NextDNS",
                primaryIp = "45.90.28.0",
                secondaryIp = "45.90.30.0",
                category = DnsPresetCategory.PRIVACY,
                tagEn = "Global privacy DNS",
                tagAr = "DNS خصوصية عالمي"
            ),
            GlobalDnsPreset(
                id = "adguard_ads",
                name = "AdGuard Ad-Block",
                primaryIp = "94.140.14.14",
                secondaryIp = "94.140.15.15",
                category = DnsPresetCategory.AD_BLOCK,
                tagEn = "Blocks ads & trackers",
                tagAr = "حجب الإعلانات والتتبع",
                blocksAds = true
            ),
            GlobalDnsPreset(
                id = "cloudflare_malware",
                name = "Cloudflare Security",
                primaryIp = "1.1.1.2",
                secondaryIp = "1.0.0.2",
                category = DnsPresetCategory.SECURITY,
                tagEn = "Blocks malware",
                tagAr = "يحجب المواقع الضارة"
            ),
            GlobalDnsPreset(
                id = "cloudflare_family",
                name = "Cloudflare Family Safe",
                primaryIp = "1.1.1.3",
                secondaryIp = "1.0.0.3",
                category = DnsPresetCategory.FAMILY,
                tagEn = "Family & malware safe",
                tagAr = "حماية العائلة والبرمجيات",
                isFamilySafe = true
            ),
            GlobalDnsPreset(
                id = "adguard_family",
                name = "AdGuard Family Safe",
                primaryIp = "94.140.14.15",
                secondaryIp = "94.140.15.16",
                category = DnsPresetCategory.FAMILY,
                tagEn = "Blocks ads & adult sites",
                tagAr = "حجب الإعلانات والمحتوى",
                isFamilySafe = true,
                blocksAds = true
            ),
            GlobalDnsPreset(
                id = "cleanbrowsing_family",
                name = "CleanBrowsing Family",
                primaryIp = "185.228.168.168",
                secondaryIp = "185.228.169.168",
                category = DnsPresetCategory.FAMILY,
                tagEn = "Strict family filter",
                tagAr = "فلتر عائلي قوي",
                isFamilySafe = true
            )
        )

        /**
         * Strict IPv4 validation (four 0..255 decimal octets, no whitespace or trailing garbage).
         */
        fun isValidIpv4(value: String): Boolean {
            val clean = value.trim()
            if (!IPV4_REGEX.matches(clean)) return false
            return clean.split('.').all { part ->
                val n = part.toIntOrNull()
                n != null && n in 0..255
            }
        }

        /**
         * Returns true when a scanned Wi-Fi network belongs to the user's own main router or
         * one of their registered access points, so it should not be counted as neighbor congestion.
         */
        fun isOwnNetworkScan(
            bssid: String?,
            ssid: String?,
            ownBssids: Set<String>,
            ownSsids: Set<String>
        ): Boolean {
            val normalizedBssid = bssid?.trim()?.lowercase().orEmpty()
            if (normalizedBssid.isNotEmpty() &&
                normalizedBssid != "00:00:00:00:00:00" &&
                normalizedBssid != "02:00:00:00:00:00" &&
                normalizedBssid in ownBssids
            ) {
                return true
            }
            val normalizedSsid = ssid?.trim()?.lowercase().orEmpty()
            if (normalizedSsid.isNotEmpty() &&
                normalizedSsid != "<unknown ssid>" &&
                normalizedSsid in ownSsids
            ) {
                return true
            }
            return false
        }

        /**
         * Picks the least congested non-overlapping 2.4 GHz channel (1, 6, or 11) using weighted
         * adjacent-channel overlap scoring (distance <= 2 overlaps strongly in 20 MHz 802.11b/g/n).
         */
        fun recommendBestChannel24(
            channelCounts: Map<Int, Int>,
            currentChannel: Int? = null
        ): Int {
            fun score(ch: Int): Int = channelCounts.entries.sumOf { (otherCh, count) ->
                val dist = kotlin.math.abs(otherCh - ch)
                if (dist <= 2) count * (3 - dist) else 0
            }
            val minScore = NON_OVERLAPPING_CHANNELS_24.minOf { score(it) }
            val tied = NON_OVERLAPPING_CHANNELS_24.filter { score(it) == minScore }
            return if (currentChannel != null && currentChannel in tied) {
                currentChannel
            } else {
                tied.firstOrNull { it == 11 } ?: tied.first()
            }
        }

        /**
         * Picks the least crowded standard non-DFS 5 GHz channel (36–48, 149–165), preferring
         * the current channel on ties to avoid unnecessary disconnects.
         */
        fun recommendBestChannel5(
            channelCounts5: Map<Int, Int>,
            currentChannel: Int? = null
        ): Int {
            val candidates = CHANNELS_5_NON_DFS
            val minCount = candidates.minOf { ch -> channelCounts5[ch] ?: 0 }
            val tied = candidates.filter { (channelCounts5[it] ?: 0) == minCount }
            return if (currentChannel != null && currentChannel in tied) {
                currentChannel
            } else {
                tied.first()
            }
        }

        /**
         * Validates a Wi-Fi SSID (IEEE 802.11: 1..32 UTF-8 bytes, no control characters).
         * Returns null if valid, or a short error code ("empty", "too_long", "invalid_chars").
         */
        fun validateWifiSsid(ssid: String): String? {
            val clean = ssid.trim()
            if (clean.isEmpty()) return "empty"
            if (clean.toByteArray(Charsets.UTF_8).size > 32) return "too_long"
            if (clean.any { it.code < 0x20 || it.code == 0x7F }) return "invalid_chars"
            return null
        }

        /**
         * Validates a WPA2-PSK password using router-safe printable ASCII rules
         * (8..63 chars, excluding `;:"'&` and control chars to avoid breaking router CGI/UCI/Lua forms).
         * Returns null if valid, or a short error code ("too_short", "too_long", "invalid_chars").
         */
        fun validateWifiPassword(password: String): String? {
            if (password.length < 8) return "too_short"
            if (password.length > 63) return "too_long"
            val forbidden = setOf(';', ':', '"', '\'', '&', '\\')
            if (password.any { it.code !in 0x20..0x7E || it in forbidden }) return "invalid_chars"
            return null
        }

        /**
         * Selects the fastest reachable standard DNS server (avoiding ad-block/family-safe filtering
         * profiles for automatic switching unless explicitly requested).
         */
        fun pickFastestStandardDns(
            benchmarks: List<DnsBenchmarkResult>,
            excludePrimaryIp: String? = null
        ): DnsBenchmarkResult? {
            val reachable = benchmarks.filter {
                it.latencyMs > 0 &&
                    it.name != "Current DNS" &&
                    it.primaryIp != excludePrimaryIp
            }
            return reachable
                .filter { !it.isFamilySafe && !it.blocksAds }
                .minByOrNull { it.latencyMs }
                ?: reachable.minByOrNull { it.latencyMs }
        }

        /** Builds a minimal RFC 1035 DNS A-record query packet with Recursion Desired (RD=1). */
        fun buildDnsQueryPacket(domain: String, txId: Int): ByteArray {
            val out = ByteArrayOutputStream(64)
            // Header: ID, Flags (0x0100 RD=1), QDCOUNT=1, ANCOUNT=0, NSCOUNT=0, ARCOUNT=0
            out.write((txId ushr 8) and 0xFF)
            out.write(txId and 0xFF)
            out.write(0x01)
            out.write(0x00)
            out.write(0x00)
            out.write(0x01)
            out.write(0x00)
            out.write(0x00)
            out.write(0x00)
            out.write(0x00)
            out.write(0x00)
            out.write(0x00)
            for (label in domain.trim('.').split('.')) {
                val bytes = label.toByteArray(Charsets.US_ASCII)
                out.write(bytes.size and 0xFF)
                out.write(bytes)
            }
            out.write(0x00) // Root label terminator
            out.write(0x00)
            out.write(0x01) // QTYPE = A
            out.write(0x00)
            out.write(0x01) // QCLASS = IN
            return out.toByteArray()
        }

        /** Checks that a UDP DNS response matches the query txId, has QR=1, and returned NOERROR (RCODE=0). */
        fun isValidDnsResponse(bytes: ByteArray, length: Int, expectedTxId: Int): Boolean {
            if (length < 12) return false
            val id = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
            if (id != (expectedTxId and 0xFFFF)) return false
            val flags = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
            val isResponse = (flags and 0x8000) != 0
            val rcode = flags and 0x000F
            return isResponse && rcode == 0
        }
    }
}
