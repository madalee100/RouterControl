/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.X
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.ui.components.CalmAnimatedUpdateBar
import com.routercontrol.app.ui.components.CalmCard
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
import com.routercontrol.app.ui.components.LtrRow
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import com.routercontrol.app.ui.components.calmSwitchColors
import com.routercontrol.app.ui.moods.moodSpecFor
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
    onOpenMore: () -> Unit = {},
    onOpenTimeline: () -> Unit = {},
    onToggleFamilyShield: (Boolean) -> Unit = {}
) {
    val p = calm()
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var showRebootConfirm by remember { mutableStateOf(false) }

    val onlineCount = devices.count { it.isOnline && !it.isBlocked }
    val trustedCount = devices.count { it.isTrusted }
    val newCount = devices.count { !it.isTrusted }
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

    val activeSpec = moodSpecFor(smartMode.activeMode)
    val activeTone = p.toneFor(activeSpec.colorKind)
    val moodName = stringResource(activeSpec.nameRes)

    val downloadValue = if (bandwidth.downloadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.downloadMbps) else "--"
    val uploadValue = if (bandwidth.uploadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.uploadMbps) else "--"
    val pingValue = if (bandwidth.pingMs > 0) bandwidth.pingMs.toString() else "--"

    val leftGb = (quota.monthlyCapGb - quota.consumedGb).coerceAtLeast(0.0)
    val recentEvents = remember(timeline) { timeline.sortedByDescending { it.timestampMillis }.take(2) }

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
                        IconButton(onClick = onDismissUpdate, modifier = Modifier.size(48.dp)) {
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
                onClick = onOpenRebootScreen,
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
                        color = p.orange.text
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

        // 1. Hero Status Banner
        CalmStaggeredEntrance(index = 0) {
            CalmHeroContainer {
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
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(Color.White.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Lucide.Wifi,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(heroTitleRes),
                                fontSize = 18.5.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = stringResource(heroSubRes),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp, end = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onOpenProtection)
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
                            size = 84.dp,
                            ringColor = ringTint,
                            ringEndColor = Color.White.copy(alpha = 0.72f),
                            trackColor = Color.White.copy(alpha = 0.22f),
                            innerFillColor = Color.White.copy(alpha = 0.12f),
                            numberColor = Color.White,
                            labelColor = Color.White.copy(alpha = 0.92f),
                            strokeWidth = 6.5.dp,
                            numberSize = 23,
                            labelSize = 11,
                            showDenominator = hasAudit
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    HeroMetric(
                        icon = Lucide.Download,
                        label = stringResource(R.string.home_metric_download),
                        value = downloadValue,
                        unit = stringResource(R.string.unit_mbps),
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetric(
                        icon = Lucide.Upload,
                        label = stringResource(R.string.home_metric_upload),
                        value = uploadValue,
                        unit = stringResource(R.string.unit_mbps),
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetric(
                        icon = Lucide.Activity,
                        label = stringResource(R.string.home_metric_ping),
                        value = pingValue,
                        unit = stringResource(R.string.unit_ms),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                val speedBtnInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmPressScale(speedBtnInteraction, enabled = !isSpeedTesting, targetScale = 0.97f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                        .clickable(
                            enabled = !isSpeedTesting,
                            interactionSource = speedBtnInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = onRunSpeedTest
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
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
                        maxLines = 1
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

        // 2. Four Equal-Size Quick Actions
        CalmStaggeredEntrance(index = 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Lucide.Ban,
                    tone = p.green,
                    title = stringResource(R.string.home_action_pause_device),
                    subtitle = stringResource(R.string.home_action_pause_sub),
                    onClick = onOpenDevices
                )
                QuickActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Lucide.Wifi,
                    tone = p.blue,
                    title = stringResource(R.string.home_action_guest),
                    subtitle = if (guestWifi.isEnabled) stringResource(R.string.home_action_guest_on)
                    else stringResource(R.string.home_action_guest_off),
                    onClick = onOpenGuestWifi,
                    highlighted = guestWifi.isEnabled
                )
                QuickActionTile(
                    modifier = Modifier.weight(1f),
                    icon = activeSpec.icon,
                    tone = activeTone,
                    title = stringResource(R.string.home_action_moods),
                    subtitle = moodName,
                    onClick = onOpenMoods,
                    highlighted = smartMode.activeMode != SmartModeType.NORMAL
                )
                QuickActionTile(
                    modifier = Modifier.weight(1f),
                    icon = Lucide.Power,
                    tone = p.sand,
                    title = stringResource(R.string.home_action_restart),
                    subtitle = stringResource(R.string.home_action_restart_sub),
                    onClick = { showRebootConfirm = true }
                )
            }
        }

        // 3. Connected Devices Summary Row
        CalmStaggeredEntrance(index = 2) {
            QuickHomeRow(
                icon = Lucide.MonitorSmartphone,
                tone = if (newCount > 0) p.orange else p.green,
                title = stringResource(R.string.home_devices_connected, onlineCount),
                subtitle = if (newCount > 0) {
                    stringResource(R.string.home_devices_summary_new, trustedCount, newCount)
                } else {
                    stringResource(R.string.home_devices_summary_ok, trustedCount)
                },
                onClick = onOpenDevices,
                highlighted = newCount > 0
            )
        }

        // 4. Quick Controls Row: Family Shield + Security Check (no duplicate Guest Wi-Fi card!)
        CalmStaggeredEntrance(index = 3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CalmCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProtection,
                    borderColor = if (adultShield.isEnabled) p.green.border else p.border,
                    contentPadding = PaddingValues(13.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = Lucide.Shield,
                            tone = p.green,
                            size = 36.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Switch(
                            checked = adultShield.isEnabled,
                            onCheckedChange = onToggleFamilyShield,
                            colors = calmSwitchColors()
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_card_family_shield),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            if (adultShield.isEnabled) R.string.home_card_active else R.string.home_card_off
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (adultShield.isEnabled) p.sageText else p.muted
                    )
                }

                val auditTone = when {
                    !hasAudit -> p.blue
                    issuesCount > 0 -> p.orange
                    else -> p.green
                }
                CalmCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProtection,
                    borderColor = if (issuesCount > 0) p.orange.border else p.border,
                    contentPadding = PaddingValues(13.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = Lucide.ShieldCheck,
                            tone = auditTone,
                            size = 36.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        CalmPill(
                            text = when {
                                !hasAudit -> stringResource(R.string.protection_badge_unscanned)
                                issuesCount > 0 -> stringResource(R.string.home_card_issues_count, issuesCount)
                                else -> stringResource(R.string.protection_ok)
                            },
                            tone = auditTone
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.home_card_security_check),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            !hasAudit -> stringResource(R.string.home_card_security_tap_scan)
                            issuesCount > 0 -> stringResource(R.string.home_card_security_tap_fix)
                            else -> stringResource(R.string.home_card_security_all_good)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = auditTone.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 5. Monthly Quota Snapshot Card
        CalmStaggeredEntrance(index = 4) {
            CalmCard(
                onClick = onOpenMore,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.ChartPie,
                            tone = if (quota.usagePercent >= 0.85f) p.orange else p.green,
                            size = 36.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.more_plan_title),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(
                                text = stringResource(
                                    R.string.home_quota_sub,
                                    String.format(Locale.US, "%.0f", leftGb),
                                    quota.daysUntilRenewal
                                ),
                                fontSize = 11.sp,
                                color = p.muted
                            )
                        }
                    }
                    CalmLtrText(
                        text = "${(quota.usagePercent * 100).toInt()}%",
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                        color = if (quota.usagePercent >= 0.85f) p.orange.text else p.sageText
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                CalmProgressBar(progress = quota.usagePercent, height = 7.dp)
            }
        }

        // 6. Contextual Smart Tip Card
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
                newCount > 0 -> {
                    tipIcon = Lucide.Lightbulb
                    tipTone = p.orange
                    tipTitle = stringResource(R.string.home_tip_new_dev_title, newCount)
                    tipBody = stringResource(R.string.home_tip_new_dev_body)
                    tipAction = onOpenDevices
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
                onClick = tipAction,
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
                    val isRtlTip = LocalLayoutDirection.current == LayoutDirection.Rtl
                    Icon(
                        imageVector = if (isRtlTip) Lucide.ChevronLeft else Lucide.ChevronRight,
                        contentDescription = null,
                        tint = p.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 7. Recent Activity Preview
        if (recentEvents.isNotEmpty()) {
            CalmStaggeredEntrance(index = 6) {
                CalmCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CalmIconBox(
                                icon = Lucide.History,
                                tone = p.sand,
                                size = 32.dp,
                                corner = 10.dp,
                                iconSize = 16.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.home_recent_activity),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_see_all),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onOpenTimeline)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    recentEvents.forEachIndexed { idx, ev ->
                        if (idx > 0) HorizontalDivider(color = p.border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val dotCol = when (ev.severity) {
                                AuditSeverity.CRITICAL -> p.danger.text
                                AuditSeverity.WARNING -> p.orange.text
                                AuditSeverity.PASS -> p.sage
                                else -> p.blue.text
                            }
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotCol)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isArabic) ev.titleAr else ev.titleEn,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = p.card,
            title = { Text(stringResource(R.string.reboot_confirm_title)) },
            text = { Text(stringResource(R.string.reboot_confirm_msg)) },
            confirmButton = {
                TextButton(onClick = {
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
            .padding(horizontal = 9.dp, vertical = 9.dp)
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
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        LtrRow(
            modifier = Modifier.padding(top = 3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = unit,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickActionTile(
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
        label = "quickActionBorder"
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
            .defaultMinSize(minHeight = 112.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 5.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 40.dp,
            corner = 14.dp,
            iconSize = 20.dp
        )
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
        Text(
            text = subtitle,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) tone.text else p.muted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickHomeRow(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    val p = calm()
    val shape = RoundedCornerShape(22.dp)
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) tone.border else p.border,
        animationSpec = CalmMotion.colorTween,
        label = "quickRowBorder"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .calmPressScale(interactionSource, targetScale = 0.98f)
            .defaultMinSize(minHeight = 64.dp)
            .clip(shape)
            .background(p.card)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 42.dp,
            corner = 14.dp,
            iconSize = 20.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        val isRtlRow = LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            imageVector = if (isRtlRow) Lucide.ChevronLeft else Lucide.ChevronRight,
            contentDescription = null,
            tint = p.faint,
            modifier = Modifier.size(20.dp)
        )
    }
}
