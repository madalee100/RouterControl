/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.X
import com.routercontrol.app.R
import com.routercontrol.app.core.notifications.NotificationHelper
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.SmartModePreferences
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.ui.components.CalmAnimatedUpdateBar
import com.routercontrol.app.ui.components.CalmUpdateWhatsNewBox
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.CalmStatusPill
import com.routercontrol.app.ui.components.LocalCalmHaptics
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import com.routercontrol.app.ui.devices.resolveDeviceIcon
import com.routercontrol.app.ui.moods.moodSpecFor
import com.routercontrol.app.ui.moods.moodSpecs
import com.routercontrol.app.ui.moods.toneFor
import com.routercontrol.app.ui.theme.CalmTone
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    status: NetworkStatusSummary,
    bandwidth: BandwidthSnapshot,
    isSpeedTesting: Boolean,
    devices: List<ClientDevice>,
    savedGroups: List<String> = emptyList(),
    pausedGroups: Map<String, Long> = emptyMap(),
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
    onToggleFamilyShield: (Boolean) -> Unit = {},
    onPauseDevice: (String) -> Unit = {},
    onResumeDevice: (String) -> Unit = {},
    onPauseGroup: (String) -> Unit = {},
    onResumeGroup: (String) -> Unit = {}
) {
    val p = calm()
    val haptics = LocalCalmHaptics.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var showRebootConfirm by remember { mutableStateOf(false) }
    var showMoodSheet by remember { mutableStateOf(false) }
    var showPauseSheet by remember { mutableStateOf(false) }
    var showConsolePicker by remember { mutableStateOf(false) }

    val onlineCount = devices.count { it.isOnline && !it.isBlocked }
    val newCount = devices.count { !it.isTrusted && !it.isBlocked }
    val hasAudit = auditReport != null
    val healthScore = auditReport?.healthScore ?: 0
    val issuesCount = auditReport?.recommendations?.count {
        !it.isResolved && (it.severity == AuditSeverity.CRITICAL || it.severity == AuditSeverity.WARNING)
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
    val signalColor by animateColorAsState(
        targetValue = routerSignalColor(signalState, p.sage),
        animationSpec = tween(420),
        label = "homeSignalColor"
    )

    val statusLabel = when {
        status.isReconnectingAfterReboot -> stringResource(R.string.status_rebooting)
        isOffline -> stringResource(R.string.calm_home_status_offline)
        needsAttention -> stringResource(R.string.calm_home_status_attention)
        else -> stringResource(R.string.calm_home_status_online)
    }
    val heroTitle = if (isOffline) stringResource(R.string.calm_home_title_offline)
    else stringResource(R.string.calm_home_title_router)
    val heroSub = when {
        isOffline -> stringResource(R.string.calm_home_sub_offline)
        needsAttention -> stringResource(R.string.calm_home_sub_attention)
        else -> stringResource(R.string.calm_home_sub_online)
    }

    val leftGb = quota.remainingGb
    val usedPct = if (quota.monthlyCapGb > 0.0) {
        ((quota.consumedGb / quota.monthlyCapGb) * 100.0).coerceIn(0.0, 100.0).roundToInt()
    } else 0
    val leftText = String.format(Locale.US, "%.0f", leftGb)
    val capText = String.format(Locale.US, "%.0f", quota.monthlyCapGb)

    val activeMood = moodSpecFor(smartMode.activeMode)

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
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.orange.text
                )
                Text(
                    text = status.routerAuthMessage,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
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
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.sageText
                            )
                            Text(
                                text = stringResource(R.string.home_update_sub),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = p.muted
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
                    if (release.releaseNotes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmUpdateWhatsNewBox(releaseNotes = release.releaseNotes)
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
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.orange.text,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    CalmLtrText(
                        text = stringResource(
                            R.string.calm_home_reboot_progress,
                            status.rebootElapsedSeconds,
                            status.rebootExpectedSeconds
                        ),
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
                    lineHeight = 15.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 1. Hero: router 3D + status + quota
        CalmStaggeredEntrance(index = 0) {
            HomeHeroCard(
                status = status,
                statusLabel = statusLabel,
                title = heroTitle,
                subtitle = heroSub,
                signalState = signalState,
                signalColor = signalColor,
                isOffline = isOffline,
                isRtl = isRtl,
                quota = quota,
                leftText = leftText,
                capText = capText,
                usedPct = usedPct,
                onOpenQuota = {
                    haptics.tap()
                    onOpenQuotaHub()
                },
                onTapRouter = {
                    haptics.tap()
                    if (status.isReconnectingAfterReboot) onOpenRebootScreen() else onOpenNetwork()
                }
            )
        }

        // 2. Health + Devices bento row
        CalmStaggeredEntrance(index = 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .heightIn(min = 148.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HomeHealthCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    hasAudit = hasAudit,
                    score = healthScore,
                    issuesCount = issuesCount,
                    onClick = {
                        haptics.tap()
                        onOpenProtection()
                    }
                )
                HomeDevicesCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onlineCount = onlineCount,
                    newCount = newCount,
                    devices = devices,
                    onClick = {
                        haptics.tap()
                        onOpenDevices()
                    }
                )
            }
        }

        // 3. Unified speed bar with inline speed test
        CalmStaggeredEntrance(index = 2) {
            HomeSpeedBar(
                bandwidth = bandwidth,
                isSpeedTesting = isSpeedTesting,
                onRunSpeedTest = {
                    haptics.confirm()
                    onRunSpeedTest()
                }
            )
        }

        // 4. Quick actions
        CalmStaggeredEntrance(index = 3) {
            HomeQuickActionsCard(
                activeMoodName = stringResource(activeMood.nameRes),
                familyShieldEnabled = adultShield.isEnabled,
                onPause = {
                    haptics.tap()
                    showPauseSheet = true
                },
                onToggleFamilyShield = {
                    val next = !adultShield.isEnabled
                    haptics.toggle(next)
                    onToggleFamilyShield(next)
                },
                onGuest = {
                    haptics.tap()
                    onOpenGuestWifi()
                },
                onMoods = {
                    haptics.tap()
                    showMoodSheet = true
                },
                onReboot = {
                    haptics.tap()
                    showRebootConfirm = true
                }
            )
        }

        Spacer(modifier = Modifier.height(100.dp))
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

    // Moods bottom sheet
    if (showMoodSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMoodSheet = false },
            sheetState = sheetState,
            containerColor = p.card,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.calm_home_moods_sheet_title),
                    fontSize = 18.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Black,
                    color = p.text
                )
                Text(
                    text = stringResource(R.string.calm_home_moods_sheet_sub),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = p.muted
                )
                Spacer(modifier = Modifier.height(2.dp))
                moodSpecs.forEach { spec ->
                    val tone = p.toneFor(spec.colorKind)
                    val selected = smartMode.activeMode == spec.type
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) tone.soft else p.cardSoft)
                            .border(
                                1.dp,
                                if (selected) tone.border else p.border,
                                RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                haptics.confirm()
                                onSelectSmartMode(spec.type)
                                showMoodSheet = false
                                if (spec.type == SmartModeType.GAME &&
                                    devices.none { it.isGamingConsole && it.isOnline && !it.isBlocked }
                                ) {
                                    showConsolePicker = true
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = spec.icon,
                            tone = tone,
                            size = 42.dp,
                            corner = 14.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(spec.nameRes),
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(
                                text = stringResource(spec.descRes),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = p.muted
                            )
                        }
                        if (selected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Lucide.Check,
                                contentDescription = null,
                                tint = tone.text,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
                TextButton(
                    onClick = {
                        haptics.tap()
                        showMoodSheet = false
                        onOpenMoods()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.mood_done),
                        fontWeight = FontWeight.Bold,
                        color = p.sageText
                    )
                }
            }
        }
    }

    // Pause devices & groups bottom sheet (compact, styled like Moods sheet)
    if (showPauseSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val allGroups = remember(devices, savedGroups, pausedGroups) {
            (savedGroups +
                pausedGroups.keys +
                devices.mapNotNull { it.parentalGroup?.trim()?.takeIf { g -> g.isNotBlank() } })
                .distinct()
        }
        val sortedDevices = remember(devices) {
            devices.sortedWith(
                compareByDescending<ClientDevice> { it.isBlocked }
                    .thenByDescending { it.isOnline }
                    .thenBy { it.displayLabel.lowercase() }
            )
        }
        ModalBottomSheet(
            onDismissRequest = { showPauseSheet = false },
            sheetState = sheetState,
            containerColor = p.card,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.calm_home_pause_sheet_title),
                    fontSize = 18.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Black,
                    color = p.text
                )
                Text(
                    text = stringResource(R.string.calm_home_pause_sheet_sub),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = p.muted
                )

                if (allGroups.isEmpty() && sortedDevices.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(p.cardSoft)
                            .border(1.dp, p.border, RoundedCornerShape(18.dp))
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.calm_home_pause_empty),
                            fontSize = 13.sp,
                            color = p.muted,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    if (allGroups.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.calm_home_pause_groups_label),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.muted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        allGroups.forEach { groupName ->
                            val members = devices.filter { it.parentalGroup.equals(groupName, ignoreCase = true) }
                            val isPaused = pausedGroups.containsKey(groupName) ||
                                (members.isNotEmpty() && members.all { it.isBlocked })
                            val countText = stringResource(R.string.calm_home_pause_group_count, members.size)
                            val subText = if (isPaused) {
                                "$countText • ${stringResource(R.string.mood_device_paused)}"
                            } else {
                                countText
                            }
                            CompactPauseRow(
                                icon = Lucide.Users,
                                iconTone = if (isPaused) p.orange else p.purple,
                                title = groupName,
                                subtitle = subText,
                                isPaused = isPaused,
                                onTogglePause = {
                                    haptics.confirm()
                                    if (isPaused) onResumeGroup(groupName) else onPauseGroup(groupName)
                                }
                            )
                        }
                    }

                    if (sortedDevices.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.calm_home_pause_devices_label),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.muted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        sortedDevices.forEach { dev ->
                            val statusText = stringResource(
                                when {
                                    dev.isBlocked -> R.string.mood_device_paused
                                    dev.isOnline -> R.string.mood_device_online
                                    else -> R.string.mood_device_offline
                                }
                            )
                            val subText = if (dev.ip.isNotBlank()) "$statusText • ${ltrIsolate(dev.ip)}" else statusText
                            CompactPauseRow(
                                icon = resolveDeviceIcon(dev),
                                iconTone = when {
                                    dev.isBlocked -> p.orange
                                    dev.isOnline -> p.blue
                                    else -> p.sand
                                },
                                title = NotificationHelper.stripDuplicateIpSuffix(dev.displayLabel, dev.ip),
                                subtitle = subText,
                                isPaused = dev.isBlocked,
                                onTogglePause = {
                                    haptics.confirm()
                                    if (dev.isBlocked) onResumeDevice(dev.mac) else onPauseDevice(dev.mac)
                                }
                            )
                        }
                    }
                }

                TextButton(
                    onClick = {
                        haptics.tap()
                        showPauseSheet = false
                        onOpenDevices()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.calm_home_pause_manage_all),
                        fontWeight = FontWeight.Bold,
                        color = p.sageText
                    )
                }
            }
        }
    }

    // Console picker dialog for Game mood
    if (showConsolePicker) {
        val sortedDevices = remember(devices) {
            devices.sortedWith(
                compareByDescending<ClientDevice> { it.isOnline }
                    .thenBy { it.displayLabel.lowercase() }
            )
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
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(p.border)
                            )
                        }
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
                                    text = NotificationHelper.stripDuplicateIpSuffix(dev.displayIpLabel(), dev.ip),
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                CalmLtrText(
                                    text = "${dev.ip} • ${dev.band}",
                                    style = TextStyle(fontSize = 11.sp),
                                    color = p.muted,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    when {
                                        dev.isBlocked -> R.string.mood_device_paused
                                        dev.isOnline -> R.string.mood_device_online
                                        else -> R.string.mood_device_offline
                                    }
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (dev.isBlocked) p.orange.text else if (dev.isOnline) p.sageText else p.muted
                            )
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
}

private fun ClientDevice.displayIpLabel(): String = displayLabel

private enum class RouterSignalVisualState {
    CONNECTED_LOCAL,
    CONNECTED_REMOTE,
    ATTENTION,
    REBOOTING,
    OFFLINE
}

private fun routerSignalColor(state: RouterSignalVisualState, accent: Color): Color = when (state) {
    RouterSignalVisualState.CONNECTED_LOCAL -> lerp(accent, Color.White, 0.60f)
    RouterSignalVisualState.CONNECTED_REMOTE -> Color(0xFF9DD7FF)
    RouterSignalVisualState.ATTENTION -> Color(0xFFFFCE8A)
    RouterSignalVisualState.REBOOTING -> Color(0xFF9DD7FF)
    RouterSignalVisualState.OFFLINE -> Color(0xFFFFA08C)
}

@Composable
private fun HomeHeroCard(
    status: NetworkStatusSummary,
    statusLabel: String,
    title: String,
    subtitle: String,
    signalState: RouterSignalVisualState,
    signalColor: Color,
    isOffline: Boolean,
    isRtl: Boolean,
    quota: QuotaState,
    leftText: String,
    capText: String,
    usedPct: Int,
    onOpenQuota: () -> Unit,
    onTapRouter: () -> Unit
) {
    val p = calm()
    val shape = RoundedCornerShape(30.dp)
    val quotaInteraction = remember { MutableInteractionSource() }
    val routerInteraction = remember { MutableInteractionSource() }
    val availability = remember(status, isOffline) { (if (isOffline) 0 else 1).toFloat() }
    val availabilityValue by animateFloatAsState(availability, tween(300), label = "offlineFade")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp)
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = p.heroEnd.copy(alpha = 0.36f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                ),
                shape = shape
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stageX = if (isRtl) size.width * 0.20f else size.width * 0.82f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        signalColor.copy(alpha = if (isOffline) 0.22f else 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(stageX, size.height * 0.46f),
                    radius = size.width * 0.42f
                ),
                radius = size.width * 0.42f,
                center = Offset(stageX, size.height * 0.46f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = size.width * 0.26f,
                center = Offset(size.width * 0.05f, size.height * 0.02f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(start = 16.dp, end = 132.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalmStatusPill(
                text = statusLabel,
                danger = isOffline,
                glowColor = if (isOffline) null else signalColor
            )
            Text(
                text = title,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Text(
                text = if (status.routerModel.isNotBlank()) "${ltrIsolate(status.routerModel)} • $subtitle" else subtitle,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.78f)
            )
            Spacer(modifier = Modifier.weight(1f))
            if (isOffline) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.calm_home_last_connected),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.76f)
                    )
                    Text(
                        text = stringResource(R.string.calm_home_last_connected_ago),
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmPressScale(quotaInteraction, targetScale = 0.98f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.13f))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = quotaInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = onOpenQuota
                        )
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.calm_home_quota_label),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.76f)
                        )
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.calm_home_quota_remaining),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                color = Color.White.copy(alpha = 0.76f)
                            )
                            Text(
                                text = ltrIsolate(stringResource(R.string.calm_home_quota_gb, leftText)),
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        if (quota.usagePercent > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(quota.usagePercent.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.White.copy(alpha = 0.94f), p.heroRingSafe)
                                        )
                                    )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.calm_home_quota_used, usedPct),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                        Text(
                            text = stringResource(R.string.calm_home_quota_of, capText),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    }
                }
            }
        }

        // Router 3D visual with ring, LED and Wi-Fi arcs (red when offline)
        HeroRouter3DVisual(
            signalState = signalState,
            signalColor = signalColor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .graphicsLayer { alpha = availabilityValue }
                .clickable(
                    interactionSource = routerInteraction,
                    indication = null,
                    onClick = onTapRouter
                )
        )
    }
}

@Composable
private fun HomeHealthCard(
    modifier: Modifier = Modifier,
    hasAudit: Boolean,
    score: Int,
    issuesCount: Int,
    onClick: () -> Unit
) {
    val p = calm()
    val tone = when {
        !hasAudit -> p.green
        score >= 85 && issuesCount == 0 -> p.green
        score >= 60 -> p.orange
        else -> p.danger
    }
    val statusText = when {
        !hasAudit -> stringResource(R.string.calm_home_health_unscanned)
        score >= 85 -> stringResource(R.string.calm_home_health_excellent)
        score >= 60 -> stringResource(R.string.calm_home_health_good)
        else -> stringResource(R.string.calm_home_health_weak)
    }
    val subText = when {
        !hasAudit -> stringResource(R.string.calm_home_health_unscanned)
        issuesCount == 0 -> stringResource(R.string.calm_home_health_all_good)
        else -> stringResource(R.string.calm_home_health_issues, issuesCount)
    }
    CalmCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tone.soft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.ShieldCheck,
                    contentDescription = null,
                    tint = tone.text,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = stringResource(R.string.calm_home_health_title),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeScoreRing(
                score = if (hasAudit) score else 0,
                showDash = !hasAudit,
                ringColor = tone.text,
                trackColor = tone.soft
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusText,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subText,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = p.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(CircleShape)
                .background(tone.soft)
                .border(1.dp, tone.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.calm_home_full_scan),
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                color = tone.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeScoreRing(
    score: Int,
    showDash: Boolean,
    ringColor: Color? = null,
    trackColor: Color? = null
) {
    val p = calm()
    val resolvedRing = ringColor ?: p.sageDeep
    val resolvedTrack = trackColor ?: p.sageSoft
    val sweep by animateFloatAsState(
        targetValue = if (showDash) 0f else (score.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = spring(stiffness = 140f, dampingRatio = 0.8f),
        label = "homeScoreSweep"
    )
    Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 4.5.dp.toPx()
            val inset = stroke / 2f + 1.5.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            drawArc(
                color = resolvedTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            if (!showDash) {
                drawArc(
                    color = resolvedRing,
                    startAngle = -90f,
                    sweepAngle = sweep.coerceAtLeast(4f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        CalmLtrText(
            text = if (showDash) "--" else score.toString(),
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black),
            color = p.text,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HomeDevicesCard(
    modifier: Modifier = Modifier,
    onlineCount: Int,
    newCount: Int,
    devices: List<ClientDevice>,
    onClick: () -> Unit
) {
    val p = calm()
    val onlineDevices = remember(devices) {
        devices.filter { it.isOnline }
    }
    val previewDevices = remember(onlineDevices) {
        onlineDevices.take(4)
    }
    CalmCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.blue.soft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.MonitorSmartphone,
                    contentDescription = null,
                    tint = p.blue.text,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = stringResource(R.string.calm_home_devices_title),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(p.blue.soft)
                    .border(1.5.dp, p.blue.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CalmLtrText(
                    text = onlineCount.toString(),
                    style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Black),
                    color = p.blue.text,
                    textAlign = TextAlign.Center
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calm_home_devices_online_now),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = p.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (newCount > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.calm_home_devices_new_badge, newCount),
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.orange.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.orange.soft)
                            .border(1.dp, p.orange.border, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((-6).dp)
        ) {
            previewDevices.forEach { dev ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(p.blue.soft)
                        .border(1.5.dp, p.card, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = resolveDeviceIcon(dev),
                        contentDescription = dev.displayLabel,
                        tint = p.blue.text,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(p.cardSoft)
                    .border(1.5.dp, p.blue.border, CircleShape)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.Ellipsis,
                    contentDescription = stringResource(R.string.calm_home_devices_title),
                    tint = p.blue.text,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeSpeedBar(
    bandwidth: BandwidthSnapshot,
    isSpeedTesting: Boolean,
    onRunSpeedTest: () -> Unit
) {
    val p = calm()
    val dlAnim by animateFloatAsState(
        targetValue = bandwidth.downloadMbps.toFloat(),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "homeDlAnim"
    )
    val ulAnim by animateFloatAsState(
        targetValue = bandwidth.uploadMbps.toFloat(),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "homeUlAnim"
    )
    val pingAnim by animateFloatAsState(
        targetValue = bandwidth.pingMs.toFloat(),
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "homePingAnim"
    )
    val pulse by rememberInfiniteTransition(label = "speedTestPulse").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "speedTestPulseAlpha"
    )
    val dlText = if (bandwidth.downloadMbps > 0.0) String.format(Locale.US, "%.0f", dlAnim) else "--"
    val ulText = if (bandwidth.uploadMbps > 0.0) String.format(Locale.US, "%.0f", ulAnim) else "--"
    val pgText = if (bandwidth.pingMs > 0) pingAnim.roundToInt().toString() else "--"

    CalmCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SpeedMetric(
                icon = Lucide.Download,
                tone = p.green,
                value = dlText,
                unit = "Mbps",
                label = stringResource(R.string.home_metric_download),
                modifier = Modifier.weight(1f)
            )
            SpeedMetric(
                icon = Lucide.Upload,
                tone = p.blue,
                value = ulText,
                unit = "Mbps",
                label = stringResource(R.string.home_metric_upload),
                modifier = Modifier.weight(1f)
            )
            SpeedMetric(
                icon = Lucide.Activity,
                tone = p.purple,
                value = pgText,
                unit = "ms",
                label = stringResource(R.string.home_metric_ping),
                modifier = Modifier.weight(1f)
            )
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 62.dp, minHeight = 48.dp)
                    .calmPressScale(interaction, enabled = !isSpeedTesting, targetScale = 0.94f)
                    .clip(RoundedCornerShape(15.dp))
                    .background(p.sageDeep)
                    .clickable(
                        enabled = !isSpeedTesting,
                        interactionSource = interaction,
                        indication = androidx.compose.material3.ripple(color = Color.White),
                        onClick = onRunSpeedTest
                    )
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isSpeedTesting) Lucide.Activity else Lucide.Gauge,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (isSpeedTesting) pulse else 1f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        if (isSpeedTesting) R.string.calm_home_testing else R.string.calm_home_speed_test
                    ),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SpeedMetric(
    icon: ImageVector,
    tone: CalmTone,
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(tone.soft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tone.text,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            CalmLtrText(
                text = value,
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Black),
                color = p.text
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = unit,
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.muted,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = p.muted
        )
    }
}

@Composable
private fun HomeQuickActionsCard(
    activeMoodName: String,
    familyShieldEnabled: Boolean,
    onPause: () -> Unit,
    onToggleFamilyShield: () -> Unit,
    onGuest: () -> Unit,
    onMoods: () -> Unit,
    onReboot: () -> Unit
) {
    val p = calm()
    val familyLabel = stringResource(R.string.calm_home_family_protection).replace("\n", " ")
    CalmCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
        // Primary control row: Pause • Family Shield • Guest Wi-Fi
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickActionTile(
                icon = Lucide.Ban,
                tone = p.danger,
                label = stringResource(R.string.calm_home_pause),
                onClick = onPause,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            QuickActionTile(
                icon = if (familyShieldEnabled) Lucide.ShieldCheck else Lucide.Shield,
                tone = if (familyShieldEnabled) p.green else p.purple,
                label = familyLabel,
                sublabel = stringResource(
                    if (familyShieldEnabled) R.string.calm_home_family_on
                    else R.string.calm_home_family_off
                ),
                isLit = familyShieldEnabled,
                onClick = onToggleFamilyShield,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            QuickActionTile(
                icon = Lucide.Wifi,
                tone = p.blue,
                label = stringResource(R.string.calm_home_guest),
                onClick = onGuest,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Secondary sleek horizontal pill row: Moods • Reboot
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickActionPill(
                icon = moodSpecFor(SmartModeType.NORMAL).icon,
                tone = p.purple,
                label = stringResource(R.string.calm_home_moods),
                badgeText = activeMoodName,
                onClick = onMoods,
                modifier = Modifier.weight(1.25f)
            )
            QuickActionPill(
                icon = Lucide.Power,
                tone = p.sand,
                label = stringResource(R.string.calm_home_reboot),
                onClick = onReboot,
                modifier = Modifier.weight(0.9f)
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    tone: CalmTone,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    isLit: Boolean = false
) {
    val p = calm()
    val interaction = remember { MutableInteractionSource() }
    val tileShape = RoundedCornerShape(18.dp)
    val tileTopBg by animateColorAsState(
        targetValue = if (isLit) tone.soft.copy(alpha = 0.95f) else p.cardSoft.copy(alpha = 0.92f),
        animationSpec = tween(260),
        label = "quickActionLitTopBg"
    )
    val tileBottomBg by animateColorAsState(
        targetValue = if (isLit) tone.soft.copy(alpha = 0.55f) else p.cardSoft.copy(alpha = 0.55f),
        animationSpec = tween(260),
        label = "quickActionLitBottomBg"
    )
    val tileBorder by animateColorAsState(
        targetValue = if (isLit) tone.border else p.border.copy(alpha = 0.65f),
        animationSpec = tween(260),
        label = "quickActionLitBorder"
    )
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .calmPressScale(interaction, targetScale = 0.95f)
            .clip(tileShape)
            .background(Brush.verticalGradient(listOf(tileTopBg, tileBottomBg)))
            .border(1.dp, tileBorder, tileShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val iconShape = RoundedCornerShape(14.dp)
        if (isLit) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = iconShape,
                        spotColor = tone.text.copy(alpha = 0.45f),
                        ambientColor = tone.text.copy(alpha = 0.25f)
                    )
                    .clip(iconShape)
                    .background(Brush.linearGradient(listOf(p.sage, p.sageDeep)))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconShape)
                    .background(tone.soft)
                    .border(1.dp, tone.border.copy(alpha = 0.8f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tone.text,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isLit) tone.text else p.text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!sublabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isLit) tone.text.copy(alpha = 0.14f) else p.card.copy(alpha = 0.7f))
                    .border(
                        width = 0.75.dp,
                        color = if (isLit) tone.border else p.border.copy(alpha = 0.6f),
                        shape = CircleShape
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (isLit) tone.text else p.muted.copy(alpha = 0.55f))
                )
                Text(
                    text = sublabel,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isLit) tone.text else p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    tone: CalmTone,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    val p = calm()
    val interaction = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .calmPressScale(interaction, targetScale = 0.96f)
            .clip(pillShape)
            .background(p.cardSoft.copy(alpha = 0.82f))
            .border(1.dp, p.border.copy(alpha = 0.65f), pillShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tone.soft)
                .border(0.75.dp, tone.border.copy(alpha = 0.75f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tone.text,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            color = p.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tone.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tone.soft)
                    .border(0.75.dp, tone.border.copy(alpha = 0.75f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun CompactPauseRow(
    icon: ImageVector,
    iconTone: CalmTone,
    title: String,
    subtitle: String,
    isPaused: Boolean,
    onTogglePause: () -> Unit
) {
    val p = calm()
    val rowShape = RoundedCornerShape(18.dp)
    val actionTone = if (isPaused) p.green else p.danger
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(if (isPaused) p.orange.soft.copy(alpha = 0.55f) else p.cardSoft)
            .border(
                1.dp,
                if (isPaused) p.orange.border else p.border,
                rowShape
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = iconTone,
            size = 40.dp,
            corner = 13.dp,
            iconSize = 19.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = if (isPaused) p.orange.text else p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(actionTone.soft)
                .border(1.dp, actionTone.border, RoundedCornerShape(12.dp))
                .clickable(onClick = onTogglePause)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isPaused) Lucide.Play else Lucide.Pause,
                contentDescription = null,
                tint = actionTone.text,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(
                    if (isPaused) R.string.calm_home_release_action
                    else R.string.calm_home_pause_action
                ),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = actionTone.text
            )
        }
    }
}

/**
 * 3D matte-white router illustration layered with breathing rings, status-matched LED
 * and live Wi-Fi signal arcs. Offline turns the ring, LED and arcs soft red.
 */
@Composable
private fun HeroRouter3DVisual(
    signalState: RouterSignalVisualState,
    signalColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "routerLiveAura")
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "routerRingBreathe"
    )
    val ripplePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "routerRingRipple"
    )
    val rebootScanPhase = if (signalState == RouterSignalVisualState.REBOOTING) ripplePhase * 3f else 3f

    Box(
        modifier = modifier
            .width(128.dp)
            .height(160.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f
            val baseCy = size.height * 0.78f
            val baseRingW = size.width * 0.74f
            val baseRingH = size.height * 0.15f
            val isOffline = signalState == RouterSignalVisualState.OFFLINE

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        signalColor.copy(alpha = (if (isOffline) 0.24f else 0.36f) + breathe * 0.08f),
                        signalColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, size.height * 0.34f),
                    radius = size.width * 0.50f
                ),
                radius = size.width * 0.50f,
                center = Offset(cx, size.height * 0.34f)
            )

            val rippleOffsets = listOf(ripplePhase, (ripplePhase + 0.5f) % 1f)
            rippleOffsets.forEach { phase ->
                val scale = 0.78f + phase * 0.46f
                val fadeIn = (phase / 0.18f).coerceIn(0f, 1f)
                val fadeOut = (1f - phase).coerceIn(0f, 1f)
                val alpha = fadeIn * fadeOut * fadeOut * 0.74f
                if (alpha > 0.01f) {
                    val rw = baseRingW * scale
                    val rh = baseRingH * scale
                    val tl = Offset(cx - rw / 2f, baseCy - rh / 2f)
                    val sz = Size(rw, rh)
                    drawOval(
                        color = signalColor.copy(alpha = alpha * 0.40f),
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = 4.5.dp.toPx())
                    )
                    drawOval(
                        color = lerp(signalColor, Color.White, 0.25f).copy(alpha = alpha),
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            val coreScale = 0.94f + breathe * 0.10f
            val coreW = baseRingW * coreScale
            val coreH = baseRingH * coreScale
            val coreTopLeft = Offset(cx - coreW / 2f, baseCy - coreH / 2f)
            val coreSize = Size(coreW, coreH)
            drawOval(
                color = signalColor.copy(alpha = 0.16f + breathe * 0.08f),
                topLeft = coreTopLeft,
                size = coreSize
            )
            drawOval(
                color = signalColor.copy(alpha = 0.24f + breathe * 0.14f),
                topLeft = Offset(coreTopLeft.x - 1.5.dp.toPx(), coreTopLeft.y - 0.8.dp.toPx()),
                size = Size(coreSize.width + 3.dp.toPx(), coreSize.height + 1.6.dp.toPx()),
                style = Stroke(width = 5.5.dp.toPx())
            )
            drawOval(
                color = signalColor.copy(alpha = 0.82f + breathe * 0.16f),
                topLeft = coreTopLeft,
                size = coreSize,
                style = Stroke(width = 2.dp.toPx())
            )
            drawOval(
                color = Color.White.copy(alpha = 0.38f + breathe * 0.20f),
                topLeft = coreTopLeft,
                size = coreSize,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }

        Image(
            painter = painterResource(id = R.drawable.img_hero_router_3d),
            contentDescription = stringResource(R.string.home_router_visual_cd),
            contentScale = ContentScale.Fit,
            colorFilter = if (signalState == RouterSignalVisualState.OFFLINE) {
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.45f) })
            } else null,
            modifier = Modifier
                .padding(top = 20.dp)
                .width(110.dp)
                .height(92.dp)
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f
            val imgTopPx = 20.dp.toPx()
            val imgHeightPx = 92.dp.toPx()
            val isOffline = signalState == RouterSignalVisualState.OFFLINE
            val isRebooting = signalState == RouterSignalVisualState.REBOOTING

            // Front LED — red when offline
            val ledCy = imgTopPx + imgHeightPx * 0.898f
            val ledW = 7.5.dp.toPx()
            val ledH = 2.1.dp.toPx()
            drawOval(
                color = signalColor.copy(alpha = 0.34f + breathe * 0.26f),
                topLeft = Offset(cx - ledW * 0.85f, ledCy - ledH * 1.3f),
                size = Size(ledW * 1.70f, ledH * 2.6f)
            )
            drawRoundRect(
                color = lerp(signalColor, Color.White, 0.28f + breathe * 0.15f),
                topLeft = Offset(cx - ledW / 2f, ledCy - ledH / 2f),
                size = Size(ledW, ledH),
                cornerRadius = CornerRadius(ledH / 2f, ledH / 2f)
            )

            // Wi-Fi arcs — dim red when offline
            val dotCenter = Offset(cx, imgTopPx + imgHeightPx * 0.42f)
            val arcBase = if (isOffline) Color(0xFFFFC7BA) else signalColor
            val arcCore = if (isOffline) Color(0xFFFFC7BA) else lerp(signalColor, Color.White, 0.28f)
            val dotAlpha = if (isRebooting) 0.95f else (0.88f + breathe * 0.12f)
            drawCircle(
                color = arcBase.copy(alpha = 0.36f * dotAlpha),
                radius = 5.dp.toPx(),
                center = dotCenter
            )
            drawCircle(
                color = arcCore.copy(alpha = dotAlpha),
                radius = 2.5.dp.toPx(),
                center = dotCenter
            )
            val arcRadii = listOf(8.2.dp.toPx(), 14.dp.toPx(), 19.8.dp.toPx())
            arcRadii.forEachIndexed { idx, r ->
                val arcAlpha = when {
                    isOffline -> if (idx == 0) 0.42f else 0.26f
                    isRebooting -> {
                        val dist = kotlin.math.abs(rebootScanPhase - (idx + 0.5f))
                        (1f - (dist * 0.55f)).coerceIn(0.24f, 1f)
                    }
                    else -> (0.86f + breathe * 0.14f)
                }
                val arcTopLeft = Offset(dotCenter.x - r, dotCenter.y - r)
                val arcSize = Size(r * 2f, r * 2f)
                drawArc(
                    color = arcBase.copy(alpha = 0.30f * arcAlpha),
                    startAngle = 228f,
                    sweepAngle = 84f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = arcCore.copy(alpha = arcAlpha),
                    startAngle = 228f,
                    sweepAngle = 84f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

/** Unicode isolate helper so mixed Latin tokens keep clean direction in Arabic. */
private fun ltrIsolate(value: String): String = "\u2066$value\u2069"
