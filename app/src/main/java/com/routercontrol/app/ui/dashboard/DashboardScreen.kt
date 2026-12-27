/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmHeroContainer
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmScoreRing
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.LtrRow
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.moods.consoleNameFor
import com.routercontrol.app.ui.moods.moodPingMs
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
    availableUpdate: GitHubReleaseInfo?,
    updateDownloadProgress: Float,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onRunSpeedTest: () -> Unit,
    onRebootRouter: () -> Unit,
    onOpenRebootScreen: () -> Unit = {},
    onOpenDevices: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenProtection: () -> Unit = {},
    onOpenMoods: () -> Unit
) {
    val p = calm()
    var showRebootConfirm by remember { mutableStateOf(false) }

    val onlineCount = devices.count { it.isOnline && !it.isBlocked }
    val trustedCount = devices.count { it.isTrusted }
    val newCount = devices.count { !it.isTrusted }
    val healthScore = auditReport?.healthScore ?: 85
    val isOffline = status.connectionMode == "OFFLINE"
    val needsAttention = !isOffline && (newCount > 0 || healthScore < 70)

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

    val activeSpec = moodSpecFor(smartMode.activeMode)
    val activeTone = p.toneFor(activeSpec.colorKind)
    val activePing = moodPingMs(smartMode)
    val consoleName = consoleNameFor(smartMode, devices)
    val moodName = stringResource(activeSpec.nameRes)
    val moodActiveLabel = if (smartMode.activeMode == SmartModeType.GAME && !consoleName.isNullOrBlank()) {
        stringResource(R.string.mood_active_template, consoleName)
    } else {
        stringResource(R.string.mood_active_template, moodName)
    }
    val moodRowSubtitle = if (smartMode.activeMode != SmartModeType.NORMAL && !consoleName.isNullOrBlank()) {
        stringResource(R.string.home_console_ping, consoleName, activePing)
    } else {
        stringResource(R.string.mood_ping_pill, activePing)
    }

    val downloadValue = if (bandwidth.downloadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.downloadMbps) else "--"
    val uploadValue = if (bandwidth.uploadMbps > 0.0) String.format(Locale.US, "%.1f", bandwidth.uploadMbps) else "--"
    val pingValue = if (bandwidth.pingMs > 0) bandwidth.pingMs.toString() else "--"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Optional router-auth note (only when credentials/driver need attention)
        if (!status.isRouterAuthenticated && status.routerAuthMessage.isNotBlank()) {
            CalmCard(borderColor = p.orange.border, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Text(
                    text = stringResource(R.string.home_auth_title, status.activeDriverName),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.orange.text
                )
                Text(
                    text = status.routerAuthMessage,
                    fontSize = 10.5.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        // Optional in-place update banner
        availableUpdate?.let { release ->
            CalmCard(borderColor = p.green.border, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_update_title, release.tagName),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.sageText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.home_update_sub),
                            fontSize = 10.5.sp,
                            color = p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismissUpdate, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.home_update_dismiss_cd),
                            modifier = Modifier.size(18.dp),
                            tint = p.muted
                        )
                    }
                }
                if (updateDownloadProgress >= 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { updateDownloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = p.sage
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_update_installing, (updateDownloadProgress * 100).toInt()),
                        fontSize = 10.5.sp,
                        color = p.sageText
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    CalmSoftButton(
                        text = stringResource(R.string.home_update_install, release.tagName),
                        tone = p.green,
                        icon = Icons.Rounded.Download,
                        onClick = onInstallUpdate,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Reboot reconnect tracker (only while rebooting after minimized background)
        if (status.isReconnectingAfterReboot) {
            CalmCard(
                onClick = onOpenRebootScreen,
                borderColor = p.orange.border,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_reboot_progress_title),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.orange.text
                    )
                    CalmLtrText(
                        text = "${status.rebootElapsedSeconds}s / ${status.rebootExpectedSeconds}s",
                        style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = p.orange.text
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { status.rebootProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = p.orange.text
                )
                Text(
                    text = stringResource(R.string.home_reboot_progress_hint),
                    fontSize = 10.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 1. Hero status card
        CalmHeroContainer {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(heroTitleRes),
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(heroSubRes),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenProtection),
                    contentAlignment = Alignment.Center
                ) {
                    CalmScoreRing(
                        score = healthScore,
                        label = stringResource(R.string.home_network_health),
                        size = 64.dp,
                        ringColor = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        numberColor = Color.White,
                        labelColor = Color.White.copy(alpha = 0.86f),
                        strokeWidth = 4.5.dp,
                        numberSize = 18,
                        labelSize = 8
                    )
                }
            }

            Spacer(modifier = Modifier.height(11.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroMetric(
                    icon = Icons.Rounded.Download,
                    label = stringResource(R.string.home_metric_download),
                    value = downloadValue,
                    unit = stringResource(R.string.unit_mbps),
                    modifier = Modifier.weight(1f)
                )
                HeroMetric(
                    icon = Icons.Rounded.Upload,
                    label = stringResource(R.string.home_metric_upload),
                    value = uploadValue,
                    unit = stringResource(R.string.unit_mbps),
                    modifier = Modifier.weight(1f)
                )
                HeroMetric(
                    icon = Icons.Rounded.Speed,
                    label = stringResource(R.string.home_metric_ping),
                    value = pingValue,
                    unit = stringResource(R.string.unit_ms),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Router,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    CalmLtrText(
                        text = status.routerModel,
                        style = androidx.compose.ui.text.TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable(enabled = !isSpeedTesting, onClick = onRunSpeedTest)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isSpeedTesting) stringResource(R.string.testing_speed)
                        else stringResource(R.string.home_speed_test),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
            if (isSpeedTesting) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.2f)
                )
            }
        }

        // 2. Four quick actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickActionTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Block,
                tone = p.green,
                title = stringResource(R.string.home_action_pause_device),
                subtitle = stringResource(R.string.home_action_pause_sub),
                onClick = onOpenDevices
            )
            QuickActionTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Wifi,
                tone = p.blue,
                title = stringResource(R.string.home_action_guest),
                subtitle = if (guestWifi.isEnabled) stringResource(R.string.home_action_guest_on)
                else stringResource(R.string.home_action_guest_off),
                onClick = onOpenNetwork,
                highlighted = guestWifi.isEnabled
            )
            QuickActionTile(
                modifier = Modifier.weight(1f),
                icon = activeSpec.icon,
                tone = activeTone,
                title = stringResource(R.string.home_action_moods),
                subtitle = moodActiveLabel,
                onClick = onOpenMoods,
                highlighted = smartMode.activeMode != SmartModeType.NORMAL
            )
            QuickActionTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.RestartAlt,
                tone = p.sand,
                title = stringResource(R.string.home_action_restart),
                subtitle = stringResource(R.string.home_action_restart_sub),
                onClick = { showRebootConfirm = true }
            )
        }

        // 3. Two quick rows: current mood + connected devices
        QuickHomeRow(
            icon = activeSpec.icon,
            tone = activeTone,
            title = stringResource(R.string.home_current_mood_title, moodName),
            subtitle = moodRowSubtitle,
            onClick = onOpenMoods,
            highlighted = smartMode.activeMode != SmartModeType.NORMAL
        )
        QuickHomeRow(
            icon = Icons.Rounded.Devices,
            tone = if (newCount > 0) p.orange else p.green,
            title = stringResource(R.string.home_devices_connected, onlineCount),
            subtitle = if (newCount > 0) {
                stringResource(R.string.home_devices_summary_new, trustedCount, newCount)
            } else {
                stringResource(R.string.home_devices_summary_ok, trustedCount)
            },
            onClick = onOpenDevices,
            highlighted = false
        )

        // small note for accessory count when available (kept visually light)
        if (accessPointCount > 0) {
            Text(
                text = stringResource(R.string.home_access_points_note, accessPointCount),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.faint,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(84.dp))
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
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
                        fontWeight = FontWeight.ExtraBold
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
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.15f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        LtrRow(
            modifier = Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = unit,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.82f),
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
    val bg = if (highlighted) {
        Brush.verticalGradient(listOf(p.card, tone.soft))
    } else {
        Brush.verticalGradient(listOf(p.card, p.card))
    }
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 94.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (highlighted) tone.border else p.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 38.dp,
            corner = 14.dp,
            iconSize = 20.dp
        )
        Text(
            text = title,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = p.text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) tone.text else p.faint,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 62.dp)
            .clip(shape)
            .background(p.card)
            .border(1.dp, if (highlighted) tone.border else p.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 40.dp,
            corner = 14.dp,
            iconSize = 20.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = p.faint,
            modifier = Modifier.size(20.dp)
        )
    }
}
