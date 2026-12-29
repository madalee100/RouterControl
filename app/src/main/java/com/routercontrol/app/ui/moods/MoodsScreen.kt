/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.moods

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import java.util.Locale
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.ShieldCheck
import com.routercontrol.app.domain.model.SmartModePreferences
import com.routercontrol.app.ui.components.CalmChip

@Composable
fun MoodsScreen(
    smartMode: SmartModeState,
    smartModePrefs: SmartModePreferences = SmartModePreferences(),
    devices: List<ClientDevice>,
    onSelectSmartMode: (SmartModeType) -> Unit,
    onSelectConsoleForGameMode: (String) -> Unit,
    onProbeQosSupport: () -> Unit = {},
    onToggleAllowRouterWrites: (Boolean) -> Unit = {},
    onToggleAutoRollback: (Boolean) -> Unit = {},
    onSelectDurationMinutes: (Int) -> Unit = {},
    onSelectCapMbps: (Int) -> Unit = {},
    onToggleExcludedMac: (String) -> Unit = {},
    onExtendSmartMode: () -> Unit = {},
    onMeasurePing: () -> Unit = {},
    onRunBufferbloatCheck: () -> Unit = {}
) {
    val p = calm()
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current
        .locales[0]?.language?.startsWith("ar") == true
    var showConsolePicker by remember { mutableStateOf(false) }
    var showExcludedPicker by remember { mutableStateOf(false) }

    val activeSpec = moodSpecFor(smartMode.activeMode)
    val activeTone = p.toneFor(activeSpec.colorKind)
    val activePing = moodPingMs(smartMode)
    val consoleName = consoleNameFor(smartMode, devices)
    val noteText = if (isArabic) smartMode.statusNoteAr else smartMode.statusNoteEn
    val remainingMinutes = smartMode.expiresAtMillis?.let { exp ->
        val diff = exp - System.currentTimeMillis()
        if (diff > 0L) ((diff + 59_999L) / 60_000L).toInt() else 0
    }
    val probe = smartMode.qosProbe
    val probeConfirmedSafe = probe?.supported == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Current mood card
        CalmCard(borderColor = if (smartMode.activeMode != SmartModeType.NORMAL) activeTone.border else p.border) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.moods_current_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                AnimatedVisibility(
                    visible = smartMode.activeMode != SmartModeType.NORMAL,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !smartMode.isBusy) { onSelectSmartMode(SmartModeType.NORMAL) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.moods_turn_off),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.orange.text
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.cardSoft)
                    .border(1.dp, activeTone.border, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = activeSpec.icon,
                    tone = activeTone,
                    size = 40.dp,
                    corner = 13.dp,
                    iconSize = 19.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(activeSpec.nameRes),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(activeSpec.descRes),
                        fontSize = 11.sp,
                        color = p.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CalmPill(
                    text = if (activePing != null) stringResource(R.string.mood_ping_pill, activePing)
                    else stringResource(R.string.mood_ping_unknown),
                    tone = activeTone
                )
            }

            // Honest status badges row (Applied on router / Safe read-only / Rolled back / Timer)
            Spacer(modifier = Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    smartMode.autoRolledBack ->
                        CalmPill(stringResource(R.string.mood_status_rolled_back), p.orange)
                    smartMode.appliedOnRouter && smartMode.appliedRulesCount > 0 ->
                        CalmPill(stringResource(R.string.mood_status_applied_router, smartMode.appliedRulesCount), p.green)
                    else ->
                        CalmPill(stringResource(R.string.mood_status_safe_readonly), p.blue)
                }
                if (smartMode.bufferbloatGrade.isNotBlank()) {
                    val gradeTone = when (smartMode.bufferbloatGrade) {
                        "A+", "A" -> p.green
                        "B", "C" -> p.sand
                        else -> p.orange
                    }
                    CalmPill(
                        stringResource(R.string.mood_bufferbloat_grade, smartMode.bufferbloatGrade, smartMode.bufferbloatDeltaMs),
                        gradeTone
                    )
                }
                if (smartMode.activeMode == SmartModeType.GAME && !consoleName.isNullOrBlank() && !smartMode.activationError) {
                    CalmPill(stringResource(R.string.mood_active_on, consoleName), activeTone)
                }
                if (smartMode.activeMode != SmartModeType.NORMAL && remainingMinutes != null && remainingMinutes > 0) {
                    CalmPill(stringResource(R.string.mood_time_left, remainingMinutes), p.sand)
                }
            }

            // Real Ping comparison line
            if (smartMode.hasLivePing && smartMode.pingMs > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                val telemetryText = if (smartMode.baselinePingMs > 0 && smartMode.baselinePingMs != smartMode.pingMs) {
                    stringResource(R.string.mood_ping_compare, smartMode.baselinePingMs, smartMode.pingMs, smartMode.jitterMs)
                } else {
                    stringResource(R.string.mood_ping_live_stats, smartMode.pingMs, smartMode.jitterMs, smartMode.packetLossPercent)
                }
                Text(
                    text = telemetryText,
                    fontSize = 11.5.sp,
                    color = p.muted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.mood_measure_ping),
                    tone = p.blue,
                    icon = Lucide.Activity,
                    enabled = !smartMode.isMeasuringPing,
                    onClick = onMeasurePing,
                    modifier = Modifier.weight(1f)
                )
                CalmSoftButton(
                    text = stringResource(R.string.mood_bufferbloat_check),
                    tone = p.purple,
                    icon = Lucide.Activity,
                    enabled = !smartMode.isMeasuringPing,
                    onClick = onRunBufferbloatCheck,
                    modifier = Modifier.weight(1f)
                )
            }
            if (smartMode.activeMode != SmartModeType.NORMAL && remainingMinutes != null && remainingMinutes > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                CalmSoftButton(
                    text = stringResource(R.string.mood_extend_30m),
                    tone = p.sand,
                    icon = Lucide.Clock,
                    onClick = onExtendSmartMode,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Mood picker
        CalmCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.moods_choose),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Text(
                    text = stringResource(R.string.moods_count, moodSpecs.size),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.muted
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                moodSpecs.forEach { spec ->
                    val selected = smartMode.activeMode == spec.type && !smartMode.activationError
                    val tone = p.toneFor(spec.colorKind)
                    MoodOptionRow(
                        spec = spec,
                        tone = tone,
                        selected = selected,
                        onClick = { if (!smartMode.isBusy) onSelectSmartMode(spec.type) }
                    )
                }
            }
        }

        // 3. Runtime note / console picker when activation needs attention
        AnimatedVisibility(visible = smartMode.activationError && noteText.isNotBlank()) {
            CalmCard(borderColor = p.orange.border) {
                val badgeLabel = when {
                    smartMode.isTargetOffline && !smartMode.targetDeviceName.isNullOrBlank() ->
                        stringResource(R.string.mood_console_offline, smartMode.targetDeviceName)
                    !smartMode.targetDeviceName.isNullOrBlank() ->
                        stringResource(R.string.mood_console_paused, smartMode.targetDeviceName)
                    else -> stringResource(R.string.mood_no_console)
                }
                CalmPill(text = badgeLabel, tone = p.orange)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = noteText,
                    fontSize = 12.sp,
                    color = p.orange.text,
                    lineHeight = 18.sp
                )
                if (smartMode.targetDeviceName.isNullOrBlank() && devices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    CalmSoftButton(
                        text = stringResource(R.string.mood_select_console),
                        tone = p.orange,
                        icon = Lucide.Gamepad2,
                        onClick = { showConsolePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        AnimatedVisibility(visible = !smartMode.activationError && smartMode.activeMode != SmartModeType.NORMAL && noteText.isNotBlank()) {
            CalmCard {
                Text(
                    text = noteText,
                    fontSize = 12.sp,
                    color = p.muted,
                    lineHeight = 18.sp
                )
            }
        }

        // 4. Firmware-safe Router QoS & Customization card
        CalmCard(borderColor = if (smartModePrefs.allowRouterQosWrites && probeConfirmedSafe) p.green.border else p.border) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.ShieldCheck,
                    tone = if (smartModePrefs.allowRouterQosWrites && probeConfirmedSafe) p.green else p.blue,
                    size = 36.dp,
                    corner = 11.dp,
                    iconSize = 17.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mood_safety_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.mood_safety_desc),
                        fontSize = 11.sp,
                        color = p.muted,
                        lineHeight = 16.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            CalmSoftButton(
                text = if (smartMode.isBusy) stringResource(R.string.mood_probe_checking)
                else stringResource(R.string.mood_probe_btn),
                tone = p.blue,
                icon = Lucide.ShieldCheck,
                enabled = !smartMode.isBusy,
                onClick = onProbeQosSupport,
                modifier = Modifier.fillMaxWidth()
            )
            if (probe != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isArabic) probe.messageAr else probe.messageEn,
                    fontSize = 11.5.sp,
                    color = if (probe.supported) p.green.text else p.orange.text,
                    lineHeight = 17.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = p.border)
            Spacer(modifier = Modifier.height(10.dp))

            // Allow router QoS writes switch (OFF by default!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mood_allow_writes_title),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = if (probeConfirmedSafe) stringResource(R.string.mood_allow_writes_desc)
                        else stringResource(R.string.mood_allow_writes_locked),
                        fontSize = 11.sp,
                        color = p.muted,
                        lineHeight = 15.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = smartModePrefs.allowRouterQosWrites && probeConfirmedSafe,
                    enabled = probeConfirmedSafe || smartModePrefs.allowRouterQosWrites,
                    onCheckedChange = onToggleAllowRouterWrites,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = p.green.text
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mood_autorollback_title),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.mood_autorollback_desc),
                        fontSize = 11.sp,
                        color = p.muted,
                        lineHeight = 15.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = smartModePrefs.autoRollbackOnHighPing,
                    onCheckedChange = onToggleAutoRollback,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = p.blue.text
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.mood_duration_label),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.muted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(30 to "30m", 60 to "1h", 120 to "2h", 240 to "4h", 0 to stringResource(R.string.mood_no_timer)).forEach { (mins, label) ->
                    CalmChip(
                        text = label,
                        selected = smartModePrefs.durationMinutes == mins,
                        onClick = { onSelectDurationMinutes(mins) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.mood_cap_label),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.muted
            )
            Spacer(modifier = Modifier.height(6.dp))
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

            if (devices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                CalmSoftButton(
                    text = stringResource(R.string.mood_excluded_label, smartModePrefs.excludedMacs.size),
                    tone = p.sand,
                    icon = Lucide.ShieldCheck,
                    onClick = { showExcludedPicker = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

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
                        val normMac = com.routercontrol.app.core.network.DeviceDeduplicator.normalizeMac(dev.mac).uppercase()
                        val checked = normMac in smartModePrefs.excludedMacs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { onToggleExcludedMac(normMac) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleExcludedMac(normMac) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = com.routercontrol.app.core.notifications.NotificationHelper.stripDuplicateIpSuffix(dev.displayLabel, dev.ip),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CalmLtrText(
                                    text = "${dev.ip} • $normMac",
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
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
                        if (idx > 0) {
                            HorizontalDivider(color = p.border)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    showConsolePicker = false
                                    onSelectConsoleForGameMode(dev.mac)
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = com.routercontrol.app.core.notifications.NotificationHelper.stripDuplicateIpSuffix(dev.displayLabel, dev.ip),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CalmLtrText(
                                    text = "${dev.ip} • ${dev.band}",
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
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
}

@Composable
private fun MoodOptionRow(
    spec: MoodSpec,
    tone: com.routercontrol.app.ui.theme.CalmTone,
    selected: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = if (selected) {
        Brush.verticalGradient(listOf(p.card, tone.soft))
    } else {
        Brush.verticalGradient(listOf(p.cardSoft, p.cardSoft))
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) tone.border else p.border,
        animationSpec = CalmMotion.colorTween,
        label = "moodBorder"
    )
    val checkBg by animateColorAsState(
        targetValue = if (selected) tone.text else p.card,
        animationSpec = CalmMotion.colorTween,
        label = "moodCheckBg"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .calmPressScale(interactionSource, targetScale = 0.975f)
            .defaultMinSize(minHeight = 60.dp)
            .clip(shape)
            .background(bgBrush)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = spec.icon,
            tone = tone,
            size = 40.dp,
            corner = 13.dp,
            iconSize = 19.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(spec.nameRes),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Text(
                text = stringResource(spec.descRes),
                fontSize = 11.sp,
                color = p.muted,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(checkBg)
                .border(1.5.dp, if (selected) tone.text else p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
