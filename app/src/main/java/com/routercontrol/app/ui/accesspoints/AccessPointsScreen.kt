/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.accesspoints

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.domain.mesh.PlacementAdvisor
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.PlacementVerdict
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.CompactButtonPadding
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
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
    onRebootAp: (AccessPointNode) -> Unit
) {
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.aps_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onDiscoverAps,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CompactButtonPadding
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ap_discover), maxLines = 1)
                }
            }
        }

        // Main Router Root Node in Topology
        item {
            BentoGlassCard(accentGlow = BrandElectricBlue) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BentoIconBadge(icon = Icons.Rounded.Router, tint = BrandCyanGlow)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "الراوتر الرئيسي: $mainRouterName" else "Main Router: $mainRouterName",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$mainRouterIp • ${accessPoints.size} Access Points",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Interactive Live Placement Radar (Walk-Test Sweet Spot Finder)
        item {
            val eval = PlacementAdvisor.evaluateSignal(liveDbm, "Wireless")
            val radarColor = when (eval.verdict) {
                PlacementVerdict.OPTIMAL_SWEET_SPOT -> AuraEmeraldSafe
                PlacementVerdict.TOO_CLOSE_CAN_EXPAND -> BrandCyanGlow
                PlacementVerdict.TOO_FAR_MOVE_CLOSER -> AuraAmberWarn
                PlacementVerdict.VERY_WEAK_USE_ETHERNET -> AuraCoralDanger
            }
            BentoGlassCard(accentGlow = if (radarActive) radarColor else null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        BentoIconBadge(icon = Icons.Rounded.Radar, tint = radarColor)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.ap_placement_radar),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { radarActive = !radarActive },
                        contentPadding = CompactButtonPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (radarActive) AuraCoralDanger else BrandElectricBlue
                        )
                    ) {
                        Text(
                            if (radarActive) (if (isArabic) "إيقاف" else "Stop")
                            else (if (isArabic) "بدء القياس" else "Start Radar")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isArabic) {
                        "امشِ بالموبايل في مكان الـ Access Point لقياس إشارة الراوتر وتحديد أفضل نقطة (-55 إلى -67 dBm)."
                    } else {
                        "Walk to your Access Point spot to measure main router signal and locate the Sweet Spot (-55 to -67 dBm)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (radarActive) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$liveDbm dBm",
                            style = MaterialTheme.typography.headlineMedium,
                            color = radarColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                        SignalBadgePill("Link $liveLinkMbps Mbps • ${eval.scorePercent}%", radarColor)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { eval.scorePercent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = radarColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isArabic) eval.adviceAr else eval.adviceEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = radarColor
                    )
                }
            }
        }

        // Discovered Access Point Cards (each with Independent Login + Placement Verdict + Reboot)
        items(accessPoints, key = { it.bssid }) { ap ->
            val verdictColor = when (ap.placementVerdict) {
                PlacementVerdict.OPTIMAL_SWEET_SPOT -> AuraEmeraldSafe
                PlacementVerdict.TOO_CLOSE_CAN_EXPAND -> BrandCyanGlow
                PlacementVerdict.TOO_FAR_MOVE_CLOSER -> AuraAmberWarn
                PlacementVerdict.VERY_WEAK_USE_ETHERNET -> AuraCoralDanger
            }
            BentoGlassCard(accentGlow = verdictColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ap.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${ap.ipAddress} • ${ap.vendor} • ${ap.band} (Ch ${ap.channel})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SignalBadgePill("${ap.rssiDbm} dBm", verdictColor)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isArabic) ap.placementAdviceAr else ap.placementAdviceEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = verdictColor
                )

                Spacer(modifier = Modifier.height(8.dp))
                SignalBadgePill(
                    text = if (ap.isAuthenticated) stringResource(R.string.ap_authenticated)
                    else stringResource(R.string.ap_needs_login),
                    color = if (ap.isAuthenticated) AuraEmeraldSafe else AuraAmberWarn
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { apForLoginDialog = ap },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactButtonPadding
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "بيانات الدخول" else "Login", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            if (ap.needsCredentials) apForLoginDialog = ap
                            else onRebootAp(ap)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactButtonPadding,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.ap_reboot), maxLines = 1)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(104.dp)) }
    }

    // Independent Encrypted Login Dialog per Access Point (with Google / Samsung Pass autofill & save)
    apForLoginDialog?.let { ap ->
        val context = LocalContext.current
        val dialogScope = rememberCoroutineScope()
        var ipInput by remember(ap.bssid) { mutableStateOf(ap.ipAddress) }
        var useMain by remember(ap.bssid) { mutableStateOf(ap.useMainRouterCredentials) }
        var userInput by remember(ap.bssid) { mutableStateOf("admin") }
        var passInput by remember(ap.bssid) { mutableStateOf("") }
        var saveToPassVault by remember(ap.bssid) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { apForLoginDialog = null },
            title = { Text("${stringResource(R.string.ap_login_title)}: ${ap.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isArabic) {
                            "يتم تشفير وحفظ بيانات كل Access Point بشكل مستقل داخل Android Keystore (AES-256-GCM) مع دعم Google / Samsung Pass."
                        } else {
                            "Each Access Point's credentials are saved independently with Android Keystore (AES-256-GCM) + Google / Samsung Pass."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = ipInput,
                        onValueChange = { ipInput = it },
                        label = { Text("AP IP Address") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useMain, onCheckedChange = { useMain = it })
                        Text(stringResource(R.string.ap_use_main_creds))
                    }
                    if (!useMain) {
                        OutlinedButton(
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
                        ) {
                            Text(stringResource(R.string.autofill_passkey))
                        }
                        OutlinedTextField(
                            value = userInput,
                            onValueChange = { userInput = it },
                            label = { Text(stringResource(R.string.username)) },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = { Text(stringResource(R.string.password)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = saveToPassVault, onCheckedChange = { saveToPassVault = it })
                            Text(stringResource(R.string.save_to_passkey))
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveApCredentials(ap, ipInput, ap.driverType, useMain, userInput, passInput)
                    if (!useMain && saveToPassVault && passInput.isNotBlank()) {
                        dialogScope.launch {
                            PasskeyCredentialHelper.savePasswordToSystemVault(context, userInput, ipInput, passInput)
                        }
                    }
                    apForLoginDialog = null
                }) {
                    Text(stringResource(R.string.test_and_save))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { apForLoginDialog = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
