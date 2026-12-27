/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.HealthScoreRing
import com.routercontrol.app.ui.components.LiveSpeedWaveform
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.AuraVioletGaming
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
import java.util.Locale

@Composable
fun DashboardScreen(
    status: NetworkStatusSummary,
    bandwidth: BandwidthSnapshot,
    isSpeedTesting: Boolean,
    speedHistory: List<Double>,
    devices: List<ClientDevice>,
    accessPointCount: Int,
    auditReport: AuditReport?,
    smartMode: SmartModeState,
    guestWifi: GuestWifiState,
    quota: QuotaState,
    adultShield: AdultContentShieldState,
    onToggleAdultShield: (Boolean, FamilyShieldProvider) -> Unit,
    onRunSpeedTest: () -> Unit,
    onRefresh: () -> Unit,
    onRebootRouter: () -> Unit,
    onSelectSmartMode: (SmartModeType) -> Unit,
    onOpenGuestWifi: () -> Unit,
    onOpenSchedules: () -> Unit,
    onOpenSmartHome: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenToolkit: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenAudit: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var showRebootConfirm by remember { mutableStateOf(false) }

    val onlineCount = devices.count { it.isOnline && !it.isBlocked }
    val unknownCount = devices.count { it.isOnline && !it.isTrusted }
    val healthScore = auditReport?.healthScore ?: 85

    val statusAuraColor = when {
        unknownCount > 0 -> AuraCoralDanger
        smartMode.activeMode == SmartModeType.GAME -> AuraVioletGaming
        healthScore < 65 -> AuraAmberWarn
        else -> AuraEmeraldSafe
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Brand & Live Status Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_logo),
                contentDescription = "Router Control Logo",
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${status.routerModel} • ${status.gatewayIp}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SignalBadgePill(
                text = when (status.connectionMode) {
                    "LOCAL" -> stringResource(R.string.status_connected)
                    "OFFLINE" -> stringResource(R.string.status_offline)
                    else -> stringResource(R.string.status_remote)
                },
                color = statusAuraColor
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
            }
        }

        // Reboot Reconnect Tracker Banner
        if (status.isReconnectingAfterReboot) {
            BentoGlassCard(accentGlow = AuraAmberWarn) {
                Text(
                    text = if (isArabic) "جاري إعادة تشغيل الراوتر ومتابعة العودة..." else "Router rebooting — tracking reconnect...",
                    style = MaterialTheme.typography.titleMedium,
                    color = AuraAmberWarn
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AuraAmberWarn)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${status.rebootElapsedSeconds}s",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // 2. Hero Bento Card: On-Demand Speed & Ping Test (Zero Background Usage)
        BentoGlassCard(accentGlow = BrandCyanGlow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.live_speed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (bandwidth.downloadMbps > 0.0) {
                            "${"%.1f".format(bandwidth.downloadMbps)} Mbps"
                        } else {
                            "-- Mbps"
                        },
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Button(
                    enabled = !isSpeedTesting,
                    onClick = onRunSpeedTest,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isSpeedTesting) stringResource(R.string.testing_speed)
                        else stringResource(R.string.run_speed_test)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (bandwidth.downloadMbps > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SignalBadgePill("↑ ${"%.1f".format(bandwidth.uploadMbps)} Mbps", BrandElectricBlue)
                    Text(
                        text = "Ping ${bandwidth.pingMs}ms • Jitter ${bandwidth.jitterMs}ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraEmeraldSafe
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.speed_test_idle_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSpeedTesting) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BrandCyanGlow)
            }
            if (speedHistory.size >= 2) {
                Spacer(modifier = Modifier.height(10.dp))
                LiveSpeedWaveform(
                    samples = speedHistory,
                    accentColor = if (smartMode.activeMode == SmartModeType.GAME) AuraVioletGaming else BrandCyanGlow
                )
            }
        }

        // 3. Smart Network Modes Strip (Game • Streaming • Downloading • Browsing)
        BentoGlassCard(
            accentGlow = when (smartMode.activeMode) {
                SmartModeType.GAME -> AuraVioletGaming
                SmartModeType.STREAMING -> BrandElectricBlue
                SmartModeType.DOWNLOADING -> BrandCyanGlow
                SmartModeType.BROWSING -> AuraEmeraldSafe
                SmartModeType.NORMAL -> null
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.smart_modes_title),
                    style = MaterialTheme.typography.titleMedium
                )
                if (smartMode.activeMode != SmartModeType.NORMAL) {
                    TextButton(onClick = { onSelectSmartMode(SmartModeType.NORMAL) }) {
                        Text(if (isArabic) "إيقاف" else "Restore")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModeChip(
                    label = stringResource(R.string.mode_game),
                    icon = Icons.Rounded.SportsEsports,
                    selected = smartMode.activeMode == SmartModeType.GAME,
                    color = AuraVioletGaming,
                    onClick = { onSelectSmartMode(SmartModeType.GAME) }
                )
                ModeChip(
                    label = stringResource(R.string.mode_streaming),
                    icon = Icons.Rounded.LiveTv,
                    selected = smartMode.activeMode == SmartModeType.STREAMING,
                    color = BrandElectricBlue,
                    onClick = { onSelectSmartMode(SmartModeType.STREAMING) }
                )
                ModeChip(
                    label = stringResource(R.string.mode_downloading),
                    icon = Icons.Rounded.Download,
                    selected = smartMode.activeMode == SmartModeType.DOWNLOADING,
                    color = BrandCyanGlow,
                    onClick = { onSelectSmartMode(SmartModeType.DOWNLOADING) }
                )
                ModeChip(
                    label = stringResource(R.string.mode_browsing),
                    icon = Icons.Rounded.Language,
                    selected = smartMode.activeMode == SmartModeType.BROWSING,
                    color = AuraEmeraldSafe,
                    onClick = { onSelectSmartMode(SmartModeType.BROWSING) }
                )
            }
            if (smartMode.activeMode != SmartModeType.NORMAL) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isArabic) smartMode.statusNoteAr else smartMode.statusNoteEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // 4. Dual Bento Grid: Health Score Ring + Devices / APs Counter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BentoGlassCard(
                modifier = Modifier.weight(1f),
                onClick = onOpenAudit
            ) {
                Text(
                    text = stringResource(R.string.health_score),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    HealthScoreRing(score = healthScore, label = "/ 100")
                }
            }

            BentoGlassCard(
                modifier = Modifier.weight(1f),
                accentGlow = if (unknownCount > 0) AuraCoralDanger else null,
                onClick = onOpenDevices
            ) {
                Text(
                    text = stringResource(R.string.connected_devices),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "$onlineCount",
                    style = MaterialTheme.typography.headlineLarge,
                    color = BrandCyanGlow
                )
                Text(
                    text = "$accessPointCount Access Points",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (unknownCount > 0) {
                    SignalBadgePill(
                        text = if (isArabic) "$unknownCount جهاز غريب!" else "$unknownCount Unknown!",
                        color = AuraCoralDanger
                    )
                } else {
                    SignalBadgePill(
                        text = if (isArabic) "كل الأجهزة موثوقة" else "All Trusted",
                        color = AuraEmeraldSafe
                    )
                }
            }
        }

        // 5. Monthly Quota Tracker Bento Card
        BentoGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.quota_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${"%.1f".format(quota.consumedGb)} / ${"%.0f".format(quota.monthlyCapGb)} GB",
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandCyanGlow
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            val quotaColor = when {
                quota.usagePercent >= 0.90f -> AuraCoralDanger
                quota.usagePercent >= 0.75f -> AuraAmberWarn
                else -> BrandElectricBlue
            }
            LinearProgressIndicator(
                progress = { quota.usagePercent },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(10.dp)),
                color = quotaColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isArabic) {
                    "المتوسط اليومي: ${"%.1f".format(quota.dailyAverageGb)} جيجا • متبقي تقريباً ${quota.estimatedDaysRemaining} يوم"
                } else {
                    "Daily avg: ${"%.1f".format(quota.dailyAverageGb)} GB • Est. ${quota.estimatedDaysRemaining} days remaining"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 5.5 Adult Content Blocker (1-Tap Family Shield) Bento Card
        BentoGlassCard(accentGlow = if (adultShield.isEnabled) AuraEmeraldSafe else null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (adultShield.isEnabled) AuraEmeraldSafe else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.adult_shield_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.adult_shield_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = adultShield.isEnabled,
                    onCheckedChange = { enabled -> onToggleAdultShield(enabled, adultShield.provider) }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FamilyShieldProvider.entries.forEach { provider ->
                    FilterChip(
                        selected = adultShield.provider == provider,
                        onClick = { onToggleAdultShield(true, provider) },
                        label = {
                            Text(
                                if (isArabic) provider.displayNameAr.substringBefore(" (")
                                else provider.displayNameEn.substringBefore(" (")
                            )
                        }
                    )
                }
            }
            if (adultShield.isEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                SignalBadgePill(
                    text = "DNS ${adultShield.activePrimaryDns} / ${adultShield.activeSecondaryDns}",
                    color = AuraEmeraldSafe
                )
            }
        }

        // 6. Quick Actions Bento Hub (Reboot, Timed Guest Wi-Fi, Schedules, Alexa/Google, Toolkit, Timeline)
        BentoGlassCard {
            Text(
                text = if (isArabic) "إجراءات سريعة وأدوات ذكية" else "Quick Actions & Smart Hub",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showRebootConfirm = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AuraCoralDanger)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.quick_reboot), maxLines = 1)
                }
                Button(
                    onClick = onOpenGuestWifi,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (guestWifi.isEnabled) AuraEmeraldSafe else BrandElectricBlue
                    )
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (guestWifi.isEnabled) "${guestWifi.remainingMinutes()}m" else stringResource(R.string.tile_guest_wifi),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionMiniTile(
                    icon = Icons.Rounded.Schedule,
                    label = if (isArabic) "الجدولة" else "Schedules",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSchedules
                )
                QuickActionMiniTile(
                    icon = Icons.Rounded.SmartToy,
                    label = stringResource(R.string.smarthome_btn),
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSmartHome
                )
                QuickActionMiniTile(
                    icon = Icons.Rounded.Build,
                    label = if (isArabic) "أدوات" else "Toolkit",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenToolkit
                )
                QuickActionMiniTile(
                    icon = Icons.Rounded.History,
                    label = if (isArabic) "السجل" else "Timeline",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTimeline
                )
            }
        }

        Spacer(modifier = Modifier.height(86.dp))
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            title = { Text(stringResource(R.string.reboot_confirm_title)) },
            text = { Text(stringResource(R.string.reboot_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        showRebootConfirm = false
                        onRebootRouter()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuraCoralDanger)
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRebootConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.22f),
            selectedLabelColor = color,
            selectedLeadingIconColor = color
        )
    )
}

@Composable
private fun QuickActionMiniTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(62.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
