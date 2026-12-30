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
            benchmarkDnsServers(currentDnsPrimary = config.currentDnsPrimary)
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
            score -= 6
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
