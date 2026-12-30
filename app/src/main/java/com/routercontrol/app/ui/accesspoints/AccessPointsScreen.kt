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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. 3D Mesh / Access Points Hero Stage Card
        val meshGlow = when {
            isDiscovering -> Color(0xFF38D9FF)
            accessPoints.isEmpty() -> Color(0xFF38D9FF)
            onlineCount == accessPoints.size -> Color(0xFF34F5A5)
            onlineCount > 0 -> Color(0xFFFFB84D)
            else -> Color(0xFFFF4D79)
        }
        BentoHero3DCard(
            drawableRes = R.drawable.img_hero_mesh_3d,
            visualDescription = stringResource(R.string.network_aps_title),
            glowColor = meshGlow,
            isScanning = isDiscovering,
            onTapVisual = if (!isDiscovering) onDiscoverAps else null,
            visualOverlay = { breathe, _ ->
                // Live glowing front LED slit on the matte-white mesh pod
                val cx = size.width * 0.50f
                val ledCy = 6.dp.toPx() + 84.dp.toPx() * 0.855f
                val ledW = 6.dp.toPx()
                val ledH = 1.8.dp.toPx()
                drawOval(
                    color = meshGlow.copy(alpha = 0.34f + breathe * 0.24f),
                    topLeft = Offset(cx - ledW * 0.85f, ledCy - ledH * 1.4f),
                    size = Size(ledW * 1.70f, ledH * 2.8f)
                )
                drawRoundRect(
                    color = lerp(meshGlow, Color.White, 0.35f + breathe * 0.15f),
                    topLeft = Offset(cx - ledW / 2f, ledCy - ledH / 2f),
                    size = Size(ledW, ledH),
                    cornerRadius = CornerRadius(ledH / 2f, ledH / 2f)
                )
            },
            endCaption = {
                CalmLtrText(
                    text = "${onlineCount + 1} / ${accessPoints.size + 1}",
                    style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.network_aps_title),
                    fontSize = 9.5.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, meshGlow.copy(alpha = 0.42f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CalmPulseDot(color = meshGlow, size = 6.dp, active = true)
                Text(
                    text = mainRouterName.ifBlank { stringResource(R.string.ap_home_router_default) },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.ap_coverage_map_title),
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    if (checkingSpot) R.string.ap_coverage_map_live_sub
                    else R.string.ap_coverage_map_sub
                ),
                fontSize = 11.sp,
                lineHeight = 14.5.sp,
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.20f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .clickable(enabled = !isDiscovering, onClick = onDiscoverAps)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Lucide.RefreshCw,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isDiscovering) R.string.ap_scanning_btn else R.string.ap_scan_btn
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 1. Visual TP-Link-style Wi-Fi Coverage Map (Router in center, APs positioned by signal quality)
        CalmCard(
            borderColor = if (checkingSpot) liveTone.border else p.green.border
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.ap_coverage_map_title),
                    fontSize = 14.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        if (checkingSpot) R.string.ap_coverage_map_live_sub
                        else R.string.ap_coverage_map_sub
                    ),
                    fontSize = 11.5.sp,
                    color = p.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Visual Concentric Signal Map
            CoveragePlacementMap(
                mainRouterName = mainRouterName.ifBlank { stringResource(R.string.ap_home_router_default) },
                accessPoints = accessPoints,
                checkingSpot = checkingSpot,
                liveTier = liveTier,
                onApClick = { ap -> apForEditDialog = ap }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Simple Legend: Excellent / Good / Poor
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SignalLegendItem(label = stringResource(R.string.ap_signal_excellent), color = p.sage)
                SignalLegendItem(label = stringResource(R.string.ap_signal_good), color = p.orange.text)
                SignalLegendItem(label = stringResource(R.string.ap_signal_poor), color = p.danger.text)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Simple Live Status Banner (only when user taps "Check spot")
            AnimatedVisibility(
                visible = checkingSpot,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(liveTone.soft)
                        .border(1.dp, liveTone.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(
                        icon = Lucide.Smartphone,
                        tone = liveTone,
                        size = 38.dp,
                        corner = 12.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(liveTier.labelRes),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Black,
                            color = liveTone.text
                        )
                        Text(
                            text = stringResource(liveTier.tipRes),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = p.text
                        )
                    }
                }
            }

            // Friendly Primary Action Button ("Check spot" instead of "Start Radar")
            CalmSoftButton(
                text = stringResource(
                    if (checkingSpot) R.string.ap_check_spot_stop else R.string.ap_check_spot_start
                ),
                tone = if (checkingSpot) p.danger else p.green,
                icon = Lucide.MapPin,
                onClick = { checkingSpot = !checkingSpot },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 2. Summary Row (Main Router + AP count)
        CalmCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 11.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Router,
                    tone = p.green,
                    size = 40.dp,
                    corner = 13.dp,
                    iconSize = 20.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mainRouterName.ifBlank { stringResource(R.string.ap_home_router_default) },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CalmLtrText(
                        text = mainRouterIp,
                        style = TextStyle(fontSize = 11.sp),
                        color = p.muted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CalmPill(
                    text = stringResource(R.string.ap_online_count, onlineCount),
                    tone = if (onlineCount > 0) p.green else p.sand
                )
            }
        }

        // 3. Discovered Access Point Cards (Clean Status: Excellent / Good / Poor)
        if (accessPoints.isEmpty()) {
            CalmCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmIconBox(icon = Lucide.Wifi, tone = p.sand, size = 48.dp, corner = 16.dp, iconSize = 24.dp)
                    Text(
                        text = stringResource(R.string.ap_empty_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.ap_empty_sub),
                        fontSize = 11.5.sp,
                        color = p.muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Text(
                text = stringResource(R.string.ap_icon_tap_hint),
                fontSize = 11.sp,
                color = p.muted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            accessPoints.forEach { ap ->
                val tier = signalTierFromVerdict(ap.placementVerdict)
                val tone = if (ap.isOnline) signalTierTone(tier, p) else p.danger
                val showTech = ap.bssid in expandedTechMacs

                CalmCard(borderColor = tone.border) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = resolveAccessPointIcon(ap),
                            tone = tone,
                            size = 44.dp,
                            corner = 14.dp,
                            iconSize = 20.dp,
                            onClick = { apForIconPicker = ap }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ap.displayLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = p.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (ap.isOnline) {
                                    if (ap.backhaulType.equals("Ethernet", ignoreCase = true)) {
                                        stringResource(R.string.ap_connected_wired)
                                    } else {
                                        stringResource(tier.tipRes)
                                    }
                                } else {
                                    stringResource(R.string.ap_status_offline)
                                },
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = p.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        CalmPill(
                            text = if (ap.isOnline) stringResource(tier.labelRes)
                            else stringResource(R.string.ap_status_offline),
                            tone = tone
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val centerAlign = Modifier.align(Alignment.CenterVertically)
                        CalmPill(
                            text = if (ap.isAuthenticated) stringResource(R.string.ap_authenticated)
                            else stringResource(R.string.ap_needs_login),
                            tone = if (ap.isAuthenticated) p.green else p.orange,
                            modifier = centerAlign
                        )
                        if (ap.connectedClientsCount > 0) {
                            CalmPill(
                                text = stringResource(R.string.ap_clients_count, ap.connectedClientsCount),
                                tone = p.blue,
                                modifier = centerAlign
                            )
                        }
                        Row(
                            modifier = centerAlign
                                .defaultMinSize(minHeight = 26.dp)
                                .clip(CircleShape)
                                .background(p.blue.soft)
                                .border(1.dp, p.blue.border, CircleShape)
                                .clickable { apForEditDialog = ap }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Lucide.Pencil,
                                contentDescription = stringResource(R.string.ap_edit_action),
                                tint = p.blue.text,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.ap_edit_action),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.blue.text,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            modifier = centerAlign
                                .defaultMinSize(minHeight = 26.dp)
                                .clip(CircleShape)
                                .background(p.cardSoft)
                                .border(1.dp, p.border, CircleShape)
                                .clickable {
                                    expandedTechMacs = if (showTech) expandedTechMacs - ap.bssid else expandedTechMacs + ap.bssid
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ap_tech_details_toggle),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.muted,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = if (showTech) Lucide.ChevronUp else Lucide.ChevronDown,
                                contentDescription = null,
                                tint = p.muted,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showTech) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (ap.customName.isNotBlank() && ap.name.isNotBlank() && !ap.customName.equals(ap.name, ignoreCase = true)) {
                                CalmLtrText(
                                    text = "Model: ${ap.name}",
                                    style = TextStyle(fontSize = 11.sp),
                                    color = p.muted
                                )
                            }
                            CalmLtrText(
                                text = "IP: ${ap.ipAddress} • ${ap.band} • Ch ${ap.channel}",
                                style = TextStyle(fontSize = 11.sp),
                                color = p.muted
                            )
                            CalmLtrText(
                                text = "Signal: ${ap.rssiDbm} dBm • BSSID: ${ap.bssid}",
                                style = TextStyle(fontSize = 11.sp),
                                color = p.muted
                            )
                            if (ap.vendor.isNotBlank() && ap.vendor != "Unknown") {
                                CalmLtrText(
                                    text = "Vendor: ${ap.vendor}",
                                    style = TextStyle(fontSize = 11.sp),
                                    color = p.sageText
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                maxLines = 1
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                    maxLines = 1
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
            maxLines = 1
        )
    }
}
