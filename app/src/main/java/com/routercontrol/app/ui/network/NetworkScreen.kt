/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.network

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DnsBenchmarkResult
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterWifiSettings
import com.routercontrol.app.domain.model.WifiChannelScanReport
import com.routercontrol.app.ui.accesspoints.AccessPointsScreen
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.guest.GuestWifiScreen

enum class NetworkTab {
    GUEST_WIFI,
    ACCESS_POINTS,
    ROUTER_SETTINGS
}

/**
 * Unified 3-Tab Network Screen:
 *  - Tab 1: Guest Wi-Fi (master toggle, live connected guest devices, QR share, credentials)
 *  - Tab 2: Access Points (main router root node, live Placement Radar, AP management)
 *  - Tab 3: Router Settings (Global DNS + Best DNS finder, 2.4/5 GHz Channels, Main Wi-Fi SSID & Password)
 */
@Composable
fun NetworkScreen(
    selectedTab: NetworkTab,
    onSelectTab: (NetworkTab) -> Unit,
    guestWifi: GuestWifiState,
    guestManager: TimedGuestWifiManager,
    guestDevices: List<ClientDevice>,
    accessPoints: List<AccessPointNode>,
    mainRouterName: String,
    mainRouterIp: String,
    routerConfig: RouterConfigSnapshot = RouterConfigSnapshot(),
    wifiSettings: RouterWifiSettings = RouterWifiSettings(),
    dnsBenchmarks: List<DnsBenchmarkResult> = emptyList(),
    channelScanReport: WifiChannelScanReport? = null,
    isUpdatingGuestWifi: Boolean = false,
    isDiscoveringAps: Boolean = false,
    isLoadingWifiSettings: Boolean = false,
    isBenchmarkingDns: Boolean = false,
    isScanningChannels: Boolean = false,
    isApplyingRouterSetting: Boolean = false,
    readLiveSignal: () -> Pair<Int, Int>,
    onRefreshGuest: () -> Unit,
    onStartGuest: (String, String, Boolean) -> Unit,
    onDisableGuestWifi: () -> Unit,
    onBlockDevice: (String) -> Unit,
    onEnsureFreshAps: () -> Unit = {},
    onDiscoverAps: () -> Unit,
    onUpdateApAppearance: (AccessPointNode, String, String?) -> Unit = { _, _, _ -> },
    onSaveApCredentials: (AccessPointNode, String, RouterDriverType, Boolean, String, String) -> Unit,
    onRebootAp: (AccessPointNode) -> Unit,
    onRefreshRouterSettings: () -> Unit = {},
    onBenchmarkDns: () -> Unit = {},
    onApplyDns: (String, String, String) -> Unit = { _, _, _ -> },
    onScanWifiChannels: () -> Unit = {},
    onApplyWifiChannel: (Boolean, Int) -> Unit = { _, _ -> },
    onSaveMainWifiCredentials: (Boolean, String, String) -> Unit = { _, _, _ -> },
    onOpenRouterAdminPage: () -> Unit = {}
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val capsuleBg = if (isDark) {
        Brush.verticalGradient(
            listOf(
                lerp(p.card, p.heroStart, 0.36f),
                lerp(p.card, p.heroEnd, 0.44f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(Color.White, p.cardSoft))
    }
    val capsuleBorder = if (isDark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f)))
    } else {
        Brush.verticalGradient(listOf(Color.White, p.sageBorder))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Frosted-glass Segmented 3-Tab Pill Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(capsuleBg)
                .border(1.dp, capsuleBorder, RoundedCornerShape(20.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NetworkSegmentTab(
                title = stringResource(R.string.guest_wifi_title),
                icon = Lucide.Wifi,
                badge = if (guestWifi.isEnabled) "${guestDevices.size}" else null,
                badgeColor = if (guestDevices.isNotEmpty()) p.blue.soft else p.green.soft,
                badgeTextColor = if (guestDevices.isNotEmpty()) p.blue.text else p.green.text,
                selected = selectedTab == NetworkTab.GUEST_WIFI,
                onClick = { onSelectTab(NetworkTab.GUEST_WIFI) },
                modifier = Modifier.weight(1f)
            )
            NetworkSegmentTab(
                title = stringResource(R.string.network_aps_title),
                icon = Lucide.Router,
                badge = "${accessPoints.size + 1}",
                badgeColor = p.sageSoft,
                badgeTextColor = p.sageText,
                selected = selectedTab == NetworkTab.ACCESS_POINTS,
                onClick = { onSelectTab(NetworkTab.ACCESS_POINTS) },
                modifier = Modifier.weight(1f)
            )
            NetworkSegmentTab(
                title = stringResource(R.string.network_router_settings_title),
                icon = Lucide.Settings,
                badge = null,
                badgeColor = p.blue.soft,
                badgeTextColor = p.blue.text,
                selected = selectedTab == NetworkTab.ROUTER_SETTINGS,
                onClick = { onSelectTab(NetworkTab.ROUTER_SETTINGS) },
                modifier = Modifier.weight(1f)
            )
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "networkTabContent"
        ) { tab ->
            when (tab) {
                NetworkTab.GUEST_WIFI -> GuestWifiScreen(
                    guestState = guestWifi,
                    guestManager = guestManager,
                    guestDevices = guestDevices,
                    isUpdating = isUpdatingGuestWifi,
                    bottomSpacerDp = 96,
                    onRefreshGuest = onRefreshGuest,
                    onStartGuest = onStartGuest,
                    onDisableGuest = onDisableGuestWifi,
                    onBlockDevice = onBlockDevice,
                    onBack = {}
                )

                NetworkTab.ACCESS_POINTS -> AccessPointsScreen(
                    mainRouterName = mainRouterName,
                    mainRouterIp = mainRouterIp,
                    accessPoints = accessPoints,
                    isDiscovering = isDiscoveringAps,
                    readLiveSignal = readLiveSignal,
                    onEnsureFreshAps = onEnsureFreshAps,
                    onDiscoverAps = onDiscoverAps,
                    onUpdateApAppearance = onUpdateApAppearance,
                    onSaveApCredentials = onSaveApCredentials,
                    onRebootAp = onRebootAp,
                    bottomSpacerDp = 96
                )

                NetworkTab.ROUTER_SETTINGS -> RouterSettingsScreen(
                    routerModel = mainRouterName,
                    gatewayIp = mainRouterIp,
                    routerConfig = routerConfig,
                    wifiSettings = wifiSettings,
                    dnsBenchmarks = dnsBenchmarks,
                    channelScanReport = channelScanReport,
                    guestManager = guestManager,
                    isLoadingSettings = isLoadingWifiSettings,
                    isBenchmarkingDns = isBenchmarkingDns,
                    isScanningChannels = isScanningChannels,
                    isApplying = isApplyingRouterSetting,
                    onRefreshSettings = onRefreshRouterSettings,
                    onBenchmarkDns = onBenchmarkDns,
                    onApplyDns = onApplyDns,
                    onScanChannels = onScanWifiChannels,
                    onApplyChannel = onApplyWifiChannel,
                    onSaveWifiCredentials = onSaveMainWifiCredentials,
                    onOpenAdminPage = onOpenRouterAdminPage,
                    bottomSpacerDp = 96
                )
            }
        }
    }
}

@Composable
private fun NetworkSegmentTab(
    title: String,
    icon: ImageVector,
    badge: String?,
    badgeColor: Color,
    badgeTextColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val bg by animateColorAsState(
        targetValue = if (selected) p.sageDeep else Color.Transparent,
        label = "networkTabBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else p.muted,
        label = "networkTabFg"
    )
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .then(
                if (selected) {
                    Modifier.shadow(
                        elevation = 5.dp,
                        shape = shape,
                        ambientColor = p.sageDeep.copy(alpha = 0.32f),
                        spotColor = p.sageDeep.copy(alpha = 0.28f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(p.sage, p.sageDeep))
                else Brush.verticalGradient(listOf(bg, bg))
            )
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.08f))),
                        shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            if (!badge.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Color.White.copy(alpha = 0.22f) else badgeColor)
                        .padding(horizontal = 5.dp, vertical = 0.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = if (selected) Color.White else badgeTextColor
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = title,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
            color = fg,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
