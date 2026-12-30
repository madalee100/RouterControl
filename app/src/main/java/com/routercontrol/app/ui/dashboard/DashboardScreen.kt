/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.WifiOff
import com.composables.icons.lucide.X
import com.routercontrol.app.R
import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.notifications.NotificationHelper
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import com.routercontrol.app.domain.model.SmartModePreferences
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.ui.components.CalmAnimatedUpdateBar
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmScoreRing
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.CalmSwitch
import com.routercontrol.app.ui.components.LocalCalmHaptics
import com.routercontrol.app.ui.components.LtrRow
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import com.routercontrol.app.ui.moods.MoodSpec
import com.routercontrol.app.ui.moods.consoleNameFor
import com.routercontrol.app.ui.moods.moodPingMs
import com.routercontrol.app.ui.moods.moodSpecFor
import com.routercontrol.app.ui.moods.moodSpecs
import com.routercontrol.app.ui.moods.toneFor
import com.routercontrol.app.ui.theme.CalmTone
import java.util.Locale

@Composable
fun DashboardScreen(
    status: NetworkStatusSummary,
    bandwidth: BandwidthSnapshot,
    isSpeedTesting: Boolean,
    devices: List<ClientDevice>,
    accessPointCount: Int,
    auditReport: AuditReport?,
    smartMode: SmartModeState,
    smartModePrefs: SmartModePreferences = SmartModePreferences(),
    guestWifi: GuestWifiState,
    quota: QuotaState = QuotaState(),
    adultShield: AdultContentShieldState = AdultContentShieldState(),
    timeline: List<TimelineEvent> = emptyList(),
    availableUpdate: GitHubReleaseInfo?,
    updateDownloadProgress: Float,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onRunSpeedTest: () -> Unit,
    onRebootRouter: () -> Unit,
    onOpenRebootScreen: () -> Unit = {},
    onOpenDevices: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenGuestWifi: () -> Unit = onOpenNetwork,
    onOpenProtection: () -> Unit = {},
    onOpenMoods: () -> Unit,
    onSelectSmartMode: (SmartModeType) -> Unit = {},
    onSelectConsoleForGameMode: (String) -> Unit = {},
    onToggleLimitSpeed: (Boolean) -> Unit = {},
    onProbeQosSupport: () -> Unit = {},
    onToggleAutoRollback: (Boolean) -> Unit = {},
    onSelectDurationMinutes: (Int) -> Unit = {},
    onSelectCapMbps: (Int) -> Unit = {},
    onToggleExcludedMac: (String) -> Unit = {},
    onOpenMore: () -> Unit = {},
    onOpenQuotaHub: () -> Unit = onOpenMore,
    onOpenTimeline: () -> Unit = {},
    onToggleFamilyShield: (Boolean) -> Unit = {}
) {
    val p = calm()
    val haptics = LocalCalmHaptics.current
    val isArabic = LocalConfiguration.current.locales[0]?.language?.startsWith("ar") == true
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var showRebootConfirm by remember { mutableStateOf(false) }
    var moodsExpanded by remember { mutableStateOf(false) }
    var limitSpeedExpanded by remember { mutableStateOf(false) }
    var showConsolePicker by remember { mutableStateOf(false) }
    var showExcludedPicker by remember { mutableStateOf(false) }

    val onlineCount = devices.count { it.isOnline && !it.isBlocked }
    val newCount = devices.count { !it.isTrusted && !it.isBlocked }
    val hasAudit = auditReport != null
    val healthScore = auditReport?.healthScore ?: 0
    val issuesCount = auditReport?.recommendations?.count {
        it.severity == AuditSeverity.CRITICAL || it.severity == AuditSeverity.WARNING
    } ?: 0
    val isOffline = status.connectionMode == "OFFLINE"
    val needsAttention = !isOffline && (newCount > 0 || (hasAudit && healthScore < 70))
    val signalState = when {
        status.isReconnectingAfterReboot -> RouterSignalVisualState.REBOOTING
        isOffline -> RouterSignalVisualState.OFFLINE
        needsAttention -> RouterSignalVisualState.ATTENTION
        status.connectionMode.startsWith("REMOTE") -> RouterSignalVisualState.CONNECTED_REMOTE
        else -> RouterSignalVisualState.CONNECTED_LOCAL
    }

    val heroTitleRes = when {
        isOffline -> R.string.home_hero_title_offline
        needsAttention -> R.string.home_hero_title_warn
        else -> R.string.home_hero_title_online
    }
    val heroSubRes = when {
        isOffline -> R.string.home_hero_sub_offline
        needsAttention -> R.string.home_hero_sub_warn
        else -> R.string.home_hero_sub_online
    }

    val downloadValue = if (bandwidth.downloadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.downloadMbps) else "--"
    val uploadValue = if (bandwidth.uploadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.uploadMbps) else "--"
    val pingValue = if (bandwidth.pingMs > 0) bandwidth.pingMs.toString() else "--"

    val leftGb = (quota.monthlyCapGb - quota.consumedGb).coerceAtLeast(0.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Optional router-auth note
        AnimatedVisibility(
            visible = !status.isRouterAuthenticated && status.routerAuthMessage.isNotBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CalmCard(borderColor = p.orange.border, contentPadding = PaddingValues(13.dp)) {
                Text(
                    text = stringResource(R.string.home_auth_title, status.activeDriverName),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.orange.text
                )
                Text(
                    text = status.routerAuthMessage,
                    fontSize = 11.5.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        // Optional in-place update banner
        AnimatedVisibility(
            visible = availableUpdate != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            availableUpdate?.let { release ->
                CalmCard(borderColor = p.green.border, contentPadding = PaddingValues(13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_update_title, release.tagName),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.sageText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.home_update_sub),
                                fontSize = 11.5.sp,
                                color = p.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            haptics.tap()
                            onDismissUpdate()
                        }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Lucide.X,
                                contentDescription = stringResource(R.string.home_update_dismiss_cd),
                                modifier = Modifier.size(18.dp),
                                tint = p.muted
                            )
                        }
                    }
                    if (updateDownloadProgress >= 0f) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmAnimatedUpdateBar(
                            progress = updateDownloadProgress,
                            label = stringResource(R.string.home_update_installing, (updateDownloadProgress * 100).toInt())
                        )
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmSoftButton(
                            text = stringResource(R.string.home_update_install, release.tagName),
                            tone = p.green,
                            icon = Lucide.Download,
                            onClick = onInstallUpdate,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Reboot reconnect tracker
        AnimatedVisibility(
            visible = status.isReconnectingAfterReboot,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CalmCard(
                onClick = {
                    haptics.tap()
                    onOpenRebootScreen()
                },
                borderColor = p.orange.border,
                contentPadding = PaddingValues(13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_reboot_progress_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.orange.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    CalmLtrText(
                        text = "${status.rebootElapsedSeconds}s / ${status.rebootExpectedSeconds}s",
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                        color = p.orange.text
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                CalmProgressBar(
                    progress = status.rebootProgress,
                    height = 6.dp,
                    startColor = p.orange.text,
                    endColor = p.orange.text
                )
                Text(
                    text = stringResource(R.string.home_reboot_progress_hint),
                    fontSize = 11.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // =====================================================================
        // 1. Modular Bento Hero Dashboard (3D Router + Live Signal + Glass Cards)
        // =====================================================================
        CalmStaggeredEntrance(index = 0) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1A. Hero Card: Monthly Quota + Protruding 3D Router with Dynamic Signal
                HeroRouterQuotaCard(
                    status = status,
                    signalState = signalState,
                    quota = quota,
                    leftGb = leftGb,
                    isRtl = isRtl,
                    onOpenQuota = {
                        haptics.tap()
                        onOpenQuotaHub()
                    },
                    onTapRouter = {
                        haptics.tap()
                        if (status.isReconnectingAfterReboot) {
                            onOpenRebootScreen()
                        } else {
                            onOpenNetwork()
                        }
                    }
                )

                // 1B. Status Summary (61%) + Network Health Score Ring (39%)
                HeroStatusAndHealthRow(
                    signalState = signalState,
                    title = stringResource(heroTitleRes),
                    subtitle = stringResource(heroSubRes),
                    hasAudit = hasAudit,
                    healthScore = healthScore,
                    isRtl = isRtl,
                    onOpenStatus = {
                        haptics.tap()
                        onOpenNetwork()
                    },
                    onOpenHealth = {
                        haptics.tap()
                        onOpenProtection()
                    }
                )

                // 1C. Unified Speed Metrics Glass Bar (Download | Upload | Ping)
                HeroSpeedMetricsBar(
                    downloadValue = downloadValue,
                    uploadValue = uploadValue,
                    pingValue = pingValue
                )

                // 1D. Split Devices + Speed Test Glass Action Bar
                HeroDevicesAndSpeedTestBar(
                    onlineCount = onlineCount,
                    newCount = newCount,
                    isSpeedTesting = isSpeedTesting,
                    isRtl = isRtl,
                    onOpenDevices = {
                        haptics.tap()
                        onOpenDevices()
                    },
                    onRunSpeedTest = {
                        haptics.confirm()
                        onRunSpeedTest()
                    }
                )
            }
        }

        // =====================================================================
        // 2. Inline Interactive Moods Card (Change mood right on Home!)
        // =====================================================================
        CalmStaggeredEntrance(index = 1) {
            HomeInlineMoodsCard(
                smartMode = smartMode,
                devices = devices,
                expanded = moodsExpanded,
                isArabic = isArabic,
                onToggleExpand = {
                    haptics.select()
                    moodsExpanded = !moodsExpanded
                },
                onSelectMode = { mode ->
                    if (mode == SmartModeType.NORMAL) {
                        haptics.toggle(false)
                    } else {
                        haptics.confirm()
                    }
                    onSelectSmartMode(mode)
                },
                onPickConsole = {
                    haptics.tap()
                    showConsolePicker = true
                },
                onOpenMoodDetails = {
                    haptics.tap()
                    onOpenMoods()
                }
            )
        }

        // =====================================================================
        // 3. Inline Set Limit Speed Card (Extracted softly from Moods + Cached Probe)
        // =====================================================================
        CalmStaggeredEntrance(index = 2) {
            HomeSetLimitSpeedCard(
                smartMode = smartMode,
                smartModePrefs = smartModePrefs,
                devicesCount = devices.size,
                expanded = limitSpeedExpanded,
                isArabic = isArabic,
                onToggleExpand = {
                    val probe = smartMode.qosProbe
                    if (probe != null && !probe.supported && !limitSpeedExpanded) {
                        haptics.reject()
                    } else {
                        haptics.select()
                    }
                    limitSpeedExpanded = !limitSpeedExpanded
                },
                onToggleEnabled = onToggleLimitSpeed,
                onSelectCapMbps = onSelectCapMbps,
                onSelectDurationMinutes = onSelectDurationMinutes,
                onToggleAutoRollback = onToggleAutoRollback,
                onOpenExcludedPicker = {
                    haptics.tap()
                    showExcludedPicker = true
                },
                onRecheckSupport = {
                    haptics.tap()
                    onProbeQosSupport()
                }
            )
        }

        // =====================================================================
        // 4. Compact 3-up Quick Actions Row (Pause • Guest Wi-Fi • Restart)
        // =====================================================================
        CalmStaggeredEntrance(index = 3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactQuickActionTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    icon = Lucide.Ban,
                    tone = p.green,
                    title = stringResource(R.string.home_action_pause_device),
                    subtitle = stringResource(R.string.home_action_pause_sub),
                    onClick = {
                        haptics.tap()
                        onOpenDevices()
                    }
                )
                CompactQuickActionTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    icon = Lucide.Wifi,
                    tone = p.blue,
                    title = stringResource(R.string.home_action_guest),
                    subtitle = if (guestWifi.isEnabled) stringResource(R.string.home_action_guest_on)
                    else stringResource(R.string.home_action_guest_off),
                    highlighted = guestWifi.isEnabled,
                    onClick = {
                        haptics.tap()
                        onOpenGuestWifi()
                    }
                )
                CompactQuickActionTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    icon = Lucide.Power,
                    tone = p.sand,
                    title = stringResource(R.string.home_action_restart),
                    subtitle = stringResource(R.string.home_action_restart_sub),
                    onClick = {
                        haptics.tap()
                        showRebootConfirm = true
                    }
                )
            }
        }

        // =====================================================================
        // 5. Family Shield Quick Control (with tactile CalmSwitch)
        // =====================================================================
        CalmStaggeredEntrance(index = 4) {
            CalmCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.tap()
                    onOpenProtection()
                },
                borderColor = if (adultShield.isEnabled) p.green.border else p.border,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(
                        icon = Lucide.Shield,
                        tone = p.green,
                        size = 42.dp,
                        corner = 14.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_card_family_shield),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                if (adultShield.isEnabled) R.string.home_card_active else R.string.home_card_off
                            ),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (adultShield.isEnabled) p.sageText else p.muted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    CalmSwitch(
                        checked = adultShield.isEnabled,
                        onCheckedChange = onToggleFamilyShield
                    )
                }
            }
        }

        // =====================================================================
        // 6. Contextual Smart Tip Card
        // =====================================================================
        CalmStaggeredEntrance(index = 5) {
            val tipIcon: ImageVector
            val tipTone: CalmTone
            val tipTitle: String
            val tipBody: String
            val tipAction: () -> Unit
            when {
                issuesCount > 0 -> {
                    tipIcon = Lucide.Lightbulb
                    tipTone = p.orange
                    tipTitle = stringResource(R.string.home_tip_issues_title, issuesCount)
                    tipBody = stringResource(R.string.home_tip_issues_body)
                    tipAction = onOpenProtection
                }
                accessPointCount == 0 -> {
                    tipIcon = Lucide.Router
                    tipTone = p.blue
                    tipTitle = stringResource(R.string.home_tip_ap_title)
                    tipBody = stringResource(R.string.home_tip_ap_body)
                    tipAction = onOpenNetwork
                }
                else -> {
                    tipIcon = Lucide.Lightbulb
                    tipTone = p.green
                    tipTitle = stringResource(R.string.home_tip_all_good_title)
                    tipBody = stringResource(R.string.home_tip_all_good_body, accessPointCount)
                    tipAction = onOpenProtection
                }
            }
            CalmCard(
                onClick = {
                    haptics.tap()
                    tipAction()
                },
                borderColor = tipTone.border,
                contentPadding = PaddingValues(13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = tipIcon,
                        tone = tipTone,
                        size = 38.dp,
                        corner = 12.dp,
                        iconSize = 19.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tipTitle,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tipBody,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                        contentDescription = null,
                        tint = p.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(96.dp))
    }

    // Reboot confirmation dialog
    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = p.card,
            title = { Text(stringResource(R.string.reboot_confirm_title)) },
            text = { Text(stringResource(R.string.reboot_confirm_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.confirm()
                    showRebootConfirm = false
                    onRebootRouter()
                }) {
                    Text(
                        text = stringResource(R.string.confirm),
                        color = p.danger.text,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRebootConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Console picker dialog (for inline Game Mode activation when no console auto-detected)
    if (showConsolePicker) {
        val sortedDevices = remember(devices) {
            devices.sortedWith(compareByDescending<ClientDevice> { it.isOnline }.thenBy { it.displayLabel.lowercase() })
        }
        AlertDialog(
            onDismissRequest = { showConsolePicker = false },
            containerColor = p.card,
            title = { Text(stringResource(R.string.mood_select_console_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.mood_select_console_hint),
                        fontSize = 12.sp,
                        color = p.muted,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    sortedDevices.forEachIndexed { idx, dev ->
                        if (idx > 0) HorizontalDivider(color = p.border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    haptics.confirm()
                                    showConsolePicker = false
                                    onSelectConsoleForGameMode(dev.mac)
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = NotificationHelper.stripDuplicateIpSuffix(dev.displayLabel, dev.ip),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CalmLtrText(
                                    text = "${dev.ip} • ${dev.band}",
                                    style = TextStyle(fontSize = 11.sp),
                                    color = p.muted,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            when {
                                dev.isBlocked -> CalmPill(stringResource(R.string.mood_device_paused), p.orange)
                                dev.isOnline -> CalmPill(stringResource(R.string.mood_device_online), p.green)
                                else -> CalmPill(stringResource(R.string.mood_device_offline), p.sand)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = { showConsolePicker = false },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Excluded devices picker dialog (for inline Set Limit Speed card)
    if (showExcludedPicker) {
        val sortedDevices = remember(devices) {
            devices.sortedWith(compareByDescending<ClientDevice> { it.isOnline }.thenBy { it.displayLabel.lowercase() })
        }
        AlertDialog(
            onDismissRequest = { showExcludedPicker = false },
            containerColor = p.card,
            title = { Text(stringResource(R.string.mood_excluded_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.mood_excluded_hint),
                        fontSize = 12.sp,
                        color = p.muted,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    sortedDevices.forEachIndexed { idx, dev ->
                        if (idx > 0) HorizontalDivider(color = p.border)
                        val normMac = DeviceDeduplicator.normalizeMac(dev.mac).uppercase()
                        val checked = normMac in smartModePrefs.excludedMacs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    haptics.toggle(!checked)
                                    onToggleExcludedMac(normMac)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { next ->
                                    haptics.toggle(next)
                                    onToggleExcludedMac(normMac)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = NotificationHelper.stripDuplicateIpSuffix(dev.displayLabel, dev.ip),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CalmLtrText(
                                    text = "${dev.ip} • $normMac",
                                    style = TextStyle(fontSize = 11.sp),
                                    color = p.muted
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = { showExcludedPicker = false },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.mood_done))
                }
            }
        )
    }
}

/** Live connection/health state driving the 3D hero router's signal arcs, front LED, and glowing neon pad. */
private enum class RouterSignalVisualState {
    CONNECTED_LOCAL,
    CONNECTED_REMOTE,
    ATTENTION,
    REBOOTING,
    OFFLINE
}

private fun routerSignalColor(state: RouterSignalVisualState): Color = when (state) {
    RouterSignalVisualState.CONNECTED_LOCAL -> Color(0xFF34F5A5)
    RouterSignalVisualState.CONNECTED_REMOTE -> Color(0xFF38D9FF)
    RouterSignalVisualState.ATTENTION -> Color(0xFFFFB84D)
    RouterSignalVisualState.REBOOTING -> Color(0xFF38BDF8)
    RouterSignalVisualState.OFFLINE -> Color(0xFFFF4D79)
}

/**
 * Modular Bento Hero Card 1: Monthly Quota summary on the start half + protruding 3D matte-white
 * router on the end half with live status-reactive Wi-Fi signal arcs, front LED, and neon base ring.
 */
@Composable
private fun HeroRouterQuotaCard(
    status: NetworkStatusSummary,
    signalState: RouterSignalVisualState,
    quota: QuotaState,
    leftGb: Double,
    isRtl: Boolean,
    onOpenQuota: () -> Unit,
    onTapRouter: () -> Unit
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val cardShape = RoundedCornerShape(26.dp)
    val animatedSignalColor by animateColorAsState(
        targetValue = routerSignalColor(signalState),
        animationSpec = tween(durationMillis = 420),
        label = "heroRouterSignalColor"
    )

    val clampedProgress = quota.usagePercent.coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "heroQuotaFill"
    )
    val barColor = when {
        clampedProgress >= 0.90f -> p.heroRingDanger
        clampedProgress >= 0.75f -> p.heroRingWarn
        else -> p.heroRingSafe
    }
    val planTitle = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispPlanName.isNotBlank()) {
        quota.ispPlanName
    } else {
        stringResource(R.string.more_plan_title)
    }
    val statusLabel = when (signalState) {
        RouterSignalVisualState.REBOOTING -> stringResource(R.string.status_rebooting)
        RouterSignalVisualState.OFFLINE -> stringResource(R.string.status_offline)
        RouterSignalVisualState.CONNECTED_REMOTE -> stringResource(R.string.status_remote)
        RouterSignalVisualState.CONNECTED_LOCAL,
        RouterSignalVisualState.ATTENTION -> stringResource(R.string.status_connected)
    }

    val quotaInteraction = remember { MutableInteractionSource() }
    val routerInteraction = remember { MutableInteractionSource() }

    // Outer Box reserves 34dp at top so the 3D router antennas & glowing Wi-Fi waves
    // protrude cleanly above the card top rim without colliding with banners above.
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 34.dp)
                .shadow(
                    elevation = if (isDark) 12.dp else 6.dp,
                    shape = cardShape,
                    ambientColor = p.heroEnd.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.20f)
                )
                .clip(cardShape)
                .background(Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd)))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.30f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = cardShape
                )
        ) {
            // Subtle themed ambient highlight + live signal-colored glow behind the router zone
            Canvas(modifier = Modifier.matchParentSize()) {
                val routerSideX = if (isRtl) size.width * 0.20f else size.width * 0.80f
                val oppositeSideX = if (isRtl) size.width * 0.86f else size.width * 0.14f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedSignalColor.copy(alpha = 0.26f),
                            animatedSignalColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(routerSideX, size.height * 0.32f),
                        radius = size.width * 0.42f
                    ),
                    radius = size.width * 0.42f,
                    center = Offset(routerSideX, size.height * 0.32f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.width * 0.30f,
                    center = Offset(oppositeSideX, -size.height * 0.05f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Start half: Status badge + Monthly Quota strip
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top row: Live connection status pill + quota percentage badge (frees space on plan row)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, animatedSignalColor.copy(alpha = 0.42f), CircleShape)
                                .padding(start = 7.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalmPulseDot(
                                color = animatedSignalColor,
                                size = 6.dp,
                                active = signalState != RouterSignalVisualState.OFFLINE
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = statusLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (quota.monthlyCapGb > 0.0) {
                            CalmLtrText(
                                text = "${(clampedProgress * 100).toInt()}%",
                                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold),
                                color = barColor,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }

                    // Interactive plan pill (opens Quota Hub) — full width for plan name so nothing clips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .calmPressScale(quotaInteraction, targetScale = 0.97f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = quotaInteraction,
                                indication = androidx.compose.material3.ripple(color = Color.White),
                                onClick = onOpenQuota
                            )
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Lucide.ChartPie,
                            contentDescription = null,
                            tint = barColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = planTitle,
                            fontSize = 11.5.sp,
                            lineHeight = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // Luminous rounded quota bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f))
                    ) {
                        if (animatedFill > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedFill)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.94f),
                                                barColor
                                            )
                                        )
                                    )
                            )
                        }
                    }

                    // Remaining GB & renewal countdown
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Lucide.Server,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(11.5.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                R.string.home_quota_sub,
                                String.format(Locale.US, "%.0f", leftGb),
                                quota.daysUntilRenewal
                            ),
                            fontSize = 10.5.sp,
                            lineHeight = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Vertical hairline divider
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .width(1.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )

                // End half: Landing zone under the 3D router + consumed/cap GB + router model
                Column(
                    modifier = Modifier
                        .width(110.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = routerInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = onTapRouter
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Spacer(modifier = Modifier.height(74.dp))
                    if (quota.monthlyCapGb > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Lucide.Server,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            CalmLtrText(
                                text = "${String.format(Locale.US, "%.0f", quota.consumedGb)} / ${String.format(Locale.US, "%.0f", quota.monthlyCapGb)} GB",
                                style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        if (status.routerModel.isNotBlank()) {
                            CalmLtrText(
                                text = status.routerModel,
                                style = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    } else {
                        CalmLtrText(
                            text = status.routerModel.ifBlank { stringResource(R.string.nav_network) },
                            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Protruding 3D Router with live animated pulsing rings, color-reactive signal & LED
        HeroRouter3DVisual(
            signalState = signalState,
            signalColor = animatedSignalColor,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp)
                .clickable(
                    interactionSource = routerInteraction,
                    indication = null,
                    onClick = onTapRouter
                )
        )
    }
}

/**
 * 3D matte-white router illustration layered with animated breathing & expanding neon rings,
 * status-matched pulsing front LED indicator, and live Wi-Fi signal arcs centered between antennas.
 */
@Composable
private fun HeroRouter3DVisual(
    signalState: RouterSignalVisualState,
    signalColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "routerLiveAura")
    // Smooth breathing scale for the primary glowing base ring & LED
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "routerRingBreathe"
    )
    // Continuous staggered expanding/shrinking ripple waves under the router
    val ripplePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "routerRingRipple"
    )
    val rebootScanPhase = if (signalState == RouterSignalVisualState.REBOOTING) {
        (ripplePhase * 3f)
    } else {
        3f
    }

    Box(
        modifier = modifier
            .width(120.dp)
            .height(112.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        // Back layer: Ambient signal bloom + animated breathing & expanding elliptical neon rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f
            val baseCy = size.height * 0.87f
            val baseRingW = size.width * 0.78f
            val baseRingH = size.height * 0.19f

            // Upper ambient glow behind Wi-Fi arcs (gently breathes with base ring)
            val glowAlpha = (if (signalState == RouterSignalVisualState.OFFLINE) 0.22f else 0.34f) + breathe * 0.08f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        signalColor.copy(alpha = glowAlpha),
                        signalColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, size.height * 0.28f),
                    radius = size.width * 0.44f
                ),
                radius = size.width * 0.44f,
                center = Offset(cx, size.height * 0.28f)
            )

            // Two staggered expanding pulse rings under the router for lively visual depth
            val rippleOffsets = listOf(ripplePhase, (ripplePhase + 0.5f) % 1f)
            rippleOffsets.forEach { phase ->
                val scale = 0.78f + phase * 0.46f // expands smoothly from 78% -> 124%
                val fadeIn = (phase / 0.18f).coerceIn(0f, 1f)
                val fadeOut = (1f - phase).coerceIn(0f, 1f)
                val alpha = fadeIn * fadeOut * fadeOut * 0.78f
                if (alpha > 0.01f) {
                    val rw = baseRingW * scale
                    val rh = baseRingH * scale
                    val tl = Offset(cx - rw / 2f, baseCy - rh / 2f)
                    val sz = Size(rw, rh)
                    // Soft glow halo
                    drawOval(
                        color = signalColor.copy(alpha = alpha * 0.40f),
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = 4.5.dp.toPx())
                    )
                    // Crisp expanding ring
                    drawOval(
                        color = lerp(signalColor, Color.White, 0.25f).copy(alpha = alpha),
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            // Primary breathing core neon ring right under router base (grows & shrinks smoothly)
            val coreScale = 0.94f + breathe * 0.10f
            val coreW = baseRingW * coreScale
            val coreH = baseRingH * coreScale
            val coreTopLeft = Offset(cx - coreW / 2f, baseCy - coreH / 2f)
            val coreSize = Size(coreW, coreH)

            // Soft pad fill
            drawOval(
                color = signalColor.copy(alpha = 0.14f + breathe * 0.08f),
                topLeft = coreTopLeft,
                size = coreSize
            )
            // Outer bloom stroke
            drawOval(
                color = signalColor.copy(alpha = 0.22f + breathe * 0.14f),
                topLeft = Offset(coreTopLeft.x - 1.5.dp.toPx(), coreTopLeft.y - 0.8.dp.toPx()),
                size = Size(coreSize.width + 3.dp.toPx(), coreSize.height + 1.6.dp.toPx()),
                style = Stroke(width = 5.5.dp.toPx())
            )
            // Primary neon ring
            drawOval(
                color = signalColor.copy(alpha = 0.78f + breathe * 0.20f),
                topLeft = coreTopLeft,
                size = coreSize,
                style = Stroke(width = 2.dp.toPx())
            )
            // Crisp specular highlight line
            drawOval(
                color = Color.White.copy(alpha = 0.38f + breathe * 0.22f),
                topLeft = coreTopLeft,
                size = coreSize,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }

        // Middle layer: Transparent 3D matte-white dual-antenna router asset
        Image(
            painter = painterResource(id = R.drawable.img_hero_router_3d),
            contentDescription = stringResource(R.string.home_router_visual_cd),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .padding(top = 7.dp)
                .width(102.dp)
                .height(86.dp)
        )

        // Front layer: Live pulsing front LED slit + Wi-Fi signal waves centered between antennas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f
            val imgTopPx = 7.dp.toPx()
            val imgHeightPx = 86.dp.toPx()

            // 1. Sleek pulsing front LED indicator aligned over the router's recessed LED slit
            val ledCy = imgTopPx + imgHeightPx * 0.898f
            val ledW = 7.dp.toPx()
            val ledH = 1.9.dp.toPx()
            drawOval(
                color = signalColor.copy(alpha = 0.30f + breathe * 0.24f),
                topLeft = Offset(cx - ledW * 0.80f, ledCy - ledH * 1.25f),
                size = Size(ledW * 1.60f, ledH * 2.50f)
            )
            drawRoundRect(
                color = lerp(signalColor, Color.White, 0.35f + breathe * 0.15f),
                topLeft = Offset(cx - ledW / 2f, ledCy - ledH / 2f),
                size = Size(ledW, ledH),
                cornerRadius = CornerRadius(ledH / 2f, ledH / 2f)
            )

            // 2. Live Wi-Fi signal icon centered cleanly between both white antennas
            val dotCenter = Offset(cx, imgTopPx + imgHeightPx * 0.42f)
            val isOffline = signalState == RouterSignalVisualState.OFFLINE
            val isRebooting = signalState == RouterSignalVisualState.REBOOTING
            val coreArcColor = lerp(signalColor, Color.White, 0.28f)

            val dotAlpha = if (isRebooting) 0.95f else (0.88f + breathe * 0.12f)
            drawCircle(
                color = signalColor.copy(alpha = 0.36f * dotAlpha),
                radius = 5.dp.toPx(),
                center = dotCenter
            )
            drawCircle(
                color = coreArcColor.copy(alpha = dotAlpha),
                radius = 2.5.dp.toPx(),
                center = dotCenter
            )

            val arcRadii = listOf(8.2.dp.toPx(), 14.dp.toPx(), 19.8.dp.toPx())
            arcRadii.forEachIndexed { idx, r ->
                val arcAlpha = when {
                    isOffline -> if (idx == 0) 0.85f else 0.34f
                    isRebooting -> {
                        val dist = kotlin.math.abs(rebootScanPhase - (idx + 0.5f))
                        (1f - (dist * 0.55f)).coerceIn(0.24f, 1f)
                    }
                    else -> (0.86f + breathe * 0.14f)
                }
                val arcTopLeft = Offset(dotCenter.x - r, dotCenter.y - r)
                val arcSize = Size(r * 2f, r * 2f)

                // Soft glow under-stroke
                drawArc(
                    color = signalColor.copy(alpha = 0.30f * arcAlpha),
                    startAngle = 228f,
                    sweepAngle = 84f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
                // Crisp luminous signal arc
                drawArc(
                    color = coreArcColor.copy(alpha = arcAlpha),
                    startAngle = 228f,
                    sweepAngle = 84f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Sleek diagonal disconnect slash when OFFLINE
            if (isOffline) {
                val slashStart = Offset(dotCenter.x - 11.dp.toPx(), dotCenter.y - 19.dp.toPx())
                val slashEnd = Offset(dotCenter.x + 11.dp.toPx(), dotCenter.y + 2.dp.toPx())
                drawLine(
                    color = Color.Black.copy(alpha = 0.36f),
                    start = slashStart,
                    end = slashEnd,
                    strokeWidth = 3.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.90f),
                    start = slashStart,
                    end = slashEnd,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Reusable tinted frosted-glass bento card for the modular Home hero deck.
 * Automatically adapts between deep translucent tinted glass (Dark Mode) and soft frosted
 * accent-tinted cards (Light Mode) across all 8 accent presets and custom wheel colors.
 */
@Composable
private fun HeroBentoGlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(13.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val shape = RoundedCornerShape(24.dp)
    val interactionSource = remember { MutableInteractionSource() }

    val bgBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(
                lerp(p.card, p.heroStart, 0.42f),
                lerp(p.card, p.heroEnd, 0.48f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                lerp(Color.White, p.sageSoft, 0.22f),
                lerp(p.cardSoft, p.sageSoft, 0.40f)
            )
        )
    }
    val borderBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.08f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.85f),
                p.sageBorder
            )
        )
    }

    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.calmPressScale(interactionSource, targetScale = 0.98f) else Modifier)
            .shadow(
                elevation = if (isDark) 6.dp else 2.dp,
                shape = shape,
                ambientColor = p.heroEnd.copy(alpha = if (isDark) 0.35f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.08f)
            )
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderBrush, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(
                            color = if (isDark) Color.White else p.sageDeep
                        ),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Modular Bento Hero Card Row 2: Network Status headline (61%) + Health Score Ring (39%).
 * Keeps the health label cleanly beneath the ring so neither English nor Arabic text truncates.
 */
@Composable
private fun HeroStatusAndHealthRow(
    signalState: RouterSignalVisualState,
    title: String,
    subtitle: String,
    hasAudit: Boolean,
    healthScore: Int,
    isRtl: Boolean,
    onOpenStatus: () -> Unit,
    onOpenHealth: () -> Unit
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val primaryText = if (isDark) Color.White else p.text
    val secondaryText = if (isDark) Color.White.copy(alpha = 0.78f) else p.muted
    val chevronTint = if (isDark) Color.White.copy(alpha = 0.72f) else p.muted

    val animatedSignal by animateColorAsState(
        targetValue = routerSignalColor(signalState),
        animationSpec = CalmMotion.colorTween,
        label = "statusCardSignalColor"
    )
    val statusBadgeIcon = if (signalState == RouterSignalVisualState.OFFLINE) Lucide.WifiOff else Lucide.Wifi
    val statusIconTint = if (isDark) {
        lerp(animatedSignal, Color.White, 0.35f)
    } else {
        when (signalState) {
            RouterSignalVisualState.OFFLINE -> p.danger.text
            RouterSignalVisualState.ATTENTION -> p.orange.text
            RouterSignalVisualState.CONNECTED_REMOTE,
            RouterSignalVisualState.REBOOTING -> p.blue.text
            RouterSignalVisualState.CONNECTED_LOCAL -> p.sageText
        }
    }
    val statusIconBg = if (isDark) {
        animatedSignal.copy(alpha = 0.20f)
    } else {
        when (signalState) {
            RouterSignalVisualState.OFFLINE -> p.danger.soft
            RouterSignalVisualState.ATTENTION -> p.orange.soft
            RouterSignalVisualState.CONNECTED_REMOTE,
            RouterSignalVisualState.REBOOTING -> p.blue.soft
            RouterSignalVisualState.CONNECTED_LOCAL -> p.sageSoft
        }
    }

    val ringTint = if (isDark) {
        when {
            !hasAudit -> Color.White.copy(alpha = 0.80f)
            healthScore >= 80 -> p.heroRingSafe
            healthScore >= 55 -> p.heroRingWarn
            else -> p.heroRingDanger
        }
    } else {
        when {
            !hasAudit -> p.muted
            healthScore >= 80 -> p.sageDeep
            healthScore >= 55 -> p.orange.text
            else -> p.danger.text
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Start Card (65%): Live network status headline & action cue — generous width so nothing truncates
        HeroBentoGlassCard(
            modifier = Modifier
                .weight(0.65f)
                .fillMaxHeight(),
            onClick = onOpenStatus,
            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(statusIconBg)
                        .border(
                            1.dp,
                            if (isDark) animatedSignal.copy(alpha = 0.36f) else statusIconTint.copy(alpha = 0.24f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = statusBadgeIcon,
                        contentDescription = null,
                        tint = statusIconTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                    contentDescription = null,
                    tint = chevronTint,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        // End Card (35%): Compact animated Health Score Ring + label beneath
        HeroBentoGlassCard(
            modifier = Modifier
                .weight(0.35f)
                .fillMaxHeight(),
            onClick = onOpenHealth,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CalmScoreRing(
                    score = healthScore,
                    displayText = if (hasAudit) null else "--",
                    label = "",
                    size = 56.dp,
                    ringColor = ringTint,
                    ringEndColor = if (isDark) Color.White.copy(alpha = 0.72f) else ringTint.copy(alpha = 0.72f),
                    trackColor = if (isDark) Color.White.copy(alpha = 0.20f) else p.border,
                    innerFillColor = if (isDark) Color.White.copy(alpha = 0.10f) else p.cardSoft,
                    numberColor = primaryText,
                    labelColor = secondaryText,
                    strokeWidth = 5.dp,
                    numberSize = 17,
                    showDenominator = hasAudit
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (hasAudit) {
                            stringResource(R.string.home_network_health)
                        } else {
                            stringResource(R.string.home_tap_to_scan)
                        },
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                        contentDescription = null,
                        tint = chevronTint,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Modular Bento Hero Card Row 3: Unified horizontal glass speed bar (Download | Upload | Ping).
 */
@Composable
private fun HeroSpeedMetricsBar(
    downloadValue: String,
    uploadValue: String,
    pingValue: String
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.15f) else p.border

    HeroBentoGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeroBentoMetricItem(
                icon = Lucide.Download,
                label = stringResource(R.string.home_metric_download),
                value = downloadValue,
                unit = stringResource(R.string.unit_mbps),
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(dividerColor)
            )
            HeroBentoMetricItem(
                icon = Lucide.Upload,
                label = stringResource(R.string.home_metric_upload),
                value = uploadValue,
                unit = stringResource(R.string.unit_mbps),
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(dividerColor)
            )
            HeroBentoMetricItem(
                icon = Lucide.Activity,
                label = stringResource(R.string.home_metric_ping),
                value = pingValue,
                unit = stringResource(R.string.unit_ms),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HeroBentoMetricItem(
    icon: ImageVector,
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val primaryText = if (isDark) Color.White else p.text
    val secondaryText = if (isDark) Color.White.copy(alpha = 0.78f) else p.muted
    val badgeBg = if (isDark) Color.White.copy(alpha = 0.14f) else p.sageSoft
    val badgeBorder = if (isDark) Color.White.copy(alpha = 0.22f) else p.sageBorder
    val iconTint = if (isDark) Color.White else p.sageText

    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(badgeBg)
                .border(1.dp, badgeBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = primaryText,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(1.dp))
        CalmLtrText(
            text = "$value $unit",
            style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
            color = secondaryText,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Modular Bento Hero Card Row 4: Split interactive bar with Connected Devices + Run Speed Test CTA.
 */
@Composable
private fun HeroDevicesAndSpeedTestBar(
    onlineCount: Int,
    newCount: Int,
    isSpeedTesting: Boolean,
    isRtl: Boolean,
    onOpenDevices: () -> Unit,
    onRunSpeedTest: () -> Unit
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val primaryText = if (isDark) Color.White else p.text
    val secondaryText = if (isDark) Color.White.copy(alpha = 0.80f) else p.muted
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.16f) else p.border
    val badgeBg = if (isDark) Color.White.copy(alpha = 0.14f) else p.sageSoft
    val badgeBorder = if (isDark) Color.White.copy(alpha = 0.22f) else p.sageBorder
    val iconTint = if (isDark) Color.White else p.sageText
    val chevronTint = if (isDark) Color.White.copy(alpha = 0.78f) else p.muted

    val devicesInteraction = remember { MutableInteractionSource() }
    val speedInteraction = remember { MutableInteractionSource() }

    HeroBentoGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Start half: Connected devices summary
            Row(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = 60.dp)
                    .calmPressScale(devicesInteraction, targetScale = 0.97f)
                    .clickable(
                        interactionSource = devicesInteraction,
                        indication = androidx.compose.material3.ripple(
                            color = if (isDark) Color.White else p.sageDeep
                        ),
                        onClick = onOpenDevices
                    )
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val warnColor = if (isDark) p.heroRingWarn else p.orange.text
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (newCount > 0) warnColor.copy(alpha = 0.20f) else badgeBg)
                        .border(
                            1.dp,
                            if (newCount > 0) warnColor.copy(alpha = 0.55f) else badgeBorder,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Lucide.MonitorSmartphone,
                        contentDescription = null,
                        tint = if (newCount > 0) warnColor else iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(7.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_devices_connected, onlineCount),
                        fontSize = 11.5.sp,
                        lineHeight = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (newCount > 0) {
                            CalmPulseDot(color = warnColor, size = 5.5.dp, active = true)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_devices_new_short, newCount),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = warnColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_devices_all_reviewed),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = secondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Center hairline divider
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(dividerColor)
            )

            // End half: Run Speed Test CTA
            Row(
                modifier = Modifier
                    .weight(0.92f)
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = 60.dp)
                    .calmPressScale(speedInteraction, enabled = !isSpeedTesting, targetScale = 0.96f)
                    .clickable(
                        enabled = !isSpeedTesting,
                        interactionSource = speedInteraction,
                        indication = androidx.compose.material3.ripple(
                            color = if (isDark) Color.White else p.sageDeep
                        ),
                        onClick = onRunSpeedTest
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(1.dp, badgeBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSpeedTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = iconTint
                        )
                    } else {
                        Icon(
                            imageVector = Lucide.Gauge,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isSpeedTesting) {
                        stringResource(R.string.testing_speed)
                    } else {
                        stringResource(R.string.run_speed_test)
                    },
                    fontSize = 11.5.sp,
                    lineHeight = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!isSpeedTesting) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                        contentDescription = null,
                        tint = chevronTint,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = isSpeedTesting) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = if (isDark) p.heroRingSafe else p.sageDeep,
                trackColor = if (isDark) Color.White.copy(alpha = 0.16f) else p.sageSoft
            )
        }
    }
}

/**
 * Tactile inline-expandable Moods control card right on the Home Page.
 * Tap header to unfold 5 mood pills in place with spring motion & haptic feedback.
 */
@Composable
private fun HomeInlineMoodsCard(
    smartMode: SmartModeState,
    devices: List<ClientDevice>,
    expanded: Boolean,
    isArabic: Boolean,
    onToggleExpand: () -> Unit,
    onSelectMode: (SmartModeType) -> Unit,
    onPickConsole: () -> Unit,
    onOpenMoodDetails: () -> Unit
) {
    val p = calm()
    val activeSpec = moodSpecFor(smartMode.activeMode)
    val activeTone = p.toneFor(activeSpec.colorKind)
    val isActive = smartMode.activeMode != SmartModeType.NORMAL
    val activePing = moodPingMs(smartMode)
    val consoleName = consoleNameFor(smartMode, devices)
    val noteText = if (isArabic) smartMode.statusNoteAr else smartMode.statusNoteEn
    val remainingMinutes = smartMode.expiresAtMillis?.let { exp ->
        val diff = exp - System.currentTimeMillis()
        if (diff > 0L) ((diff + 59_999L) / 60_000L).toInt() else 0
    }

    val shape = RoundedCornerShape(24.dp)
    val borderColor by animateColorAsState(
        targetValue = if (isActive || expanded) activeTone.border else p.border,
        animationSpec = CalmMotion.colorTween,
        label = "homeMoodCardBorder"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = CalmMotion.snappySpring,
        label = "homeMoodChevron"
    )
    val headerInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f))
            .clip(shape)
            .background(
                if (isActive) Brush.verticalGradient(listOf(p.card, activeTone.soft.copy(alpha = 0.65f)))
                else Brush.verticalGradient(listOf(p.card, p.card))
            )
            .border(if (isActive || expanded) 1.25.dp else 1.dp, borderColor, shape)
    ) {
        // Tactile header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .calmPressScale(headerInteraction, targetScale = 0.98f)
                .defaultMinSize(minHeight = 68.dp)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onToggleExpand
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = activeSpec,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.85f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.85f))
                },
                label = "homeMoodIconAnim"
            ) { spec ->
                CalmIconBox(
                    icon = spec.icon,
                    tone = p.toneFor(spec.colorKind),
                    size = 44.dp,
                    corner = 14.dp,
                    iconSize = 21.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_action_moods),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedContent(
                    targetState = Triple(activeSpec.nameRes, remainingMinutes, consoleName),
                    transitionSpec = {
                        (fadeIn(tween(160)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it / 3 })
                    },
                    label = "homeMoodSubAnim"
                ) { (nameRes, remMins, console) ->
                    val nameText = stringResource(nameRes)
                    val subtitle = buildString {
                        append(nameText)
                        if (smartMode.activeMode == SmartModeType.GAME && !console.isNullOrBlank()) {
                            append(" • ")
                            append(console)
                        } else if (isActive && remMins != null && remMins > 0) {
                            append(" • ")
                            append("${remMins}m")
                        } else if (!isActive) {
                            append(" • ")
                            append(stringResource(R.string.home_mood_tap_to_switch))
                        }
                    }
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) activeTone.text else p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (smartMode.isBusy && !smartMode.isCheckingQosSupport) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = activeTone.text
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (activePing != null) {
                CalmPill(
                    text = stringResource(R.string.mood_ping_pill, activePing),
                    tone = activeTone,
                    ltrText = true
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (expanded) activeTone.soft else p.cardSoft)
                    .border(1.dp, if (expanded) activeTone.border else p.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.ChevronDown,
                    contentDescription = null,
                    tint = if (expanded) activeTone.text else p.muted,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }

        // Inline expandable tactile mood selector
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(color = p.border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_mood_inline_hint),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.muted,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(p.orange.soft)
                                    .border(1.dp, p.orange.border, CircleShape)
                                    .clickable(enabled = !smartMode.isBusy) { onSelectMode(SmartModeType.NORMAL) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.moods_turn_off),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.orange.text
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(p.cardSoft)
                                .border(1.dp, p.border, CircleShape)
                                .clickable(onClick = onOpenMoodDetails)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_mood_diagnostics),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.muted
                            )
                        }
                    }
                }

                // Tactile 2-column grid of all 5 moods
                val rows = remember { moodSpecs.chunked(2) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowSpecs ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSpecs.forEach { spec ->
                                val selected = smartMode.activeMode == spec.type && !smartMode.activationError
                                InlineMoodPill(
                                    spec = spec,
                                    tone = p.toneFor(spec.colorKind),
                                    selected = selected,
                                    enabled = !smartMode.isBusy,
                                    onClick = { onSelectMode(spec.type) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            if (rowSpecs.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Inline Game Mode console attention banner (no need to open MoodsScreen!)
                AnimatedVisibility(visible = smartMode.activationError && noteText.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.orange.soft)
                            .border(1.dp, p.orange.border, RoundedCornerShape(16.dp))
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = noteText,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = p.orange.text
                        )
                        if (smartMode.targetDeviceName.isNullOrBlank() && devices.isNotEmpty()) {
                            CalmSoftButton(
                                text = stringResource(R.string.mood_select_console),
                                tone = p.orange,
                                icon = Lucide.Gamepad2,
                                onClick = onPickConsole,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineMoodPill(
    spec: MoodSpec,
    tone: CalmTone,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val shape = RoundedCornerShape(16.dp)
    val bgColor by animateColorAsState(
        targetValue = if (selected) tone.soft else p.cardSoft,
        animationSpec = CalmMotion.colorTween,
        label = "inlineMoodBg_${spec.type}"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) tone.text.copy(alpha = 0.72f) else p.border,
        animationSpec = CalmMotion.colorTween,
        label = "inlineMoodBorder_${spec.type}"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = CalmMotion.snappySpring,
        label = "inlineMoodScale_${spec.type}"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .calmPressScale(interactionSource, enabled = enabled, targetScale = 0.94f)
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .background(bgColor)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) tone.text else tone.soft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                tint = if (selected) Color.White else tone.text,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(spec.nameRes),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (selected) tone.text else p.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        AnimatedVisibility(
            visible = selected,
            enter = scaleIn(CalmMotion.snappySpring) + fadeIn(),
            exit = scaleOut() + fadeOut()
        ) {
            Icon(
                imageVector = Lucide.Check,
                contentDescription = null,
                tint = tone.text,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(15.dp)
            )
        }
    }
}

/**
 * Set Limit Speed card extracted softly from Moods onto the Home Page.
 * - Auto-checks router QoS capability once by default and remembers definitive results.
 * - When unsupported, clearly displays "Unsupported via router" without re-checking every launch.
 * - When supported, provides the same inline tactile Home Page experience as Moods.
 */
@Composable
private fun HomeSetLimitSpeedCard(
    smartMode: SmartModeState,
    smartModePrefs: SmartModePreferences,
    devicesCount: Int,
    expanded: Boolean,
    isArabic: Boolean,
    onToggleExpand: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectCapMbps: (Int) -> Unit,
    onSelectDurationMinutes: (Int) -> Unit,
    onToggleAutoRollback: (Boolean) -> Unit,
    onOpenExcludedPicker: () -> Unit,
    onRecheckSupport: () -> Unit
) {
    val p = calm()
    val probe = smartMode.qosProbe
    val isChecking = smartMode.isCheckingQosSupport
    val isSupported = probe?.supported == true
    val isUnsupported = probe != null && !probe.supported
    val isEnabled = isSupported && smartModePrefs.allowRouterQosWrites

    val accentTone = when {
        isEnabled -> p.green
        isSupported -> p.blue
        isUnsupported -> p.sand
        else -> p.blue
    }
    val shape = RoundedCornerShape(24.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isEnabled -> p.green.border
            expanded -> accentTone.border
            else -> p.border
        },
        animationSpec = CalmMotion.colorTween,
        label = "limitSpeedBorder"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = CalmMotion.snappySpring,
        label = "limitSpeedChevron"
    )
    val headerInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f))
            .clip(shape)
            .background(
                if (isEnabled) Brush.verticalGradient(listOf(p.card, p.green.soft.copy(alpha = 0.65f)))
                else Brush.verticalGradient(listOf(p.card, p.card))
            )
            .border(if (isEnabled || expanded) 1.25.dp else 1.dp, borderColor, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .calmPressScale(headerInteraction, targetScale = 0.98f)
                .defaultMinSize(minHeight = 68.dp)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onToggleExpand
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconBox(
                icon = Lucide.SlidersHorizontal,
                tone = accentTone,
                size = 44.dp,
                corner = 14.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_limit_speed_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isUnsupported) p.muted else p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText = when {
                    isChecking -> stringResource(R.string.home_limit_speed_checking)
                    isUnsupported -> stringResource(R.string.home_limit_speed_unsupported)
                    isEnabled -> stringResource(R.string.home_limit_speed_active, smartModePrefs.otherDevicesCapMbps)
                    isSupported -> stringResource(R.string.home_limit_speed_ready, smartModePrefs.otherDevicesCapMbps)
                    else -> stringResource(R.string.home_limit_speed_tap_check)
                }
                Text(
                    text = statusText,
                    fontSize = 11.5.sp,
                    fontWeight = if (isEnabled || isUnsupported) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        isEnabled -> p.green.text
                        isUnsupported -> p.sand.text
                        else -> p.muted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))

            when {
                isChecking -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = p.blue.text
                    )
                }
                isSupported -> {
                    CalmSwitch(
                        checked = isEnabled,
                        onCheckedChange = onToggleEnabled
                    )
                }
                isUnsupported -> {
                    CalmPill(
                        text = stringResource(R.string.home_limit_speed_unsupported_pill),
                        tone = p.sand
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (expanded) accentTone.soft else p.cardSoft)
                            .border(1.dp, if (expanded) accentTone.border else p.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Lucide.ChevronDown,
                            contentDescription = null,
                            tint = if (expanded) accentTone.text else p.muted,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = chevronRotation }
                        )
                    }
                }
            }
        }

        // Inline expanded drawer for Set Limit Speed
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(color = p.border)

                when {
                    isUnsupported -> {
                        val reason = if (isArabic) probe!!.messageAr else probe!!.messageEn
                        Text(
                            text = reason.ifBlank { stringResource(R.string.home_limit_speed_unsupported_desc) },
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = p.muted
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.home_limit_speed_recheck),
                            tone = p.sand,
                            icon = Lucide.RefreshCw,
                            enabled = !isChecking && !smartMode.isBusy,
                            onClick = onRecheckSupport,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    probe == null -> {
                        Text(
                            text = stringResource(R.string.home_limit_speed_desc),
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = p.muted
                        )
                        CalmSoftButton(
                            text = if (isChecking) stringResource(R.string.home_limit_speed_checking)
                            else stringResource(R.string.home_limit_speed_check_now),
                            tone = p.blue,
                            icon = Lucide.ShieldCheck,
                            enabled = !isChecking && !smartMode.isBusy,
                            onClick = onRecheckSupport,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> {
                        // Supported: full inline speed cap & safety controls
                        Text(
                            text = stringResource(R.string.mood_cap_label),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.muted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(2, 5, 8, 12).forEach { mbps ->
                                CalmChip(
                                    text = stringResource(R.string.mood_cap_mbps, mbps),
                                    selected = smartModePrefs.otherDevicesCapMbps == mbps,
                                    onClick = { onSelectCapMbps(mbps) }
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.mood_duration_label),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.muted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                30 to "30m",
                                60 to "1h",
                                120 to "2h",
                                240 to "4h",
                                0 to stringResource(R.string.mood_no_timer)
                            ).forEach { (mins, label) ->
                                CalmChip(
                                    text = label,
                                    selected = smartModePrefs.durationMinutes == mins,
                                    onClick = { onSelectDurationMinutes(mins) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.mood_autorollback_title),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                Text(
                                    text = stringResource(R.string.mood_autorollback_desc),
                                    fontSize = 10.5.sp,
                                    color = p.muted,
                                    lineHeight = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            CalmSwitch(
                                checked = smartModePrefs.autoRollbackOnHighPing,
                                onCheckedChange = onToggleAutoRollback
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (devicesCount > 0) {
                                CalmSoftButton(
                                    text = stringResource(R.string.mood_excluded_label, smartModePrefs.excludedMacs.size),
                                    tone = p.sand,
                                    icon = Lucide.ShieldCheck,
                                    onClick = onOpenExcludedPicker,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            CalmSoftButton(
                                text = stringResource(R.string.home_limit_speed_recheck),
                                tone = p.blue,
                                icon = Lucide.RefreshCw,
                                enabled = !isChecking && !smartMode.isBusy,
                                onClick = onRecheckSupport,
                                modifier = if (devicesCount > 0) Modifier else Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactQuickActionTile(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val shape = RoundedCornerShape(22.dp)
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) tone.border else if (isDark) Color.White.copy(alpha = 0.16f) else p.sageBorder,
        animationSpec = CalmMotion.colorTween,
        label = "compactQuickActionBorder"
    )
    val bg = when {
        highlighted -> Brush.verticalGradient(listOf(if (isDark) lerp(p.card, p.heroStart, 0.30f) else p.card, tone.soft))
        isDark -> Brush.verticalGradient(
            listOf(
                lerp(p.card, p.heroStart, 0.34f),
                lerp(p.card, p.heroEnd, 0.42f)
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                lerp(Color.White, p.sageSoft, 0.16f),
                lerp(p.cardSoft, p.sageSoft, 0.30f)
            )
        )
    }
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .calmPressScale(interactionSource, targetScale = 0.95f)
            .defaultMinSize(minHeight = 96.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 38.dp,
            corner = 13.dp,
            iconSize = 18.dp
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            color = p.text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) tone.text else p.muted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
