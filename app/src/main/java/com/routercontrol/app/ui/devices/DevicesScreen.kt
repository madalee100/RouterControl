/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.devices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.CompactButtonPadding
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.AuraVioletGaming
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
import kotlinx.coroutines.delay
import java.util.Locale

private sealed interface PauseTarget {
    data class Device(val device: ClientDevice) : PauseTarget
    data class Group(val groupName: String, val memberCount: Int) : PauseTarget
}

@Composable
fun DevicesScreen(
    devices: List<ClientDevice>,
    savedGroups: List<String> = emptyList(),
    pausedGroups: Map<String, Long> = emptyMap(),
    isScanning: Boolean = false,
    apNameByBssid: Map<String, String> = emptyMap(),
    onScanDevices: () -> Unit = {},
    onPauseDevice: (String, Int?) -> Unit,
    onResumeDevice: (String) -> Unit,
    onTrustDevice: (String) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onAssignParentalGroup: (String, String?) -> Unit,
    onPauseGroup: (String, Int?) -> Unit,
    onResumeGroup: (String) -> Unit,
    onWakeOnLan: (String) -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var selectedFilter by remember { mutableStateOf("ALL") }
    var editingDevice by remember { mutableStateOf<ClientDevice?>(null) }
    var pauseTarget by remember { mutableStateOf<PauseTarget?>(null) }
    var expandedDetailsMacs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Keep countdown badges accurate while the screen is open
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val allGroups = remember(devices, savedGroups, pausedGroups) {
        (savedGroups +
            pausedGroups.keys +
            devices.mapNotNull { it.parentalGroup?.trim()?.takeIf { g -> g.isNotBlank() } })
            .distinct()
    }

    val filtered = remember(devices, selectedFilter) {
        when (selectedFilter) {
            "ONLINE" -> devices.filter { it.isOnline && !it.isBlocked }
            "BLOCKED" -> devices.filter { it.isBlocked }
            "UNKNOWN" -> devices.filter { !it.isTrusted }
            else -> devices
        }
    }

    val pausedCount = remember(devices) { devices.count { it.isBlocked } }
    val newCount = remember(devices) { devices.count { !it.isTrusted } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isArabic) "أجهزة البيت" else stringResource(R.string.devices_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onScanDevices,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = CompactButtonPadding
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isScanning) {
                                if (isArabic) "جاري البحث..." else "Scanning..."
                            } else {
                                if (isArabic) "إعادة البحث" else "Scan"
                            },
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = if (isArabic) {
                        "شبكة موحدة (الراوتر + الأكسس بوينت) — تحكم في أي جهاز أو مجموعة بضغطة واحدة"
                    } else {
                        "Unified network (Router + Access Points) — pause any device or group with one tap."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedVisibility(visible = isScanning) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = BrandCyanGlow
                        )
                        Text(
                            text = if (isArabic) {
                                "جاري فحص الراوتر الرئيسي والأكسس بوينت والشبكة المحلية..."
                            } else {
                                "Scanning main router, access points & local subnet..."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandCyanGlow
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == "ALL",
                    onClick = { selectedFilter = "ALL" },
                    label = { Text("${stringResource(R.string.filter_all)} (${devices.size})") }
                )
                FilterChip(
                    selected = selectedFilter == "ONLINE",
                    onClick = { selectedFilter = "ONLINE" },
                    label = { Text(if (isArabic) "شغال الآن" else stringResource(R.string.filter_online)) }
                )
                FilterChip(
                    selected = selectedFilter == "BLOCKED",
                    onClick = { selectedFilter = "BLOCKED" },
                    label = {
                        Text(
                            if (isArabic) "موقوف ($pausedCount)"
                            else "Paused ($pausedCount)"
                        )
                    }
                )
                FilterChip(
                    selected = selectedFilter == "UNKNOWN",
                    onClick = { selectedFilter = "UNKNOWN" },
                    label = {
                        Text(
                            if (isArabic) "جديد ($newCount)"
                            else "New ($newCount)"
                        )
                    }
                )
            }
        }

        // Friendly Groups Management Card
        if (allGroups.isNotEmpty()) {
            item {
                BentoGlassCard(accentGlow = AuraAmberWarn) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoIconBadge(
                            icon = Icons.Rounded.Group,
                            tint = AuraAmberWarn,
                            containerSize = 36.dp,
                            iconSize = 18.dp
                        )
                        Column {
                            Text(
                                text = if (isArabic) "مجموعات الأجهزة" else "Device Groups",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isArabic) {
                                    "أوقف أو شغّل كل أجهزة المجموعة معاً بوقت محدد"
                                } else {
                                    "Pause or resume all devices in a group together"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    allGroups.forEachIndexed { idx, groupName ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                        val members = devices.filter { it.parentalGroup.equals(groupName, ignoreCase = true) }
                        val count = members.size
                        val groupPauseUntil = pausedGroups[groupName]
                        val allMembersBlocked = members.isNotEmpty() && members.all { it.isBlocked }
                        val isGroupPaused = groupPauseUntil != null || allMembersBlocked
                        val remainingMins = when {
                            groupPauseUntil != null && groupPauseUntil > nowMillis ->
                                (((groupPauseUntil - nowMillis) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                            allMembersBlocked -> members
                                .mapNotNull { it.blockedUntilMillis }
                                .filter { it > nowMillis }
                                .maxOrNull()
                                ?.let { (((it - nowMillis) + 59_999L) / 60_000L).toInt().coerceAtLeast(1) }
                            else -> null
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$groupName • ${if (isArabic) "$count جهاز" else "$count devices"}",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        !isGroupPaused -> if (isArabic) "الإنترنت شغال عادي" else "Internet is ON"
                                        remainingMins != null -> if (isArabic) {
                                            "موقوف مؤقتاً • يرجع بعد ${formatMinutesAr(remainingMins)}"
                                        } else {
                                            "Paused • back on in ${formatMinutesEn(remainingMins)}"
                                        }
                                        else -> if (isArabic) "موقوف حتى تشغّله" else "Paused until resumed"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isGroupPaused) AuraAmberWarn else AuraEmeraldSafe
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (isGroupPaused) {
                                Button(
                                    onClick = { onResumeGroup(groupName) },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = CompactButtonPadding,
                                    colors = ButtonDefaults.buttonColors(containerColor = AuraEmeraldSafe)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isArabic) "تشغيل" else "Resume", maxLines = 1)
                                }
                            } else {
                                Button(
                                    onClick = { pauseTarget = PauseTarget.Group(groupName, count) },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = CompactButtonPadding,
                                    colors = ButtonDefaults.buttonColors(containerColor = AuraAmberWarn)
                                ) {
                                    Icon(Icons.Rounded.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isArabic) "إيقاف مؤقت" else "Pause", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Empty State when filter yields nothing
        if (filtered.isEmpty()) {
            item {
                BentoGlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isArabic) "لا توجد أجهزة في هذه القائمة حالياً" else "No devices in this view right now",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Clean, Easy-to-Understand Device Cards
        items(filtered, key = { it.mac }) { dev ->
            val isTimed = dev.isTimedPause && (dev.blockedUntilMillis ?: 0L) > nowMillis
            val remMinutes = if (isTimed) dev.remainingPauseMinutes(nowMillis) else 0
            val showDetails = dev.mac in expandedDetailsMacs

            val glow = when {
                isTimed -> AuraAmberWarn
                dev.isBlocked -> AuraCoralDanger
                !dev.isTrusted -> AuraAmberWarn
                dev.isGamingConsole -> AuraVioletGaming
                else -> null
            }
            val categoryIcon = when (dev.category) {
                DeviceCategory.CONSOLE -> Icons.Rounded.SportsEsports
                DeviceCategory.SMART_TV, DeviceCategory.STREAMING_BOX -> Icons.Rounded.LiveTv
                DeviceCategory.PHONE -> Icons.Rounded.Smartphone
                DeviceCategory.LAPTOP -> Icons.Rounded.Computer
                DeviceCategory.ACCESS_POINT -> Icons.Rounded.Router
                else -> Icons.Rounded.DevicesOther
            }
            val iconTint = glow ?: BrandCyanGlow

            val statusText = when {
                isTimed -> if (isArabic) "باقي ${formatMinutesAr(remMinutes)}" else "${formatMinutesEn(remMinutes)} left"
                dev.isBlocked -> if (isArabic) "موقوف" else "Paused"
                !dev.isTrusted -> if (isArabic) "جهاز جديد" else "New"
                dev.isOnline -> if (isArabic) "متصل" else "Online"
                else -> if (isArabic) "غير متصل" else "Offline"
            }
            val statusColor = when {
                isTimed -> AuraAmberWarn
                dev.isBlocked -> AuraCoralDanger
                !dev.isTrusted -> AuraAmberWarn
                dev.isOnline -> AuraEmeraldSafe
                else -> BrandElectricBlue
            }

            BentoGlassCard(accentGlow = glow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BentoIconBadge(
                        icon = categoryIcon,
                        tint = iconTint,
                        containerSize = 42.dp,
                        iconSize = 22.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = dev.displayLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = { editingDevice = dev },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = if (isArabic) "تعديل" else "Edit",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = friendlyDeviceSubtitle(dev, apNameByBssid, isArabic),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    SignalBadgePill(text = statusText, color = statusColor)
                }

                // Clear human-readable auto-resume message when paused
                if (isTimed) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = AuraAmberWarn
                        )
                        Text(
                            text = if (isArabic) {
                                "الإنترنت هيرجع يشتغل تلقائياً بعد ${formatMinutesAr(remMinutes)}"
                            } else {
                                "Will automatically reconnect in ${formatMinutesEn(remMinutes)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = AuraAmberWarn
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dev.isBlocked) {
                        Button(
                            onClick = { onResumeDevice(dev.mac) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CompactButtonPadding,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraEmeraldSafe)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "تشغيل الآن" else "Resume Now",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = { pauseTarget = PauseTarget.Device(dev) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CompactButtonPadding,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraCoralDanger)
                        ) {
                            Icon(Icons.Rounded.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "إيقاف مؤقت" else "Pause",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!dev.isTrusted) {
                        OutlinedButton(
                            onClick = { onTrustDevice(dev.mac) },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CompactButtonPadding
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "موثوق" else "Trust", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { editingDevice = dev },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CompactButtonPadding
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = dev.parentalGroup?.takeIf { it.isNotBlank() }
                                    ?: if (isArabic) "مجموعة" else "Group",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Expandable technical details so the main card stays friendly for non-technical users
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedDetailsMacs = if (showDetails) {
                                expandedDetailsMacs - dev.mac
                            } else {
                                expandedDetailsMacs + dev.mac
                            }
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isArabic) {
                            if (showDetails) "إخفاء التفاصيل" else "تفاصيل أكثر"
                        } else {
                            if (showDetails) "Hide details" else "More details"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = showDetails) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Text(
                            text = if (isArabic) "العنوان (IP): ${dev.ip}" else "IP Address: ${dev.ip}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (dev.mac.startsWith("02:A1:", ignoreCase = true)) {
                                if (isArabic) "الـ MAC: مخفي بواسطة Android" else "MAC: Hidden by Android"
                            } else {
                                "MAC: ${dev.mac}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isArabic) "الاتصال: ${dev.band}" else "Connection: ${dev.band}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { onWakeOnLan(dev.mac) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = CompactButtonPadding
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "تشغيل الجهاز عن بُعد (WoL)" else "Wake Device (WoL)",
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(104.dp)) }
    }

    // 1. Timed Pause Picker Dialog (works for both individual Device & whole Group)
    pauseTarget?.let { target ->
        val titleText = when (target) {
            is PauseTarget.Device -> if (isArabic) {
                "إيقاف «${target.device.displayLabel}»"
            } else {
                "Pause ${target.device.displayLabel}"
            }
            is PauseTarget.Group -> if (isArabic) {
                "إيقاف مجموعة «${target.groupName}» (${target.memberCount})"
            } else {
                "Pause Group ${target.groupName} (${target.memberCount})"
            }
        }

        val presets = listOf(
            15 to (if (isArabic) "15 دقيقة" else "15 minutes"),
            30 to (if (isArabic) "30 دقيقة" else "30 minutes"),
            60 to (if (isArabic) "ساعة واحدة" else "1 hour"),
            120 to (if (isArabic) "ساعتين" else "2 hours"),
            240 to (if (isArabic) "4 ساعات" else "4 hours")
        )

        AlertDialog(
            onDismissRequest = { pauseTarget = null },
            title = { Text(titleText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isArabic) {
                            "اختار مدة الإيقاف — بعد ما الوقت يخلص هيرجع الإنترنت يشتغل تلقائياً:"
                        } else {
                            "Pick how long to pause — internet will automatically turn back on afterward:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    presets.forEach { (mins, label) ->
                        OutlinedButton(
                            onClick = {
                                when (target) {
                                    is PauseTarget.Device -> onPauseDevice(target.device.mac, mins)
                                    is PauseTarget.Group -> onPauseGroup(target.groupName, mins)
                                }
                                pauseTarget = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                    Button(
                        onClick = {
                            when (target) {
                                is PauseTarget.Device -> onPauseDevice(target.device.mac, null)
                                is PauseTarget.Group -> onPauseGroup(target.groupName, null)
                            }
                            pauseTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraCoralDanger)
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isArabic) "إيقاف دائم حتى أشغّله بنفسي"
                            else "Pause until I turn it back on"
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pauseTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 2. Edit Device & Group Dropdown Picker Dialog
    editingDevice?.let { dev ->
        EditDeviceDialog(
            device = dev,
            existingGroups = allGroups,
            isArabic = isArabic,
            onDismiss = { editingDevice = null },
            onSave = { newName, groupName ->
                onRenameDevice(dev.mac, newName)
                onAssignParentalGroup(dev.mac, groupName)
                editingDevice = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditDeviceDialog(
    device: ClientDevice,
    existingGroups: List<String>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit
) {
    var nameInput by remember(device.mac) { mutableStateOf(device.customName.ifBlank { device.hostname }) }
    var selectedGroup by remember(device.mac) { mutableStateOf(device.parentalGroup.orEmpty()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var creatingNewGroup by remember { mutableStateOf(false) }
    var newGroupInput by remember { mutableStateOf("") }

    val noGroupLabel = if (isArabic) "بدون مجموعة" else "No group"
    val createNewLabel = if (isArabic) "+ إنشاء مجموعة جديدة" else "+ Create new group"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "تعديل اسم الجهاز والمجموعة" else "Edit Name & Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(if (isArabic) "اسم سهل للجهاز" else "Friendly Device Name") },
                    placeholder = { Text(if (isArabic) "مثال: موبايل أحمد" else "e.g. Kids Tablet") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = when {
                            creatingNewGroup -> createNewLabel
                            selectedGroup.isBlank() -> noGroupLabel
                            else -> selectedGroup
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isArabic) "المجموعة" else "Group") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(noGroupLabel) },
                            onClick = {
                                creatingNewGroup = false
                                selectedGroup = ""
                                dropdownExpanded = false
                            }
                        )
                        existingGroups.forEach { group ->
                            DropdownMenuItem(
                                text = { Text(group) },
                                onClick = {
                                    creatingNewGroup = false
                                    selectedGroup = group
                                    dropdownExpanded = false
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            text = { Text(createNewLabel, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                creatingNewGroup = true
                                dropdownExpanded = false
                            }
                        )
                    }
                }

                if (creatingNewGroup) {
                    OutlinedTextField(
                        value = newGroupInput,
                        onValueChange = { newGroupInput = it },
                        label = { Text(if (isArabic) "اكتب اسم المجموعة الجديدة" else "New Group Name") },
                        placeholder = { Text(if (isArabic) "مثال: أولادي أو الريسيفر" else "e.g. Kids or TVs") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }

                if (existingGroups.isNotEmpty() && !creatingNewGroup) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingGroups.forEach { grp ->
                            FilterChip(
                                selected = selectedGroup.equals(grp, ignoreCase = true),
                                onClick = { selectedGroup = grp },
                                label = { Text(grp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val finalGroup = if (creatingNewGroup) {
                    newGroupInput.trim().ifBlank { null }
                } else {
                    selectedGroup.trim().ifBlank { null }
                }
                onSave(nameInput, finalGroup)
            }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private fun friendlyDeviceSubtitle(
    dev: ClientDevice,
    apNameByBssid: Map<String, String>,
    isArabic: Boolean
): String {
    val typeLabel = when (dev.category) {
        DeviceCategory.PHONE -> if (isArabic) "تليفون" else "Phone"
        DeviceCategory.LAPTOP -> if (isArabic) "كمبيوتر / لاب" else "Computer"
        DeviceCategory.SMART_TV -> if (isArabic) "تلفزيون ذكي" else "Smart TV"
        DeviceCategory.STREAMING_BOX -> if (isArabic) "ريسيفر / بث" else "TV Box / Receiver"
        DeviceCategory.CONSOLE -> if (isArabic) "جهاز ألعاب" else "Game Console"
        DeviceCategory.ACCESS_POINT -> if (isArabic) "مقوّي شبكة" else "Wi-Fi Extender"
        DeviceCategory.PRINTER -> if (isArabic) "طابعة" else "Printer"
        DeviceCategory.IOT -> if (isArabic) "جهاز ذكي" else "Smart Device"
        else -> dev.vendor.takeIf { it.isNotBlank() && !it.equals("Unknown Vendor", true) && !it.equals("Unknown", true) }
            ?: if (isArabic) "جهاز متصل" else "Connected Device"
    }
    val apPart = dev.connectedApBssid?.takeIf { it.isNotBlank() }?.let { bssid ->
        val apName = apNameByBssid[bssid.uppercase()]
        if (isArabic) {
            if (!apName.isNullOrBlank()) " • أكسس بوينت ($apName)" else " • أكسس بوينت"
        } else {
            if (!apName.isNullOrBlank()) " • AP ($apName)" else " • Via AP"
        }
    }.orEmpty()
    val groupPart = dev.parentalGroup?.takeIf { it.isNotBlank() }?.let {
        if (isArabic) " • مجموعة: $it" else " • $it"
    }.orEmpty()
    return "$typeLabel$apPart$groupPart"
}

private fun formatMinutesEn(minutes: Int): String = when {
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
    minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
    else -> "${minutes}m"
}

private fun formatMinutesAr(minutes: Int): String = when {
    minutes == 1 -> "دقيقة"
    minutes == 2 -> "دقيقتين"
    minutes == 60 -> "ساعة"
    minutes == 120 -> "ساعتين"
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60} ساعات"
    minutes >= 60 -> "${minutes / 60} س و ${minutes % 60} د"
    else -> "$minutes د"
}
