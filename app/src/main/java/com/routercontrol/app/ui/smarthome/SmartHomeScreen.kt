/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.smarthome

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.routercontrol.app.ui.components.CalmSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Wifi
import androidx.compose.ui.res.stringResource
import com.routercontrol.app.R
import com.routercontrol.app.core.smarthome.GoogleHomeShortcutPublisher
import com.routercontrol.app.core.smarthome.MiuiBackgroundHelper
import com.routercontrol.app.core.smarthome.RelayConnectionState
import com.routercontrol.app.core.smarthome.RelayDeviceInfo
import com.routercontrol.app.core.smarthome.RelayPairingPayload
import com.routercontrol.app.core.smarthome.SmartHomeCapabilitySet
import com.routercontrol.app.core.smarthome.SmartHomeDeviceRole
import com.routercontrol.app.core.smarthome.SmartHomeExposurePrefs
import com.routercontrol.app.core.smarthome.SmartHomeUiState
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import androidx.compose.ui.text.style.TextAlign
import com.routercontrol.app.ui.components.BentoHero3DCard
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calmSwitchColors
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette
import kotlinx.coroutines.delay

private val CompactBtnPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
private const val GOOGLE_HOME_CONSOLE_URL = "https://console.home.google.com"
private const val ALEXA_CONSOLE_URL = "https://developer.amazon.com/alexa/console/ask"
private const val CLOUDFLARE_DASH_URL = "https://dash.cloudflare.com"
private const val REPO_PRIVACY_URL = "https://github.com/madalee100/RouterControl"
private const val DEFAULT_GOOGLE_CLIENT_ID = "router-control-google"

@Composable
fun SmartHomeScreen(
    state: SmartHomeUiState,
    hardwareCapabilities: SmartHomeCapabilitySet,
    routerModel: String,
    qrGenerator: TimedGuestWifiManager,
    onSelectRole: (SmartHomeDeviceRole) -> Unit,
    onCreateCloudHome: (bridgeUrl: String, role: SmartHomeDeviceRole) -> Unit,
    onPairWithCloudHome: (pairingInput: String, role: SmartHomeDeviceRole) -> Unit,
    onGeneratePairingQr: () -> Unit,
    onRefreshRelays: () -> Unit,
    onSelectActiveRelay: (deviceId: String) -> Unit,
    onRevokeRelay: (deviceId: String) -> Unit,
    onDisconnectCloud: () -> Unit,
    onPingActiveRelay: () -> Unit,
    onUpdateExposure: (SmartHomeExposurePrefs) -> Unit,
    onSyncGoogleShortcuts: () -> Unit,
    onBack: () -> Unit
) {
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language.startsWith("ar")
    val context = LocalContext.current
    val p = LocalCalmPalette.current
    val isXiaomi = remember { MiuiBackgroundHelper.isXiaomiDevice() }
    var ignoringBattery by remember { mutableStateOf(MiuiBackgroundHelper.isIgnoringBatteryOptimizations(context)) }

    var setupTab by remember {
        mutableIntStateOf(if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) 0 else 1)
    }
    var assistantTab by remember { mutableIntStateOf(0) } // 0 = Google Home, 1 = Alexa
    var bridgeUrlInput by remember(state.bridgeUrl) {
        mutableStateOf(state.bridgeUrl.ifBlank { "" })
    }
    var pairingInput by remember { mutableStateOf("") }
    var lastCopiedKey by remember { mutableStateOf<String?>(null) }
    var showCapabilities by remember { mutableStateOf(false) }
    var generatedClientSecret by remember { mutableStateOf(generateOAuthClientSecret()) }

    LaunchedEffect(lastCopiedKey) {
        if (lastCopiedKey != null) {
            delay(1800)
            lastCopiedKey = null
        }
    }

    val normalizedBridgeUrl = remember(state.bridgeUrl, bridgeUrlInput) {
        val raw = state.bridgeUrl.ifBlank { bridgeUrlInput }.trim()
        com.routercontrol.app.core.smarthome.SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(raw)
    }

    val parsedPairing = remember(state.pairingQrPayload) {
        RelayPairingPayload.parse(state.pairingQrPayload)
    }
    val pairingShortCode = parsedPairing?.pairingToken.orEmpty()

    val qrBitmap = remember(state.pairingQrPayload) {
        if (state.pairingQrPayload.isNotBlank()) {
            qrGenerator.generateQrBitmap(state.pairingQrPayload, 420)
        } else {
            null
        }
    }

    LaunchedEffect(state.isPaired) {
        if (state.isPaired) {
            onRefreshRelays()
        }
    }

    fun copyWithFeedback(key: String, label: String, text: String) {
        if (text.isBlank()) return
        copyToClipboard(context, label, text)
        lastCopiedKey = key
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // =====================================================================
        // 0. 3D Smart Home Hub Hero + Quick 3-Step Visual Progress Tracker
        // =====================================================================
        val hubGlow = when {
            state.isPaired && (state.googleLinked || state.alexaLinked) -> Color(0xFF34F5A5)
            state.isPaired -> Color(0xFF38D9FF)
            else -> Color(0xFFC084FC)
        }
        BentoHero3DCard(
            drawableRes = R.drawable.img_hero_smarthome_3d,
            visualDescription = stringResource(R.string.header_title_smarthome),
            glowColor = hubGlow,
            endCaption = {
                Text(
                    text = if (state.isPaired) {
                        stringResource(R.string.sh_stat_cloud)
                    } else {
                        stringResource(R.string.sh_stat_voice)
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            bottomContent = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepStatusChip(
                        number = "1",
                        label = stringResource(R.string.sh_stat_role),
                        done = true,
                        tone = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) p.green else p.blue,
                        modifier = Modifier.weight(1f)
                    )
                    StepStatusChip(
                        number = "2",
                        label = stringResource(R.string.sh_stat_cloud),
                        done = state.isPaired,
                        tone = if (state.isPaired) p.green else p.orange,
                        modifier = Modifier.weight(1f)
                    )
                    StepStatusChip(
                        number = "3",
                        label = stringResource(R.string.sh_stat_voice),
                        done = state.googleLinked || state.alexaLinked,
                        tone = if (state.googleLinked || state.alexaLinked) p.green else p.purple,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, hubGlow.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CalmPulseDot(color = hubGlow, size = 6.dp, active = state.isPaired)
                Text(
                    text = routerModel,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.header_title_smarthome),
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.header_sub_smarthome),
                fontSize = 11.sp,
                lineHeight = 14.5.sp,
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // =====================================================================
        // 1. Device Role Selector (Primary Phone = Zero BG vs Dedicated Hub)
        // =====================================================================
        CalmCard {
            val isHub = state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB
            val roleTone = if (isHub) p.green else p.blue
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    CalmIconBox(
                        icon = if (isHub) Lucide.Radio else Lucide.MonitorSmartphone,
                        tone = roleTone
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.sh_step1_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = state.thisDeviceName.ifBlank { "Android Device" },
                            fontSize = 12.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                CalmPill(
                    text = if (!isHub) {
                        stringResource(R.string.sh_badge_zero_bg)
                    } else {
                        when (state.connectionState) {
                            RelayConnectionState.CONNECTED -> stringResource(R.string.sh_badge_online)
                            RelayConnectionState.CONNECTING, RelayConnectionState.RECONNECTING -> stringResource(R.string.sh_badge_connecting)
                            else -> stringResource(R.string.sh_badge_hub)
                        }
                    },
                    tone = if (isHub && state.connectionState == RelayConnectionState.CONNECTED) {
                        p.green
                    } else if (!isHub) {
                        p.blue
                    } else {
                        p.orange
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoleOptionTile(
                    selected = !isHub,
                    title = stringResource(R.string.sh_role_controller_title),
                    subtitle = stringResource(R.string.sh_role_controller_sub),
                    tone = p.blue,
                    onClick = { onSelectRole(SmartHomeDeviceRole.CONTROLLER) },
                    modifier = Modifier.weight(1f)
                )
                RoleOptionTile(
                    selected = isHub,
                    title = stringResource(R.string.sh_role_hub_title),
                    subtitle = stringResource(R.string.sh_role_hub_sub),
                    tone = p.green,
                    onClick = { onSelectRole(SmartHomeDeviceRole.HOME_RELAY_HUB) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (!isHub) {
                    stringResource(R.string.sh_role_controller_desc)
                } else {
                    stringResource(R.string.sh_role_hub_desc)
                },
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = p.muted
            )

            AnimatedVisibility(visible = isHub) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = p.border)
                    Spacer(modifier = Modifier.height(10.dp))

                    if (state.connectionMessage.isNotBlank()) {
                        Text(
                            text = state.connectionMessage,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.connectionState == RelayConnectionState.CONNECTED) p.sageText else p.orange.text
                        )
                    }
                    if (state.hubBatteryPercent >= 0) {
                        val tempWarn = state.hubBatteryTempC >= 43.0
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append(context.getString(R.string.sh_battery_prefix))
                                append("${state.hubBatteryPercent}%")
                                if (state.hubIsCharging) append(context.getString(R.string.sh_battery_charging))
                                if (state.hubBatteryTempC > 0) append(" • %.1f°C".format(state.hubBatteryTempC))
                                if (tempWarn) append(context.getString(R.string.sh_battery_hot))
                            },
                            fontSize = 11.5.sp,
                            color = if (tempWarn) p.danger.text else p.muted
                        )
                    }
                    if (state.lastCommandSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.sh_last_command, state.lastCommandSummary),
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(if (isXiaomi) R.string.sh_checklist_miui else R.string.sh_checklist_generic),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalmSoftButton(
                            text = stringResource(R.string.sh_btn_battery_exempt),
                            tone = if (ignoringBattery) p.green else p.orange,
                            icon = if (ignoringBattery) Lucide.Check else Lucide.Shield,
                            onClick = {
                                MiuiBackgroundHelper.openIgnoreBatteryOptimization(context)
                                ignoringBattery = MiuiBackgroundHelper.isIgnoringBatteryOptimizations(context)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (isXiaomi) {
                            CalmSoftButton(
                                text = stringResource(R.string.sh_btn_miui_autostart),
                                tone = p.blue,
                                icon = Lucide.Power,
                                onClick = { MiuiBackgroundHelper.openMiuiAutostart(context) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (isXiaomi) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmSoftButton(
                            text = stringResource(R.string.sh_btn_battery_saver),
                            tone = p.purple,
                            icon = Lucide.ExternalLink,
                            onClick = { MiuiBackgroundHelper.openMiuiBatterySaver(context) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.sh_miui_recents_hint),
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                    }
                }
            }
        }

        // =====================================================================
        // 2. Cloud Bridge Setup / Credentials (1-Tap Paste & Copy!)
        // =====================================================================
        CalmCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    CalmIconBox(
                        icon = Lucide.Router,
                        tone = if (state.isPaired) p.green else p.orange
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.sh_step2_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = if (state.isPaired) {
                                stringResource(R.string.sh_step2_connected)
                            } else {
                                stringResource(R.string.sh_step2_disconnected)
                            },
                            fontSize = 12.sp,
                            color = if (state.isPaired) p.sageText else p.muted
                        )
                    }
                }
                if (state.isPaired) {
                    TextButton(onClick = onDisconnectCloud) {
                        Text(
                            text = stringResource(R.string.sh_btn_disconnect),
                            color = p.danger.text,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!state.isPaired) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoleOptionTile(
                        selected = setupTab == 0,
                        title = stringResource(R.string.sh_mode_create_title),
                        subtitle = stringResource(R.string.sh_mode_create_sub),
                        tone = p.green,
                        onClick = { setupTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    RoleOptionTile(
                        selected = setupTab == 1,
                        title = stringResource(R.string.sh_mode_pair_title),
                        subtitle = stringResource(R.string.sh_mode_pair_sub),
                        tone = p.blue,
                        onClick = { setupTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (setupTab == 0) {
                    OutlinedTextField(
                        value = bridgeUrlInput,
                        onValueChange = { bridgeUrlInput = it },
                        label = { Text(stringResource(R.string.sh_worker_url_label)) },
                        placeholder = { Text("https://router-control-cloud-bridge.you.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = {
                                val pasted = readFromClipboard(context)
                                if (pasted.isNotBlank()) bridgeUrlInput = pasted.trim()
                            }) {
                                Text(stringResource(R.string.sh_btn_paste), fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onCreateCloudHome(bridgeUrlInput, state.deviceRole) },
                        enabled = bridgeUrlInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.sageDeep,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) {
                                stringResource(R.string.sh_btn_create_hub)
                            } else {
                                stringResource(R.string.sh_btn_create_controller)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    CalmSoftButton(
                        text = stringResource(R.string.sh_btn_open_cf),
                        tone = p.sand,
                        icon = Lucide.ExternalLink,
                        onClick = { openUrl(context, CLOUDFLARE_DASH_URL) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = pairingInput,
                        onValueChange = { pairingInput = it },
                        label = { Text(stringResource(R.string.sh_pair_input_label)) },
                        placeholder = { Text("routercontrol://pair?b=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = {
                                val pasted = readFromClipboard(context)
                                if (pasted.isNotBlank()) pairingInput = pasted.trim()
                            }) {
                                Text(stringResource(R.string.sh_btn_paste), fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onPairWithCloudHome(pairingInput, state.deviceRole) },
                        enabled = pairingInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.blue.text,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (state.deviceRole == SmartHomeDeviceRole.CONTROLLER) {
                                stringResource(R.string.sh_btn_pair_controller)
                            } else {
                                stringResource(R.string.sh_btn_pair_hub)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Quick copyable Home ID & Link Code right here
                CopyableFieldRow(
                    label = stringResource(R.string.sh_home_id_label),
                    value = state.homeId,
                    copied = lastCopiedKey == "home_id",
                    isArabic = isArabic,
                    onCopy = { copyWithFeedback("home_id", "Home ID", state.homeId) }
                )
                Spacer(modifier = Modifier.height(6.dp))
                CopyableFieldRow(
                    label = stringResource(R.string.sh_worker_url_short),
                    value = normalizedBridgeUrl,
                    copied = lastCopiedKey == "bridge_url",
                    isArabic = isArabic,
                    onCopy = { copyWithFeedback("bridge_url", "Worker URL", normalizedBridgeUrl) }
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmSoftButton(
                        text = stringResource(R.string.sh_btn_pairing_qr),
                        tone = p.blue,
                        icon = Lucide.KeyRound,
                        onClick = onGeneratePairingQr,
                        modifier = Modifier.weight(1f)
                    )
                    CalmSoftButton(
                        text = stringResource(R.string.sh_btn_ping_relay),
                        tone = p.green,
                        icon = Lucide.Wifi,
                        onClick = onPingActiveRelay,
                        modifier = Modifier.weight(1f)
                    )
                }

                AnimatedVisibility(visible = state.pairingQrPayload.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (pairingShortCode.isNotBlank()) {
                            CopyableFieldRow(
                                label = stringResource(R.string.sh_link_code_hint_label),
                                value = pairingShortCode,
                                copied = lastCopiedKey == "short_code",
                                isArabic = isArabic,
                                highlightTone = p.green,
                                onCopy = { copyWithFeedback("short_code", "Link Code", pairingShortCode) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        qrBitmap?.let { bmp ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White)
                                    .padding(12.dp)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Pairing QR",
                                    modifier = Modifier.size(172.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { copyWithFeedback("pair_uri", "RouterControl Pairing", state.pairingQrPayload) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CompactBtnPadding
                            ) {
                                Icon(
                                    if (lastCopiedKey == "pair_uri") Lucide.Check else Lucide.Copy,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (lastCopiedKey == "pair_uri") stringResource(R.string.settings_copied)
                                    else stringResource(R.string.sh_btn_copy_pair_link),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, state.pairingQrPayload)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, null)) }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CompactBtnPadding
                            ) {
                                Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_share), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 3. Multi-Device Relay Selector (when paired)
        // =====================================================================
        if (state.isPaired) {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sh_relays_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.sh_relays_sub),
                            fontSize = 12.sp,
                            color = p.muted
                        )
                    }
                    IconButton(onClick = onRefreshRelays, enabled = !state.isRefreshingRelays) {
                        if (state.isRefreshingRelays) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = p.sageDeep)
                        } else {
                            Icon(Lucide.RefreshCw, contentDescription = "Refresh Relays", modifier = Modifier.size(18.dp), tint = p.text)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (state.registeredRelays.isEmpty()) {
                    Text(
                        text = stringResource(R.string.sh_relays_empty),
                        fontSize = 12.sp,
                        color = p.muted
                    )
                } else {
                    state.registeredRelays.forEach { dev ->
                        RelayDeviceRow(
                            device = dev,
                            isThisDevice = dev.deviceId == state.thisDeviceId,
                            isArabic = isArabic,
                            onSetActive = { onSelectActiveRelay(dev.deviceId) },
                            onRevoke = { onRevokeRelay(dev.deviceId) }
                        )
                    }
                }
            }
        }

        // =====================================================================
        // 4. Guided 1-Tap Google Home & Amazon Alexa Setup (No Puzzles!)
        // =====================================================================
        CalmCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(icon = Lucide.Bot, tone = p.purple)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sh_step3_title),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.sh_step3_sub),
                        fontSize = 12.sp,
                        color = p.muted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Honest explanation banner — prevents searching for a public listing that doesn't exist!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.blue.soft)
                    .border(1.dp, p.blue.border, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Lucide.Info, contentDescription = null, tint = p.blue.text, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.sh_private_bridge_note),
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = p.blue.text
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Segmented Tabs: Google Home | Amazon Alexa
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.cardSoft)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistantTabButton(
                    title = "Google Home",
                    linked = state.googleLinked,
                    selected = assistantTab == 0,
                    tone = p.blue,
                    onClick = { assistantTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                AssistantTabButton(
                    title = "Amazon Alexa",
                    linked = state.alexaLinked,
                    selected = assistantTab == 1,
                    tone = p.green,
                    onClick = { assistantTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(targetState = assistantTab, label = "assistant_tab") { tab ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (normalizedBridgeUrl.isBlank()) {
                        Text(
                            text = if (isArabic) {
                                "⚠️ اكتب رابط Cloudflare Worker فوق الأول عشان الروابط تتجهزلك جاهزة للنسخ."
                            } else {
                                "⚠️ Enter your Cloudflare Worker URL above so every link below auto-fills for 1-tap copy."
                            },
                            fontSize = 12.sp,
                            color = p.orange.text,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val base = normalizedBridgeUrl.ifBlank { "https://YOUR-WORKER.workers.dev" }

                    if (tab == 0) {
                        // Google Home Guided Steps
                        StepHeader(
                            step = "1",
                            text = stringResource(R.string.sh_google_step1)
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.sh_btn_open_google_console),
                            tone = p.blue,
                            icon = Lucide.Globe,
                            onClick = { openUrl(context, GOOGLE_HOME_CONSOLE_URL) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(2.dp))
                        StepHeader(
                            step = "2",
                            text = stringResource(R.string.sh_google_step2)
                        )
                        CopyableFieldRow(
                            label = "Cloud Fulfillment URL",
                            value = "$base/google/fulfillment",
                            copied = lastCopiedKey == "g_fulfill",
                            isArabic = isArabic,
                            enabled = normalizedBridgeUrl.isNotBlank(),
                            onCopy = { copyWithFeedback("g_fulfill", "Fulfillment URL", "$base/google/fulfillment") }
                        )
                        CopyableFieldRow(
                            label = "Authorization URL",
                            value = "$base/oauth/authorize",
                            copied = lastCopiedKey == "g_auth",
                            isArabic = isArabic,
                            enabled = normalizedBridgeUrl.isNotBlank(),
                            onCopy = { copyWithFeedback("g_auth", "Authorization URL", "$base/oauth/authorize") }
                        )
                        CopyableFieldRow(
                            label = "Token URL",
                            value = "$base/oauth/token",
                            copied = lastCopiedKey == "g_token",
                            isArabic = isArabic,
                            enabled = normalizedBridgeUrl.isNotBlank(),
                            onCopy = { copyWithFeedback("g_token", "Token URL", "$base/oauth/token") }
                        )
                        CopyableFieldRow(
                            label = "OAuth Client ID",
                            value = DEFAULT_GOOGLE_CLIENT_ID,
                            copied = lastCopiedKey == "g_client",
                            isArabic = isArabic,
                            onCopy = { copyWithFeedback("g_client", "Client ID", DEFAULT_GOOGLE_CLIENT_ID) }
                        )
                        CopyableFieldRow(
                            label = "OAuth Client Secret",
                            value = generatedClientSecret,
                            copied = lastCopiedKey == "g_secret",
                            isArabic = isArabic,
                            onCopy = { copyWithFeedback("g_secret", "Client Secret", generatedClientSecret) }
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.sh_btn_gen_secret),
                            tone = p.purple,
                            icon = Lucide.RefreshCw,
                            onClick = { generatedClientSecret = generateOAuthClientSecret() },
                            modifier = Modifier.fillMaxWidth()
                        )
                        CopyableFieldRow(
                            label = stringResource(R.string.sh_privacy_url_label),
                            value = REPO_PRIVACY_URL,
                            copied = lastCopiedKey == "g_privacy",
                            isArabic = isArabic,
                            onCopy = { copyWithFeedback("g_privacy", "Privacy Policy", REPO_PRIVACY_URL) }
                        )
                        Text(
                            text = stringResource(R.string.sh_google_icon_note),
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = p.muted
                        )

                        Spacer(modifier = Modifier.height(2.dp))
                        StepHeader(
                            step = "3",
                            text = stringResource(R.string.sh_google_step3)
                        )
                        if (state.isPaired) {
                            CopyableFieldRow(
                                label = "Home ID",
                                value = state.homeId,
                                copied = lastCopiedKey == "g_home_id",
                                isArabic = isArabic,
                                highlightTone = p.green,
                                onCopy = { copyWithFeedback("g_home_id", "Home ID", state.homeId) }
                            )
                            if (pairingShortCode.isNotBlank()) {
                                CopyableFieldRow(
                                    label = stringResource(R.string.sh_link_code_label),
                                    value = pairingShortCode,
                                    copied = lastCopiedKey == "g_code",
                                    isArabic = isArabic,
                                    highlightTone = p.green,
                                    onCopy = { copyWithFeedback("g_code", "Link Code", pairingShortCode) }
                                )
                            } else {
                                CalmSoftButton(
                                    text = stringResource(R.string.sh_btn_gen_link_code),
                                    tone = p.green,
                                    icon = Lucide.KeyRound,
                                    onClick = onGeneratePairingQr,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.sh_complete_step2_hint),
                                fontSize = 11.5.sp,
                                color = p.orange.text
                            )
                        }

                        Button(
                            onClick = { GoogleHomeShortcutPublisher.openGoogleHomeApp(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.blue.text, contentColor = Color.White)
                        ) {
                            Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.sh_btn_open_google_app), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        // Amazon Alexa Guided Steps
                        StepHeader(
                            step = "1",
                            text = stringResource(R.string.sh_alexa_step1)
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.sh_btn_open_alexa_console),
                            tone = p.green,
                            icon = Lucide.Globe,
                            onClick = { openUrl(context, ALEXA_CONSOLE_URL) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        StepHeader(
                            step = "2",
                            text = stringResource(R.string.sh_alexa_step2)
                        )
                        CopyableFieldRow(
                            label = "Alexa Fulfillment Endpoint",
                            value = "$base/alexa/fulfillment",
                            copied = lastCopiedKey == "a_fulfill",
                            isArabic = isArabic,
                            enabled = normalizedBridgeUrl.isNotBlank(),
                            onCopy = { copyWithFeedback("a_fulfill", "Alexa Endpoint", "$base/alexa/fulfillment") }
                        )
                        CopyableFieldRow(
                            label = "Web Authorization URI",
                            value = "$base/oauth/authorize",
                            copied = lastCopiedKey == "a_auth",
                            isArabic = isArabic,
                            enabled = normalizedBridgeUrl.isNotBlank(),
                            onCopy = { copyWithFeedback("a_auth", "Authorization URI", "$base/oauth/authorize") }
                        )
                        CopyableFieldRow(
                            label = "Access Token URI",
                            value = "$base/oauth/token",
                            copied = lastCopiedKey == "a_token",
                            isArabic = isArabic,
                            enabled = normalizedBridgeUrl.isNotBlank(),
                            onCopy = { copyWithFeedback("a_token", "Access Token URI", "$base/oauth/token") }
                        )

                        StepHeader(
                            step = "3",
                            text = stringResource(R.string.sh_alexa_step3)
                        )
                        if (state.isPaired) {
                            CopyableFieldRow(
                                label = "Home ID",
                                value = state.homeId,
                                copied = lastCopiedKey == "a_home_id",
                                isArabic = isArabic,
                                highlightTone = p.green,
                                onCopy = { copyWithFeedback("a_home_id", "Home ID", state.homeId) }
                            )
                            if (pairingShortCode.isNotBlank()) {
                                CopyableFieldRow(
                                    label = stringResource(R.string.sh_link_code_label),
                                    value = pairingShortCode,
                                    copied = lastCopiedKey == "a_code",
                                    isArabic = isArabic,
                                    highlightTone = p.green,
                                    onCopy = { copyWithFeedback("a_code", "Link Code", pairingShortCode) }
                                )
                            } else {
                                CalmSoftButton(
                                    text = stringResource(R.string.sh_btn_gen_link_code),
                                    tone = p.green,
                                    icon = Lucide.KeyRound,
                                    onClick = onGeneratePairingQr,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Button(
                            onClick = { GoogleHomeShortcutPublisher.openAlexaApp(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep, contentColor = Color.White)
                        ) {
                            Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.sh_btn_open_alexa_app), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onSyncGoogleShortcuts,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(15.dp), tint = p.muted)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.sh_btn_sync_shortcuts),
                    color = p.muted,
                    fontSize = 12.sp
                )
            }
        }

        // =====================================================================
        // 5. Honest Exposed Router Capabilities (Collapsible to keep screen calm)
        // =====================================================================
        CalmCard(
            onClick = { showCapabilities = !showCapabilities }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    CalmIconBox(icon = Lucide.ShieldCheck, tone = p.green, size = 38.dp, iconSize = 18.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.sh_exposed_title),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = routerModel,
                            fontSize = 11.5.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (showCapabilities) Lucide.ChevronUp else Lucide.ChevronDown,
                    contentDescription = null,
                    tint = p.muted
                )
            }

            AnimatedVisibility(visible = showCapabilities) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = p.border)
                    Spacer(modifier = Modifier.height(6.dp))
                    val prefs = state.exposurePrefs
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_reboot),
                        supported = hardwareCapabilities.canReboot,
                        checked = hardwareCapabilities.canReboot && prefs.exposeReboot,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeReboot = it)) }
                    )
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_confirm_reboot),
                        supported = hardwareCapabilities.canReboot && prefs.exposeReboot,
                        checked = prefs.requireRebootConfirmation,
                        isArabic = isArabic,
                        icon = Lucide.Lock,
                        onCheckedChange = { onUpdateExposure(prefs.copy(requireRebootConfirmation = it)) }
                    )
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_guest),
                        supported = hardwareCapabilities.canManageGuestWifi,
                        checked = hardwareCapabilities.canManageGuestWifi && prefs.exposeGuestWifi,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeGuestWifi = it)) }
                    )
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_shield),
                        supported = hardwareCapabilities.canToggleFamilyShield,
                        checked = hardwareCapabilities.canToggleFamilyShield && prefs.exposeFamilyShield,
                        isArabic = isArabic,
                        icon = Lucide.Shield,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeFamilyShield = it)) }
                    )
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_speedtest),
                        supported = hardwareCapabilities.canRunSpeedTest,
                        checked = hardwareCapabilities.canRunSpeedTest && prefs.exposeSpeedTest,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeSpeedTest = it)) }
                    )
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_main_wifi),
                        supported = hardwareCapabilities.canToggleMainWifi,
                        checked = hardwareCapabilities.canToggleMainWifi && prefs.exposeMainWifi,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeMainWifi = it)) }
                    )
                    CapabilityToggleRow(
                        title = stringResource(R.string.sh_cap_smart_modes),
                        supported = hardwareCapabilities.canApplySmartModes,
                        checked = hardwareCapabilities.canApplySmartModes && prefs.exposeSmartModes,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeSmartModes = it)) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(72.dp))
    }
}

@Composable
private fun StepStatusChip(
    number: String,
    label: String,
    done: Boolean,
    tone: CalmTone,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(tone.soft)
            .border(1.dp, tone.border, CircleShape)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (done) {
            Icon(Lucide.CircleCheck, contentDescription = null, tint = tone.text, modifier = Modifier.size(14.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(tone.text.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(number, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tone.text)
            }
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = tone.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StepHeader(step: String, text: String) {
    val p = LocalCalmPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(p.sageSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(step, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = p.sageText)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = p.text, lineHeight = 17.sp)
    }
}

@Composable
private fun AssistantTabButton(
    title: String,
    linked: Boolean,
    selected: Boolean,
    tone: CalmTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCalmPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) tone.soft else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) tone.border else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (linked) {
            Icon(Lucide.CircleCheck, contentDescription = null, tint = p.sageText, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = title,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (selected) tone.text else p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CopyableFieldRow(
    label: String,
    value: String,
    copied: Boolean,
    isArabic: Boolean,
    enabled: Boolean = true,
    highlightTone: CalmTone? = null,
    onCopy: () -> Unit
) {
    val p = LocalCalmPalette.current
    val tone = highlightTone ?: p.green
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlightTone != null) tone.soft else p.cardSoft)
            .border(1.dp, if (highlightTone != null) tone.border else p.border, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (highlightTone != null) tone.text else p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) p.text else p.faint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (copied) p.sageSoft else p.card)
                .border(1.dp, if (copied) p.sageBorder else p.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 9.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (copied) Lucide.Check else Lucide.Copy,
                    contentDescription = null,
                    tint = if (copied) p.sageText else p.muted,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(if (copied) R.string.settings_copied else R.string.settings_copy),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (copied) p.sageText else p.text
                )
            }
        }
    }
}

@Composable
private fun RoleOptionTile(
    selected: Boolean,
    title: String,
    subtitle: String,
    tone: CalmTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCalmPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) tone.soft else p.cardSoft,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) tone.border else p.border
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Icon(Lucide.CircleCheck, contentDescription = null, tint = tone.text, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) tone.text else p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = p.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RelayDeviceRow(
    device: RelayDeviceInfo,
    isThisDevice: Boolean,
    isArabic: Boolean,
    onSetActive: () -> Unit,
    onRevoke: () -> Unit
) {
    val p = LocalCalmPalette.current
    val context = LocalContext.current
    val isHub = device.role == SmartHomeDeviceRole.HOME_RELAY_HUB.name
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = p.cardSoft,
        border = BorderStroke(
            1.dp,
            if (device.isActivePrimary) p.sageBorder else p.border
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(device.deviceName)
                            if (isThisDevice) append(context.getString(R.string.sh_this_device_suffix))
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(context.getString(if (isHub) R.string.sh_role_hub_title else R.string.sh_role_controller_title))
                            if (isHub) {
                                append(" • ")
                                append(context.getString(if (device.isOnline) R.string.sh_device_status_online else R.string.sh_device_status_offline))
                            }
                            if (device.batteryPercent >= 0) {
                                append(" • ${device.batteryPercent}%")
                                if (device.isCharging) append("⚡")
                            }
                            if (device.batteryTempC > 0) append(" • %.0f°C".format(device.batteryTempC))
                        },
                        fontSize = 11.sp,
                        color = if (device.isOnline) p.sageText else p.muted
                    )
                }
                IconButton(onClick = onRevoke, modifier = Modifier.size(32.dp)) {
                    Icon(Lucide.Trash2, contentDescription = "Remove", modifier = Modifier.size(16.dp), tint = p.danger.text)
                }
            }

            if (isHub) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (device.isActivePrimary) {
                        CalmPill(
                            text = stringResource(R.string.sh_active_relay_badge),
                            tone = p.green
                        )
                    } else {
                        OutlinedButton(
                            onClick = onSetActive,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.sh_btn_set_active_relay),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    if (device.routerModel.isNotBlank()) {
                        Text(
                            text = device.routerModel,
                            fontSize = 11.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityToggleRow(
    title: String,
    supported: Boolean,
    checked: Boolean,
    isArabic: Boolean,
    icon: ImageVector = Lucide.Power,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = LocalCalmPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            CalmIconBox(
                icon = icon,
                tone = if (supported && checked) p.green else p.sand,
                size = 32.dp,
                corner = 10.dp,
                iconSize = 16.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (supported) p.text else p.muted
                )
                if (!supported) {
                    Text(
                        text = stringResource(R.string.sh_cap_unsupported),
                        fontSize = 11.sp,
                        color = p.faint
                    )
                }
            }
        }
        CalmSwitch(
            checked = checked,
            enabled = supported,
            onCheckedChange = onCheckedChange,
            colors = calmSwitchColors()
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readFromClipboard(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
    return cm.primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        .orEmpty()
}

private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun generateOAuthClientSecret(length: Int = 32): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    val rng = java.security.SecureRandom()
    return buildString(length) {
        repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) }
    }
}
