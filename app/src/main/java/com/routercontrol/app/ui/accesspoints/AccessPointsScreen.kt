/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.accesspoints

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Radar
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.domain.mesh.PlacementAdvisor
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.PlacementVerdict
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmRadarPulse
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AccessPointsScreen(
    mainRouterName: String,
    mainRouterIp: String,
    accessPoints: List<AccessPointNode>,
    readLiveSignal: () -> Pair<Int, Int>,
    onDiscoverAps: () -> Unit,
    onSaveApCredentials: (AccessPointNode, String, RouterDriverType, Boolean, String, String) -> Unit,
    onRebootAp: (AccessPointNode) -> Unit,
    bottomSpacerDp: Int = 88
) {
    val p = calm()
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var radarActive by remember { mutableStateOf(false) }
    var liveDbm by remember { mutableIntStateOf(-60) }
    var liveLinkMbps by remember { mutableIntStateOf(150) }
    var apForLoginDialog by remember { mutableStateOf<AccessPointNode?>(null) }

    LaunchedEffect(radarActive) {
        while (radarActive) {
            val (dbm, link) = readLiveSignal()
            liveDbm = dbm
            liveLinkMbps = link
            delay(1200L)
        }
    }

    val onlineCount = accessPoints.count { it.isOnline }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Main Router Root Node + Quick Discover
        CalmCard(borderColor = p.green.border) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Router,
                    tone = p.green,
                    size = 46.dp,
                    corner = 15.dp,
                    iconSize = 22.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ap_main_router),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.sageText
                    )
                    Text(
                        text = mainRouterName.ifBlank { stringResource(R.string.ap_home_router_default) },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CalmLtrText(
                        text = mainRouterIp,
                        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = p.muted
                    )
                }
                CalmSoftButton(
                    text = stringResource(R.string.ap_scan_btn),
                    tone = p.blue,
                    icon = Lucide.RefreshCw,
                    onClick = onDiscoverAps
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmPill(
                    text = stringResource(R.string.ap_nodes_count, accessPoints.size + 1),
                    tone = p.green
                )
                CalmPill(
                    text = stringResource(R.string.ap_online_count, onlineCount),
                    tone = if (onlineCount > 0) p.blue else p.sand
                )
            }
        }

        // 2. Interactive Live Placement Radar (Calm Home Walk-Test Sweet Spot Finder)
        val eval = PlacementAdvisor.evaluateSignal(liveDbm, "Wireless")
        val radarTone = when (eval.verdict) {
            PlacementVerdict.OPTIMAL_SWEET_SPOT -> p.green
            PlacementVerdict.TOO_CLOSE_CAN_EXPAND -> p.blue
            PlacementVerdict.TOO_FAR_MOVE_CLOSER -> p.orange
            PlacementVerdict.VERY_WEAK_USE_ETHERNET -> p.danger
        }
        CalmCard(borderColor = if (radarActive) radarTone.border else p.border) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Radar,
                    tone = radarTone,
                    size = 40.dp,
                    corner = 14.dp,
                    iconSize = 20.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ap_placement_radar),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.ap_radar_sub),
                        fontSize = 11.sp,
                        color = p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CalmSoftButton(
                    text = stringResource(if (radarActive) R.string.ap_radar_stop else R.string.ap_radar_start),
                    tone = if (radarActive) p.danger else p.green,
                    icon = Lucide.Radar,
                    onClick = { radarActive = !radarActive }
                )
            }

            AnimatedVisibility(
                visible = radarActive,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CalmRadarPulse(
                            signalDbm = liveDbm,
                            color = radarTone.text,
                            active = radarActive,
                            modifier = Modifier.size(74.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CalmLtrText(
                                text = "$liveDbm dBm",
                                style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                                color = radarTone.text
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CalmPill(text = "$liveLinkMbps Mbps", tone = p.blue)
                                CalmPill(text = "${eval.scorePercent}%", tone = radarTone)
                            }
                        }
                    }
                    CalmProgressBar(
                        progress = eval.scorePercent / 100f,
                        height = 10.dp,
                        startColor = radarTone.text.copy(alpha = 0.72f),
                        endColor = radarTone.text
                    )
                    Text(
                        text = if (isArabic) eval.adviceAr else eval.adviceEn,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = radarTone.text
                    )
                }
            }
        }

        // 3. Discovered Access Point Cards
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
            accessPoints.forEach { ap ->
                val verdictTone = when (ap.placementVerdict) {
                    PlacementVerdict.OPTIMAL_SWEET_SPOT -> p.green
                    PlacementVerdict.TOO_CLOSE_CAN_EXPAND -> p.blue
                    PlacementVerdict.TOO_FAR_MOVE_CLOSER -> p.orange
                    PlacementVerdict.VERY_WEAK_USE_ETHERNET -> p.danger
                }
                CalmCard(borderColor = if (ap.isOnline) verdictTone.border else p.danger.border) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = Lucide.Wifi,
                            tone = if (ap.isOnline) verdictTone else p.danger,
                            size = 42.dp,
                            corner = 14.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ap.name.ifBlank { ap.ssid.ifBlank { ap.ipAddress } },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = p.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            CalmLtrText(
                                text = "${ap.ipAddress} • ${ap.band} • Ch ${ap.channel}",
                                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                color = p.muted,
                                maxLines = 1
                            )
                        }
                        CalmPill(
                            text = if (ap.isOnline) "${ap.rssiDbm} dBm" else stringResource(R.string.ap_status_offline),
                            tone = if (ap.isOnline) verdictTone else p.danger
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmPill(
                            text = if (ap.isAuthenticated) stringResource(R.string.ap_authenticated)
                            else stringResource(R.string.ap_needs_login),
                            tone = if (ap.isAuthenticated) p.green else p.orange
                        )
                        if (ap.vendor.isNotBlank() && ap.vendor != "Unknown") {
                            CalmPill(text = ap.vendor, tone = p.sand)
                        }
                        if (ap.connectedClientsCount > 0) {
                            CalmPill(
                                text = stringResource(R.string.ap_clients_count, ap.connectedClientsCount),
                                tone = p.blue
                            )
                        }
                    }

                    val advice = if (isArabic) ap.placementAdviceAr else ap.placementAdviceEn
                    if (advice.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = advice,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = verdictTone.text
                        )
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

    // Independent Encrypted Login Dialog per Access Point
    apForLoginDialog?.let { ap ->
        val context = LocalContext.current
        val dialogScope = rememberCoroutineScope()
        var ipInput by remember(ap.bssid) { mutableStateOf(ap.ipAddress) }
        var useMain by remember(ap.bssid) { mutableStateOf(ap.useMainRouterCredentials) }
        var userInput by remember(ap.bssid) { mutableStateOf("admin") }
        var passInput by remember(ap.bssid) { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }
        var saveToPassVault by remember(ap.bssid) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { apForLoginDialog = null },
            containerColor = p.card,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(icon = Lucide.ShieldCheck, tone = p.green, size = 34.dp, corner = 11.dp, iconSize = 18.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${stringResource(R.string.ap_login_title)}: ${ap.name}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
