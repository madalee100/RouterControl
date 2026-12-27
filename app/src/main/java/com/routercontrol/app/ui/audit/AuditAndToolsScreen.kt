/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.audit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.toolkit.PingStats
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.CompactButtonPadding
import com.routercontrol.app.ui.components.HealthScoreRing
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.components.WifiChannelGraph
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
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
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val scope = rememberCoroutineScope()
    var targetHost by remember { mutableStateOf("1.1.1.1") }
    var pingResult by remember { mutableStateOf<PingStats?>(null) }
    var openPortsResult by remember { mutableStateOf<List<Int>?>(null) }
    var isRunningTool by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.audit_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onRunAudit,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CompactButtonPadding
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.run_audit), maxLines = 1)
                }
            }
        }

        // Health Score Overview
        auditReport?.let { report ->
            item {
                BentoGlassCard(accentGlow = if (report.healthScore >= 80) AuraEmeraldSafe else AuraAmberWarn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HealthScoreRing(score = report.healthScore, size = 96.dp, label = "/ 100")
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isArabic) "تقييم أمان وأداء الراوتر" else "Router Security & Health",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${routerConfig.modelName} • ${routerConfig.wifiEncryption}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isArabic) {
                                    "أفضل قناة 2.4GHz مقترحة: القناة ${report.recommendedChannel24}"
                                } else {
                                    "Recommended 2.4 GHz Channel: Ch ${report.recommendedChannel24}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = AuraEmeraldSafe
                            )
                        }
                    }
                }
            }

            // VDSL Line Health Card (WE Huawei / ZTE)
            routerConfig.vdslStats?.let { vdsl ->
                item {
                    BentoGlassCard(accentGlow = if (vdsl.snrDownDb >= 8.0) AuraEmeraldSafe else AuraCoralDanger) {
                        Text(stringResource(R.string.vdsl_line_health), style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("SNR ↓ ${"%.1f".format(vdsl.snrDownDb)} dB")
                            Text("Atten ↓ ${"%.1f".format(vdsl.attenuationDownDb)} dB")
                            Text("Max ${"%.0f".format(vdsl.maxRateDownMbps)} Mbps")
                        }
                    }
                }
            }

            // Wi-Fi 2.4GHz Channel Congestion Graph
            item {
                BentoGlassCard {
                    Text(stringResource(R.string.wifi_channels), style = MaterialTheme.typography.titleMedium)
                    WifiChannelGraph(
                        channelCounts = report.channelCongestion,
                        recommendedChannel = report.recommendedChannel24
                    )
                }
            }

            // Recommendations List
            items(report.recommendations, key = { it.id }) { rec ->
                val color = when (rec.severity) {
                    AuditSeverity.CRITICAL -> AuraCoralDanger
                    AuditSeverity.WARNING -> AuraAmberWarn
                    AuditSeverity.INFO -> BrandCyanGlow
                    AuditSeverity.PASS -> AuraEmeraldSafe
                }
                BentoGlassCard(accentGlow = color) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) rec.titleAr else rec.titleEn,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        SignalBadgePill(rec.severity.name, color)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isArabic) rec.detailAr else rec.detailEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "→ " + if (isArabic) rec.actionHintAr else rec.actionHintEn,
                        style = MaterialTheme.typography.labelLarge,
                        color = color
                    )
                }
            }

            // DNS & Family Safe DNS Benchmarks
            if (report.dnsBenchmarks.isNotEmpty()) {
                item {
                    BentoGlassCard {
                        Text(stringResource(R.string.dns_benchmark), style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        report.dnsBenchmarks.forEach { dns ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(dns.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${dns.primaryIp} / ${dns.secondaryIp}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (dns.isFamilySafe) SignalBadgePill("Family Safe", AuraEmeraldSafe)
                                    SignalBadgePill("${dns.latencyMs} ms", BrandCyanGlow)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pro Offline Network Toolkit (Ping + Jitter + Port Scanner)
        item {
            BentoGlassCard(accentGlow = BrandCyanGlow) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BentoIconBadge(icon = Icons.Rounded.Speed, tint = BrandCyanGlow)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(stringResource(R.string.toolkit_title), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = targetHost,
                    onValueChange = { targetHost = it },
                    label = { Text(if (isArabic) "العنوان المستهدف (IP / DNS)" else "Target Host / IP") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ping & Jitter")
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isArabic) "فحص البورتات" else "Port Scan")
                    }
                }
                pingResult?.let { p ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Ping ${p.host}: avg ${p.avgMs}ms (min ${p.minMs}ms / max ${p.maxMs}ms) • Jitter ${p.jitterMs}ms • Loss ${"%.0f".format(p.packetLossPercent)}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AuraEmeraldSafe
                    )
                }
                openPortsResult?.let { ports ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (ports.isEmpty()) "No common open TCP ports found."
                        else "Open Ports: ${ports.joinToString(", ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AuraAmberWarn
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(104.dp)) }
    }
}
