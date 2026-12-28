/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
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
import androidx.compose.material3.Switch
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
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette
import kotlinx.coroutines.delay
import java.util.Locale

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
    val isArabic = Locale.getDefault().language.startsWith("ar")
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
        // 0. Quick 3-Step Visual Progress Tracker
        // =====================================================================
        CalmCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepStatusChip(
                    number = "1",
                    label = if (isArabic) "دور الجهاز" else "Role",
                    done = true,
                    tone = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) p.green else p.blue,
                    modifier = Modifier.weight(1f)
                )
                StepStatusChip(
                    number = "2",
                    label = if (isArabic) "السحابة" else "Cloud",
                    done = state.isPaired,
                    tone = if (state.isPaired) p.green else p.orange,
                    modifier = Modifier.weight(1f)
                )
                StepStatusChip(
                    number = "3",
                    label = if (isArabic) "الصوت" else "Voice",
                    done = state.googleLinked || state.alexaLinked,
                    tone = if (state.googleLinked || state.alexaLinked) p.green else p.purple,
                    modifier = Modifier.weight(1f)
                )
            }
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
                            text = if (isArabic) "1) هذا الجهاز يعمل إيه؟" else "1) This Device's Role",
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
                        if (isArabic) "صفر خلفية" else "Zero BG"
                    } else {
                        when (state.connectionState) {
                            RelayConnectionState.CONNECTED -> if (isArabic) "متصل 24/7" else "Online"
                            RelayConnectionState.CONNECTING, RelayConnectionState.RECONNECTING -> if (isArabic) "جارٍ الاتصال" else "Connecting"
                            else -> if (isArabic) "جسر منزلي" else "Relay Hub"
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
                    title = if (isArabic) "تحكم فقط" else "Controller",
                    subtitle = if (isArabic) "موبايلك الأساسي • بدون خلفية" else "Primary phone • Zero BG",
                    tone = p.blue,
                    onClick = { onSelectRole(SmartHomeDeviceRole.CONTROLLER) },
                    modifier = Modifier.weight(1f)
                )
                RoleOptionTile(
                    selected = isHub,
                    title = if (isArabic) "جسر 24/7" else "Relay Hub",
                    subtitle = if (isArabic) "الموبايل القديم في البيت" else "Old phone at home",
                    tone = p.green,
                    onClick = { onSelectRole(SmartHomeDeviceRole.HOME_RELAY_HUB) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (!isHub) {
                    if (isArabic) {
                        "لا يعمل أي شيء في الخلفية على هذا الموبايل. فقط يتحكم في اختيار الموبايل القديم (الجسر) وربط Google Home / Alexa."
                    } else {
                        "Zero background services or WebSockets on this phone. Use it to manage your home relay and link Google Home / Alexa."
                    }
                } else {
                    if (isArabic) {
                        "اترك هذا الموبايل القديم (مثل Redmi Note 7) على Wi-Fi المنزل والشاحن. باسورد الراوتر يظل محلياً 100%."
                    } else {
                        "Keep this old phone (e.g. Redmi Note 7) on home Wi-Fi & charger. Router passwords stay strictly on your LAN."
                    }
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
                                append(if (isArabic) "البطارية: " else "Battery: ")
                                append("${state.hubBatteryPercent}%")
                                if (state.hubIsCharging) append(if (isArabic) " (يشحن ⚡)" else " (Charging ⚡)")
                                if (state.hubBatteryTempC > 0) append(" • %.1f°C".format(state.hubBatteryTempC))
                                if (tempWarn) append(if (isArabic) " — حرارة مرتفعة!" else " — High temp!")
                            },
                            fontSize = 11.5.sp,
                            color = if (tempWarn) p.danger.text else p.muted
                        )
                    }
                    if (state.lastCommandSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = (if (isArabic) "آخر أمر: " else "Last command: ") + state.lastCommandSummary,
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isArabic) {
                            if (isXiaomi) "اضغط كل زر بالترتيب لضمان عدم إغلاق التطبيق (Xiaomi/MIUI):" else "اضغط لضمان عمل الجسر 24/7:"
                        } else {
                            if (isXiaomi) "Tap each button to keep the Hub alive on Xiaomi / MIUI:" else "24/7 Hub Reliability Checklist:"
                        },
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
                            text = if (isArabic) "استثناء البطارية" else "Battery Exempt",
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
                                text = if (isArabic) "تشغيل تلقائي" else "MIUI Autostart",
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
                            text = if (isArabic) "موفر البطارية ← No restrictions" else "Battery Saver → No restrictions",
                            tone = p.purple,
                            icon = Lucide.ExternalLink,
                            onClick = { MiuiBackgroundHelper.openMiuiBatterySaver(context) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isArabic) {
                                "آخر خطوة: افتح التطبيقات الأخيرة (Recents) ← اضغط مطولاً على Router Control ← علامة القفل 🔒."
                            } else {
                                "Last step: Open Recents → long-press Router Control → tap the Lock icon 🔒."
                            },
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
                            text = if (isArabic) "2) ربط السحابة (Cloud Bridge)" else "2) Cloud Bridge Setup",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = if (state.isPaired) {
                                if (isArabic) "متصل • جاهز للربط بالصوت" else "Connected • Ready for voice"
                            } else {
                                if (isArabic) "اربط الجسر بالـ Cloudflare Worker" else "Connect to your Cloudflare Worker"
                            },
                            fontSize = 12.sp,
                            color = if (state.isPaired) p.sageText else p.muted
                        )
                    }
                }
                if (state.isPaired) {
                    TextButton(onClick = onDisconnectCloud) {
                        Text(
                            text = if (isArabic) "فصل" else "Disconnect",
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
                        title = if (isArabic) "إنشاء بيت جديد" else "Create Home",
                        subtitle = if (isArabic) "على الموبايل القديم" else "On old Hub phone",
                        tone = p.green,
                        onClick = { setupTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    RoleOptionTile(
                        selected = setupTab == 1,
                        title = if (isArabic) "عندي كود ربط" else "Pair Device",
                        subtitle = if (isArabic) "على موبايلك الأساسي" else "On primary phone",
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
                        label = { Text(if (isArabic) "رابط Cloudflare Worker" else "Cloudflare Worker URL") },
                        placeholder = { Text("https://router-control-cloud-bridge.you.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = {
                                val pasted = readFromClipboard(context)
                                if (pasted.isNotBlank()) bridgeUrlInput = pasted.trim()
                            }) {
                                Text(if (isArabic) "لصق" else "Paste", fontWeight = FontWeight.Bold)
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
                                if (isArabic) "إنشاء وبدء جسر المنزل 24/7" else "Create & Start 24/7 Home Hub"
                            } else {
                                if (isArabic) "إنشاء البيت (وضع Controller)" else "Create Home (Controller)"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    CalmSoftButton(
                        text = if (isArabic) "افتح Cloudflare Workers" else "Open Cloudflare Workers",
                        tone = p.sand,
                        icon = Lucide.ExternalLink,
                        onClick = { openUrl(context, CLOUDFLARE_DASH_URL) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = pairingInput,
                        onValueChange = { pairingInput = it },
                        label = { Text(if (isArabic) "رابط أو كود الاقتران من الموبايل القديم" else "Pairing Link from Hub Phone") },
                        placeholder = { Text("routercontrol://pair?b=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = {
                                val pasted = readFromClipboard(context)
                                if (pasted.isNotBlank()) pairingInput = pasted.trim()
                            }) {
                                Text(if (isArabic) "لصق" else "Paste", fontWeight = FontWeight.Bold)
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
                                if (isArabic) "ربط هذا الموبايل كـ Controller (بدون خلفية)" else "Pair as Controller (Zero BG)"
                            } else {
                                if (isArabic) "ربط هذا الموبايل كـ Home Relay Hub" else "Pair as Home Relay Hub"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Quick copyable Home ID & Link Code right here
                CopyableFieldRow(
                    label = if (isArabic) "Home ID (مطلوب لربط Google Home / Alexa)" else "Home ID (needed for Google Home / Alexa)",
                    value = state.homeId,
                    copied = lastCopiedKey == "home_id",
                    isArabic = isArabic,
                    onCopy = { copyWithFeedback("home_id", "Home ID", state.homeId) }
                )
                Spacer(modifier = Modifier.height(6.dp))
                CopyableFieldRow(
                    label = if (isArabic) "Worker URL" else "Worker URL",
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
                        text = if (isArabic) "توليد كود ربط / QR" else "Pairing Code / QR",
                        tone = p.blue,
                        icon = Lucide.KeyRound,
                        onClick = onGeneratePairingQr,
                        modifier = Modifier.weight(1f)
                    )
                    CalmSoftButton(
                        text = if (isArabic) "اختبار الجسر" else "Ping Relay",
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
                                label = if (isArabic) "كود الربط (8 حروف — لصفحة Google / Alexa)" else "Link Code (8 chars — for Google / Alexa)",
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
                                    if (lastCopiedKey == "pair_uri") (if (isArabic) "تم النسخ" else "Copied")
                                    else (if (isArabic) "نسخ رابط الموبايل" else "Copy Pair Link"),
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
                                Text(if (isArabic) "مشاركة" else "Share", maxLines = 1)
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
                            text = if (isArabic) "أجهزة المنزل (Active Relay)" else "Home Devices (Active Relay)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = if (isArabic) "اختر الموبايل القديم ليكون الجسر المعتمد" else "Pick your dedicated old phone as Active Relay",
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
                        text = if (isArabic) "اضغط تحديث لعرض الأجهزة المرتبطة." else "Tap refresh to load paired devices.",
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
                        text = if (isArabic) "3) ربط Google Home أو Alexa" else "3) Link Google Home or Alexa",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                    Text(
                        text = if (isArabic) "خطوات واضحة بأزرار نسخ وفتح مباشرة" else "Step-by-step with 1-tap copy & open buttons",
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
                    text = if (isArabic) {
                        "ليه «Router Control» مش ظاهر في قائمة Google Home؟ لأنه تكامل شخصي خاص بيك (مش تطبيق منشور على المتجر). سجّله مرة واحدة بالخطوات اللي تحت وهيظهرلك في أول القائمة باسم [test] Router Control."
                    } else {
                        "Why isn't Router Control in Google Home's public list? It's your private self-hosted bridge. Register it once below and it appears right at the top as [test] Router Control."
                    },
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
                            text = if (isArabic) "افتح Google Home Developer Console واعمل مشروع جديد (Cloud-to-cloud)" else "Open Google Home Developer Console & create a Cloud-to-cloud project"
                        )
                        CalmSoftButton(
                            text = if (isArabic) "افتح Google Home Console" else "Open Google Home Console",
                            tone = p.blue,
                            icon = Lucide.Globe,
                            onClick = { openUrl(context, GOOGLE_HOME_CONSOLE_URL) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(2.dp))
                        StepHeader(
                            step = "2",
                            text = if (isArabic) "اضغط «نسخ» والصق كل خانة في مكانها" else "Tap Copy and paste each field into Console"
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
                            text = if (isArabic) "توليد Client Secret جديد (Generate)" else "Generate New Client Secret",
                            tone = p.purple,
                            icon = Lucide.RefreshCw,
                            onClick = { generatedClientSecret = generateOAuthClientSecret() },
                            modifier = Modifier.fillMaxWidth()
                        )
                        CopyableFieldRow(
                            label = if (isArabic) "Privacy Policy URL (لو طلبها)" else "Privacy Policy URL (if asked)",
                            value = REPO_PRIVACY_URL,
                            copied = lastCopiedKey == "g_privacy",
                            isArabic = isArabic,
                            onCopy = { copyWithFeedback("g_privacy", "Privacy Policy", REPO_PRIVACY_URL) }
                        )
                        Text(
                            text = if (isArabic) {
                                "• App Icon: أي صورة مربعة PNG (144×144+).\n• سيب App Flip مقفول → دوس Save ثم Test."
                            } else {
                                "• App Icon: any square PNG (144×144+).\n• Leave App Flip off → tap Save, then Test."
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = p.muted
                        )

                        Spacer(modifier = Modifier.height(2.dp))
                        StepHeader(
                            step = "3",
                            text = if (isArabic) "افتح Google Home ← + Add ← [test] Router Control وحط دول:" else "Open Google Home → + Add → [test] Router Control & enter:"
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
                                    label = if (isArabic) "كود الربط (8 حروف)" else "Link Code (8 chars)",
                                    value = pairingShortCode,
                                    copied = lastCopiedKey == "g_code",
                                    isArabic = isArabic,
                                    highlightTone = p.green,
                                    onCopy = { copyWithFeedback("g_code", "Link Code", pairingShortCode) }
                                )
                            } else {
                                CalmSoftButton(
                                    text = if (isArabic) "اعرض كود الربط (8 حروف)" else "Generate 8-Char Link Code",
                                    tone = p.green,
                                    icon = Lucide.KeyRound,
                                    onClick = onGeneratePairingQr,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Text(
                                text = if (isArabic) "كمّل الخطوة 2 (ربط السحابة) الأول عشان يظهرلك الـ Home ID وكود الربط هنا." else "Complete Step 2 above first so your Home ID & Link Code appear here.",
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
                            Text(if (isArabic) "افتح تطبيق Google Home" else "Open Google Home App", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        // Amazon Alexa Guided Steps
                        StepHeader(
                            step = "1",
                            text = if (isArabic) "افتح Alexa Developer Console واعمل Smart Home Skill (v3)" else "Open Alexa Developer Console & create a Smart Home Skill (v3)"
                        )
                        CalmSoftButton(
                            text = if (isArabic) "افتح Alexa Console" else "Open Alexa Console",
                            tone = p.green,
                            icon = Lucide.Globe,
                            onClick = { openUrl(context, ALEXA_CONSOLE_URL) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        StepHeader(
                            step = "2",
                            text = if (isArabic) "انسخ روابط Account Linking والـ Fulfillment:" else "Copy Account Linking & Fulfillment URLs:"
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
                            text = if (isArabic) "فعّل الـ Skill في Alexa وحط Home ID وكود الربط:" else "Enable the Skill in Alexa & enter your Home ID & Link Code:"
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
                                    label = if (isArabic) "كود الربط (8 حروف)" else "Link Code (8 chars)",
                                    value = pairingShortCode,
                                    copied = lastCopiedKey == "a_code",
                                    isArabic = isArabic,
                                    highlightTone = p.green,
                                    onCopy = { copyWithFeedback("a_code", "Link Code", pairingShortCode) }
                                )
                            } else {
                                CalmSoftButton(
                                    text = if (isArabic) "اعرض كود الربط (8 حروف)" else "Generate 8-Char Link Code",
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
                            Text(if (isArabic) "افتح تطبيق Amazon Alexa" else "Open Amazon Alexa App", fontWeight = FontWeight.Bold)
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
                    text = if (isArabic) "مزامنة اختصارات Google Assistant المحلية" else "Sync On-Device Assistant Shortcuts",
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
                            text = if (isArabic) "أوامر الراوتر المسموح بها للصوت" else "Exposed Router Controls",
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
                        title = if (isArabic) "إعادة تشغيل الراوتر (Reboot)" else "Router Reboot",
                        supported = hardwareCapabilities.canReboot,
                        checked = hardwareCapabilities.canReboot && prefs.exposeReboot,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeReboot = it)) }
                    )
                    CapabilityToggleRow(
                        title = if (isArabic) "تأكيد صوتي قبل Reboot (حماية)" else "Require Confirmation Before Reboot",
                        supported = hardwareCapabilities.canReboot && prefs.exposeReboot,
                        checked = prefs.requireRebootConfirmation,
                        isArabic = isArabic,
                        icon = Lucide.Lock,
                        onCheckedChange = { onUpdateExposure(prefs.copy(requireRebootConfirmation = it)) }
                    )
                    CapabilityToggleRow(
                        title = if (isArabic) "شبكة الضيوف (Guest Wi-Fi)" else "Guest Wi-Fi (ON / OFF)",
                        supported = hardwareCapabilities.canManageGuestWifi,
                        checked = hardwareCapabilities.canManageGuestWifi && prefs.exposeGuestWifi,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeGuestWifi = it)) }
                    )
                    CapabilityToggleRow(
                        title = if (isArabic) "درع العائلة (Family Shield DNS)" else "Family Shield (Safe DNS)",
                        supported = hardwareCapabilities.canToggleFamilyShield,
                        checked = hardwareCapabilities.canToggleFamilyShield && prefs.exposeFamilyShield,
                        isArabic = isArabic,
                        icon = Lucide.Shield,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeFamilyShield = it)) }
                    )
                    CapabilityToggleRow(
                        title = if (isArabic) "اختبار سرعة الإنترنت (Speed Test)" else "Network Speed Test",
                        supported = hardwareCapabilities.canRunSpeedTest,
                        checked = hardwareCapabilities.canRunSpeedTest && prefs.exposeSpeedTest,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeSpeedTest = it)) }
                    )
                    CapabilityToggleRow(
                        title = if (isArabic) "إيقاف/تشغيل الواي فاي الرئيسي" else "Main Wi-Fi Toggle",
                        supported = hardwareCapabilities.canToggleMainWifi,
                        checked = hardwareCapabilities.canToggleMainWifi && prefs.exposeMainWifi,
                        isArabic = isArabic,
                        onCheckedChange = { onUpdateExposure(prefs.copy(exposeMainWifi = it)) }
                    )
                    CapabilityToggleRow(
                        title = if (isArabic) "أوضاع الألعاب/البث (Hardware QoS)" else "Smart Modes (Hardware QoS)",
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
                    text = if (copied) (if (isArabic) "تم" else "Copied") else (if (isArabic) "نسخ" else "Copy"),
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
                            if (isThisDevice) append(if (isArabic) " (هذا الجهاز)" else " (This device)")
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(if (isHub) (if (isArabic) "جسر 24/7" else "Relay Hub") else (if (isArabic) "تحكم فقط" else "Controller"))
                            if (isHub) {
                                append(" • ")
                                append(if (device.isOnline) (if (isArabic) "متصل" else "Online") else (if (isArabic) "غير متصل" else "Offline"))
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
                            text = if (isArabic) "Active Relay ✓" else "Active Relay ✓",
                            tone = p.green
                        )
                    } else {
                        OutlinedButton(
                            onClick = onSetActive,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isArabic) "تعيين كـ Active Relay" else "Set as Active Relay",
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
                        text = if (isArabic) "غير مدعوم فعلياً على راوترك الحالي" else "Not natively supported on current router",
                        fontSize = 11.sp,
                        color = p.faint
                    )
                }
            }
        }
        Switch(
            checked = checked,
            enabled = supported,
            onCheckedChange = onCheckedChange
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
