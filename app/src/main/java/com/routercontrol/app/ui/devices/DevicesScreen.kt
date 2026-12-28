/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.devices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CirclePause
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.X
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmEmptyState
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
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
    apNameByBssid: Map<String, String> = emptyMap(),
    onScanDevices: () -> Unit = {},
    onPauseDevice: (String, Int?) -> Unit,
    onResumeDevice: (String) -> Unit,
    onTrustDevice: (String) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onSetDeviceIcon: (String, String?) -> Unit = { _, _ -> },
    onAssignParentalGroup: (String, String?) -> Unit,
    onPauseGroup: (String, Int?) -> Unit,
    onResumeGroup: (String) -> Unit,
    onWakeOnLan: (String) -> Unit
) {
    val p = calm()
    var selectedFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var editingDevice by remember { mutableStateOf<ClientDevice?>(null) }
    var iconPickerDevice by remember { mutableStateOf<ClientDevice?>(null) }
    var pauseTarget by remember { mutableStateOf<PauseTarget?>(null) }
    var showGroupsSheet by remember { mutableStateOf(false) }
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

    val onlineCount = remember(devices) { devices.count { it.isOnline && !it.isBlocked } }
    val pausedCount = remember(devices) { devices.count { it.isBlocked } }
    val newCount = remember(devices) { devices.count { !it.isTrusted } }

    val filtered = remember(devices, selectedFilter, searchQuery) {
        val byStatus = when (selectedFilter) {
            "ONLINE" -> devices.filter { it.isOnline && !it.isBlocked }
            "BLOCKED" -> devices.filter { it.isBlocked }
            "UNKNOWN" -> devices.filter { !it.isTrusted }
            "BAND_24" -> devices.filter { it.is24Ghz }
            "BAND_5" -> devices.filter { it.is5Ghz }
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
                .thenByDescending { it.isBlocked }
                .thenBy { it.displayLabel.lowercase() }
        )
    }

    val reviewDevice = remember(devices) {
        devices.firstOrNull { !it.isTrusted && it.isOnline } ?: devices.firstOrNull { !it.isTrusted }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Interactive Live Summary Stat Strip (Online / Paused / New)
        item(key = "device_stats_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeviceStatPillCard(
                    count = onlineCount,
                    label = stringResource(R.string.filter_online),
                    tone = p.green,
                    selected = selectedFilter == "ONLINE",
                    onClick = { selectedFilter = if (selectedFilter == "ONLINE") "ALL" else "ONLINE" },
                    modifier = Modifier.weight(1f)
                )
                DeviceStatPillCard(
                    count = pausedCount,
                    label = stringResource(R.string.filter_paused),
                    tone = p.sand,
                    selected = selectedFilter == "BLOCKED",
                    onClick = { selectedFilter = if (selectedFilter == "BLOCKED") "ALL" else "BLOCKED" },
                    modifier = Modifier.weight(1f)
                )
                DeviceStatPillCard(
                    count = newCount,
                    label = stringResource(R.string.filter_new),
                    tone = p.orange,
                    selected = selectedFilter == "UNKNOWN",
                    onClick = { selectedFilter = if (selectedFilter == "UNKNOWN") "ALL" else "UNKNOWN" },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 0b. Instant Search Bar
        item(key = "device_search_bar") {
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
        }
        // 1. New device review card
        if (reviewDevice != null) {
            item(key = "review_card") {
                CalmCard(
                    modifier = Modifier.animateItem(),
                    borderColor = p.orange.border
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = resolveDeviceIcon(reviewDevice),
                            tone = p.orange,
                            size = 44.dp,
                            corner = 15.dp,
                            iconSize = 21.dp,
                            onClick = { iconPickerDevice = reviewDevice }
                        )
                        Spacer(modifier = Modifier.width(11.dp))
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
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    R.string.device_review_sub,
                                    "${reviewDevice.displayLabel} • ${reviewDevice.band}",
                                    reviewTimeLabel(reviewDevice.lastSeenMillis)
                                ),
                                fontSize = 11.sp,
                                color = p.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 1.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(11.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalmSoftButton(
                            text = stringResource(R.string.trust_device),
                            tone = p.green,
                            icon = Lucide.Check,
                            onClick = { onTrustDevice(reviewDevice.mac) },
                            modifier = Modifier.weight(1f)
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.device_pause_short),
                            tone = p.sand,
                            icon = Lucide.Ban,
                            onClick = { pauseTarget = PauseTarget.Device(reviewDevice) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Filter chips + compact Groups button
        item(key = "filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasPausedGroup = pausedGroups.isNotEmpty()
                val grpTone = if (hasPausedGroup) p.orange else p.blue
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(grpTone.soft)
                        .border(1.dp, grpTone.border, CircleShape)
                        .clickable { showGroupsSheet = true }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Users,
                            contentDescription = null,
                            tint = grpTone.text,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (allGroups.isNotEmpty()) {
                                "${stringResource(R.string.device_groups_button_short)} (${allGroups.size})"
                            } else {
                                stringResource(R.string.device_groups_button_short)
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = grpTone.text,
                            maxLines = 1
                        )
                    }
                }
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
                CalmChip(
                    text = stringResource(R.string.filter_paused),
                    selected = selectedFilter == "BLOCKED",
                    onClick = { selectedFilter = "BLOCKED" },
                    tone = p.sand
                )
                CalmChip(
                    text = stringResource(R.string.filter_new),
                    selected = selectedFilter == "UNKNOWN",
                    onClick = { selectedFilter = "UNKNOWN" },
                    tone = p.orange
                )
                CalmChip(
                    text = "2.4 GHz",
                    selected = selectedFilter == "BAND_24",
                    onClick = { selectedFilter = "BAND_24" },
                    tone = p.orange,
                    leadingIcon = Lucide.Wifi
                )
                CalmChip(
                    text = "5 GHz",
                    selected = selectedFilter == "BAND_5",
                    onClick = { selectedFilter = "BAND_5" },
                    tone = p.blue,
                    leadingIcon = Lucide.Wifi
                )
            }
        }

        // 3. Clean section header row (cohesive with device cards below)
        item(key = "list_header") {
            val spinAngle = if (isScanning) {
                val tr = rememberInfiniteTransition(label = "scanSpin")
                tr.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 850, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "scanSpinAngle"
                ).value
            } else {
                0f
            }

            Column(modifier = Modifier.fillMaxWidth()) {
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
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                            .background(p.sageSoft)
                            .border(1.dp, p.sageBorder, CircleShape)
                            .clickable(enabled = !isScanning, onClick = onScanDevices)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Lucide.RefreshCw,
                                contentDescription = null,
                                tint = p.sageText,
                                modifier = Modifier
                                    .size(15.dp)
                                    .graphicsLayer { rotationZ = spinAngle }
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(
                                    if (isScanning) R.string.device_scanning else R.string.scan_now
                                ),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.sageText,
                                maxLines = 1
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = isScanning,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    DeviceScanAnimationBanner(
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty_devices") {
                CalmEmptyState(
                    icon = Lucide.MonitorSmartphone,
                    title = stringResource(R.string.device_empty_filter),
                    subtitle = stringResource(R.string.device_empty_hint),
                    tone = p.green,
                    actionLabel = stringResource(R.string.scan_now),
                    onAction = onScanDevices,
                    modifier = Modifier.animateItem()
                )
            }
        }

        items(filtered, key = { it.mac }) { dev ->
            val isTimed = dev.isTimedPause && (dev.blockedUntilMillis ?: 0L) > nowMillis
            val remMinutes = if (isTimed) dev.remainingPauseMinutes(nowMillis) else 0
            val showDetails = dev.mac in expandedDetailsMacs
            val tone = deviceTone(dev, isTimed)
            val bandTone = deviceBandTone(dev)
            val networkSsid = dev.networkSsid
            val statusText = when {
                isTimed -> stringResource(R.string.device_pill_timed, formatDurationLabel(remMinutes))
                dev.isBlocked -> stringResource(R.string.device_pill_paused)
                !dev.isTrusted -> stringResource(R.string.device_pill_new)
                dev.isOnline -> stringResource(R.string.device_pill_online)
                else -> stringResource(R.string.device_pill_offline)
            }
            val chevronRotation by animateFloatAsState(
                targetValue = if (showDetails) 180f else 0f,
                animationSpec = CalmMotion.snappySpring,
                label = "chevronRot_${dev.mac}"
            )

            CalmCard(
                modifier = Modifier.animateItem(),
                onClick = {
                    expandedDetailsMacs = if (showDetails) {
                        expandedDetailsMacs - dev.mac
                    } else {
                        expandedDetailsMacs + dev.mac
                    }
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                borderColor = when {
                    isTimed || !dev.isTrusted -> tone.border
                    dev.isOnline && (dev.is5Ghz || dev.is24Ghz) -> bandTone.border
                    else -> p.border
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Device icon tinted clearly by 2.4 GHz (amber) vs 5 GHz (blue) vs Ethernet (green)
                    Box {
                        CalmIconBox(
                            icon = resolveDeviceIcon(dev),
                            tone = tone,
                            size = 46.dp,
                            corner = 15.dp,
                            iconSize = 21.dp,
                            onClick = { iconPickerDevice = dev }
                        )
                        val dotColor = when {
                            isTimed || dev.isBlocked -> p.sand.text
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
                    Spacer(modifier = Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.displayLabel,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        // Colored Band Pill (2.4 GHz vs 5 GHz vs Ethernet) + Connected Network Name (SSID)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(bandTone.soft)
                                    .border(1.dp, bandTone.border, CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                CalmLtrText(
                                    text = dev.baseBandLabel,
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                    color = bandTone.text
                                )
                            }
                            if (!networkSsid.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(p.cardSoft)
                                        .border(1.dp, p.border, CircleShape)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Lucide.Wifi,
                                        contentDescription = null,
                                        tint = bandTone.text,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    CalmLtrText(
                                        text = networkSsid,
                                        style = androidx.compose.ui.text.TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = p.text
                                    )
                                }
                            } else {
                                CalmLtrText(
                                    text = dev.ip.ifBlank { friendlyDeviceSubtitle(dev, apNameByBssid) },
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                    color = p.muted
                                )
                            }
                        }
                        val extraGroup = dev.parentalGroup?.takeIf { it.isNotBlank() }
                        if (extraGroup != null || dev.isGuestWifi) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (extraGroup != null) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(p.blue.soft)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Lucide.Users,
                                            contentDescription = null,
                                            tint = p.blue.text,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = extraGroup,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = p.blue.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (dev.isGuestWifi) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(p.purple.soft)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Lucide.Wifi,
                                            contentDescription = null,
                                            tint = p.purple.text,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.home_action_guest),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = p.purple.text,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        CalmPill(text = statusText, tone = tone)
                        Icon(
                            imageVector = Lucide.ChevronDown,
                            contentDescription = null,
                            tint = p.faint,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(18.dp)
                                .graphicsLayer { rotationZ = chevronRotation }
                        )
                    }
                }

                AnimatedVisibility(visible = showDetails) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = p.border)

                        if (isTimed) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(p.orange.soft)
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = Lucide.Clock,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = p.orange.text
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        R.string.device_timed_notice,
                                        formatDurationLabel(remMinutes)
                                    ),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.orange.text
                                )
                            }
                        }

                        // Structured technical info container
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CalmLtrText(
                                text = stringResource(R.string.device_ip_label, dev.ip),
                                style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                                color = p.muted
                            )
                            CalmLtrText(
                                text = if (dev.mac.startsWith("02:A1:", ignoreCase = true)) {
                                    stringResource(R.string.device_mac_hidden)
                                } else {
                                    stringResource(R.string.device_mac_label, dev.mac)
                                },
                                style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                                color = p.muted
                            )
                            CalmLtrText(
                                text = stringResource(R.string.device_vendor_label, dev.vendor),
                                style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = p.sageText
                            )
                            if (dev.hostname.isNotBlank()) {
                                CalmLtrText(
                                    text = stringResource(R.string.device_hostname_label, dev.hostname),
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                                    color = p.muted
                                )
                            }
                            if (!networkSsid.isNullOrBlank()) {
                                CalmLtrText(
                                    text = stringResource(R.string.device_network_label, networkSsid),
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                    color = bandTone.text
                                )
                            }
                            CalmLtrText(
                                text = stringResource(R.string.device_band_label, dev.baseBandLabel),
                                style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                                color = p.muted
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (dev.isBlocked) {
                                CalmSoftButton(
                                    text = stringResource(R.string.device_resume_now),
                                    tone = p.green,
                                    icon = Lucide.Play,
                                    onClick = { onResumeDevice(dev.mac) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                CalmSoftButton(
                                    text = stringResource(R.string.device_pause_action),
                                    tone = p.sand,
                                    icon = Lucide.CirclePause,
                                    onClick = { pauseTarget = PauseTarget.Device(dev) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (!dev.isTrusted) {
                                CalmSoftButton(
                                    text = stringResource(R.string.trust_device),
                                    tone = p.green,
                                    icon = Lucide.CircleCheck,
                                    onClick = { onTrustDevice(dev.mac) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            CalmSoftButton(
                                text = stringResource(R.string.device_edit_action),
                                tone = p.blue,
                                icon = Lucide.Pencil,
                                onClick = { editingDevice = dev },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (dev.parentalGroup.isNullOrBlank() && dev.isTrusted) {
                            CalmSoftButton(
                                text = stringResource(R.string.device_group_button),
                                tone = p.blue,
                                icon = Lucide.Users,
                                onClick = { editingDevice = dev },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CalmSoftButton(
                            text = stringResource(R.string.wake_on_lan),
                            tone = p.green,
                            icon = Lucide.Power,
                            onClick = { onWakeOnLan(dev.mac) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(96.dp)) }
    }

    // 1. Timed Pause Picker Dialog (works for both individual Device & whole Group)
    pauseTarget?.let { target ->
        val titleText = when (target) {
            is PauseTarget.Device -> stringResource(
                R.string.device_pause_title_device,
                target.device.displayLabel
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
            title = { Text(titleText) },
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

    // 3. Dedicated Groups Bottom Sheet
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.Users,
                            tone = p.blue,
                            size = 40.dp,
                            corner = 13.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.device_groups_title),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.device_groups_sub),
                                fontSize = 11.sp,
                                color = p.muted
                            )
                        }
                    }
                    CalmSoftButton(
                        text = stringResource(R.string.device_group_new_short),
                        tone = p.green,
                        icon = Lucide.Plus,
                        onClick = { showCreateInline = !showCreateInline }
                    )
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
                                    text = dev.displayLabel,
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
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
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
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(13.dp)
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
                                                        text = m.displayLabel,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text(stringResource(R.string.device_edit_title)) },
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
                    onSelect = { selectedIcon = it }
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
                    contentColor = androidx.compose.ui.graphics.Color.White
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

@Composable
private fun deviceTone(dev: ClientDevice, isTimed: Boolean): CalmTone {
    val p = calm()
    return when {
        isTimed || dev.isBlocked -> p.sand
        !dev.isTrusted -> p.orange
        !dev.isOnline -> p.sand
        dev.isGuestWifi -> p.purple
        dev.isEthernet -> p.green
        dev.is5Ghz -> p.blue
        dev.is24Ghz -> p.orange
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

@Composable
private fun friendlyDeviceSubtitle(
    dev: ClientDevice,
    apNameByBssid: Map<String, String>
): String {
    val typeLabel = when (dev.category) {
        DeviceCategory.PHONE -> stringResource(R.string.device_type_phone)
        DeviceCategory.LAPTOP -> stringResource(R.string.device_type_laptop)
        DeviceCategory.SMART_TV -> stringResource(R.string.device_type_tv)
        DeviceCategory.STREAMING_BOX -> stringResource(R.string.device_type_streaming)
        DeviceCategory.CONSOLE -> stringResource(R.string.device_type_console)
        DeviceCategory.ACCESS_POINT -> stringResource(R.string.device_type_ap)
        DeviceCategory.PRINTER -> stringResource(R.string.device_type_printer)
        DeviceCategory.IOT -> stringResource(R.string.device_type_iot)
        else -> dev.vendor.takeIf { it.isNotBlank() && !it.equals("Unknown Vendor", true) && !it.equals("Unknown", true) }
            ?: stringResource(R.string.device_type_default)
    }
    val apPart = dev.connectedApBssid?.takeIf { it.isNotBlank() }?.let { bssid ->
        val apName = apNameByBssid[bssid.uppercase()]
        if (!apName.isNullOrBlank()) {
            " • " + stringResource(R.string.device_ap_named, apName)
        } else {
            " • " + stringResource(R.string.device_ap_generic)
        }
    }.orEmpty()
    return "$typeLabel$apPart"
}

@Composable
private fun DeviceStatPillCard(
    count: Int,
    label: String,
    tone: CalmTone,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 62.dp)
            .clip(shape)
            .background(if (selected) tone.soft else p.card)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) tone.border else p.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CalmLtrText(
            text = count.toString(),
            style = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Black),
            color = if (selected || count > 0) tone.text else p.muted
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) tone.text else p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Smooth animated scanning banner shown while actively scanning devices on the LAN. */
@Composable
private fun DeviceScanAnimationBanner(modifier: Modifier = Modifier) {
    val p = calm()
    val transition = rememberInfiniteTransition(label = "deviceLanScanAnim")
    val wave1 by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanWave1"
    )
    val wave2 by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, delayMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanWave2"
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanSweep"
    )

    CalmCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = p.green.border,
        background = p.sageSoft.copy(alpha = 0.72f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(52.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f - 2.dp.toPx()

                    // Expanding signal rings
                    listOf(wave1, wave2).forEach { progress ->
                        val alpha = (1f - progress).coerceIn(0f, 1f)
                        drawCircle(
                            color = p.sage.copy(alpha = alpha * 0.55f),
                            radius = maxR * progress,
                            center = c,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Rotating sweep arc
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to Color.Transparent,
                            0.65f to p.sage.copy(alpha = 0.15f),
                            1f to p.sageDeep
                        ),
                        startAngle = sweepAngle,
                        sweepAngle = 110f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Orbiting discovered-node dot
                    val rad = Math.toRadians(sweepAngle.toDouble())
                    val dotPt = Offset(
                        x = c.x + (maxR * 0.72f * kotlin.math.cos(rad)).toFloat(),
                        y = c.y + (maxR * 0.72f * kotlin.math.sin(rad)).toFloat()
                    )
                    drawCircle(color = p.sageDeep, radius = 3.5.dp.toPx(), center = dotPt)
                }
                Icon(
                    imageVector = Lucide.Wifi,
                    contentDescription = null,
                    tint = p.sageDeep,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.device_scan_banner_title),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.sageText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.device_scan_banner_sub),
                    fontSize = 11.5.sp,
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.height(7.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = p.sageDeep,
                    trackColor = p.card
                )
            }
        }
    }
}
