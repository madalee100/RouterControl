/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.devices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CirclePause
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.Radar
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.WifiOff
import com.composables.icons.lucide.X
import com.routercontrol.app.R
import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.notifications.NotificationHelper
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmEmptyState
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import com.routercontrol.app.ui.theme.CalmTone
import kotlinx.coroutines.delay

private sealed interface PauseTarget {
    data class Device(val device: ClientDevice) : PauseTarget
    data class Group(val groupName: String, val memberCount: Int) : PauseTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    devices: List<ClientDevice>,
    savedGroups: List<String> = emptyList(),
    pausedGroups: Map<String, Long> = emptyMap(),
    isScanning: Boolean = false,
    isOffline: Boolean = false,
    networkName: String = "",
    apNameByBssid: Map<String, String> = emptyMap(),
    onScanDevices: () -> Unit = {},
    onPauseDevice: (String, Int?) -> Unit,
    onResumeDevice: (String) -> Unit,
    onTrustDevice: (String) -> Unit,
    onTrustAllDevices: () -> Unit = {},
    onRenameDevice: (String, String) -> Unit,
    onSetDeviceIcon: (String, String?) -> Unit = { _, _ -> },
    onAssignParentalGroup: (String, String?) -> Unit,
    onPauseGroup: (String, Int?) -> Unit,
    onResumeGroup: (String) -> Unit,
    onWakeOnLan: (String) -> Unit
) {
    val p = calm()
    val haptics = LocalHapticFeedback.current
    var selectedFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var editingDevice by remember { mutableStateOf<ClientDevice?>(null) }
    var iconPickerDevice by remember { mutableStateOf<ClientDevice?>(null) }
    var pauseTarget by remember { mutableStateOf<PauseTarget?>(null) }
    var showGroupsSheet by remember { mutableStateOf(false) }
    var expandedDetailsMacs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Keep countdown badges accurate while the screen is open
    // Only tick while at least one timed pause is actually counting down (saves battery when idle).
    val hasTimedPause = devices.any { it.isTimedPause } || pausedGroups.isNotEmpty()
    LaunchedEffect(hasTimedPause) {
        nowMillis = System.currentTimeMillis()
        while (hasTimedPause) {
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

    val onlineCount = remember(devices) { devices.count { it.isOnline && !it.isBlocked } }
    val pausedCount = remember(devices) { devices.count { it.isBlocked } }
    val newCount = remember(devices) { devices.count { !it.isTrusted && !it.isBlocked } }
    val hasWired = remember(devices) { devices.any { it.isEthernet } }
    val hasGuest = remember(devices) { devices.any { it.isGuestWifi } }

    val filtered = remember(devices, selectedFilter, searchQuery) {
        val byStatus = when (selectedFilter) {
            "ONLINE" -> devices.filter { it.isOnline && !it.isBlocked }
            "BLOCKED" -> devices.filter { it.isBlocked }
            "UNKNOWN" -> devices.filter { !it.isTrusted && !it.isBlocked }
            "BAND_24" -> devices.filter { it.is24Ghz }
            "BAND_5" -> devices.filter { it.is5Ghz }
            "ETHERNET" -> devices.filter { it.isEthernet }
            "GUEST" -> devices.filter { it.isGuestWifi }
            else -> devices
        }
        val q = searchQuery.trim().lowercase()
        val matching = if (q.isBlank()) {
            byStatus
        } else {
            byStatus.filter { dev ->
                dev.displayLabel.lowercase().contains(q) ||
                    dev.hostname.lowercase().contains(q) ||
                    dev.ip.lowercase().contains(q) ||
                    dev.mac.lowercase().contains(q) ||
                    dev.vendor.lowercase().contains(q) ||
                    (dev.parentalGroup?.lowercase()?.contains(q) == true)
            }
        }
        matching.sortedWith(
            compareByDescending<ClientDevice> { it.isOnline && !it.isBlocked }
                .thenByDescending { !it.isTrusted && !it.isBlocked }
                .thenByDescending { it.isBlocked }
                .thenBy { cleanDeviceTitle(it).lowercase() }
        )
    }

    val reviewDevice = remember(devices) {
        devices.firstOrNull { !it.isTrusted && !it.isBlocked && it.isOnline }
            ?: devices.firstOrNull { !it.isTrusted && !it.isBlocked }
    }

    // Native Pull-to-Refresh like Ubiquiti UniFi / Fing / eero
    PullToRefreshBox(
        isRefreshing = isScanning,
        onRefresh = onScanDevices,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // 1. Compact Spatial Glass Hero Card with Morphing Live Radar Ring
            item(key = "devices_hero_card") {
                DevicesHeroCard(
                    totalCount = devices.size,
                    onlineCount = onlineCount,
                    pausedCount = pausedCount,
                    newCount = newCount,
                    groupCount = allGroups.size,
                    hasPausedGroup = pausedGroups.isNotEmpty(),
                    isScanning = isScanning,
                    isOffline = isOffline,
                    networkName = networkName,
                    selectedFilter = selectedFilter,
                    onSelectFilter = { target ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedFilter = if (selectedFilter == target) "ALL" else target
                    },
                    onScanDevices = onScanDevices,
                    onTrustAllDevices = onTrustAllDevices,
                    onOpenGroups = { showGroupsSheet = true }
                )
            }

            // 2. Needs Review Card with 1-tap Trust, Pause & Trust All
            if (reviewDevice != null) {
                item(key = "review_card") {
                    NewDevicesReviewCard(
                        reviewDevice = reviewDevice,
                        newCount = newCount,
                        onOpenIconPicker = { iconPickerDevice = reviewDevice },
                        onTrustOne = { onTrustDevice(reviewDevice.mac) },
                        onPauseOne = { pauseTarget = PauseTarget.Device(reviewDevice) },
                        onTrustAll = onTrustAllDevices,
                        modifier = Modifier.animateItem()
                    )
                }
            }

            // 3. Instant Search Bar + Filter Chip Ribbon
            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.device_search_placeholder),
                                fontSize = 13.sp,
                                color = p.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Lucide.Search,
                                contentDescription = null,
                                tint = p.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (searchQuery.isNotBlank()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Lucide.X,
                                        contentDescription = stringResource(R.string.cancel),
                                        tint = p.muted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = p.card,
                            unfocusedContainerColor = p.card,
                            focusedBorderColor = p.sageDeep,
                            unfocusedBorderColor = p.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmChip(
                            text = stringResource(R.string.filter_all),
                            selected = selectedFilter == "ALL",
                            onClick = { selectedFilter = "ALL" }
                        )
                        CalmChip(
                            text = stringResource(R.string.filter_online),
                            selected = selectedFilter == "ONLINE",
                            onClick = { selectedFilter = "ONLINE" },
                            leadingIcon = Lucide.Wifi
                        )
                        if (newCount > 0 || selectedFilter == "UNKNOWN") {
                            CalmChip(
                                text = "${stringResource(R.string.filter_new)} ($newCount)",
                                selected = selectedFilter == "UNKNOWN",
                                onClick = { selectedFilter = "UNKNOWN" },
                                tone = p.orange,
                                leadingIcon = Lucide.Sparkles
                            )
                        }
                        if (pausedCount > 0 || selectedFilter == "BLOCKED") {
                            CalmChip(
                                text = stringResource(R.string.filter_paused),
                                selected = selectedFilter == "BLOCKED",
                                onClick = { selectedFilter = "BLOCKED" },
                                tone = p.sand,
                                leadingIcon = Lucide.CirclePause
                            )
                        }
                        CalmChip(
                            text = "5 GHz",
                            selected = selectedFilter == "BAND_5",
                            onClick = { selectedFilter = "BAND_5" },
                            tone = p.blue,
                            leadingIcon = Lucide.Radio
                        )
                        CalmChip(
                            text = "2.4 GHz",
                            selected = selectedFilter == "BAND_24",
                            onClick = { selectedFilter = "BAND_24" },
                            tone = p.orange,
                            leadingIcon = Lucide.Wifi
                        )
                        if (hasWired || selectedFilter == "ETHERNET") {
                            CalmChip(
                                text = stringResource(R.string.filter_ethernet),
                                selected = selectedFilter == "ETHERNET",
                                onClick = { selectedFilter = "ETHERNET" },
                                tone = p.green,
                                leadingIcon = Lucide.Router
                            )
                        }
                        if (hasGuest || selectedFilter == "GUEST") {
                            CalmChip(
                                text = stringResource(R.string.filter_guest),
                                selected = selectedFilter == "GUEST",
                                onClick = { selectedFilter = "GUEST" },
                                tone = p.purple,
                                leadingIcon = Lucide.Users
                            )
                        }
                    }
                }
            }

            // 4. Clean Section Header
            item(key = "list_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.device_list_title, filtered.size),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.device_icon_tap_hint),
                            fontSize = 11.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (newCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(CircleShape)
                                .background(p.green.soft)
                                .border(1.dp, p.green.border, CircleShape)
                                .clickable(onClick = onTrustAllDevices)
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Lucide.ShieldCheck,
                                    contentDescription = null,
                                    tint = p.green.text,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.trust_all_devices),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.green.text,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 5. Empty State
            if (filtered.isEmpty()) {
                item(key = "empty_devices") {
                    CalmEmptyState(
                        icon = if (isOffline) Lucide.WifiOff else Lucide.Wifi,
                        title = stringResource(R.string.device_empty_filter),
                        subtitle = if (isOffline) {
                            stringResource(R.string.device_hero_offline_sub)
                        } else {
                            stringResource(R.string.device_empty_hint)
                        },
                        tone = if (isOffline) p.orange else p.green,
                        actionLabel = stringResource(R.string.scan_now),
                        onAction = onScanDevices,
                        modifier = Modifier.animateItem()
                    )
                }
            }

            // 6. Zero-Clipping Pro Device Cards (Full-width FlowRow tags + Status-tinted icons)
            items(filtered, key = { it.mac }) { dev ->
                val isTimed = dev.isTimedPause && (dev.blockedUntilMillis ?: 0L) > nowMillis
                val remMinutes = if (isTimed) dev.remainingPauseMinutes(nowMillis) else 0
                val showDetails = dev.mac in expandedDetailsMacs

                DeviceItemCard(
                    dev = dev,
                    isTimed = isTimed,
                    remMinutes = remMinutes,
                    showDetails = showDetails,
                    apNameByBssid = apNameByBssid,
                    onToggleExpand = {
                        expandedDetailsMacs = if (showDetails) {
                            expandedDetailsMacs - dev.mac
                        } else {
                            expandedDetailsMacs + dev.mac
                        }
                    },
                    onTapIcon = { iconPickerDevice = dev },
                    onPause = { pauseTarget = PauseTarget.Device(dev) },
                    onResume = { onResumeDevice(dev.mac) },
                    onTrust = { onTrustDevice(dev.mac) },
                    onEdit = { editingDevice = dev },
                    onWakeOnLan = { onWakeOnLan(dev.mac) },
                    modifier = Modifier.animateItem()
                )
            }

            item { Spacer(modifier = Modifier.height(96.dp)) }
        }
    }

    // 1. Timed Pause Picker Dialog (works for both individual Device & whole Group)
    pauseTarget?.let { target ->
        val titleText = when (target) {
            is PauseTarget.Device -> stringResource(
                R.string.device_pause_title_device,
                cleanDeviceTitle(target.device)
            )
            is PauseTarget.Group -> stringResource(
                R.string.device_pause_title_group,
                target.groupName,
                target.memberCount
            )
        }

        val presets = listOf(
            15 to stringResource(R.string.device_pause_15m),
            30 to stringResource(R.string.device_pause_30m),
            60 to stringResource(R.string.device_pause_1h),
            120 to stringResource(R.string.device_pause_2h),
            240 to stringResource(R.string.device_pause_4h)
        )

        AlertDialog(
            onDismissRequest = { pauseTarget = null },
            containerColor = p.card,
            title = { Text(titleText, fontWeight = FontWeight.Bold, color = p.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.device_pause_dialog_msg),
                        fontSize = 12.5.sp,
                        color = p.muted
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
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Lucide.Clock, contentDescription = null, modifier = Modifier.size(16.dp))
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
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.danger.text)
                    ) {
                        Icon(Lucide.Ban, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.device_pause_permanent))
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

    // 2. Quick 1-Tap Device Icon Picker Dialog
    iconPickerDevice?.let { dev ->
        DeviceIconPickerDialog(
            device = dev,
            onSelect = { iconKey ->
                onSetDeviceIcon(dev.mac, iconKey)
                iconPickerDevice = null
            },
            onDismiss = { iconPickerDevice = null }
        )
    }

    // 3. Edit Device, Icon & Group Dropdown Picker Dialog
    editingDevice?.let { dev ->
        EditDeviceDialog(
            device = dev,
            existingGroups = allGroups,
            onDismiss = { editingDevice = null },
            onSave = { newName, groupName, iconKey ->
                onRenameDevice(dev.mac, newName)
                onAssignParentalGroup(dev.mac, groupName)
                onSetDeviceIcon(dev.mac, iconKey)
                editingDevice = null
            }
        )
    }

    // 4. Dedicated Groups Bottom Sheet (fixed weighted header so + New button is never squished)
    if (showGroupsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var expandedGroup by remember { mutableStateOf<String?>(null) }
        var showCreateInline by remember { mutableStateOf(false) }
        var newGroupText by remember { mutableStateOf("") }
        var assigningGroup by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(
            onDismissRequest = { showGroupsSheet = false },
            sheetState = sheetState,
            containerColor = p.card,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = Lucide.Users,
                            tone = p.blue,
                            size = 42.dp,
                            corner = 14.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.device_groups_title),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                color = p.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.device_groups_sub),
                                fontSize = 11.sp,
                                color = p.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Dedicated non-squishable + New pill button
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (showCreateInline) p.sageDeep else p.green.soft)
                            .border(
                                1.dp,
                                if (showCreateInline) p.sageDeep else p.green.border,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { showCreateInline = !showCreateInline }
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (showCreateInline) Lucide.X else Lucide.Plus,
                                contentDescription = stringResource(R.string.device_group_new_short),
                                tint = if (showCreateInline) Color.White else p.green.text,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.device_group_new_short),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (showCreateInline) Color.White else p.green.text,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showCreateInline) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newGroupText,
                            onValueChange = { newGroupText = it },
                            label = { Text(stringResource(R.string.device_new_group_label)) },
                            placeholder = { Text(stringResource(R.string.device_new_group_placeholder)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            enabled = newGroupText.isNotBlank(),
                            onClick = {
                                val targetName = newGroupText.trim()
                                newGroupText = ""
                                showCreateInline = false
                                assigningGroup = targetName
                            },
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .defaultMinSize(minHeight = 52.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.sageDeep,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.save))
                        }
                    }
                }

                if (assigningGroup != null) {
                    val grpName = assigningGroup!!
                    Text(
                        text = stringResource(R.string.device_group_pick_members, grpName),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.sageText
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(devices, key = { "assign_${it.mac}" }) { dev ->
                            val inGroup = dev.parentalGroup.equals(grpName, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (inGroup) p.sageSoft else p.cardSoft)
                                    .border(1.dp, if (inGroup) p.sageBorder else p.border, RoundedCornerShape(14.dp))
                                    .clickable {
                                        onAssignParentalGroup(dev.mac, if (inGroup) null else grpName)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = resolveDeviceIcon(dev),
                                    contentDescription = null,
                                    tint = if (inGroup) p.sageText else p.muted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = cleanDeviceTitle(dev),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (inGroup) {
                                    Icon(
                                        imageVector = Lucide.Check,
                                        contentDescription = null,
                                        tint = p.sageText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { assigningGroup = null },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.sageDeep,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.webview_close))
                    }
                } else if (allGroups.isEmpty()) {
                    CalmCard(background = p.cardSoft) {
                        Text(
                            text = stringResource(R.string.device_groups_empty),
                            fontSize = 12.sp,
                            color = p.muted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(allGroups, key = { it }) { groupName ->
                            val members = devices.filter { it.parentalGroup.equals(groupName, ignoreCase = true) }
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
                            val isExpanded = expandedGroup == groupName

                            CalmCard(
                                background = p.cardSoft,
                                borderColor = if (isGroupPaused) p.orange.border else p.border,
                                onClick = { expandedGroup = if (isExpanded) null else groupName },
                                contentPadding = PaddingValues(13.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.device_group_members, groupName, members.size),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = p.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                !isGroupPaused -> stringResource(R.string.device_group_on)
                                                remainingMins != null -> stringResource(
                                                    R.string.device_group_paused_timed,
                                                    formatDurationLabel(remainingMins)
                                                )
                                                else -> stringResource(R.string.device_group_paused_until)
                                            },
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isGroupPaused) p.orange.text else p.sageText
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (isGroupPaused) {
                                        CalmSoftButton(
                                            text = stringResource(R.string.device_group_resume),
                                            tone = p.green,
                                            icon = Lucide.Play,
                                            onClick = { onResumeGroup(groupName) }
                                        )
                                    } else {
                                        CalmSoftButton(
                                            text = stringResource(R.string.device_group_pause),
                                            tone = p.sand,
                                            icon = Lucide.CirclePause,
                                            onClick = {
                                                pauseTarget = PauseTarget.Group(groupName, members.size)
                                            }
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        HorizontalDivider(color = p.border)
                                        if (members.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.device_group_no_members),
                                                fontSize = 11.sp,
                                                color = p.muted
                                            )
                                        } else {
                                            members.forEach { m ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = resolveDeviceIcon(m),
                                                        contentDescription = null,
                                                        tint = p.muted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = cleanDeviceTitle(m),
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = p.text,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(onClick = { onAssignParentalGroup(m.mac, null) }) {
                                                        Text(
                                                            text = stringResource(R.string.device_group_remove_member),
                                                            fontSize = 11.sp,
                                                            color = p.danger.text
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        CalmSoftButton(
                                            text = stringResource(R.string.device_group_manage_members),
                                            tone = p.blue,
                                            icon = Lucide.Pencil,
                                            onClick = { assigningGroup = groupName },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Spatial Glass Network Hero Card (UniFi / Fing / eero style):
 * - Smoothly morphs the right circular gauge into a live rotating Radar Sweep while scanning
 * - Shows a sleek glowing progress edge along the bottom of the card during scans (no ugly extra banner!)
 */
@Composable
private fun DevicesHeroCard(
    totalCount: Int,
    onlineCount: Int,
    pausedCount: Int,
    newCount: Int,
    groupCount: Int,
    hasPausedGroup: Boolean,
    isScanning: Boolean,
    isOffline: Boolean,
    networkName: String,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    onScanDevices: () -> Unit,
    onTrustAllDevices: () -> Unit,
    onOpenGroups: () -> Unit
) {
    val p = calm()
    val heroStart by animateColorAsState(
        targetValue = if (isOffline) Color(0xFF4B5563) else p.heroStart,
        animationSpec = CalmMotion.colorTween,
        label = "devHeroStart"
    )
    val heroMid by animateColorAsState(
        targetValue = if (isOffline) Color(0xFF374151) else p.heroMid,
        animationSpec = CalmMotion.colorTween,
        label = "devHeroMid"
    )
    val heroEnd by animateColorAsState(
        targetValue = if (isOffline) Color(0xFF1F2937) else p.heroEnd,
        animationSpec = CalmMotion.colorTween,
        label = "devHeroEnd"
    )

    val animatedOnline by animateIntAsState(
        targetValue = onlineCount,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "devHeroOnlineAnim"
    )
    val activeRatio = if (totalCount > 0) (onlineCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedRatio by animateFloatAsState(
        targetValue = activeRatio,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "devHeroRingAnim"
    )

    // Smooth radar sweep & sonar wave animations only run when actively scanning
    val scanTransition = if (isScanning) rememberInfiniteTransition(label = "heroRadarScan") else null
    val radarSweepAngle = scanTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarSweep"
    )?.value ?: 0f
    val sonarWave1 = scanTransition?.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sonar1"
    )?.value ?: 0f
    val sonarWave2 = scanTransition?.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, delayMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sonar2"
    )?.value ?: 0f

    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(heroStart, heroMid, heroEnd)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
    ) {
        // Subtle ambient glass glow orbs
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.20f),
                    radius = size.minDimension * 0.70f
                ),
                radius = size.minDimension * 0.70f,
                center = Offset(size.width * 0.88f, size.height * 0.20f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                    center = Offset(size.width * 0.10f, size.height * 0.90f),
                    radius = size.minDimension * 0.52f
                ),
                radius = size.minDimension * 0.52f,
                center = Offset(size.width * 0.10f, size.height * 0.90f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Live Wi-Fi / Scanning / Offline pill + Groups button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (isScanning) 0.24f else 0.15f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isOffline && !isScanning) {
                        Icon(
                            imageVector = Lucide.WifiOff,
                            contentDescription = null,
                            tint = Color(0xFFFDE68A),
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        CalmPulseDot(
                            color = if (isScanning) Color(0xFF6EE7B7) else Color(0xFF86EFAC),
                            size = 7.dp
                        )
                    }
                    Text(
                        text = when {
                            isScanning -> stringResource(R.string.device_scan_banner_title)
                            isOffline -> stringResource(R.string.device_hero_offline_cache)
                            networkName.isNotBlank() -> networkName
                            else -> stringResource(R.string.device_hero_live_wifi)
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasPausedGroup) Color(0xFFF59E0B).copy(alpha = 0.28f)
                            else Color.White.copy(alpha = 0.16f)
                        )
                        .border(
                            1.dp,
                            if (hasPausedGroup) Color(0xFFFDE68A).copy(alpha = 0.55f)
                            else Color.White.copy(alpha = 0.24f),
                            CircleShape
                        )
                        .clickable(onClick = onOpenGroups)
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Users,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.5.dp)
                        )
                        Text(
                            text = if (groupCount > 0) {
                                "${stringResource(R.string.device_groups_button_short)} ($groupCount)"
                            } else {
                                stringResource(R.string.device_groups_button_short)
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Center hero row: Online count + Morphing Radar / Active Ratio Ring
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row {
                        CalmLtrText(
                            text = animatedOnline.toString(),
                            style = TextStyle(
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-1).sp
                            ),
                            color = Color.White,
                            modifier = Modifier.alignByBaseline()
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.device_hero_online_label),
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                    Text(
                        text = when {
                            isScanning -> stringResource(R.string.device_scan_banner_sub)
                            isOffline -> stringResource(R.string.device_hero_offline_sub)
                            else -> stringResource(R.string.device_hero_total_sub, totalCount)
                        },
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Interactive Circular Gauge that morphs into a sleek UniFi/Fing Radar Sweep while scanning
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isScanning, onClick = onScanDevices),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val stroke = 5.dp.toPx()
                        val pad = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)

                        if (isScanning) {
                            val maxR = size.minDimension / 2f - 2.dp.toPx()
                            // Subtle concentric radar rings
                            drawCircle(
                                color = Color.White.copy(alpha = 0.14f),
                                radius = maxR * 0.55f,
                                center = c,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.18f),
                                radius = maxR,
                                center = c,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            // Expanding sonar pulses
                            listOf(sonarWave1, sonarWave2).forEach { prog ->
                                val alpha = (1f - prog).coerceIn(0f, 1f)
                                drawCircle(
                                    color = Color(0xFF86EFAC).copy(alpha = alpha * 0.55f),
                                    radius = maxR * prog,
                                    center = c,
                                    style = Stroke(width = 1.8.dp.toPx())
                                )
                            }
                            // Glowing rotating radar sweep arc
                            drawArc(
                                brush = Brush.sweepGradient(
                                    0f to Color.Transparent,
                                    0.65f to Color(0xFF86EFAC).copy(alpha = 0.18f),
                                    1f to Color(0xFF86EFAC)
                                ),
                                startAngle = radarSweepAngle,
                                sweepAngle = 115f,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Orbiting live discovery ping dot
                            val rad = Math.toRadians((radarSweepAngle + 115f).toDouble())
                            val dotPt = Offset(
                                x = c.x + (maxR * 0.72f * kotlin.math.cos(rad)).toFloat(),
                                y = c.y + (maxR * 0.72f * kotlin.math.sin(rad)).toFloat()
                            )
                            drawCircle(color = Color(0xFF86EFAC), radius = 3.dp.toPx(), center = dotPt)
                        } else {
                            drawArc(
                                color = Color.White.copy(alpha = 0.18f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = if (isOffline) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                                startAngle = -90f,
                                sweepAngle = 360f * animatedRatio,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Icon(
                        imageVector = when {
                            isScanning -> Lucide.Radar
                            isOffline -> Lucide.WifiOff
                            else -> Lucide.Router
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Interactive 3-tile Glass Stat Strip (Online / Paused / New)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroGlassStatTile(
                    count = onlineCount,
                    label = stringResource(R.string.filter_online),
                    accent = Color(0xFF86EFAC),
                    selected = selectedFilter == "ONLINE",
                    onClick = { onSelectFilter("ONLINE") },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                HeroGlassStatTile(
                    count = pausedCount,
                    label = stringResource(R.string.filter_paused),
                    accent = Color(0xFFFDE68A),
                    selected = selectedFilter == "BLOCKED",
                    onClick = { onSelectFilter("BLOCKED") },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                HeroGlassStatTile(
                    count = newCount,
                    label = stringResource(R.string.filter_new),
                    accent = Color(0xFFFDBA74),
                    selected = selectedFilter == "UNKNOWN",
                    onClick = { onSelectFilter("UNKNOWN") },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            // Bottom tactile action row: Scan Now + Trust All (when newCount > 0)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val scanInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                        .calmPressScale(scanInteraction)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = scanInteraction,
                            indication = androidx.compose.material3.ripple(),
                            enabled = !isScanning,
                            onClick = onScanDevices
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.RefreshCw,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .size(15.dp)
                                .graphicsLayer { rotationZ = radarSweepAngle }
                        )
                        Text(
                            text = stringResource(if (isScanning) R.string.device_scanning else R.string.scan_now),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (newCount > 0) {
                    val trustInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                            .calmPressScale(trustInteraction)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .clickable(
                                interactionSource = trustInteraction,
                                indication = androidx.compose.material3.ripple(),
                                onClick = onTrustAllDevices
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Lucide.ShieldCheck,
                                contentDescription = null,
                                tint = p.sageDeep,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.trust_all_devices_count, newCount),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = p.sageDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Sleek 3dp integrated glowing scan line along the bottom edge of the hero card (zero layout jump)
        if (isScanning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = Color(0xFF86EFAC),
                trackColor = Color.White.copy(alpha = 0.14f)
            )
        }
    }
}

@Composable
private fun HeroGlassStatTile(
    count: Int,
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.12f),
        animationSpec = CalmMotion.colorTween,
        label = "heroStatBg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.16f),
        animationSpec = CalmMotion.colorTween,
        label = "heroStatBorder"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CalmLtrText(
            text = count.toString(),
            style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Black),
            color = if (count > 0 || selected) accent else Color.White.copy(alpha = 0.72f)
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = Color.White.copy(alpha = if (selected) 1f else 0.84f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NewDevicesReviewCard(
    reviewDevice: ClientDevice,
    newCount: Int,
    onOpenIconPicker: () -> Unit,
    onTrustOne: () -> Unit,
    onPauseOne: () -> Unit,
    onTrustAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val cleanTitle = cleanDeviceTitle(reviewDevice)

    CalmCard(
        modifier = modifier,
        borderColor = p.orange.border,
        background = p.card
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalmIconBox(
                icon = resolveDeviceIcon(reviewDevice),
                tone = p.orange,
                size = 46.dp,
                corner = 15.dp,
                iconSize = 22.dp,
                onClick = onOpenIconPicker
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.device_review_eyebrow),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.orange.text
                )
                Text(
                    text = if (newCount > 1) {
                        stringResource(R.string.device_review_title_many, newCount)
                    } else {
                        stringResource(R.string.device_review_title)
                    },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.device_review_sub,
                        "$cleanTitle • ${reviewDevice.ip.ifBlank { reviewDevice.baseBandLabel }}",
                        reviewTimeLabel(reviewDevice.lastSeenMillis)
                    ),
                    fontSize = 11.5.sp,
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CalmSoftButton(
                text = stringResource(R.string.trust_device),
                tone = p.green,
                icon = Lucide.Check,
                onClick = onTrustOne,
                modifier = Modifier.weight(1f)
            )
            CalmSoftButton(
                text = stringResource(R.string.device_pause_short),
                tone = p.sand,
                icon = Lucide.Ban,
                onClick = onPauseOne,
                modifier = Modifier.weight(1f)
            )
        }

        if (newCount > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            CalmSoftButton(
                text = stringResource(R.string.trust_all_devices_count, newCount),
                tone = p.blue,
                icon = Lucide.ShieldCheck,
                onClick = onTrustAll,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Pro-grade Zero-Clipping Device Card (UniFi / Fing / eero layout):
 * - Row 1: Crisp status-colored icon + full-width title & accurate type/IP + compact status/chevron
 * - Row 2: Full-width wrapping FlowRow for Band, SSID/AP, Group, and Guest badges (zero mid-word clipping!)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceItemCard(
    dev: ClientDevice,
    isTimed: Boolean,
    remMinutes: Int,
    showDetails: Boolean,
    apNameByBssid: Map<String, String>,
    onToggleExpand: () -> Unit,
    onTapIcon: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onTrust: () -> Unit,
    onEdit: () -> Unit,
    onWakeOnLan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val statusTone = deviceStatusTone(dev, isTimed)
    val bandTone = deviceBandTone(dev)
    val networkSsid = dev.networkSsid
    val cleanTitle = cleanDeviceTitle(dev)
    val typeLabel = friendlyDeviceTypeLabel(dev)
    val apLabel = dev.connectedApBssid?.takeIf { it.isNotBlank() }?.let { bssid ->
        val apName = apNameByBssid[bssid.uppercase()]
        if (!apName.isNullOrBlank()) {
            stringResource(R.string.device_ap_named, apName)
        } else {
            stringResource(R.string.device_ap_generic)
        }
    }
    val hasRealMac = !OfflineLanScanner.isSyntheticMac(dev.mac) && dev.mac.isNotBlank()
    val needsAttentionPill = isTimed || dev.isBlocked || !dev.isTrusted || !dev.isOnline
    val attentionPillText = when {
        isTimed -> stringResource(R.string.device_pill_timed, formatDurationLabel(remMinutes))
        dev.isBlocked -> stringResource(R.string.device_pill_paused)
        !dev.isTrusted -> stringResource(R.string.device_pill_new)
        !dev.isOnline -> stringResource(R.string.device_pill_offline)
        else -> ""
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (showDetails) 180f else 0f,
        animationSpec = CalmMotion.snappySpring,
        label = "chevronRot_${dev.mac}"
    )

    CalmCard(
        modifier = modifier,
        onClick = onToggleExpand,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        borderColor = when {
            isTimed || (!dev.isTrusted && !dev.isBlocked) -> statusTone.border
            showDetails -> p.sageBorder
            else -> p.border
        }
    ) {
        // Row 1: Icon + Spacious Title & Subtitle + Compact Trailing Indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                CalmIconBox(
                    icon = resolveDeviceIcon(dev),
                    tone = statusTone,
                    size = 46.dp,
                    corner = 15.dp,
                    iconSize = 21.dp,
                    onClick = onTapIcon
                )
                val dotColor = when {
                    isTimed || dev.isBlocked -> p.danger.text
                    !dev.isTrusted -> p.orange.text
                    dev.isOnline -> p.sage
                    else -> p.faint.copy(alpha = 0.55f)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(2.dp, p.card, CircleShape)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cleanTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(
                        text = typeLabel,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .alignByBaseline()
                    )
                    if (dev.ip.isNotBlank()) {
                        Text(
                            text = "•",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = p.faint,
                            modifier = Modifier.alignByBaseline()
                        )
                        CalmLtrText(
                            text = dev.ip,
                            style = TextStyle(
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = p.muted,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (needsAttentionPill) {
                    CalmPill(text = attentionPillText, tone = statusTone)
                }
                Icon(
                    imageVector = Lucide.ChevronDown,
                    contentDescription = null,
                    tint = p.faint,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }

        // Row 2: Full-width wrapping FlowRow for Band, SSID/AP, Group & Guest tags (zero clipping & uniform vertical alignment!)
        Spacer(modifier = Modifier.height(9.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val tagAlign = Modifier.align(Alignment.CenterVertically)
            DeviceMiniTag(
                text = dev.baseBandLabel,
                tone = bandTone,
                icon = if (dev.isEthernet) Lucide.Router else Lucide.Wifi,
                ltrText = true,
                modifier = tagAlign
            )
            if (!networkSsid.isNullOrBlank()) {
                DeviceMiniTag(
                    text = networkSsid,
                    tone = CalmTone(soft = p.cardSoft, border = p.border, text = p.text),
                    ltrText = true,
                    modifier = tagAlign
                )
            }
            if (!apLabel.isNullOrBlank()) {
                DeviceMiniTag(
                    text = apLabel,
                    tone = CalmTone(soft = p.cardSoft, border = p.border, text = p.muted),
                    icon = Lucide.Radio,
                    modifier = tagAlign
                )
            }
            dev.parentalGroup?.takeIf { it.isNotBlank() }?.let { group ->
                DeviceMiniTag(
                    text = group,
                    tone = p.blue,
                    icon = Lucide.Users,
                    modifier = tagAlign
                )
            }
            if (dev.isGuestWifi) {
                DeviceMiniTag(
                    text = stringResource(R.string.home_action_guest),
                    tone = p.purple,
                    modifier = tagAlign
                )
            }
        }

        // Expanded Drawer: Timed banner + 2x2 Bento Spec Grid + Crisp Action Buttons
        AnimatedVisibility(
            visible = showDetails,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(color = p.border)

                if (isTimed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.orange.soft)
                            .border(1.dp, p.orange.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Clock,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = p.orange.text
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = stringResource(
                                R.string.device_timed_notice,
                                formatDurationLabel(remMinutes)
                            ),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.orange.text
                        )
                    }
                }

                // 2x2 Technical Specs Bento Grid
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        DeviceSpecTile(
                            label = stringResource(R.string.device_spec_ip),
                            value = dev.ip.ifBlank { "—" },
                            ltrValue = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        DeviceSpecTile(
                            label = stringResource(R.string.device_spec_mac),
                            value = if (hasRealMac) dev.mac else stringResource(R.string.device_mac_private_short),
                            ltrValue = hasRealMac,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        DeviceSpecTile(
                            label = stringResource(R.string.device_spec_vendor),
                            value = dev.vendor.ifBlank { "—" },
                            accentColor = p.sageText,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        DeviceSpecTile(
                            label = stringResource(R.string.device_spec_band),
                            value = if (!networkSsid.isNullOrBlank()) {
                                "${dev.baseBandLabel} • $networkSsid"
                            } else {
                                dev.baseBandLabel
                            },
                            accentColor = bandTone.text,
                            ltrValue = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    if (dev.hostname.isNotBlank() && !dev.hostname.equals(cleanTitle, ignoreCase = true)) {
                        DeviceSpecTile(
                            label = stringResource(R.string.device_spec_host),
                            value = dev.hostname,
                            ltrValue = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Primary Actions Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dev.isBlocked) {
                        CalmSoftButton(
                            text = stringResource(R.string.device_resume_now),
                            tone = p.green,
                            icon = Lucide.Play,
                            onClick = onResume,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        CalmSoftButton(
                            text = stringResource(R.string.device_pause_action),
                            tone = p.sand,
                            icon = Lucide.CirclePause,
                            onClick = onPause,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!dev.isTrusted && !dev.isBlocked) {
                        CalmSoftButton(
                            text = stringResource(R.string.trust_device),
                            tone = p.green,
                            icon = Lucide.CircleCheck,
                            onClick = onTrust,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    CalmSoftButton(
                        text = stringResource(R.string.device_edit_action),
                        tone = p.blue,
                        icon = Lucide.Pencil,
                        onClick = onEdit,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Secondary Actions Row
                val showGroupBtn = dev.parentalGroup.isNullOrBlank() && dev.isTrusted
                if (showGroupBtn || hasRealMac) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showGroupBtn) {
                            CalmSoftButton(
                                text = stringResource(R.string.device_group_button),
                                tone = p.blue,
                                icon = Lucide.Users,
                                onClick = onEdit,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (hasRealMac) {
                            CalmSoftButton(
                                text = stringResource(R.string.wake_on_lan),
                                tone = p.green,
                                icon = Lucide.Power,
                                onClick = onWakeOnLan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceMiniTag(
    text: String,
    tone: CalmTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    ltrText: Boolean = false
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 26.dp)
            .clip(CircleShape)
            .background(tone.soft)
            .border(1.dp, tone.border, CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tone.text,
                modifier = Modifier.size(12.dp)
            )
        }
        if (ltrText) {
            CalmLtrText(
                text = text,
                style = TextStyle(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = tone.text,
                maxLines = 1
            )
        } else {
            Text(
                text = text,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                color = tone.text,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeviceSpecTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    ltrValue: Boolean = false
) {
    val p = calm()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(p.cardSoft)
            .border(1.dp, p.border, RoundedCornerShape(13.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (ltrValue) {
            CalmLtrText(
                text = value,
                style = TextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor ?: p.text
            )
        } else {
            Text(
                text = value,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor ?: p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun cleanDeviceTitle(dev: ClientDevice): String {
    val raw = dev.displayLabel
    return NotificationHelper.stripDuplicateIpSuffix(raw, dev.ip)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditDeviceDialog(
    device: ClientDevice,
    existingGroups: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String?, String?) -> Unit
) {
    val p = calm()
    var nameInput by remember(device.mac) { mutableStateOf(device.customName.ifBlank { device.hostname }) }
    var selectedGroup by remember(device.mac) { mutableStateOf(device.parentalGroup.orEmpty()) }
    var selectedIcon by remember(device.mac, device.customIcon) { mutableStateOf(device.customIcon) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var creatingNewGroup by remember { mutableStateOf(false) }
    var newGroupInput by remember { mutableStateOf("") }

    val noGroupLabel = stringResource(R.string.device_no_group)
    val createNewLabel = stringResource(R.string.device_create_group)
    val createNewLabelClean = createNewLabel.removePrefix("+").trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text(stringResource(R.string.device_edit_title), fontWeight = FontWeight.Bold, color = p.text) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.device_name_label)) },
                    placeholder = { Text(stringResource(R.string.device_name_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text(
                    text = stringResource(R.string.device_icon_picker_title),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                DeviceIconPickerGrid(
                    selectedKey = selectedIcon,
                    fallbackCategory = device.category,
                    onSelect = { selectedIcon = it },
                    deviceForAutoPreview = device
                )

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = when {
                            creatingNewGroup -> createNewLabelClean
                            selectedGroup.isBlank() -> noGroupLabel
                            else -> selectedGroup
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.device_group_label)) },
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
                            leadingIcon = { Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            text = { Text(createNewLabelClean, fontWeight = FontWeight.SemiBold) },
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
                        label = { Text(stringResource(R.string.device_new_group_label)) },
                        placeholder = { Text(stringResource(R.string.device_new_group_placeholder)) },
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
                            CalmChip(
                                text = grp,
                                selected = selectedGroup.equals(grp, ignoreCase = true),
                                onClick = { selectedGroup = grp }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalGroup = if (creatingNewGroup) {
                        newGroupInput.trim().ifBlank { null }
                    } else {
                        selectedGroup.trim().ifBlank { null }
                    }
                    onSave(nameInput, finalGroup, selectedIcon)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun deviceBandTone(dev: ClientDevice): CalmTone {
    val p = calm()
    return when {
        dev.isGuestWifi -> p.purple
        dev.isEthernet -> p.green
        dev.is5Ghz -> p.blue
        dev.is24Ghz -> p.orange
        else -> p.sand
    }
}

/**
 * Status-driven calm icon tint (never colors trusted 2.4 GHz devices orange like intruder alerts).
 */
@Composable
private fun deviceStatusTone(dev: ClientDevice, isTimed: Boolean): CalmTone {
    val p = calm()
    return when {
        isTimed || dev.isBlocked -> p.sand
        !dev.isTrusted -> p.orange
        !dev.isOnline -> CalmTone(soft = p.cardSoft, text = p.muted, border = p.border)
        dev.isGuestWifi -> p.purple
        else -> p.green
    }
}

@Composable
private fun reviewTimeLabel(timestampMillis: Long): String {
    val diff = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    return when {
        minutes < 1L -> stringResource(R.string.device_time_now)
        minutes < 60L -> stringResource(R.string.device_time_minutes, minutes.toInt())
        hours < 24L -> stringResource(R.string.device_time_hours, hours.toInt())
        else -> stringResource(R.string.device_time_days, (hours / 24L).toInt())
    }
}

@Composable
private fun formatDurationLabel(minutes: Int): String {
    val hours = minutes / 60
    val rem = minutes % 60
    return when {
        minutes == 1 -> stringResource(R.string.duration_one_min)
        minutes == 2 -> stringResource(R.string.duration_two_min)
        minutes < 60 -> stringResource(R.string.duration_minutes, minutes)
        minutes == 60 -> stringResource(R.string.duration_one_hour)
        minutes == 120 -> stringResource(R.string.duration_two_hours)
        minutes % 60 == 0 -> stringResource(R.string.duration_hours, hours)
        else -> stringResource(R.string.duration_hours_minutes, hours, rem)
    }
}

/**
 * Resolves the exact localized type label matching the device's custom or auto-inferred icon
 * (covering all 35 icons including Vacuum, CCTV, Washer, AC, Smart Plug, etc.).
 */
@Composable
private fun friendlyDeviceTypeLabel(dev: ClientDevice): String {
    val customKey = dev.customIcon?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val resolvedKey = customKey ?: inferAutoIconKey(dev)

    if (resolvedKey != "generic") {
        deviceIconOptions.firstOrNull { it.key == resolvedKey }?.let { opt ->
            return stringResource(opt.labelRes)
        }
    }

    return when (dev.category) {
        DeviceCategory.PHONE -> stringResource(R.string.device_type_phone)
        DeviceCategory.LAPTOP -> stringResource(R.string.device_type_laptop)
        DeviceCategory.SMART_TV -> stringResource(R.string.device_type_tv)
        DeviceCategory.STREAMING_BOX -> stringResource(R.string.device_type_streaming)
        DeviceCategory.CONSOLE -> stringResource(R.string.device_type_console)
        DeviceCategory.ACCESS_POINT -> stringResource(R.string.device_type_ap)
        DeviceCategory.PRINTER -> stringResource(R.string.device_type_printer)
        DeviceCategory.IOT -> stringResource(R.string.device_type_iot)
        else -> dev.vendor.takeIf {
            it.isNotBlank() &&
                !it.equals("Unknown Vendor", true) &&
                !it.equals("Unknown", true) &&
                !it.equals("Wi-Fi Device", true)
        } ?: stringResource(R.string.device_type_default)
    }
}
