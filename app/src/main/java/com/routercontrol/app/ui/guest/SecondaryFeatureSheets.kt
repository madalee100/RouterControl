/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.guest

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.core.smarthome.GoogleHomeShortcutPublisher
import com.routercontrol.app.core.smarthome.VirtualSmartSwitch
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.RouterSchedule
import com.routercontrol.app.domain.model.ScheduleType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CompactButtonPadding
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GuestWifiScreen(
    guestState: GuestWifiState,
    guestManager: TimedGuestWifiManager,
    onStartGuest: (String, String, Int, Boolean, Int) -> Unit,
    onExtend30m: () -> Unit,
    onDisableGuest: () -> Unit,
    onBack: () -> Unit
) {
    val p = calm()
    var ssid by remember(guestState.ssid) { mutableStateOf(guestState.ssid) }
    var password by remember(guestState.password) { mutableStateOf(guestState.password) }
    var duration by remember(guestState.durationMinutes) { mutableIntStateOf(guestState.durationMinutes) }
    var isolation by remember(guestState.clientIsolation) { mutableStateOf(guestState.clientIsolation) }
    var maxSpeed by remember(guestState.maxSpeedMbps) { mutableIntStateOf(guestState.maxSpeedMbps.coerceIn(1, 200)) }
    var speedSlider by remember(guestState.maxSpeedMbps) { mutableFloatStateOf(guestState.maxSpeedMbps.coerceIn(1, 100).toFloat()) }

    val qrBitmap = remember(guestState.isEnabled, guestState.ssid, guestState.password) {
        if (guestState.isEnabled) guestManager.generateQrBitmap(guestState.wifiQrPayload(), 420) else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (guestState.isEnabled) {
            CalmCard(borderColor = p.green.border) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        CalmIconBox(
                            icon = Lucide.Wifi,
                            tone = p.green,
                            size = 40.dp,
                            corner = 13.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = guestState.ssid,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.guest_speed_limit_badge, guestState.maxSpeedMbps),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.sageText
                            )
                        }
                    }
                    CalmPill(
                        text = stringResource(R.string.guest_minutes_left, guestState.remainingMinutes()),
                        tone = p.green
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                qrBitmap?.let { bmp ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.guest_qr_cd),
                            modifier = Modifier
                                .size(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.guest_qr_hint),
                    fontSize = 11.5.sp,
                    color = p.muted
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmSoftButton(
                        text = stringResource(R.string.guest_extend_30),
                        tone = p.blue,
                        onClick = onExtend30m,
                        modifier = Modifier.weight(1f)
                    )
                    CalmSoftButton(
                        text = stringResource(R.string.guest_disable),
                        tone = p.danger,
                        onClick = onDisableGuest,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        CalmCard {
            OutlinedTextField(
                value = ssid,
                onValueChange = { ssid = it },
                label = { Text(stringResource(R.string.guest_ssid_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.password)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Auto-off Timer
            Text(
                text = stringResource(R.string.guest_duration_label),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.text
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(30, 60, 120, 240).forEach { mins ->
                    CalmChip(
                        text = if (mins < 60) "${mins}m" else "${mins / 60}h",
                        selected = duration == mins,
                        onClick = { duration = mins },
                        tone = p.blue
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Guest Speed Limit Control
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Lucide.Gauge,
                        contentDescription = null,
                        tint = p.sageText,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.guest_speed_limit_title),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                }
                CalmPill(
                    text = "$maxSpeed Mbps",
                    tone = p.green
                )
            }
            Slider(
                value = speedSlider,
                onValueChange = {
                    speedSlider = it
                    maxSpeed = it.toInt().coerceIn(1, 100)
                },
                valueRange = 2f..100f
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(5, 10, 15, 25, 50, 100).forEach { preset ->
                    CalmChip(
                        text = "$preset Mbps",
                        selected = maxSpeed == preset,
                        onClick = {
                            maxSpeed = preset
                            speedSlider = preset.toFloat()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isolation, onCheckedChange = { isolation = it })
                Text(
                    text = stringResource(R.string.guest_isolation),
                    fontSize = 12.5.sp,
                    color = p.text
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onStartGuest(ssid, password, duration, isolation, maxSpeed) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep)
            ) {
                Text(
                    text = stringResource(
                        if (guestState.isEnabled) R.string.guest_update_settings else R.string.guest_enable
                    ),
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
fun SchedulesScreen(
    schedules: List<RouterSchedule>,
    onUpsert: (RouterSchedule) -> Unit,
    onDelete: (RouterSchedule) -> Unit,
    onBack: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var newTitle by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ScheduleType.WIFI_SLEEP) }
    var startHour by remember { mutableIntStateOf(1) }
    var endHour by remember { mutableIntStateOf(7) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BentoGlassCard(accentGlow = BrandCyanGlow) {
                Text(
                    text = if (isArabic) "إضافة جدول جديد (إطفاء الواي فاي / ريستارت / إيقاف أجهزة)" else "Add Smart Schedule",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text(if (isArabic) "اسم الجدول" else "Schedule Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScheduleType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.name.replace("_", " "), maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onUpsert(
                            RouterSchedule(
                                title = newTitle.ifBlank { selectedType.name.replace("_", " ") },
                                type = selectedType,
                                startHour = startHour,
                                startMinute = 0,
                                endHour = if (selectedType == ScheduleType.AUTO_REBOOT) null else endHour,
                                endMinute = if (selectedType == ScheduleType.AUTO_REBOOT) null else 0,
                                enabled = true,
                                syncToRouterNative = true
                            )
                        )
                        newTitle = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "حفظ الجدول" else "Add Schedule")
                }
            }
        }

        items(schedules, key = { it.id }) { sched ->
            BentoGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sched.title, style = MaterialTheme.typography.titleMedium)
                        val timeRange = if (sched.endHour != null) {
                            "%02d:%02d → %02d:%02d".format(sched.startHour, sched.startMinute, sched.endHour, sched.endMinute ?: 0)
                        } else {
                            "%02d:%02d".format(sched.startHour, sched.startMinute)
                        }
                        Text("${sched.type.name} • $timeRange", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = sched.enabled,
                        onCheckedChange = { onUpsert(sched.copy(enabled = it)) }
                    )
                    IconButton(onClick = { onDelete(sched) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Lucide.Trash2,
                            contentDescription = "Delete",
                            tint = AuraCoralDanger,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SmartHomeScreen(
    alexaBridgeEnabled: Boolean,
    bridgeEndpoint: String,
    exposedSwitches: List<VirtualSmartSwitch>,
    onToggleAlexaBridge: (Boolean) -> Unit,
    onTriggerSwitch: (VirtualSmartSwitch, Boolean) -> Unit,
    onSyncGoogleShortcuts: () -> Unit,
    onBack: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Amazon Alexa Local Discovery Bridge (100% Offline LAN with MulticastLock)
        BentoGlassCard(accentGlow = if (alexaBridgeEnabled) AuraEmeraldSafe else BrandCyanGlow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    BentoIconBadge(
                        icon = Lucide.Radio,
                        tint = if (alexaBridgeEnabled) AuraEmeraldSafe else BrandCyanGlow
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isArabic) "جسر Amazon Alexa المحلي" else "Amazon Alexa Local Bridge",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (alexaBridgeEnabled) "ON • $bridgeEndpoint" else (if (isArabic) "متوقف — شغّله لاكتشاف الأجهزة" else "Stopped — turn ON to discover devices"),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (alexaBridgeEnabled) AuraEmeraldSafe else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = alexaBridgeEnabled, onCheckedChange = onToggleAlexaBridge)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isArabic) {
                    "لإضافة أجهزتك داخل تطبيق Alexa:\n1) فعّل الجسر أعلاه على نفس شبكة الواي فاي.\n2) افتح تطبيق Alexa ← Devices ← (+) ← Add Device ← Other ← Philips Hue V1 أو قل لـ Echo: \"Alexa, discover devices\"."
                } else {
                    "Add devices in Alexa:\n1) Turn ON the bridge above on your home Wi-Fi.\n2) Open Alexa App → Devices → (+) → Add Device → Other / Philips Hue V1, or say \"Alexa, discover devices\"."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { GoogleHomeShortcutPublisher.openAlexaApp(context) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = CompactButtonPadding
            ) {
                Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isArabic) "فتح تطبيق Amazon Alexa" else "Open Amazon Alexa App")
            }
        }

        // 2. Google Home & Google Assistant Integration
        BentoGlassCard(accentGlow = BrandElectricBlue) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BentoIconBadge(icon = Lucide.Bot, tint = BrandElectricBlue)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "ربط Google Home و Google Assistant" else "Google Home & Assistant",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isArabic) "اختصارات فورية أوفلاين + دعم Cloud Works with Google" else "Instant offline Routines + optional Works with Google Cloud",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isArabic) {
                    "• الطريقة الفورية (أوفلاين): اضغط «مزامنة الاختصارات» ثم افتح Google Home ← Automations ← Add Routine ← Custom Action واكتب: \"Open Game Mode in Router Control\" أو \"Reboot Router in Router Control\".\n• لإظهارها كأجهزة Switches حقيقية داخل Google Home (+ Add Device → Works with Google): استخدم ملف cloud-bridge/google-home-worker.js المجاني على Cloudflare Workers المرفق في المستودع."
                } else {
                    "• Instant (Offline): Tap Sync Shortcuts, then in Google Home → Automations → Add Routine → Custom Action type: \"Open Game Mode in Router Control\" or \"Reboot Router in Router Control\".\n• Native Google Home Devices (+ Add Device → Works with Google): Deploy the free cloud-bridge/google-home-worker.js included in the GitHub repo."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncGoogleShortcuts,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = CompactButtonPadding,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                ) {
                    Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "مزامنة الأوامر" else "Sync Shortcuts", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { GoogleHomeShortcutPublisher.openGoogleHomeApp(context) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = CompactButtonPadding
                ) {
                    Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Google Home", maxLines = 1)
                }
            }
        }

        // 3. Exposed Smart Home Devices (Interactive Test Switches)
        BentoGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "الأجهزة الافتراضية المكشوفة (${exposedSwitches.size})" else "Exposed Smart Devices (${exposedSwitches.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                SignalBadgePill(if (isArabic) "تفاعلي" else "Live Test", AuraEmeraldSafe)
            }
            Spacer(modifier = Modifier.height(8.dp))
            exposedSwitches.forEach { sw ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        BentoIconBadge(
                            icon = Lucide.Power,
                            tint = if (sw.isOn) AuraEmeraldSafe else BrandCyanGlow,
                            containerSize = 34.dp,
                            iconSize = 17.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(sw.friendlyName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = sw.actionType.replace("_", " "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = sw.isOn,
                        onCheckedChange = { turnOn -> onTriggerSwitch(sw, turnOn) }
                    )
                }
            }
        }
    }
}

@Composable
fun TimelineScreen(
    events: List<TimelineEvent>,
    onBack: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(events, key = { it.id }) { ev ->
            val color = when (ev.severity) {
                AuditSeverity.CRITICAL -> AuraCoralDanger
                AuditSeverity.WARNING -> AuraAmberWarn
                AuditSeverity.PASS -> AuraEmeraldSafe
                AuditSeverity.INFO -> BrandCyanGlow
            }
            BentoGlassCard(accentGlow = color) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isArabic) ev.titleAr else ev.titleEn,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    SignalBadgePill(ev.category, color)
                }
                Text(
                    text = if (isArabic) ev.detailAr else ev.detailEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = fmt.format(Date(ev.timestampMillis)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
