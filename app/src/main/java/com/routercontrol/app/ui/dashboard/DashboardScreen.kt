/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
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
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Wifi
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
import com.routercontrol.app.ui.components.CalmHeroContainer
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
    val trustedCount = devices.count { it.isTrusted }
    val newCount = devices.count { !it.isTrusted && !it.isBlocked }
    val hasAudit = auditReport != null
    val healthScore = auditReport?.healthScore ?: 0
    val issuesCount = auditReport?.recommendations?.count {
        it.severity == AuditSeverity.CRITICAL || it.severity == AuditSeverity.WARNING
    } ?: 0
    val isOffline = status.connectionMode == "OFFLINE"
    val needsAttention = !isOffline && (newCount > 0 || (hasAudit && healthScore < 70))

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
    val ringTint = when {
        !hasAudit -> Color.White.copy(alpha = 0.8f)
        healthScore >= 80 -> p.heroRingSafe
        healthScore >= 55 -> p.heroRingWarn
        else -> p.heroRingDanger
    }

    val downloadValue = if (bandwidth.downloadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.downloadMbps) else "--"
    val uploadValue = if (bandwidth.uploadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.uploadMbps) else "--"
    val pingValue = if (bandwidth.pingMs > 0) bandwidth.pingMs.toString() else "--"

    val leftGb = (quota.monthlyCapGb - quota.consumedGb).coerceAtLeast(0.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
        // 1. Hero Command Card (Quota Bar FIRST + Health + Connected Devices + Speed)
        // =====================================================================
        CalmStaggeredEntrance(index = 0) {
            CalmHeroContainer {
                // Top micro status strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(start = 6.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmPulseDot(
                            color = if (isOffline) p.heroStatusOffline else p.heroStatusOnline,
                            size = 6.5.dp,
                            active = !isOffline
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = when {
                                isOffline -> stringResource(R.string.status_offline)
                                status.connectionMode.startsWith("REMOTE") -> stringResource(R.string.status_remote)
                                else -> stringResource(R.string.status_connected)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    CalmLtrText(
                        text = status.routerModel,
                        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.90f),
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(start = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // FIRST MODULE INSIDE HERO: Monthly Quota Tracker Glass Strip
                HeroQuotaStrip(
                    quota = quota,
                    leftGb = leftGb,
                    isRtl = isRtl,
                    onClick = {
                        haptics.tap()
                        onOpenQuotaHub()
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Network Headline + Health Score Ring
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Lucide.Wifi,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(heroTitleRes),
                                fontSize = 17.5.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = stringResource(heroSubRes),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp, end = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = {
                                haptics.tap()
                                onOpenProtection()
                            })
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CalmScoreRing(
                            score = healthScore,
                            displayText = if (hasAudit) null else "--",
                            label = if (hasAudit) {
                                stringResource(R.string.home_network_health)
                            } else {
                                stringResource(R.string.home_tap_to_scan)
                            },
                            size = 80.dp,
                            ringColor = ringTint,
                            ringEndColor = Color.White.copy(alpha = 0.72f),
                            trackColor = Color.White.copy(alpha = 0.22f),
                            innerFillColor = Color.White.copy(alpha = 0.12f),
                            numberColor = Color.White,
                            labelColor = Color.White.copy(alpha = 0.92f),
                            strokeWidth = 6.dp,
                            numberSize = 22,
                            labelSize = 11,
                            showDenominator = hasAudit
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // CONNECTED DEVICES MODULE INSIDE HERO
                HeroConnectedDevicesStrip(
                    onlineCount = onlineCount,
                    trustedCount = trustedCount,
                    newCount = newCount,
                    isRtl = isRtl,
                    onClick = {
                        haptics.tap()
                        onOpenDevices()
                    }
                )

                Spacer(modifier = Modifier.height(11.dp))

                // Speed Metrics 3-up
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    HeroMetric(
                        icon = Lucide.Download,
                        label = stringResource(R.string.home_metric_download),
                        value = downloadValue,
                        unit = stringResource(R.string.unit_mbps),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    HeroMetric(
                        icon = Lucide.Upload,
                        label = stringResource(R.string.home_metric_upload),
                        value = uploadValue,
                        unit = stringResource(R.string.unit_mbps),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    HeroMetric(
                        icon = Lucide.Activity,
                        label = stringResource(R.string.home_metric_ping),
                        value = pingValue,
                        unit = stringResource(R.string.unit_ms),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }

                Spacer(modifier = Modifier.height(11.dp))

                val speedBtnInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmPressScale(speedBtnInteraction, enabled = !isSpeedTesting, targetScale = 0.97f)
                        .defaultMinSize(minHeight = 46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                        .clickable(
                            enabled = !isSpeedTesting,
                            interactionSource = speedBtnInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = {
                                haptics.confirm()
                                onRunSpeedTest()
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isSpeedTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Lucide.Gauge,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSpeedTesting) stringResource(R.string.testing_speed)
                        else stringResource(R.string.run_speed_test),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AnimatedVisibility(visible = isSpeedTesting) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.22f)
                    )
                }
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

/**
 * First module inside the Hero Command Card:
 * Frosted glass monthly quota tracker with animated semantic progress fill.
 */
@Composable
private fun HeroQuotaStrip(
    quota: QuotaState,
    leftGb: Double,
    isRtl: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    val shape = RoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .calmPressScale(interactionSource, targetScale = 0.98f)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.15f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Lucide.ChartPie,
                        contentDescription = null,
                        tint = barColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = planTitle,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmLtrText(
                    text = "${(clampedProgress * 100).toInt()}%",
                    style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold),
                    color = barColor
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Luminous frosted progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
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
                                    Color.White.copy(alpha = 0.92f),
                                    barColor
                                )
                            )
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    R.string.home_quota_sub,
                    String.format(Locale.US, "%.0f", leftGb),
                    quota.daysUntilRenewal
                ),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            CalmLtrText(
                text = "${String.format(Locale.US, "%.0f", quota.consumedGb)} / ${String.format(Locale.US, "%.0f", quota.monthlyCapGb)} GB",
                style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

/**
 * Integrated Connected Devices interactive frosted glass bar inside the Hero Command Card.
 */
@Composable
private fun HeroConnectedDevicesStrip(
    onlineCount: Int,
    trustedCount: Int,
    newCount: Int,
    isRtl: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    val shape = RoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .calmPressScale(interactionSource, targetScale = 0.98f)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.15f))
            .border(
                width = 1.dp,
                color = if (newCount > 0) p.heroRingWarn.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Lucide.MonitorSmartphone,
                contentDescription = null,
                tint = if (newCount > 0) p.heroRingWarn else Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_devices_connected, onlineCount),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (newCount > 0) {
                    stringResource(R.string.home_devices_summary_new, trustedCount, newCount)
                } else {
                    stringResource(R.string.home_devices_summary_ok, trustedCount)
                },
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (newCount > 0) {
            Spacer(modifier = Modifier.width(6.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(p.heroRingWarn.copy(alpha = 0.25f))
                    .border(1.dp, p.heroRingWarn.copy(alpha = 0.65f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmPulseDot(color = p.heroRingWarn, size = 5.5.dp, active = true)
                Spacer(modifier = Modifier.width(3.dp))
                CalmLtrText(
                    text = "+$newCount",
                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
                    color = p.heroRingWarn
                )
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.78f),
            modifier = Modifier.size(16.dp)
        )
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
private fun HeroMetric(
    icon: ImageVector,
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        LtrRow(
            modifier = Modifier.padding(top = 3.dp)
        ) {
            Text(
                text = value,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.alignByBaseline()
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = unit,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alignByBaseline()
            )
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
    val shape = RoundedCornerShape(22.dp)
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) tone.border else p.border,
        animationSpec = CalmMotion.colorTween,
        label = "compactQuickActionBorder"
    )
    val bg = if (highlighted) {
        Brush.verticalGradient(listOf(p.card, tone.soft))
    } else {
        Brush.verticalGradient(listOf(p.card, p.card))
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
