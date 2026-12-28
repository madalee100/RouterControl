/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.smarthome

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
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
import com.routercontrol.app.core.smarthome.SmartHomeCapabilitySet
import com.routercontrol.app.core.smarthome.SmartHomeDeviceRole
import com.routercontrol.app.core.smarthome.SmartHomeExposurePrefs
import com.routercontrol.app.core.smarthome.SmartHomeUiState
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
import java.util.Locale

private val CompactBtnPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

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
    val isXiaomi = remember { MiuiBackgroundHelper.isXiaomiDevice() }
    var ignoringBattery by remember { mutableStateOf(MiuiBackgroundHelper.isIgnoringBatteryOptimizations(context)) }

    var setupTab by remember {
        mutableIntStateOf(if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) 0 else 1)
    }
    var bridgeUrlInput by remember(state.bridgeUrl) {
        mutableStateOf(state.bridgeUrl.ifBlank { "" })
    }
    var pairingInput by remember { mutableStateOf("") }
    var copiedFeedback by remember { mutableStateOf(false) }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // =====================================================================
        // 1. Device Role Selector (Primary Phone = Zero Background Controller vs Dedicated Hub)
        // =====================================================================
        BentoGlassCard(
            accentGlow = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) AuraEmeraldSafe else BrandElectricBlue
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    BentoIconBadge(
                        icon = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) Lucide.Radio else Lucide.MonitorSmartphone,
                        tint = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) AuraEmeraldSafe else BrandElectricBlue
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isArabic) "دور هذا الجهاز" else "This Device's Role",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.thisDeviceName.ifBlank { "Android Device" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SignalBadgePill(
                    text = if (state.deviceRole == SmartHomeDeviceRole.CONTROLLER) {
                        if (isArabic) "صفر خلفية" else "Zero BG"
                    } else {
                        when (state.connectionState) {
                            RelayConnectionState.CONNECTED -> if (isArabic) "متصل 24/7" else "Online 24/7"
                            RelayConnectionState.CONNECTING, RelayConnectionState.RECONNECTING -> if (isArabic) "جارٍ الاتصال" else "Connecting"
                            else -> if (isArabic) "جسر منزلي" else "Relay Hub"
                        }
                    },
                    color = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB && state.connectionState == RelayConnectionState.CONNECTED) {
                        AuraEmeraldSafe
                    } else if (state.deviceRole == SmartHomeDeviceRole.CONTROLLER) {
                        BrandElectricBlue
                    } else {
                        AuraAmberWarn
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoleOptionTile(
                    selected = state.deviceRole == SmartHomeDeviceRole.CONTROLLER,
                    title = if (isArabic) "تحكم فقط" else "Controller",
                    subtitle = if (isArabic) "موبايلك الأساسي • بدون خلفية" else "Primary phone • Zero BG",
                    accent = BrandElectricBlue,
                    onClick = { onSelectRole(SmartHomeDeviceRole.CONTROLLER) },
                    modifier = Modifier.weight(1f)
                )
                RoleOptionTile(
                    selected = state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB,
                    title = if (isArabic) "جسر المنزل 24/7" else "Home Relay Hub",
                    subtitle = if (isArabic) "للموبايل القديم في البيت" else "Dedicated old phone",
                    accent = AuraEmeraldSafe,
                    onClick = { onSelectRole(SmartHomeDeviceRole.HOME_RELAY_HUB) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (state.deviceRole == SmartHomeDeviceRole.CONTROLLER) {
                    if (isArabic) {
                        "الوضع الافتراضي لموبايلك الأساسي: لا يشغّل أي خدمة في الخلفية ولا يستهلك بطارية. استخدمه لاختيار الموبايل القديم كـ Active Relay وربط Google Home وAlexa."
                    } else {
                        "Default mode for your primary phone: runs zero background services and zero WebSockets. Use it to pick your dedicated old phone as the Active Relay and link Google Home & Alexa."
                    }
                } else {
                    if (isArabic) {
                        "وضع الجسر المخصص (مثل Redmi Note 7): يحافظ على اتصال مشفر خارجي (WSS) مع Cloud Bridge بدون فتح أي بورتات في الراوتر. باسورد الراوتر يظل محلياً 100%."
                    } else {
                        "Dedicated Hub mode (e.g. Redmi Note 7): maintains an outbound encrypted WebSocket to your Cloud Bridge with zero open ports. Router credentials never leave your LAN."
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live Hub telemetry & Xiaomi/MIUI 24/7 checklist ONLY when HOME_RELAY_HUB is active
            AnimatedVisibility(visible = state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(10.dp))

                    if (state.connectionMessage.isNotBlank()) {
                        Text(
                            text = state.connectionMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.connectionState == RelayConnectionState.CONNECTED) AuraEmeraldSafe else AuraAmberWarn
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
                                if (state.hubBatteryTempC > 0) {
                                    append(" • %.1f°C".format(state.hubBatteryTempC))
                                }
                                if (tempWarn) {
                                    append(if (isArabic) " — تنبيه: حرارة مرتفعة!" else " — High temp warning!")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tempWarn) AuraCoralDanger else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.lastCommandSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = (if (isArabic) "آخر أمر: " else "Last command: ") + state.lastCommandSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isArabic) {
                            if (isXiaomi) "إعدادات Xiaomi / MIUI لتشغيل 24/7 بدون انقطاع:" else "إعدادات ثبات التشغيل 24/7 على جهاز الجسر:"
                        } else {
                            if (isXiaomi) "Xiaomi / MIUI 24/7 Reliability Checklist:" else "24/7 Hub Reliability Checklist:"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                MiuiBackgroundHelper.openIgnoreBatteryOptimization(context)
                                ignoringBattery = MiuiBackgroundHelper.isIgnoringBatteryOptimizations(context)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = CompactBtnPadding
                        ) {
                            if (ignoringBattery) {
                                Icon(Lucide.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = AuraEmeraldSafe)
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (isArabic) "استثناء البطارية" else "Battery Exempt",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isXiaomi) {
                            OutlinedButton(
                                onClick = { MiuiBackgroundHelper.openMiuiAutostart(context) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CompactBtnPadding
                            ) {
                                Text(
                                    text = if (isArabic) "MIUI تشغيل تلقائي" else "MIUI Autostart",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (isXiaomi) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { MiuiBackgroundHelper.openMiuiBatterySaver(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = CompactBtnPadding
                        ) {
                            Text(
                                text = if (isArabic) "موفر بطارية MIUI ← اختر «بدون قيود / No restrictions»" else "MIUI Battery Saver → Choose 'No restrictions'",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isArabic) {
                                "تلميح لـ Redmi Note 7: افتح التطبيقات الأخيرة (Recents) ← اضغط مطولاً على Router Control ← اضغط علامة القفل 🔒، واستخدم شاحن عادي (5V) والشاشة مطفية."
                            } else {
                                "Redmi Note 7 tip: Lock Router Control in Recent Apps 🔒 so MIUI's cleaner never swipes it, and use a standard 5V charger with screen off."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // =====================================================================
        // 2. Cloud-to-Cloud Bridge Setup & Pairing
        // =====================================================================
        BentoGlassCard(accentGlow = if (state.isPaired) AuraEmeraldSafe else BrandCyanGlow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    BentoIconBadge(icon = Lucide.Router, tint = if (state.isPaired) AuraEmeraldSafe else BrandCyanGlow)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isArabic) "جسر السحابة (Cloud-to-Cloud)" else "Cloud-to-Cloud Bridge",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.isPaired) {
                                "Home ID: ${state.homeId}"
                            } else {
                                if (isArabic) "Cloudflare Worker + Outbound WSS" else "Cloudflare Worker + Outbound WSS"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isPaired) AuraEmeraldSafe else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (state.isPaired) {
                    TextButton(onClick = onDisconnectCloud) {
                        Text(
                            text = if (isArabic) "فصل" else "Disconnect",
                            color = AuraCoralDanger
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!state.isPaired) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoleOptionTile(
                        selected = setupTab == 0,
                        title = if (isArabic) "1) إنشاء جسر جديد" else "1) Create Home",
                        subtitle = if (isArabic) "ابدأ على الموبايل القديم" else "Start on old Hub phone",
                        accent = AuraEmeraldSafe,
                        onClick = { setupTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    RoleOptionTile(
                        selected = setupTab == 1,
                        title = if (isArabic) "2) ربط بجسر موجود" else "2) Pair Device",
                        subtitle = if (isArabic) "على موبايلك الأساسي" else "On your primary phone",
                        accent = BrandElectricBlue,
                        onClick = { setupTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (setupTab == 0) {
                    OutlinedTextField(
                        value = bridgeUrlInput,
                        onValueChange = { bridgeUrlInput = it },
                        label = { Text(if (isArabic) "رابط Cloudflare Worker" else "Cloudflare Worker URL") },
                        placeholder = { Text("https://router-control-cloud-bridge.you.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onCreateCloudHome(bridgeUrlInput, state.deviceRole) },
                        enabled = bridgeUrlInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) AuraEmeraldSafe else BrandElectricBlue
                        )
                    ) {
                        Text(
                            text = if (state.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB) {
                                if (isArabic) "إنشاء وبدء جسر المنزل 24/7" else "Create & Start 24/7 Home Hub"
                            } else {
                                if (isArabic) "إنشاء المنزل (وضع Controller)" else "Create Home (Controller Mode)"
                            }
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = pairingInput,
                        onValueChange = { pairingInput = it },
                        label = { Text(if (isArabic) "رابط أو كود الاقتران من الموبايل القديم" else "Pairing Link / QR Payload from Hub Phone") },
                        placeholder = { Text("routercontrol://pair?b=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onPairWithCloudHome(pairingInput, state.deviceRole) },
                        enabled = pairingInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                    ) {
                        Text(
                            text = if (state.deviceRole == SmartHomeDeviceRole.CONTROLLER) {
                                if (isArabic) "ربط هذا الهاتف كـ Controller (بدون خلفية)" else "Pair as Controller (Zero Background)"
                            } else {
                                if (isArabic) "ربط هذا الهاتف كـ Home Relay Hub" else "Pair as Home Relay Hub"
                            }
                        )
                    }
                }
            } else {
                Text(
                    text = state.bridgeUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onGeneratePairingQr,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactBtnPadding,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                    ) {
                        Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "كود ربط / QR" else "Pairing QR / Code", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPingActiveRelay,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactBtnPadding
                    ) {
                        Icon(Lucide.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "اختبار الجسر" else "Ping Relay", maxLines = 1)
                    }
                }

                AnimatedVisibility(visible = state.pairingQrPayload.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        qrBitmap?.let { bmp ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .padding(12.dp)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Pairing QR",
                                    modifier = Modifier.size(180.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, "RouterControl Pairing", state.pairingQrPayload)
                                    copiedFeedback = true
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CompactBtnPadding
                            ) {
                                Icon(
                                    if (copiedFeedback) Lucide.Check else Lucide.Copy,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (copiedFeedback) (if (isArabic) "تم النسخ" else "Copied")
                                    else (if (isArabic) "نسخ رابط الربط" else "Copy Pairing Link"),
                                    maxLines = 1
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
        // 3. Multi-Device Relay Selector (Pick which dedicated device is Active Relay!)
        // =====================================================================
        if (state.isPaired) {
            BentoGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "أجهزة المنزل واختيار الـ Relay" else "Home Devices & Active Relay",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isArabic) {
                                "اختر الموبايل القديم (مثل Redmi Note 7) ليكون الـ Active Relay"
                            } else {
                                "Pick which dedicated Hub device handles Google Home & Alexa"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefreshRelays, enabled = !state.isRefreshingRelays) {
                        if (state.isRefreshingRelays) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Lucide.RefreshCw, contentDescription = "Refresh Relays", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (state.registeredRelays.isEmpty()) {
                    Text(
                        text = if (isArabic) "اضغط تحديث لعرض الأجهزة المرتبطة." else "Tap refresh to load paired devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
        // 4. Official Voice Assistants Linking (Google Home + Amazon Alexa)
        // =====================================================================
        BentoGlassCard(accentGlow = BrandElectricBlue) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BentoIconBadge(icon = Lucide.Bot, tint = BrandElectricBlue)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "ربط Google Home و Amazon Alexa" else "Google Home & Amazon Alexa",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isArabic) {
                            "النوع الرسمي ROUTER + OAuth 2.0 / App Flip"
                        } else {
                            "Official ROUTER schema + OAuth 2.0 / App Flip"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SignalBadgePill(
                    text = if (state.googleLinked) {
                        if (isArabic) "Google Home مرتبط ✓" else "Google Home Linked ✓"
                    } else {
                        if (isArabic) "Google Home جاهز" else "Google Home Ready"
                    },
                    color = if (state.googleLinked) AuraEmeraldSafe else BrandElectricBlue
                )
                SignalBadgePill(
                    text = if (state.alexaLinked) {
                        if (isArabic) "Alexa مرتبط ✓" else "Alexa Linked ✓"
                    } else {
                        if (isArabic) "Alexa جاهز" else "Alexa Ready"
                    },
                    color = if (state.alexaLinked) AuraEmeraldSafe else BrandCyanGlow
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (isArabic) {
                    "1) في Google Home ← Devices ← + Add ← Works with Google ← اختر Router Control (يدعم App Flip بضغطة واحدة).\n2) في Amazon Alexa ← Skills & Games ← ابحث عن Router Control ← Enable to Use."
                } else {
                    "1) In Google Home → Devices → + Add → Works with Google → select Router Control (supports 1-tap App Flip).\n2) In Amazon Alexa → Skills & Games → enable Router Control Skill."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { GoogleHomeShortcutPublisher.openGoogleHomeApp(context) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = CompactBtnPadding,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                ) {
                    Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Google Home", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { GoogleHomeShortcutPublisher.openAlexaApp(context) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = CompactBtnPadding
                ) {
                    Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Amazon Alexa", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onSyncGoogleShortcuts,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isArabic) "مزامنة اختصارات الهاتف المحلية (Google Assistant)" else "Sync On-Device Assistant Shortcuts"
                )
            }
        }

        // =====================================================================
        // 5. Honest Exposed Router Capabilities & Safety Controls
        // =====================================================================
        BentoGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "قدرات الراوتر المكشوفة للمساعد الصوتي" else "Exposed Router Capabilities",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = routerModel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BentoIconBadge(icon = Lucide.ShieldCheck, tint = AuraEmeraldSafe, containerSize = 36.dp, iconSize = 18.dp)
            }

            Spacer(modifier = Modifier.height(8.dp))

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

        Spacer(modifier = Modifier.height(72.dp))
    }
}

@Composable
private fun RoleOptionTile(
    selected: Boolean,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val isHub = device.role == SmartHomeDeviceRole.HOME_RELAY_HUB.name
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            1.dp,
            if (device.isActivePrimary) AuraEmeraldSafe.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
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
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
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
                            if (device.batteryTempC > 0) {
                                append(" • %.0f°C".format(device.batteryTempC))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (device.isOnline) AuraEmeraldSafe else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRevoke, modifier = Modifier.size(32.dp)) {
                    Icon(Lucide.Trash2, contentDescription = "Remove", modifier = Modifier.size(16.dp), tint = AuraCoralDanger)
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
                        SignalBadgePill(
                            text = if (isArabic) "Active Relay المعتمد ✓" else "Active Relay ✓",
                            color = AuraEmeraldSafe
                        )
                    } else {
                        OutlinedButton(
                            onClick = onSetActive,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isArabic) "تعيين كـ Active Relay" else "Set as Active Relay",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    if (device.routerModel.isNotBlank()) {
                        Text(
                            text = device.routerModel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    icon: androidx.compose.ui.graphics.vector.ImageVector = Lucide.Power,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            BentoIconBadge(
                icon = icon,
                tint = if (supported && checked) AuraEmeraldSafe else MaterialTheme.colorScheme.onSurfaceVariant,
                containerSize = 32.dp,
                iconSize = 16.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!supported) {
                    Text(
                        text = if (isArabic) "غير مدعوم فعلياً على راوترك الحالي" else "Not natively supported on current router",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
