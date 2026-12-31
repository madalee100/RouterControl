/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.accesspoints

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.PlacementVerdict
import com.routercontrol.app.domain.model.RouterDriverType
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import com.routercontrol.app.ui.components.BentoHero3DCard
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmTabHero
import com.routercontrol.app.ui.components.ltrIsolate
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.CalmTone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class SimpleSignalTier(
    @StringRes val labelRes: Int,
    @StringRes val tipRes: Int,
    val radiusFraction: Float
) {
    EXCELLENT(
        labelRes = R.string.ap_signal_excellent,
        tipRes = R.string.ap_signal_tip_excellent,
        radiusFraction = 0.44f
    ),
    GOOD(
        labelRes = R.string.ap_signal_good,
        tipRes = R.string.ap_signal_tip_good,
        radiusFraction = 0.66f
    ),
    POOR(
        labelRes = R.string.ap_signal_poor,
        tipRes = R.string.ap_signal_tip_poor,
        radiusFraction = 0.86f
    )
}

private fun signalTierFromVerdict(verdict: PlacementVerdict): SimpleSignalTier = when (verdict) {
    PlacementVerdict.OPTIMAL_SWEET_SPOT -> SimpleSignalTier.EXCELLENT
    PlacementVerdict.TOO_CLOSE_CAN_EXPAND -> SimpleSignalTier.EXCELLENT
    PlacementVerdict.TOO_FAR_MOVE_CLOSER -> SimpleSignalTier.GOOD
    PlacementVerdict.VERY_WEAK_USE_ETHERNET -> SimpleSignalTier.POOR
}

private fun signalTierFromDbm(dbm: Int): SimpleSignalTier = when {
    dbm >= -67 -> SimpleSignalTier.EXCELLENT
    dbm >= -75 -> SimpleSignalTier.GOOD
    else -> SimpleSignalTier.POOR
}

private fun signalTierTone(tier: SimpleSignalTier, p: com.routercontrol.app.ui.theme.CalmPalette): CalmTone =
    when (tier) {
        SimpleSignalTier.EXCELLENT -> p.green
        SimpleSignalTier.GOOD -> p.orange
        SimpleSignalTier.POOR -> p.danger
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessPointsScreen(
    mainRouterName: String,
    mainRouterIp: String,
    accessPoints: List<AccessPointNode>,
    isDiscovering: Boolean = false,
    readLiveSignal: () -> Pair<Int, Int>,
    onEnsureFreshAps: () -> Unit = {},
    onDiscoverAps: () -> Unit,
    onUpdateApAppearance: (AccessPointNode, String, String?) -> Unit = { _, _, _ -> },
    onSaveApCredentials: (AccessPointNode, String, RouterDriverType, Boolean, String, String) -> Unit,
    onRebootAp: (AccessPointNode) -> Unit,
    bottomSpacerDp: Int = 88
) {
    val p = calm()
    var checkingSpot by remember { mutableStateOf(false) }
    var liveDbm by remember { mutableIntStateOf(-60) }
    var apForLoginDialog by remember { mutableStateOf<AccessPointNode?>(null) }
    var apForEditDialog by remember { mutableStateOf<AccessPointNode?>(null) }
    var apForIconPicker by remember { mutableStateOf<AccessPointNode?>(null) }
    var expandedTechMacs by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Automatically verify LAN Access Points once per Wi-Fi session on open (no manual Scan needed)
    LaunchedEffect(Unit) {
        onEnsureFreshAps()
    }

    LaunchedEffect(checkingSpot) {
        while (checkingSpot) {
            val (dbm, _) = readLiveSignal()
            liveDbm = dbm
            delay(1200L)
        }
    }

    val liveTier = signalTierFromDbm(liveDbm)
    val liveTone = signalTierTone(liveTier, p)
    val onlineCount = accessPoints.count { it.isOnline }

    val isArabic = LocalConfiguration.current.locales[0]?.language?.startsWith("ar") == true
    var showMap by remember { mutableStateOf(false) }
    val mainRouterLabel = mainRouterName.ifBlank { stringResource(R.string.ap_home_router_default) }

    val coveragePct = if (accessPoints.isEmpty()) 98 else {
        val avgRssi = accessPoints.map { it.rssiDbm }.average()
        ((avgRssi + 95.0) * 2.2).roundToInt().coerceIn(35, 100)
    }
    val coverageRes = when {
        coveragePct >= 80 -> R.string.calm_net_coverage_good
        coveragePct >= 60 -> R.string.calm_net_coverage_ok
        else -> R.string.calm_net_coverage_bad
    }
    val channel5 = accessPoints.firstOrNull { it.band.contains("5") }?.channel?.toString() ?: "--"
    val interferenceRes = when {
        accessPoints.isEmpty() -> R.string.calm_net_interference_low
        accessPoints.any {
            !it.isOnline || it.placementVerdict == PlacementVerdict.VERY_WEAK_USE_ETHERNET
        } -> R.string.calm_net_interference_high
        accessPoints.any {
            it.placementVerdict == PlacementVerdict.TOO_CLOSE_CAN_EXPAND || it.rssiDbm > -45
        } -> R.string.calm_net_interference_med
        else -> R.string.calm_net_interference_low
    }
    val interferenceTone = when (interferenceRes) {
        R.string.calm_net_interference_high -> p.danger
        R.string.calm_net_interference_med -> p.orange
        else -> p.green
    }

    val tipAp = accessPoints.firstOrNull { it.placementVerdict != PlacementVerdict.OPTIMAL_SWEET_SPOT }
        ?: accessPoints.firstOrNull()
    val tipText = run {
        if (tipAp == null) {
            stringResource(R.string.calm_net_ap_tip_generic)
        } else {
            val advice = if (isArabic) tipAp.placementAdviceAr else tipAp.placementAdviceEn
            if (advice.isNotBlank()) {
                advice
            } else {
                when (tipAp.placementVerdict) {
                    PlacementVerdict.TOO_FAR_MOVE_CLOSER, PlacementVerdict.VERY_WEAK_USE_ETHERNET ->
                        stringResource(R.string.calm_net_ap_tip_far, tipAp.displayLabel)
                    PlacementVerdict.TOO_CLOSE_CAN_EXPAND ->
                        stringResource(R.string.calm_net_ap_tip_close, tipAp.displayLabel)
                    PlacementVerdict.OPTIMAL_SWEET_SPOT ->
                        stringResource(R.string.calm_net_ap_tip_ok, tipAp.displayLabel)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Mesh / Access points hero
        CalmTabHero(
            title = stringResource(R.string.calm_net_aps_hero_title, accessPoints.size + 1),
            statusText = stringResource(coverageRes),
            subtitle = if (accessPoints.isEmpty()) {
                stringResource(R.string.calm_net_aps_hero_sub_zero)
            } else {
                stringResource(R.string.calm_net_aps_hero_sub, accessPoints.size)
            },
            drawableRes = R.drawable.img_hero_mesh_3d,
            contentDescription = stringResource(R.string.network_aps_title),
            danger = accessPoints.isNotEmpty() && onlineCount == 0,
            isDown = accessPoints.isNotEmpty() && onlineCount == 0,
            isLoading = isDiscovering,
            mirrorInRtl = true,
            minHeight = 138.dp,
            stageWidth = 124.dp,
            assetWidth = 112.dp,
            assetHeight = 86.dp,
            onTapVisual = if (!isDiscovering) onDiscoverAps else null
        )

        // 2. Three-stat strip
        CalmCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 11.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatCell(
                    value = ltrIsolate("$coveragePct%"),
                    label = stringResource(R.string.calm_net_stat_coverage),
                    valueColor = if (coveragePct >= 60) p.sageText else p.orange.text,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    value = ltrIsolate(channel5),
                    label = stringResource(R.string.calm_net_stat_channel),
                    valueColor = p.text,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    value = stringResource(interferenceRes),
                    label = stringResource(R.string.calm_net_stat_interference),
                    valueColor = interferenceTone.text,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.calm_net_aps_list, accessPoints.size + 1),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !isDiscovering, onClick = onDiscoverAps),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(
                        if (isDiscovering) R.string.ap_scanning_btn else R.string.calm_net_scan_network
                    ),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.sageText,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // 4. Access points list card
        CalmCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            // Main router row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Router,
                    tone = p.green,
                    size = 40.dp,
                    corner = 13.dp,
                    iconSize = 19.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${ltrIsolate(mainRouterLabel)} ${stringResource(R.string.calm_net_main_ap)}",
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CalmLtrText(
                            text = mainRouterIp,
                            style = TextStyle(fontSize = 10.5.sp),
                            color = p.muted
                        )
                        MiniTag(
                            text = stringResource(R.string.calm_net_ap_primary_tag),
                            tone = p.green
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    SignalBars(onCount = 4, color = p.sage)
                    CalmLtrText(
                        text = "100%",
                        style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = p.muted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            accessPoints.forEach { ap ->
                HorizontalDivider(color = p.border)
                val tier = signalTierFromVerdict(ap.placementVerdict)
                val tone = if (ap.isOnline) signalTierTone(tier, p) else p.danger
                val showTech = ap.bssid in expandedTechMacs
                val pct = if (!ap.isOnline) 0
                else ((ap.rssiDbm + 95.0) * 2.2).roundToInt().coerceIn(15, 100)
                val bars = when {
                    !ap.isOnline -> 0
                    pct >= 85 -> 4
                    pct >= 65 -> 3
                    pct >= 45 -> 2
                    else -> 1
                }
                val tagText = when {
                    !ap.isOnline -> stringResource(R.string.calm_net_ap_offline_tag)
                    ap.placementVerdict == PlacementVerdict.TOO_FAR_MOVE_CLOSER ||
                        ap.placementVerdict == PlacementVerdict.VERY_WEAK_USE_ETHERNET ->
                        stringResource(R.string.calm_net_ap_move_closer)
                    else -> stringResource(tier.labelRes)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedTechMacs = if (showTech) expandedTechMacs - ap.bssid
                            else expandedTechMacs + ap.bssid
                        }
                        .padding(vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = resolveAccessPointIcon(ap),
                            tone = tone,
                            size = 40.dp,
                            corner = 13.dp,
                            iconSize = 19.dp,
                            onClick = { apForIconPicker = ap }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ap.displayLabel,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Row(
                                modifier = Modifier.padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (ap.isOnline) {
                                    Text(
                                        text = "${ltrIsolate(ap.backhaulType)} • ${ltrIsolate(ap.band)}",
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        color = p.muted
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.ap_status_offline),
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        color = p.danger.text
                                    )
                                }
                                MiniTag(text = tagText, tone = tone)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            SignalBars(onCount = bars, color = tone.text)
                            CalmLtrText(
                                text = "$pct%",
                                style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = p.muted,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showTech) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CalmSoftButton(
                                    text = stringResource(R.string.ap_login_btn),
                                    tone = p.purple,
                                    icon = Lucide.KeyRound,
                                    onClick = { apForLoginDialog = ap },
                                    modifier = Modifier.weight(1f)
                                )
                                CalmSoftButton(
                                    text = stringResource(R.string.ap_reboot),
                                    tone = p.blue,
                                    icon = Lucide.RotateCw,
                                    onClick = {
                                        if (ap.needsCredentials) apForLoginDialog = ap
                                        else onRebootAp(ap)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            CalmSoftButton(
                                text = stringResource(R.string.ap_edit_action),
                                tone = p.orange,
                                icon = Lucide.Pencil,
                                onClick = { apForEditDialog = ap },
                                modifier = Modifier.fillMaxWidth()
                            )
                            CalmPill(
                                text = if (ap.isAuthenticated) stringResource(R.string.ap_authenticated)
                                else stringResource(R.string.ap_needs_login),
                                tone = if (ap.isAuthenticated) p.green else p.orange
                            )
                            if (ap.connectedClientsCount > 0) {
                                CalmPill(
                                    text = stringResource(R.string.ap_clients_count, ap.connectedClientsCount),
                                    tone = p.blue
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                CalmLtrText(
                                    text = "IP: ${ap.ipAddress} • ${ap.band} • Ch ${ap.channel}",
                                    style = TextStyle(fontSize = 10.5.sp),
                                    color = p.muted
                                )
                                CalmLtrText(
                                    text = "Signal: ${ap.rssiDbm} dBm • BSSID: ${ap.bssid}",
                                    style = TextStyle(fontSize = 10.5.sp),
                                    color = p.muted
                                )
                                if (ap.vendor.isNotBlank() && ap.vendor != "Unknown") {
                                    CalmLtrText(
                                        text = "Vendor: ${ap.vendor}",
                                        style = TextStyle(fontSize = 10.5.sp),
                                        color = p.sageText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (accessPoints.isEmpty()) {
                HorizontalDivider(color = p.border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ap_empty_title),
                        fontSize = 13.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.ap_empty_sub),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = p.muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // 5. Placement tip
        CalmCard(
            background = p.cardSoft,
            borderColor = p.border,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                CalmIconBox(
                    icon = Lucide.MapPin,
                    tone = p.sand,
                    size = 34.dp,
                    corner = 12.dp,
                    iconSize = 16.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.calm_net_ap_tip_title),
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = tipText,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = p.muted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }

        // 6. Coverage map (collapsed by default)
        CalmCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ap_coverage_map_title),
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(
                            if (checkingSpot) R.string.ap_coverage_map_live_sub
                            else R.string.ap_coverage_map_sub
                        ),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CalmSoftButton(
                    text = stringResource(
                        if (checkingSpot) R.string.ap_check_spot_stop else R.string.ap_check_spot_start
                    ),
                    tone = if (checkingSpot) p.danger else p.green,
                    icon = Lucide.MapPin,
                    onClick = {
                        showMap = true
                        checkingSpot = !checkingSpot
                    }
                )
            }
            AnimatedVisibility(visible = showMap) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    CoveragePlacementMap(
                        mainRouterName = mainRouterLabel,
                        accessPoints = accessPoints,
                        checkingSpot = checkingSpot,
                        liveTier = liveTier,
                        onApClick = { ap -> apForEditDialog = ap }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SignalLegendItem(label = stringResource(R.string.ap_signal_excellent), color = p.sage)
                        SignalLegendItem(label = stringResource(R.string.ap_signal_good), color = p.orange.text)
                        SignalLegendItem(label = stringResource(R.string.ap_signal_poor), color = p.danger.text)
                    }
                    if (checkingSpot) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(liveTone.soft)
                                .border(1.dp, liveTone.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalmIconBox(
                                icon = Lucide.Smartphone,
                                tone = liveTone,
                                size = 34.dp,
                                corner = 11.dp,
                                iconSize = 16.dp
                            )
                            Spacer(modifier = Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(liveTier.labelRes),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = liveTone.text
                                )
                                Text(
                                    text = stringResource(liveTier.tipRes),
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = p.text
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(bottomSpacerDp.dp))
    }


    // Quick 1-Tap Access Point Icon Picker Dialog
    apForIconPicker?.let { ap ->
        AccessPointIconPickerDialog(
            ap = ap,
            onSelect = { iconKey ->
                onUpdateApAppearance(ap, ap.customName, iconKey)
                apForIconPicker = null
            },
            onDismiss = { apForIconPicker = null }
        )
    }

    // Unified Rename + Custom Icon Dialog per Access Point
    apForEditDialog?.let { ap ->
        EditAccessPointDialog(
            ap = ap,
            onDismiss = { apForEditDialog = null },
            onSave = { newName, iconKey ->
                onUpdateApAppearance(ap, newName, iconKey)
                apForEditDialog = null
            }
        )
    }

    // Independent Encrypted Login Dialog per Access Point
    apForLoginDialog?.let { ap ->
        val context = LocalContext.current
        val dialogScope = rememberCoroutineScope()
        var ipInput by remember(ap.bssid) { mutableStateOf(ap.ipAddress) }
        var useMain by remember(ap.bssid) { mutableStateOf(ap.useMainRouterCredentials) }
        var userInput by remember(ap.bssid) { mutableStateOf("admin") }
        var passInput by remember(ap.bssid) { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }
        var saveToPassVault by remember(ap.bssid) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { apForLoginDialog = null },
            containerColor = p.card,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(icon = Lucide.ShieldCheck, tone = p.green, size = 34.dp, corner = 11.dp, iconSize = 18.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${stringResource(R.string.ap_login_title)}: ${ap.displayLabel}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        modifier = Modifier.weight(1f)
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ap_login_keystore_hint),
                        fontSize = 11.5.sp,
                        color = p.muted
                    )
                    OutlinedTextField(
                        value = ipInput,
                        onValueChange = { ipInput = it },
                        label = { Text(stringResource(R.string.ap_ip_address_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.cardSoft)
                            .clickable { useMain = !useMain }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = useMain, onCheckedChange = { useMain = it })
                        Text(stringResource(R.string.ap_use_main_creds), fontSize = 12.5.sp, color = p.text)
                    }
                    if (!useMain) {
                        CalmSoftButton(
                            text = stringResource(R.string.autofill_passkey),
                            tone = p.purple,
                            icon = Lucide.KeyRound,
                            onClick = {
                                dialogScope.launch {
                                    PasskeyCredentialHelper.requestSavedPassword(context).onSuccess { cred ->
                                        userInput = cred.username
                                        passInput = cred.password
                                        if (cred.hostHint.isNotBlank()) ipInput = cred.hostHint
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = userInput,
                            onValueChange = { userInput = it },
                            label = { Text(stringResource(R.string.username)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = { Text(stringResource(R.string.password)) },
                            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPass = !showPass }) {
                                    Icon(
                                        imageVector = if (showPass) Lucide.EyeOff else Lucide.Eye,
                                        contentDescription = null,
                                        tint = p.muted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { saveToPassVault = !saveToPassVault }
                        ) {
                            Checkbox(checked = saveToPassVault, onCheckedChange = { saveToPassVault = it })
                            Text(stringResource(R.string.save_to_passkey), fontSize = 12.sp, color = p.text)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveApCredentials(ap, ipInput, ap.driverType, useMain, userInput, passInput)
                        if (!useMain && saveToPassVault && passInput.isNotBlank()) {
                            dialogScope.launch {
                                PasskeyCredentialHelper.savePasswordToSystemVault(context, userInput, ipInput, passInput)
                            }
                        }
                        apForLoginDialog = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep)
                ) {
                    Text(stringResource(R.string.test_and_save), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { apForLoginDialog = null },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/**
 * Shortens verbose AP names for the concentric coverage map so labels stay readable
 * without ugly mid-word or unclosed-parenthesis truncation.
 * Examples:
 *  - "Access Point Corridor" -> "Corridor"
 *  - "TP-Link (192.168.100.12)" -> "TP-Link .12"
 */
internal fun compactMapLabel(displayLabel: String): String {
    val trimmed = displayLabel.trim()
    if (trimmed.isBlank()) return "AP"

    val ipParenMatch = Regex("""^(.+?)\s*\(\s*\d{1,3}\.\d{1,3}\.\d{1,3}\.(\d{1,3})\s*\)\s*$""")
        .matchEntire(trimmed)
    if (ipParenMatch != null) {
        val base = ipParenMatch.groupValues[1].trim()
        val lastOctet = ipParenMatch.groupValues[2]
        return if (base.isNotBlank()) "$base .$lastOctet" else ".$lastOctet"
    }

    val withoutPrefix = trimmed
        .replace(Regex("""^(?:access\s*point|ap)\s+""", RegexOption.IGNORE_CASE), "")
        .trim()
    return withoutPrefix.ifBlank { trimmed }
}

private data class MapApPlacement(
    val ap: AccessPointNode,
    val tier: SimpleSignalTier,
    val angleRad: Double,
    val radiusFraction: Float
)

/**
 * TP-Link Deco-inspired interactive visual coverage map:
 * - Main router sits at the center emitting gentle Wi-Fi waves.
 * - Concentric colored rings represent Excellent (inner), Good (middle), and Poor (outer) zones.
 * - Every discovered Access Point (and optional live phone dot) sits closer or farther from the
 *   router according to its real signal quality, with compact outward labels that never cover the router.
 */
@Composable
private fun CoveragePlacementMap(
    mainRouterName: String,
    accessPoints: List<AccessPointNode>,
    checkingSpot: Boolean,
    liveTier: SimpleSignalTier,
    onApClick: (AccessPointNode) -> Unit
) {
    val p = calm()
    val density = LocalDensity.current
    val transition = rememberInfiniteTransition(label = "coverageWaves")
    val wave1 by transition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave1"
    )
    val wave2 by transition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, delayMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave2"
    )
    val liveRadius by animateFloatAsState(
        targetValue = liveTier.radiusFraction.coerceAtLeast(0.54f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "livePhoneRadius"
    )
    val liveColor by animateColorAsState(
        targetValue = signalTierTone(liveTier, p).text,
        animationSpec = CalmMotion.colorTween,
        label = "livePhoneColor"
    )

    val apPositions = remember(accessPoints) {
        val tierSeenCounts = mutableMapOf<SimpleSignalTier, Int>()
        val n = accessPoints.size
        accessPoints.mapIndexed { idx, ap ->
            val tier = if (ap.isOnline) signalTierFromVerdict(ap.placementVerdict) else SimpleSignalTier.POOR
            val tierIndex = tierSeenCounts.getOrDefault(tier, 0)
            tierSeenCounts[tier] = tierIndex + 1
            // Spread nodes evenly around the router while keeping bottom-center clear for the Router label
            val angleDeg = when (n) {
                1 -> -35.0
                2 -> if (idx == 0) -150.0 else -30.0
                3 -> when (idx) {
                    0 -> -150.0
                    1 -> -30.0
                    else -> 130.0
                }
                else -> -150.0 + (idx * (360.0 / n))
            }
            // Match ring radii with generous clearance from the 52dp center Router icon
            val staggeredRadius = when (tier) {
                SimpleSignalTier.EXCELLENT -> if (tierIndex % 2 == 0) 0.52f else 0.60f
                SimpleSignalTier.GOOD -> if (tierIndex % 2 == 0) 0.72f else 0.80f
                SimpleSignalTier.POOR -> if (tierIndex % 2 == 0) 0.88f else 0.94f
            }
            MapApPlacement(
                ap = ap,
                tier = tier,
                angleRad = angleDeg * PI / 180.0,
                radiusFraction = staggeredRadius
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.14f)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        p.sageSoft.copy(alpha = 0.75f),
                        p.cardSoft
                    )
                )
            )
            .border(1.dp, p.border, RoundedCornerShape(24.dp))
    ) {
        val mapW = constraints.maxWidth.toFloat()
        val mapH = constraints.maxHeight.toFloat()
        val maxR = minOf(mapW, mapH) * 0.44f
        val apPillOffsetPx = with(density) { 30.dp.roundToPx() }
        val routerPillOffsetPx = with(density) { 38.dp.roundToPx() }
        val phonePillOffsetPx = with(density) { 29.dp.roundToPx() }

        // Animated waves + 3 coverage zones + dashed link lines to APs
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val outerR = minOf(size.width, size.height) * 0.44f

            // Outer Poor zone
            drawCircle(
                color = p.danger.text.copy(alpha = 0.055f),
                radius = outerR,
                center = c
            )
            drawCircle(
                color = p.danger.text.copy(alpha = 0.22f),
                radius = outerR,
                center = c,
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            )

            // Middle Good zone
            drawCircle(
                color = p.orange.text.copy(alpha = 0.065f),
                radius = outerR * 0.74f,
                center = c
            )
            drawCircle(
                color = p.orange.text.copy(alpha = 0.24f),
                radius = outerR * 0.74f,
                center = c,
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            )

            // Inner Excellent zone
            drawCircle(
                color = p.sage.copy(alpha = 0.14f),
                radius = outerR * 0.50f,
                center = c
            )
            drawCircle(
                color = p.sage.copy(alpha = 0.36f),
                radius = outerR * 0.50f,
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Two soft expanding Wi-Fi waves from the router
            listOf(wave1, wave2).forEach { progress ->
                val fade = (1f - progress).coerceIn(0f, 1f)
                drawCircle(
                    color = p.sage.copy(alpha = fade * 0.40f),
                    radius = outerR * progress,
                    center = c,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Dashed link line from Router to each discovered AP
            apPositions.forEach { placement ->
                val ap = placement.ap
                val tier = placement.tier
                val rad = placement.angleRad
                val r = maxR * placement.radiusFraction
                val target = Offset(
                    x = c.x + (r * cos(rad)).toFloat(),
                    y = c.y + (r * sin(rad)).toFloat()
                )
                val lineColor = if (ap.isOnline) {
                    when (tier) {
                        SimpleSignalTier.EXCELLENT -> p.sage
                        SimpleSignalTier.GOOD -> p.orange.text
                        SimpleSignalTier.POOR -> p.danger.text
                    }
                } else {
                    p.danger.text
                }
                drawLine(
                    color = lineColor.copy(alpha = 0.65f),
                    start = c,
                    end = target,
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
            }

            // Dashed link line for live phone spot check
            if (checkingSpot) {
                val liveAngle = 62.0 * PI / 180.0
                val phonePt = Offset(
                    x = c.x + (outerR * liveRadius * cos(liveAngle)).toFloat(),
                    y = c.y + (outerR * liveRadius * sin(liveAngle)).toFloat()
                )
                drawLine(
                    color = liveColor.copy(alpha = 0.72f),
                    start = c,
                    end = phonePt,
                    strokeWidth = 2.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }
        }

        // Center Main Router Icon (exact origin of dashed lines & expanding waves)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(52.dp)
                .shadow(8.dp, CircleShape, ambientColor = p.sageDeep.copy(alpha = 0.35f))
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(p.sage, p.sageDeep)))
                .border(2.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Lucide.Router,
                contentDescription = mainRouterName,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .absoluteOffset { IntOffset(0, routerPillOffsetPx) }
                .clip(CircleShape)
                .background(p.card.copy(alpha = 0.94f))
                .border(1.dp, p.sageBorder, CircleShape)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = stringResource(R.string.ap_map_router_label),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.sageText,
            )
        }

        // Access Point Nodes: icon centered strictly on the dashed line endpoint;
        // compact label pill placed radially outward (above upper nodes, below lower nodes)
        apPositions.forEach { placement ->
            val ap = placement.ap
            val tier = placement.tier
            val rad = placement.angleRad
            val r = maxR * placement.radiusFraction
            val offsetX = (r * cos(rad)).roundToInt()
            val offsetY = (r * sin(rad)).roundToInt()
            val labelAbove = sin(rad) < 0.0
            val labelOffsetY = if (labelAbove) offsetY - apPillOffsetPx else offsetY + apPillOffsetPx
            val nodeTone = if (ap.isOnline) signalTierTone(tier, p) else p.danger
            val shortName = compactMapLabel(ap.displayLabel)

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .absoluteOffset { IntOffset(offsetX, offsetY) }
                    .size(36.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(p.card)
                    .border(2.dp, nodeTone.text, CircleShape)
                    .clickable { onApClick(ap) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = resolveAccessPointIcon(ap),
                    contentDescription = ap.displayLabel,
                    tint = nodeTone.text,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .absoluteOffset { IntOffset(offsetX, labelOffsetY) }
                    .widthIn(max = 106.dp)
                    .clip(CircleShape)
                    .background(p.card.copy(alpha = 0.94f))
                    .border(1.dp, nodeTone.border, CircleShape)
                    .clickable { onApClick(ap) }
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(nodeTone.text)
                )
                Text(
                    text = shortName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = nodeTone.text,
                )
            }
        }

        // Live "Your Phone" Placement Marker
        if (checkingSpot) {
            val liveAngle = 62.0 * PI / 180.0
            val phoneX = (maxR * liveRadius * cos(liveAngle)).roundToInt()
            val phoneY = (maxR * liveRadius * sin(liveAngle)).roundToInt()
            val liveTone = signalTierTone(liveTier, p)

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .absoluteOffset { IntOffset(phoneX, phoneY) }
                    .size(34.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(liveTone.text)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.Smartphone,
                    contentDescription = stringResource(liveTier.labelRes),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .absoluteOffset { IntOffset(phoneX, phoneY + phonePillOffsetPx) }
                    .clip(CircleShape)
                    .background(p.card.copy(alpha = 0.94f))
                    .border(1.dp, liveTone.border, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            ) {
                Text(
                    text = stringResource(liveTier.labelRes),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = liveTone.text,
                )
            }
        }
    }
}

@Composable
private fun SignalLegendItem(label: String, color: Color) {
    val p = calm()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = p.muted,
        )
    }
}
@Composable
private fun StatCell(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Black,
            color = valueColor,
            textAlign = TextAlign.Center
        )
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = p.muted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MiniTag(text: String, tone: CalmTone) {
    Text(
        text = text,
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Bold,
        color = tone.text,
        modifier = Modifier
            .clip(CircleShape)
            .background(tone.soft)
            .border(1.dp, tone.border, CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun SignalBars(onCount: Int, color: Color) {
    val p = calm()
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(4.dp, 7.dp, 10.dp, 13.dp).forEachIndexed { idx, h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (idx < onCount) color else p.border)
            )
        }
    }
}
