/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.parental.AdultContentShieldEngine
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.BentoQuickTile
import com.routercontrol.app.ui.components.CompactButtonPadding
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
    availableUpdate: GitHubReleaseInfo?,
    updateDownloadProgress: Float,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onToggleAdultShield: (Boolean, FamilyShieldProvider) -> Unit,
    onDismissAdultShieldRefresh: () -> Unit,
    onRunSpeedTest: () -> Unit,
    onRefresh: () -> Unit,
    onRebootRouter: () -> Unit,
    onOpenRebootScreen: () -> Unit = {},
    onSelectSmartMode: (SmartModeType) -> Unit,
    onSelectConsoleForGameMode: (String) -> Unit = {},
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
    var showConsolePicker by remember { mutableStateOf(false) }
    var dnsRefreshTargetPair by remember { mutableStateOf<Pair<String, String>?>(null) }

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
        // 1. Clean Hero Brand Header (balanced icon sizes, zero crowding on 360dp screens)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_logo),
                contentDescription = "Router Control Logo",
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SignalBadgePill(
                        text = when (status.connectionMode) {
                            "LOCAL" -> stringResource(R.string.status_connected)
                            "OFFLINE" -> stringResource(R.string.status_offline)
                            else -> stringResource(R.string.status_remote)
                        },
                        color = statusAuraColor
                    )
                    Text(
                        text = status.gatewayIp,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // 1.25 Router API Auth Warning Banner (transparent when credentials/driver failed)
        if (!status.isRouterAuthenticated && status.routerAuthMessage.isNotBlank()) {
            BentoGlassCard(accentGlow = AuraAmberWarn) {
                Text(
                    text = if (isArabic) {
                        "تنبيه ربط الراوتر (${status.activeDriverName})"
                    } else {
                        "Router API Not Logged In (${status.activeDriverName})"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = AuraAmberWarn
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = status.routerAuthMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1.5 Automatic GitHub Live Update Alert Banner (1-Tap Install directly from Home!)
        availableUpdate?.let { release ->
            BentoGlassCard(accentGlow = AuraEmeraldSafe) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BentoIconBadge(
                        icon = Icons.Rounded.SystemUpdate,
                        tint = AuraEmeraldSafe,
                        containerSize = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "تحديث جديد متاح (${release.tagName})" else "New Update Available (${release.tagName})",
                            style = MaterialTheme.typography.titleMedium,
                            color = AuraEmeraldSafe,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isArabic) "اضغط تثبيت للتحديث المباشر بدون مسح النسخة القديمة" else "Tap Install to upgrade in place without losing data",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismissUpdate,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (updateDownloadProgress >= 0f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { updateDownloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = AuraEmeraldSafe
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isArabic) "جاري التحميل... ${(updateDownloadProgress * 100).toInt()}%" else "Downloading update... ${(updateDownloadProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraEmeraldSafe
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onInstallUpdate,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = CompactButtonPadding,
                        colors = ButtonDefaults.buttonColors(containerColor = AuraEmeraldSafe)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = Color(0xFF002117)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "تثبيت التحديث (${release.tagName})" else "Install Update (${release.tagName})",
                            color = Color(0xFF002117),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Reboot Reconnect Tracker Banner (visible when minimized to background)
        if (status.isReconnectingAfterReboot) {
            BentoGlassCard(accentGlow = AuraAmberWarn, onClick = onOpenRebootScreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isArabic) "جاري إعادة تشغيل الراوتر..." else "Router rebooting...",
                        style = MaterialTheme.typography.titleMedium,
                        color = AuraAmberWarn
                    )
                    Text(
                        text = "${status.rebootElapsedSeconds}s / ${status.rebootExpectedSeconds}s",
                        style = MaterialTheme.typography.labelLarge,
                        color = AuraAmberWarn,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { status.rebootProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = AuraAmberWarn
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isArabic) "اضغط هنا لعرض العداد والشاشة الكاملة" else "Tap to open live countdown screen",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    enabled = !isSpeedTesting,
                    onClick = onRunSpeedTest,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CompactButtonPadding,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSpeedTesting) stringResource(R.string.testing_speed)
                        else stringResource(R.string.run_speed_test),
                        maxLines = 1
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

        // 3. Smart Network Modes Strip
        BentoGlassCard(
            accentGlow = when {
                smartMode.activationError && smartMode.isTargetOffline -> AuraAmberWarn
                smartMode.activationError -> AuraCoralDanger
                smartMode.activeMode == SmartModeType.GAME -> AuraVioletGaming
                smartMode.activeMode == SmartModeType.STREAMING -> BrandElectricBlue
                smartMode.activeMode == SmartModeType.DOWNLOADING -> BrandCyanGlow
                smartMode.activeMode == SmartModeType.BROWSING -> AuraEmeraldSafe
                else -> null
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.smart_modes_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                    selected = smartMode.activeMode == SmartModeType.GAME && !smartMode.activationError,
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
            val noteText = if (isArabic) smartMode.statusNoteAr else smartMode.statusNoteEn
            if (smartMode.activationError && noteText.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                val badgeColor = if (smartMode.isTargetOffline || smartMode.targetDeviceName != null) {
                    AuraAmberWarn
                } else {
                    AuraCoralDanger
                }
                val badgeLabel = when {
                    smartMode.isTargetOffline && !smartMode.targetDeviceName.isNullOrBlank() ->
                        if (isArabic) "الكونسول مقفول: ${smartMode.targetDeviceName}"
                        else "Console Offline: ${smartMode.targetDeviceName}"
                    !smartMode.targetDeviceName.isNullOrBlank() ->
                        if (isArabic) "الكونسول متوقف: ${smartMode.targetDeviceName}"
                        else "Console Paused: ${smartMode.targetDeviceName}"
                    else ->
                        if (isArabic) "لم يتم العثور على كونسول"
                        else "No Console Found"
                }
                SignalBadgePill(text = badgeLabel, color = badgeColor)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = noteText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = badgeColor
                )
                if (smartMode.targetDeviceName.isNullOrBlank() && devices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showConsolePicker = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactButtonPadding
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "تحديد جهاز الكونسول يدوياً" else "Select My Console",
                            maxLines = 1
                        )
                    }
                }
            } else if (smartMode.activeMode != SmartModeType.NORMAL) {
                Spacer(modifier = Modifier.height(10.dp))
                if (smartMode.activeMode == SmartModeType.GAME && !smartMode.targetDeviceName.isNullOrBlank()) {
                    SignalBadgePill(
                        text = if (isArabic) "مفعّل على: ${smartMode.targetDeviceName}"
                        else "Active Console: ${smartMode.targetDeviceName}",
                        color = AuraVioletGaming
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = noteText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (smartMode.activeMode == SmartModeType.GAME) AuraVioletGaming else MaterialTheme.colorScheme.primary
                )
            }
        }

        // 4. Dual Bento Grid: Health Score Ring + Connected Devices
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "$onlineCount",
                    style = MaterialTheme.typography.headlineLarge,
                    color = BrandCyanGlow
                )
                Text(
                    text = "$accessPointCount APs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (unknownCount > 0) {
                    SignalBadgePill(
                        text = if (isArabic) "$unknownCount غريب!" else "$unknownCount Unknown",
                        color = AuraCoralDanger
                    )
                } else {
                    SignalBadgePill(
                        text = if (isArabic) "موثوقة" else "All Trusted",
                        color = AuraEmeraldSafe
                    )
                }
            }
        }

        // 5. Monthly Quota Tracker
        BentoGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.quota_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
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
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp)),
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

        // 6. 1-Tap Adult Content Blocker (Family Shield)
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
                    BentoIconBadge(
                        icon = Icons.Rounded.Shield,
                        tint = if (adultShield.isEnabled) AuraEmeraldSafe else BrandCyanGlow,
                        containerSize = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.adult_shield_title),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.adult_shield_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = adultShield.isEnabled,
                    onCheckedChange = { enabled ->
                        onToggleAdultShield(enabled, adultShield.provider)
                        dnsRefreshTargetPair = if (enabled) {
                            adultShield.provider.primaryDns to adultShield.provider.secondaryDns
                        } else {
                            AdultContentShieldEngine.STANDARD_PRIMARY_DNS to AdultContentShieldEngine.STANDARD_SECONDARY_DNS
                        }
                    }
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
                        onClick = {
                            onToggleAdultShield(true, provider)
                            dnsRefreshTargetPair = provider.primaryDns to provider.secondaryDns
                        },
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
            if (adultShield.needsDeviceRefresh) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isArabic) {
                        "لتحديث الـ DNS فوراً على الأجهزة اللي كانت مفتوحة (مثل الريسيفر أو الشاشات)، أعد تشغيل الراوتر."
                    } else {
                        "Already-connected devices (receivers, TVs) may keep the old DNS lease until the router reboots."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraAmberWarn
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            onDismissAdultShieldRefresh()
                            onRebootRouter()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactButtonPadding,
                        colors = ButtonDefaults.buttonColors(containerColor = AuraAmberWarn)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "تطبيق على كل الأجهزة (ريستارت)" else "Apply to All Devices (Reboot)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onDismissAdultShieldRefresh) {
                        Text(if (isArabic) "تجاهل" else "Dismiss")
                    }
                }
            }
        }

        // 7. Quick Actions Hub (Proper Bento Tiles — Zero Cramped Buttons!)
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
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CompactButtonPadding,
                    colors = ButtonDefaults.buttonColors(containerColor = AuraCoralDanger)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.quick_reboot),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onOpenGuestWifi,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CompactButtonPadding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (guestWifi.isEnabled) AuraEmeraldSafe else BrandElectricBlue
                    )
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (guestWifi.isEnabled) "${guestWifi.remainingMinutes()}m"
                        else stringResource(R.string.tile_guest_wifi),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BentoQuickTile(
                    icon = Icons.Rounded.Schedule,
                    label = if (isArabic) "الجدولة" else "Schedules",
                    tint = BrandCyanGlow,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSchedules
                )
                BentoQuickTile(
                    icon = Icons.Rounded.SmartToy,
                    label = stringResource(R.string.smarthome_btn),
                    tint = AuraVioletGaming,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSmartHome
                )
                BentoQuickTile(
                    icon = Icons.Rounded.Build,
                    label = if (isArabic) "أدوات" else "Toolkit",
                    tint = AuraAmberWarn,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenToolkit
                )
                BentoQuickTile(
                    icon = Icons.Rounded.History,
                    label = if (isArabic) "السجل" else "Timeline",
                    tint = AuraEmeraldSafe,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTimeline
                )
            }
        }

        Spacer(modifier = Modifier.height(104.dp))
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

    val targetDns = dnsRefreshTargetPair
    if (targetDns != null) {
        AlertDialog(
            onDismissRequest = { dnsRefreshTargetPair = null },
            title = {
                Text(
                    if (isArabic) "تطبيق DNS الجديد على كل الأجهزة"
                    else "Apply New DNS to All Devices"
                )
            },
            text = {
                Text(
                    if (isArabic) {
                        "تم تحديث DNS الراوتر إلى ${targetDns.first} / ${targetDns.second}.\n\nالأجهزة التي كانت مفتوحة وقت التغيير (مثل الريسيفر أو الشاشات) بتفضل محتفظة بالـ DNS القديم حتى ينتهي الـ DHCP Lease أو تفصل عنها الكهرباء.\n\nهل تريد إعادة تشغيل الراوتر الآن لتحديث كل الأجهزة فوراً؟"
                    } else {
                        "Router DNS was updated to ${targetDns.first} / ${targetDns.second}.\n\nDevices that were already online (like satellite receivers or Smart TVs) keep their old DHCP DNS lease until reconnected or power-cycled.\n\nReboot the router now to apply immediately to all devices?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dnsRefreshTargetPair = null
                        onDismissAdultShieldRefresh()
                        onRebootRouter()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuraAmberWarn)
                ) {
                    Text(if (isArabic) "ريستارت الراوتر الآن" else "Reboot Router Now")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { dnsRefreshTargetPair = null }) {
                    Text(if (isArabic) "لاحقاً" else "Later")
                }
            }
        )
    }

    if (showConsolePicker) {
        val sortedDevices = remember(devices) {
            devices.sortedWith(compareByDescending<ClientDevice> { it.isOnline }.thenBy { it.displayLabel.lowercase() })
        }
        AlertDialog(
            onDismissRequest = { showConsolePicker = false },
            title = {
                Text(if (isArabic) "اختر جهاز الكونسول" else "Select Your Gaming Console")
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isArabic) {
                            "اختيار الجهاز هيحفظه ككونسول بشكل دائم وهيفعّل وضع الألعاب عليه فوراً لو شغال."
                        } else {
                            "Selecting a device saves it permanently as your console and activates Game Mode if it's online."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    sortedDevices.forEachIndexed { idx, dev ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showConsolePicker = false
                                    onSelectConsoleForGameMode(dev.mac)
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dev.displayLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${dev.ip} • ${dev.band}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SignalBadgePill(
                                text = when {
                                    dev.isBlocked -> if (isArabic) "موقوف" else "Paused"
                                    dev.isOnline -> if (isArabic) "شغال" else "Online"
                                    else -> if (isArabic) "مقفول" else "Offline"
                                },
                                color = when {
                                    dev.isBlocked -> AuraCoralDanger
                                    dev.isOnline -> AuraEmeraldSafe
                                    else -> AuraAmberWarn
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(onClick = { showConsolePicker = false }) {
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
        label = { Text(label, maxLines = 1) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.22f),
            selectedLabelColor = color,
            selectedLeadingIconColor = color
        )
    )
}
