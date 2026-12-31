/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.audit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldCheck
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.toolkit.PingStats
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import com.routercontrol.app.ui.components.BentoHero3DCard
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmEmptyState
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmScoreRing
import com.routercontrol.app.ui.components.Channel5GhzBarChart
import com.routercontrol.app.ui.components.WifiChannelGraph
import com.routercontrol.app.ui.components.calm
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AuditAndToolsScreen(
    auditReport: AuditReport?,
    routerConfig: RouterConfigSnapshot,
    gatewayIp: String,
    onRunAudit: () -> Unit,
    onRunPing: suspend (String) -> PingStats,
    onScanPorts: suspend (String) -> List<Int>
) {
    val p = calm()
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current
        .locales[0]?.language?.startsWith("ar") == true
    val scope = rememberCoroutineScope()
    var targetHost by remember { mutableStateOf("1.1.1.1") }
    var pingResult by remember { mutableStateOf<PingStats?>(null) }
    var openPortsResult by remember { mutableStateOf<List<Int>?>(null) }
    var isRunningTool by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "run_btn") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRunAudit,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.sageDeep,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Lucide.ShieldCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.run_audit), maxLines = 1, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (auditReport == null) {
            item(key = "empty_audit") {
                CalmEmptyState(
                    icon = Lucide.ShieldCheck,
                    title = stringResource(R.string.audit_empty_title),
                    subtitle = stringResource(R.string.audit_empty_sub),
                    tone = p.green,
                    actionLabel = stringResource(R.string.run_audit),
                    onAction = onRunAudit
                )
            }
        } else {
            // Health Score Overview with 3D Security Shield Hero
            item(key = "score_overview") {
                val auditGlow = when {
                    auditReport.healthScore >= 80 -> Color(0xFF34F5A5)
                    auditReport.healthScore >= 55 -> Color(0xFFFFB84D)
                    else -> Color(0xFFFF4D79)
                }
                BentoHero3DCard(
                    drawableRes = R.drawable.img_hero_shield_3d,
                    visualDescription = stringResource(R.string.audit_health_title),
                    glowColor = auditGlow,
                    onTapVisual = onRunAudit,
                    endCaption = {
                        CalmLtrText(
                            text = "${auditReport.healthScore}%",
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black),
                            color = auditGlow,
                            textAlign = TextAlign.Center
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(1.dp, auditGlow.copy(alpha = 0.42f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CalmPulseDot(color = auditGlow, size = 6.dp, active = true)
                        Text(
                            text = stringResource(
                                R.string.audit_best_channels_dual,
                                auditReport.recommendedChannel24,
                                auditReport.recommendedChannel5
                            ),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.audit_health_title),
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    val encSummary = if (!routerConfig.wifiEncryption5.isNullOrBlank()) {
                        "2.4G: ${routerConfig.wifiEncryption} • 5G: ${routerConfig.wifiEncryption5}"
                    } else {
                        routerConfig.wifiEncryption
                    }
                    Text(
                        text = "${routerConfig.modelName} • $encSummary",
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }

            // VDSL Line Health Card (WE Huawei / ZTE)
            routerConfig.vdslStats?.let { vdsl ->
                item(key = "vdsl") {
                    val vdslTone = if (vdsl.snrDownDb >= 8.0) p.green else p.danger
                    CalmCard(borderColor = vdslTone.border) {
                        Text(
                            text = stringResource(R.string.vdsl_line_health),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple("SNR ↓", "${"%.1f".format(Locale.US, vdsl.snrDownDb)} dB", vdslTone.text),
                                Triple("Atten ↓", "${"%.1f".format(Locale.US, vdsl.attenuationDownDb)} dB", p.muted),
                                Triple("Max", "${"%.0f".format(Locale.US, vdsl.maxRateDownMbps)} Mbps", p.text)
                            ).forEach { (metricLabel, metricVal, metricColor) ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(p.cardSoft)
                                        .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    CalmLtrText(
                                        text = metricLabel,
                                        style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                                        color = p.muted
                                    )
                                    CalmLtrText(
                                        text = metricVal,
                                        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                        color = metricColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Wi-Fi 2.4 GHz & 5 GHz Channel Congestion Graphs
            item(key = "channels") {
                CalmCard {
                    Text(
                        text = stringResource(R.string.wifi_channels),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.rs_ch24_title),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.muted
                    )
                    WifiChannelGraph(
                        channelCounts = auditReport.channelCongestion,
                        recommendedChannel = auditReport.recommendedChannel24
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.rs_ch5_title),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.muted
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Channel5GhzBarChart(
                        channelCounts5 = auditReport.channelCongestion5,
                        recommendedChannel = auditReport.recommendedChannel5
                    )
                }
            }

            // Recommendations List
            items(auditReport.recommendations, key = { it.id }) { rec ->
                val tone = when (rec.severity) {
                    AuditSeverity.CRITICAL -> p.danger
                    AuditSeverity.WARNING -> p.orange
                    AuditSeverity.INFO -> p.blue
                    AuditSeverity.PASS -> p.green
                }
                CalmCard(
                    modifier = Modifier.animateItem(),
                    borderColor = tone.border
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) rec.titleAr else rec.titleEn,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        CalmPill(rec.severity.name, tone)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isArabic) rec.detailAr else rec.detailEn,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = p.muted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.protection_solution_prefix,
                            if (isArabic) rec.actionHintAr else rec.actionHintEn
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tone.text
                    )
                }
            }

            // DNS & Family Safe DNS Benchmarks
            if (auditReport.dnsBenchmarks.isNotEmpty()) {
                item(key = "dns_bench") {
                    CalmCard {
                        Text(
                            text = stringResource(R.string.dns_benchmark),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val fastestPrimaryIp = com.routercontrol.app.domain.audit.RouterAuditorEngine
                            .pickFastestStandardDns(auditReport.dnsBenchmarks)
                            ?.primaryIp
                        auditReport.dnsBenchmarks.forEachIndexed { idx, dns ->
                            if (idx > 0) HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 4.dp))
                            val reachable = dns.latencyMs > 0
                            val isFastest = reachable && dns.primaryIp == fastestPrimaryIp
                            val latencyTone = when {
                                !reachable -> p.danger
                                dns.latencyMs <= 30 -> p.green
                                dns.latencyMs <= 65 -> p.blue
                                else -> p.orange
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dns.name,
                                        fontWeight = FontWeight.Bold,
                                        color = p.text,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    CalmLtrText(
                                        text = if (dns.secondaryIp.isNotBlank()) {
                                            "${dns.primaryIp} / ${dns.secondaryIp}"
                                        } else {
                                            dns.primaryIp
                                        },
                                        style = TextStyle(fontSize = 11.sp),
                                        color = p.muted
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isFastest) CalmPill(stringResource(R.string.audit_dns_fastest_badge), p.green)
                                    if (dns.isFamilySafe) CalmPill(stringResource(R.string.audit_family_safe_badge), p.green)
                                    CalmPill(
                                        text = if (reachable) "${dns.latencyMs} ms" else stringResource(R.string.audit_dns_unreachable),
                                        tone = latencyTone,
                                        ltrText = reachable
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Offline Network Toolkit (Ping + Jitter + Port Scanner)
        item(key = "toolkit") {
            CalmCard(borderColor = p.blue.border) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Lucide.Gauge,
                        tone = p.blue,
                        size = 40.dp,
                        corner = 13.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.toolkit_title),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetHost,
                    onValueChange = { targetHost = it },
                    label = { Text(stringResource(R.string.audit_target_host_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isRunningTool,
                        onClick = {
                            scope.launch {
                                isRunningTool = true
                                pingResult = onRunPing(targetHost.trim())
                                isRunningTool = false
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.sageDeep,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.audit_ping_btn),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        enabled = !isRunningTool,
                        onClick = {
                            scope.launch {
                                isRunningTool = true
                                openPortsResult = onScanPorts(targetHost.trim().ifBlank { gatewayIp })
                                isRunningTool = false
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.audit_port_scan_btn),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
                pingResult?.let { stat ->
                    Spacer(modifier = Modifier.height(8.dp))
                    CalmLtrText(
                        text = "Ping ${stat.host}: avg ${stat.avgMs}ms (${stat.minMs}-${stat.maxMs}ms) • Jitter ${stat.jitterMs}ms • Loss ${"%.0f".format(Locale.US, stat.packetLossPercent)}%",
                        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = p.sageText,
                        maxLines = 2
                    )
                }
                openPortsResult?.let { ports ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (ports.isEmpty()) {
                            stringResource(R.string.audit_no_open_ports)
                        } else {
                            stringResource(R.string.audit_open_ports, ports.joinToString(", "))
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ports.isEmpty()) p.sageText else p.orange.text
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }
}
