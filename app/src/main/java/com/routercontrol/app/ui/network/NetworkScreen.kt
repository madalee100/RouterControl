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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.routercontrol.app.ui.components.ltrIsolate
import com.routercontrol.app.ui.guest.GuestWifiScreen

enum class NetworkTab {
    GUEST_WIFI,
    ACCESS_POINTS,
    ROUTER_SETTINGS
}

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
    onOpenRouterAdminPage: () -> Unit = {},
    canRenewWanIp: Boolean = false,
    isRenewingWanIp: Boolean = false,
    onRenewWanIp: () -> Unit = {}
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val capsuleBg = if (isDark) {
        Brush.verticalGradient(listOf(lerp(p.cardSoft, p.card, 0.4f), p.card))
    } else {
        Brush.verticalGradient(listOf(p.card, p.card))
    }

    val hasAccessPoints = accessPoints.isNotEmpty()
    val effectiveTab = if (selectedTab == NetworkTab.ACCESS_POINTS && !hasAccessPoints) {
        NetworkTab.GUEST_WIFI
    } else {
        selectedTab
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Glass segment switcher (Access Points tab hidden when none are found)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(capsuleBg)
                .border(1.dp, p.border, RoundedCornerShape(20.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NetworkSegmentTab(
                title = stringResource(R.string.calm_net_guest_tab),
                icon = Lucide.Wifi,
                badge = if (guestWifi.isEnabled) guestDevices.size.toString() else null,
                selected = effectiveTab == NetworkTab.GUEST_WIFI,
                onClick = { onSelectTab(NetworkTab.GUEST_WIFI) },
                modifier = Modifier.weight(1f)
            )
            if (hasAccessPoints) {
                NetworkSegmentTab(
                    title = stringResource(R.string.calm_net_aps_tab),
                    icon = Lucide.Router,
                    badge = accessPoints.size.toString(),
                    selected = effectiveTab == NetworkTab.ACCESS_POINTS,
                    onClick = { onSelectTab(NetworkTab.ACCESS_POINTS) },
                    modifier = Modifier.weight(1f)
                )
            }
            NetworkSegmentTab(
                title = stringResource(R.string.calm_net_settings_tab),
                icon = Lucide.Settings,
                badge = null,
                selected = effectiveTab == NetworkTab.ROUTER_SETTINGS,
                onClick = { onSelectTab(NetworkTab.ROUTER_SETTINGS) },
                modifier = Modifier.weight(1f)
            )
        }

        AnimatedContent(
            targetState = effectiveTab,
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
                    canRenewWanIp = canRenewWanIp,
                    isRenewingWanIp = isRenewingWanIp,
                    onRenewWanIp = onRenewWanIp,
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
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val fg by animateColorAsState(
        targetValue = when {
            selected && isDark -> Color(0xFF0D1C16)
            selected -> Color.White
            else -> p.muted
        },
        label = "networkTabFg"
    )
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 54.dp)
            .clip(shape)
            .background(
                if (selected) {
                    if (isDark) {
                        Brush.verticalGradient(listOf(p.sage, androidx.compose.ui.graphics.lerp(p.sage, p.sageDeep, 0.30f)))
                    } else {
                        Brush.verticalGradient(listOf(p.sage, p.sageDeep))
                    }
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                1.dp,
                if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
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
                        .clip(RoundedCornerShape(50))
                        .background(
                            when {
                                selected && isDark -> Color(0x2E0D1C16)
                                selected -> Color.White.copy(alpha = 0.24f)
                                else -> p.green.soft
                            }
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ltrIsolate(badge),
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            selected && isDark -> Color(0xFF0D1C16)
                            selected -> Color.White
                            else -> p.green.text
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = title,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
            color = fg,
            textAlign = TextAlign.Center
        )
    }
}
