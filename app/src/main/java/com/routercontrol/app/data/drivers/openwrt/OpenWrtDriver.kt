/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers.openwrt

import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.network.OuiVendorDatabase
import com.routercontrol.app.data.drivers.DriverActionResult
import com.routercontrol.app.data.drivers.RouterCredentials
import com.routercontrol.app.data.drivers.RouterDriver
import com.routercontrol.app.data.drivers.RouterHttpClientFactory
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DriverCapabilities
import com.routercontrol.app.domain.model.QosEnforcementLevel
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterQosProbeResult
import com.routercontrol.app.domain.model.RouterQosRuleRef
import com.routercontrol.app.domain.model.SmartModeApplyConfig
import com.routercontrol.app.domain.model.SmartModeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * OpenWrt LuCI JSON-RPC Driver inspired by YALA & WrtCtrl.
 * Supports full native device listing, firewall MAC blocking, SQM/QoS, Wi-Fi toggle, and reboot.
 */
class OpenWrtDriver(
    private val lanScanner: OfflineLanScanner = OfflineLanScanner()
) : RouterDriver {

    private val client = RouterHttpClientFactory.createLocalRouterClient()
    private var authToken: String = ""

    override val type: RouterDriverType = RouterDriverType.OPENWRT

    override val capabilities: DriverCapabilities = DriverCapabilities(
        canListDevices = true,
        canBlockDevice = true,
        canReboot = true,
        canReadPerDeviceSpeed = true,
        canReadWanStats = true,
        canToggleWifi = true,
        canManageGuestWifi = true,
        canApplyQos = true,
        canSyncNativeSchedule = true,
        canSetDns = true,
        hasRealQos = true,
        canQueryLiveGuestStatus = false
    )

    override suspend fun probe(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url("${baseUrl.trimEnd('/')}/cgi-bin/luci/").build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().lowercase()
                body.contains("openwrt") || body.contains("luci")
            }
        }.getOrDefault(false)
    }

    override suspend fun login(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val payload = """{"id":1,"method":"login","params":["${credentials.username}","${credentials.password}"]}"""
            val req = Request.Builder()
                .url("$base/cgi-bin/luci/rpc/auth")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val token = Regex(""""result"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1).orEmpty()
                if (token.isNotBlank()) {
                    authToken = token
                    DriverActionResult(true, "Authenticated with OpenWrt LuCI RPC")
                } else {
                    DriverActionResult(false, "OpenWrt auth failed")
                }
            }
        }.getOrElse { DriverActionResult(false, it.message ?: "OpenWrt login error") }
    }

    override suspend fun getConnectedDevices(credentials: RouterCredentials): List<ClientDevice> = withContext(Dispatchers.IO) {
        val leases = rpcExec(credentials, "cat /tmp/dhcp.leases")
        if (leases.isNotBlank()) {
            return@withContext parseDhcpLeases(leases)
        }
        if (!credentials.allowLanFallback) return@withContext emptyList()
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        lanScanner.scanSubnet(hostIp.substringBeforeLast('.', ""), hostIp, 64)
    }

    override suspend fun blockDevice(credentials: RouterCredentials, mac: String): DriverActionResult = withContext(Dispatchers.IO) {
        if (authToken.isBlank() && credentials.password.isNotBlank()) {
            login(credentials)
        }
        val cleanMac = DeviceDeduplicator.normalizeMac(mac)
        val ruleName = "rc_block_${cleanMac.replace(":", "")}"
        val cmd = "uci set firewall.$ruleName=rule && uci set firewall.$ruleName.name='RouterControl Block $cleanMac' && uci set firewall.$ruleName.src='lan' && uci set firewall.$ruleName.dest='wan' && uci set firewall.$ruleName.src_mac='$cleanMac' && uci set firewall.$ruleName.target='REJECT' && uci commit firewall && /etc/init.d/firewall reload"
        val out = rpcExec(credentials, cmd)
        DriverActionResult(out != "ERROR", "OpenWrt firewall rule added for $cleanMac", fallbackRequired = out == "ERROR")
    }

    override suspend fun unblockDevice(credentials: RouterCredentials, mac: String): DriverActionResult = withContext(Dispatchers.IO) {
        if (authToken.isBlank() && credentials.password.isNotBlank()) {
            login(credentials)
        }
        val cleanMac = DeviceDeduplicator.normalizeMac(mac)
        val ruleName = "rc_block_${cleanMac.replace(":", "")}"
        val out = rpcExec(credentials, "uci delete firewall.$ruleName && uci commit firewall && /etc/init.d/firewall reload")
        DriverActionResult(out != "ERROR", "OpenWrt firewall rule removed for $cleanMac", fallbackRequired = out == "ERROR")
    }

    override suspend fun reboot(credentials: RouterCredentials): DriverActionResult = withContext(Dispatchers.IO) {
        if (authToken.isBlank() && credentials.password.isNotBlank()) {
            login(credentials)
        }
        val out = rpcExec(credentials, "reboot")
        if (out != "ERROR") {
            DriverActionResult(true, "OpenWrt reboot initiated")
        } else {
            DriverActionResult(false, "OpenWrt RPC reboot failed — opening router admin WebView", fallbackRequired = true)
        }
    }

    override suspend fun getBandwidthStats(credentials: RouterCredentials): BandwidthSnapshot = withContext(Dispatchers.IO) {
        val hostIp = credentials.baseUrl.substringAfter("://").substringBefore(":").substringBefore("/")
        val ping = lanScanner.measureTcpLatencyMs(hostIp, 80, 500).coerceAtLeast(1)
        var rx = 0L
        var tx = 0L
        val raw = rpcExec(credentials, "cat /proc/net/dev")
        if (raw != "ERROR" && raw.isNotBlank()) {
            raw.lines().firstOrNull { line ->
                val trimmed = line.trim()
                trimmed.startsWith("wan") || trimmed.startsWith("eth0:") || trimmed.startsWith("pppoe")
            }?.let { line ->
                val afterColon = line.substringAfter(":").trim().split(Regex("\\s+"))
                rx = afterColon.getOrNull(0)?.toLongOrNull() ?: 0L
                tx = afterColon.getOrNull(8)?.toLongOrNull() ?: 0L
            }
        }
        BandwidthSnapshot(pingMs = ping, jitterMs = 1, wanRxBytesTotal = rx, wanTxBytesTotal = tx)
    }

    override suspend fun getRouterConfig(credentials: RouterCredentials): RouterConfigSnapshot =
        RouterConfigSnapshot(modelName = "OpenWrt Router", firmwareVersion = "OpenWrt 24.x")

    override suspend fun setWifiEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult = withContext(Dispatchers.IO) {
        val cmd = if (enabled) "wifi up" else "wifi down"
        DriverActionResult(rpcExec(credentials, cmd) != "ERROR", "OpenWrt Wi-Fi ${if (enabled) "up" else "down"}")
    }

    override suspend fun setGuestWifi(
        credentials: RouterCredentials,
        enabled: Boolean,
        ssid: String,
        password: String,
        clientIsolation: Boolean,
        maxSpeedMbps: Int
    ): DriverActionResult = withContext(Dispatchers.IO) {
        if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
        val disabledFlag = if (enabled) "0" else "1"
        val limitKbps = (maxSpeedMbps.coerceIn(1, 500)) * 1000
        val sqmCmd = if (enabled && maxSpeedMbps in 1..499) {
            " && (uci set sqm.guest.enabled='1' && uci set sqm.guest.download='$limitKbps' && uci set sqm.guest.upload='$limitKbps' && uci commit sqm && /etc/init.d/sqm restart || true)"
        } else {
            ""
        }
        val cmd = "uci set wireless.guest.disabled='$disabledFlag' && uci set wireless.guest.ssid='$ssid' && uci set wireless.guest.key='$password' && uci set wireless.guest.isolate='${if (clientIsolation) 1 else 0}' && uci commit wireless && wifi reload$sqmCmd"
        val out = rpcExec(credentials, cmd)
        DriverActionResult(
            out != "ERROR",
            if (out != "ERROR") {
                if (enabled) "OpenWrt Guest Wi-Fi '$ssid' ON (${maxSpeedMbps} Mbps)" else "OpenWrt Guest Wi-Fi OFF"
            } else {
                "OpenWrt Guest Wi-Fi failed — open LuCI WebView"
            },
            fallbackRequired = out == "ERROR"
        )
    }

    override suspend fun setWpsEnabled(credentials: RouterCredentials, enabled: Boolean): DriverActionResult =
        withContext(Dispatchers.IO) {
            if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
            val out = rpcExec(credentials, "uci set wireless.default_radio0.wps_pushbutton='${if (enabled) 1 else 0}' && uci commit wireless && wifi reload")
            DriverActionResult(out != "ERROR", "OpenWrt WPS ${if (enabled) "enabled" else "disabled"}", fallbackRequired = out == "ERROR")
        }

    override suspend fun setWifiChannel(credentials: RouterCredentials, channel24: Int): DriverActionResult =
        withContext(Dispatchers.IO) {
            if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
            val valStr = if (channel24 <= 0) "auto" else channel24.toString()
            val out = rpcExec(credentials, "uci set wireless.radio0.channel='$valStr' && uci commit wireless && wifi reload")
            DriverActionResult(out != "ERROR", "OpenWrt 2.4 GHz channel set to ${if (channel24 <= 0) "Auto" else channel24}", fallbackRequired = out == "ERROR")
        }

    override suspend fun setWifiChannel5(credentials: RouterCredentials, channel5: Int): DriverActionResult =
        withContext(Dispatchers.IO) {
            if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
            val valStr = if (channel5 <= 0) "auto" else channel5.toString()
            val out = rpcExec(credentials, "uci set wireless.radio1.channel='$valStr' && uci commit wireless && wifi reload")
            DriverActionResult(out != "ERROR", "OpenWrt 5 GHz channel set to ${if (channel5 <= 0) "Auto" else channel5}", fallbackRequired = out == "ERROR")
        }

    override suspend fun setMainWifiCredentials(
        credentials: RouterCredentials,
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
        val iface = if (is5Ghz) "default_radio1" else "default_radio0"
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val safeSsid = ssid.trim().replace("'", "'\\''")
        val safePass = password.replace("'", "'\\''")
        val cmd = "uci set wireless.$iface.ssid='$safeSsid' && uci set wireless.$iface.key='$safePass' && uci commit wireless && wifi reload"
        val out = rpcExec(credentials, cmd)
        DriverActionResult(
            out != "ERROR",
            if (out != "ERROR") "OpenWrt $bandLabel Wi-Fi updated to '${ssid.trim()}'" else "Open LuCI WebView to update $bandLabel Wi-Fi",
            fallbackRequired = out == "ERROR"
        )
    }

    override suspend fun probeQosSupport(credentials: RouterCredentials): RouterQosProbeResult =
        withContext(Dispatchers.IO) {
            if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
            val sqmOut = rpcExec(credentials, "uci -q show sqm")
            if (sqmOut == "ERROR") {
                return@withContext RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    diagCode = "h403",
                    messageEn = "Could not query OpenWrt SQM status (check credentials).",
                    messageAr = "تعذّر فحص حالة SQM على OpenWrt (راجع بيانات الدخول)."
                )
            }
            val parsed = parseOpenWrtSqmSection(sqmOut)
            if (parsed.sectionName.isBlank()) {
                return@withContext RouterQosProbeResult(
                    supported = false,
                    enforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
                    readOnlySafe = true,
                    diagCode = "sqm_missing",
                    messageEn = "sqm-scripts is not configured on this OpenWrt router. RouterControl will not install packages or alter kernel settings automatically.",
                    messageAr = "حزمة SQM غير مُعدّة على OpenWrt. التطبيق لن يثبّت حزم أو يغيّر إعدادات النظام تلقائياً."
                )
            }
            RouterQosProbeResult(
                supported = true,
                enforcementLevel = QosEnforcementLevel.NATIVE_PRIORITY,
                readOnlySafe = true,
                qosCurrentlyEnabled = parsed.enabled,
                hasExistingUserRules = parsed.enabled,
                existingRulesCount = if (parsed.enabled) 1 else 0,
                diagCode = "ok",
                messageEn = "OpenWrt SQM section '${parsed.sectionName}' detected (${parsed.qdisc.ifBlank { "cake" }}). Writes stay OFF until enabled.",
                messageAr = "تم اكتشاف قسم SQM '${parsed.sectionName}' على OpenWrt. التعديل يظل موقوفاً حتى تفعّله بنفسك."
            )
        }

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?
    ): DriverActionResult = DriverActionResult(
        success = true,
        message = "Safe read-only mode active — enable router QoS writes manually to switch OpenWrt SQM profiles.",
        qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
        diagCode = "safe_mode_off",
        appliedOnRouter = false
    )

    override suspend fun applySmartModeQos(
        credentials: RouterCredentials,
        mode: SmartModeType,
        priorityMac: String?,
        config: SmartModeApplyConfig
    ): DriverActionResult = withContext(Dispatchers.IO) {
        if (!config.allowRouterWrites) {
            return@withContext DriverActionResult(
                success = true,
                message = "Safe read-only mode active — no OpenWrt settings were changed.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = "safe_mode_off",
                appliedOnRouter = false
            )
        }
        if (mode == SmartModeType.NORMAL) {
            return@withContext clearSmartModeQos(credentials, config.knownOwnedRules)
        }
        if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
        val sqmOut = rpcExec(credentials, "uci -q show sqm")
        val parsed = parseOpenWrtSqmSection(sqmOut)
        if (sqmOut == "ERROR" || parsed.sectionName.isBlank()) {
            return@withContext DriverActionResult(
                success = false,
                message = "OpenWrt SQM is not configured — refusing to touch network/kernel settings.",
                qosLevel = QosEnforcementLevel.ADVISORY_ONLY,
                diagCode = if (sqmOut == "ERROR") "h403" else "sqm_missing",
                appliedOnRouter = false
            )
        }
        val cmd = buildOpenWrtModeCommand(parsed.sectionName, mode)
        val out = rpcExec(credentials, cmd)
        val ok = out != "ERROR"
        val prevSnapshot = if (ok) {
            listOf(
                RouterQosRuleRef(
                    domain = "sqm.${parsed.sectionName}",
                    direction = parsed.script,
                    policerId = parsed.qdisc,
                    targetMac = parsed.prevOpts
                )
            )
        } else emptyList()
        DriverActionResult(
            success = ok,
            message = if (ok) "OpenWrt SQM/CAKE tuned for $mode (${parsed.sectionName})" else "OpenWrt SQM update failed safely.",
            fallbackRequired = !ok,
            qosLevel = if (ok) QosEnforcementLevel.NATIVE_PRIORITY else QosEnforcementLevel.ADVISORY_ONLY,
            diagCode = if (ok) "ok" else "uci_failed",
            appliedOnRouter = ok,
            ownedRules = prevSnapshot
        )
    }

    override suspend fun clearSmartModeQos(
        credentials: RouterCredentials,
        ownedRules: List<RouterQosRuleRef>
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val prev = ownedRules.firstOrNull { it.domain.startsWith("sqm.") }
            ?: return@withContext DriverActionResult(true, "No OpenWrt SQM changes to restore.", qosLevel = QosEnforcementLevel.ADVISORY_ONLY, diagCode = "noop")
        if (authToken.isBlank() && credentials.password.isNotBlank()) login(credentials)
        val section = prev.domain.removePrefix("sqm.").ifBlank { return@withContext DriverActionResult(true, "No SQM section to restore.", diagCode = "noop") }
        val restoreScript = prev.direction.ifBlank { "layer_cake.qos" }
        val restoreQdisc = prev.policerId.ifBlank { "cake" }
        val cmd = "uci set sqm.$section.script='$restoreScript' && uci set sqm.$section.qdisc='$restoreQdisc' && uci set sqm.$section.iqdisc_opts='besteffort' && uci set sqm.$section.eqdisc_opts='besteffort' && uci commit sqm && /etc/init.d/sqm reload"
        val out = rpcExec(credentials, cmd)
        val ok = out != "ERROR"
        DriverActionResult(
            success = ok,
            message = if (ok) "Restored OpenWrt SQM profile ($section)" else "Failed to restore OpenWrt SQM profile.",
            qosLevel = if (ok) QosEnforcementLevel.NATIVE_PRIORITY else QosEnforcementLevel.ADVISORY_ONLY,
            diagCode = if (ok) "ok" else "uci_failed",
            appliedOnRouter = ok,
            ownedRules = if (ok) emptyList() else ownedRules
        )
    }

    override suspend fun setDnsServers(
        credentials: RouterCredentials,
        primaryDns: String,
        secondaryDns: String
    ): DriverActionResult = withContext(Dispatchers.IO) {
        val cmd = "uci set network.wan.peerdns='0' && uci -q delete network.wan.dns && uci add_list network.wan.dns='$primaryDns' && uci add_list network.wan.dns='$secondaryDns' && uci commit network && /etc/init.d/dnsmasq restart && (conntrack -F 2>/dev/null || true)"
        val out = rpcExec(credentials, cmd)
        DriverActionResult(out != "ERROR", "OpenWrt Family DNS set to $primaryDns / $secondaryDns (cache flushed)")
    }

    private fun rpcExec(credentials: RouterCredentials, command: String): String {
        if (authToken.isBlank()) return "ERROR"
        return runCatching {
            val base = credentials.baseUrl.trimEnd('/')
            val escaped = command.replace("\\", "\\\\").replace("\"", "\\\"")
            val payload = """{"id":2,"method":"exec","params":["$escaped"]}"""
            val req = Request.Builder()
                .url("$base/cgi-bin/luci/rpc/sys?auth=$authToken")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "ERROR"
                val body = resp.body?.string().orEmpty()
                Regex(""""result"\s*:\s*"(.*)"""").find(body)?.groupValues?.getOrNull(1)
                    ?.replace("\\n", "\n").orEmpty()
            }
        }.getOrDefault("ERROR")
    }

    companion object {
        fun parseDhcpLeases(leasesText: String): List<ClientDevice> {
            val parsed = leasesText.lines().mapNotNull { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 4) return@mapNotNull null
                val mac = DeviceDeduplicator.normalizeMac(parts[1])
                val ip = parts[2]
                val host = if (parts[3] == "*") "" else parts[3]
                val match = OuiVendorDatabase.lookup(mac, host)
                ClientDevice(
                    mac = mac,
                    ip = ip,
                    hostname = host,
                    vendor = match.vendor,
                    category = match.defaultCategory,
                    isOnline = true
                )
            }
            return DeviceDeduplicator.deduplicate(parsed)
        }

        data class OpenWrtSqmSection(
            val sectionName: String = "",
            val enabled: Boolean = false,
            val qdisc: String = "",
            val script: String = "",
            val prevOpts: String = ""
        )

        fun parseOpenWrtSqmSection(uciShowOut: String): OpenWrtSqmSection {
            if (uciShowOut.isBlank()) return OpenWrtSqmSection()
            val sectionRegex = Regex("""^sqm\.([a-zA-Z0-9_]+)\.([a-zA-Z0-9_]+)='?([^'\n]*)'?$""", RegexOption.MULTILINE)
            val sections = mutableMapOf<String, MutableMap<String, String>>()
            for (m in sectionRegex.findAll(uciShowOut)) {
                val sec = m.groupValues[1]
                val key = m.groupValues[2]
                val value = m.groupValues[3]
                sections.getOrPut(sec) { mutableMapOf() }[key] = value
            }
            val entry = sections.entries.firstOrNull { it.value["enabled"] == "1" }
                ?: sections.entries.firstOrNull()
                ?: return OpenWrtSqmSection()
            val vals = entry.value
            return OpenWrtSqmSection(
                sectionName = entry.key,
                enabled = vals["enabled"] == "1",
                qdisc = vals["qdisc"].orEmpty(),
                script = vals["script"].orEmpty(),
                prevOpts = vals["iqdisc_opts"].orEmpty()
            )
        }

        fun buildOpenWrtModeCommand(rawSection: String, mode: SmartModeType): String {
            val section = rawSection.filter { it.isLetterOrDigit() || it == '_' }.ifBlank { return "" }
            val (script, opts) = when (mode) {
                SmartModeType.GAME -> "piece_of_cake.qos" to "diffserv4 dual-dsthost ack-filter"
                SmartModeType.STREAMING -> "layer_cake.qos" to "diffserv4 dual-dsthost"
                SmartModeType.DOWNLOADING -> "piece_of_cake.qos" to "besteffort"
                SmartModeType.BROWSING -> "layer_cake.qos" to "diffserv3"
                SmartModeType.NORMAL -> "layer_cake.qos" to "besteffort"
            }
            return "uci set sqm.$section.qdisc='cake' && uci set sqm.$section.script='$script' && uci set sqm.$section.iqdisc_opts='$opts' && uci set sqm.$section.eqdisc_opts='$opts' && uci commit sqm && /etc/init.d/sqm reload"
        }
    }
}
