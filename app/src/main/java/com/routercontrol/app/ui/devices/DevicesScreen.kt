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
import com.routercontrol.app.ui.components.BentoHero3DCard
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

import androidx.compose.ui.platform.LocalConfiguration
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.WifiOff
import com.routercontrol.app.ui.components.CalmEmptyCard
import com.routercontrol.app.ui.components.CalmStatusPill
import com.routercontrol.app.ui.components.CalmTabHero
import com.routercontrol.app.ui.components.ltrIsolate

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

    val byFilter = remember(devices, selectedFilter) {
        when (selectedFilter) {
            "ONLINE" -> devices.filter { it.isOnline && !it.isBlocked }
            "NEW" -> devices.filter { !it.isTrusted && !it.isBlocked }
            "BLOCKED" -> devices.filter { it.isBlocked }
            "BAND_5" -> devices.filter { it.is5Ghz }
            "BAND_24" -> devices.filter { it.is24Ghz }
            else -> devices
        }
    }
    val filtered = remember(byFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val matching = if (q.isBlank()) {
            byFilter
        } else {
            byFilter.filter { dev ->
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
            // Hero
            item(key = "devices_hero") {
                val heroStatus = when {
                    isOffline -> stringResource(R.string.calm_dev_hero_offline)
                    isScanning -> stringResource(R.string.calm_dev_scanning)
                    else -> {
                        val name = networkName.takeIf { it.isNotBlank() } ?: stringResource(R.string.nav_devices)
                        "${ltrIsolate(name)} • ${stringResource(R.string.calm_dev_hero_live)}"
                    }
                }
                CalmTabHero(
                    title = stringResource(
                        if (isOffline) R.string.calm_dev_hero_offline_title else R.string.calm_dev_hero_title
                    ),
                    statusText = heroStatus,
                    drawableRes = R.drawable.img_hero_devices_3d,
                    contentDescription = stringResource(R.string.calm_dev_hero_title),
                    danger = isOffline,
                    isDown = isOffline,
                    isLoading = isScanning && !isOffline,
                    mirrorInRtl = true,
                    minHeight = 142.dp,
                    stageWidth = 126.dp,
                    assetWidth = 112.dp,
                    assetHeight = 86.dp,
                    onTapVisual = onScanDevices,
                    subtitle = if (isOffline) stringResource(R.string.calm_dev_hero_last_attempt) else null
                ) {
                    if (!isOffline) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CalmLtrText(
                                text = onlineCount.toString(),
                                style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Black),
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.calm_dev_hero_online_label),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.calm_dev_hero_total_sub, devices.size),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = Color.White.copy(alpha = 0.76f)
                        )
                    }
                }
            }

            if (isOffline) {
                item(key = "devices_offline_empty") {
                    CalmEmptyCard(
                        icon = Lucide.WifiOff,
                        title = stringResource(R.string.calm_dev_empty_title),
                        subtitle = stringResource(R.string.calm_dev_empty_sub),
                        actionLabel = stringResource(R.string.calm_dev_rescan),
                        onAction = onScanDevices,
                        tone = p.orange
                    )
                }
            } else {
                // Needs review card
                if (reviewDevice != null) {
                    item(key = "review_card") {
                        DevicesReviewCard(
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

                // Search + filter chips
                item(key = "search_and_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.calm_dev_search_placeholder_short),
                                    fontSize = 12.5.sp,
                                    color = p.muted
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
                                            contentDescription = stringResource(R.string.calm_dev_clear_search),
                                            tint = p.muted,
                                            modifier = Modifier.size(17.dp)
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
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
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
                                onClick = { selectedFilter = "ONLINE" }
                            )
                            if (newCount > 0 || selectedFilter == "NEW") {
                                CalmChip(
                                    text = "${stringResource(R.string.filter_new)} $newCount",
                                    selected = selectedFilter == "NEW",
                                    onClick = { selectedFilter = "NEW" },
                                    tone = p.orange
                                )
                            }
                            if (pausedCount > 0 || selectedFilter == "BLOCKED") {
                                CalmChip(
                                    text = "${stringResource(R.string.filter_paused)} $pausedCount",
                                    selected = selectedFilter == "BLOCKED",
                                    onClick = { selectedFilter = "BLOCKED" },
                                    tone = p.sand
                                )
                            }
                            CalmChip(
                                text = ltrIsolate("5 GHz"),
                                selected = selectedFilter == "BAND_5",
                                onClick = { selectedFilter = "BAND_5" },
                                tone = p.blue
                            )
                            CalmChip(
                                text = ltrIsolate("2.4 GHz"),
                                selected = selectedFilter == "BAND_24",
                                onClick = { selectedFilter = "BAND_24" },
                                tone = p.orange
                            )
                        }
                    }
                }

                // Section header
                item(key = "list_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.calm_dev_connected_section, filtered.size),
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.calm_dev_groups_count, allGroups.size),
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showGroupsSheet = true }
                                .padding(horizontal = 8.dp, vertical = 14.dp)
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_devices") {
                        val hasQuery = searchQuery.isNotBlank()
                        CalmEmptyCard(
                            icon = if (hasQuery) Lucide.Search else Lucide.Wifi,
                            title = if (hasQuery) {
                                stringResource(R.string.calm_dev_no_results_title, searchQuery.trim())
                            } else {
                                stringResource(R.string.calm_dev_no_filter_results)
                            },
                            subtitle = stringResource(
                                if (hasQuery) R.string.calm_dev_no_results_sub else R.string.calm_dev_empty_sub
                            ),
                            actionLabel = stringResource(
                                if (hasQuery) R.string.calm_dev_clear_search else R.string.calm_dev_reset_filter
                            ),
                            onAction = {
                                if (hasQuery) searchQuery = "" else selectedFilter = "ALL"
                            },
                            tone = p.orange,
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                items(filtered, key = { it.mac }) { dev ->
                    val isTimed = dev.isTimedPause && (dev.blockedUntilMillis ?: 0L) > nowMillis
                    val remMinutes = if (isTimed) dev.remainingPauseMinutes(nowMillis) else 0
                    val showDetails = dev.mac in expandedDetailsMacs

                    DevicesListCard(
                        dev = dev,
                        isTimed = isTimed,
                        remMinutes = remMinutes,
                        showDetails = showDetails,
                        networkName = networkName,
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
            }

            item { Spacer(modifier = Modifier.height(96.dp)) }
        }
    }

    // Timed Pause Picker Dialog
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

    // Icon picker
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

    // Edit device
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

    // Groups bottom sheet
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
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.Black,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.device_groups_sub),
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = p.muted
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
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
                                color = if (showCreateInline) Color.White else p.green.text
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
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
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
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = p.text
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
                                            lineHeight = 14.sp,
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

@Composable
private fun DevicesReviewCard(
    reviewDevice: ClientDevice,
    newCount: Int,
    onOpenIconPicker: () -> Unit,
    onTrustOne: () -> Unit,
    onPauseOne: () -> Unit,
    onTrustAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    CalmCard(
        modifier = modifier,
        borderColor = p.orange.border,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(p.orange.text)
                )
                Text(
                    text = stringResource(R.string.calm_dev_new_device_eyebrow),
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.orange.text
                )
            }
            Text(
                text = stringResource(R.string.calm_dev_trust_all),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                color = p.sageText,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onTrustAll)
                    .padding(horizontal = 8.dp, vertical = 15.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.orange.soft)
                    .border(1.dp, p.orange.border, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenIconPicker),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = resolveDeviceIcon(reviewDevice),
                    contentDescription = null,
                    tint = p.orange.text,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cleanDeviceTitle(reviewDevice),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Text(
                    text = "${friendlyDeviceTypeLabel(reviewDevice)} • ${ltrIsolate(reviewDevice.band)} • ${ltrIsolate(reviewDevice.ip)}",
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.sageDeep)
                    .clickable(onClick = onTrustOne),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.trust_device),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.sand.soft)
                    .border(1.dp, p.sand.border, RoundedCornerShape(14.dp))
                    .clickable(onClick = onPauseOne),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.device_pause_short),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.sand.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevicesListCard(
    dev: ClientDevice,
    isTimed: Boolean,
    remMinutes: Int,
    showDetails: Boolean,
    networkName: String,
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
    val tone = deviceStatusTone(dev, isTimed)
    val isPaused = dev.isBlocked
    val borderColor = if (isPaused) p.orange.border.copy(alpha = 0.65f) else p.border
    val statusText = when {
        isPaused && isTimed -> stringResource(R.string.calm_dev_paused_minutes, remMinutes)
        isPaused -> stringResource(R.string.calm_dev_paused)
        dev.isOnline -> stringResource(R.string.device_pill_online)
        else -> stringResource(R.string.calm_dev_offline_tag)
    }
    val statusTone = when {
        isPaused -> p.sand
        dev.isOnline -> p.green
        else -> CalmTone(soft = p.cardSoft, text = p.muted, border = p.border)
    }
    val apLabel = dev.connectedApBssid?.let { apNameByBssid[it.uppercase()] } ?: networkName

    CalmCard(
        modifier = modifier,
        onClick = onToggleExpand,
        borderColor = borderColor,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tone.soft)
                    .border(1.dp, tone.border, RoundedCornerShape(14.dp))
                    .clickable(onClick = onTapIcon),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = resolveDeviceIcon(dev),
                    contentDescription = null,
                    tint = tone.text,
                    modifier = Modifier.size(21.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (dev.isOnline && !dev.isBlocked) p.sage else p.sand.text)
                        .border(1.5.dp, p.card, CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cleanDeviceTitle(dev),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Text(
                    text = "${friendlyDeviceTypeLabel(dev)} • ${ltrIsolate(dev.ip)}",
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            CalmStatusPill(
                text = statusText,
                danger = isPaused,
                glowColor = if (isPaused) null else if (dev.isOnline) p.sage else null
            )
        }

        Spacer(modifier = Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                DeviceTag(
                    text = ltrIsolate(dev.band),
                    tone = deviceBandTone(dev)
                )
                dev.parentalGroup?.takeIf { it.isNotBlank() }?.let { grp ->
                    DeviceTag(text = grp, tone = p.blue)
                }
                if (apLabel.isNotBlank()) {
                    DeviceTag(text = ltrIsolate(apLabel), tone = CalmTone(p.cardSoft, p.muted, p.border))
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            if (isPaused) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.green.soft)
                        .border(1.dp, p.green.border, RoundedCornerShape(14.dp))
                        .clickable(onClick = onResume)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.device_resume_now),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.green.text
                    )
                }
            } else {
                Icon(
                    imageVector = if (showDetails) Lucide.ChevronDown else Lucide.ChevronRight,
                    contentDescription = null,
                    tint = p.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(visible = showDetails) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                HorizontalDivider(color = p.border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (!dev.isTrusted && !dev.isBlocked) {
                        SmallDeviceAction(
                            text = stringResource(R.string.trust_device),
                            tone = p.green,
                            onClick = onTrust,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SmallDeviceAction(
                        text = stringResource(if (dev.isBlocked) R.string.device_resume_now else R.string.device_pause_short),
                        tone = if (dev.isBlocked) p.green else p.sand,
                        onClick = if (dev.isBlocked) onResume else onPause,
                        modifier = Modifier.weight(1f)
                    )
                    SmallDeviceAction(
                        text = stringResource(R.string.device_edit_action),
                        tone = p.blue,
                        onClick = onEdit,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!dev.isOnline) {
                    SmallDeviceAction(
                        text = stringResource(R.string.wake_on_lan),
                        tone = p.purple,
                        onClick = onWakeOnLan,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.device_ip_label, dev.ip),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                    Text(
                        text = stringResource(R.string.device_mac_label, dev.mac),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceTag(text: String, tone: CalmTone) {
    Text(
        text = text,
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = tone.text,
        modifier = Modifier
            .clip(CircleShape)
            .background(tone.soft)
            .border(1.dp, tone.border, CircleShape)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun SmallDeviceAction(
    text: String,
    tone: CalmTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tone.soft)
            .border(1.dp, tone.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            color = tone.text,
            textAlign = TextAlign.Center
        )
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
