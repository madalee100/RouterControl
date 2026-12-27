/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.guest

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.RouterSchedule
import com.routercontrol.app.domain.model.ScheduleType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.SignalBadgePill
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
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var ssid by remember(guestState.ssid) { mutableStateOf(guestState.ssid) }
    var password by remember(guestState.password) { mutableStateOf(guestState.password) }
    var duration by remember { mutableIntStateOf(guestState.durationMinutes) }
    var isolation by remember { mutableStateOf(guestState.clientIsolation) }
    var maxSpeed by remember { mutableIntStateOf(guestState.maxSpeedMbps) }

    val qrBitmap = remember(guestState.isEnabled, ssid, password) {
        if (guestState.isEnabled) guestManager.generateQrBitmap(guestState.wifiQrPayload(), 420) else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text(stringResource(R.string.guest_wifi_title), style = MaterialTheme.typography.headlineMedium)
        }

        if (guestState.isEnabled) {
            BentoGlassCard(accentGlow = AuraEmeraldSafe) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(guestState.ssid, style = MaterialTheme.typography.titleLarge)
                    SignalBadgePill("${guestState.remainingMinutes()} min left", AuraEmeraldSafe)
                }
                Spacer(modifier = Modifier.height(10.dp))
                qrBitmap?.let { bmp ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Guest Wi-Fi QR Code",
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.guest_qr_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExtend30m, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.guest_extend_30))
                    }
                    Button(
                        onClick = onDisableGuest,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraCoralDanger)
                    ) {
                        Text(stringResource(R.string.guest_disable))
                    }
                }
            }
        }

        BentoGlassCard {
            OutlinedTextField(
                value = ssid,
                onValueChange = { ssid = it },
                label = { Text("Guest SSID") },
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
            Spacer(modifier = Modifier.height(10.dp))
            Text(if (isArabic) "مدة التشغيل التلقائي (تايمر):" else "Auto-Off Timer Duration:")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 120, 240).forEach { mins ->
                    FilterChip(
                        selected = duration == mins,
                        onClick = { duration = mins },
                        label = { Text(if (mins < 60) "${mins}m" else "${mins / 60}h") }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isolation, onCheckedChange = { isolation = it })
                Text(stringResource(R.string.guest_isolation))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onStartGuest(ssid, password, duration, isolation, maxSpeed) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
            ) {
                Text(stringResource(R.string.guest_enable))
            }
        }
        Spacer(modifier = Modifier.height(80.dp))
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                Text(stringResource(R.string.schedules_title), style = MaterialTheme.typography.headlineMedium)
            }
        }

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
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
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
                            Icons.Rounded.Delete,
                            contentDescription = "Delete",
                            tint = AuraCoralDanger,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

@Composable
fun SmartHomeScreen(
    alexaBridgeEnabled: Boolean,
    accessPoints: List<AccessPointNode>,
    onToggleAlexaBridge: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text(stringResource(R.string.smarthome_title), style = MaterialTheme.typography.headlineMedium)
        }

        BentoGlassCard(accentGlow = if (alexaBridgeEnabled) AuraEmeraldSafe else BrandCyanGlow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.alexa_bridge_toggle), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (isArabic) {
                            "جسر محلي أوفلاين (SSDP/Hue) بدون سيرفر سحابي. قل لـ Echo: \"Alexa, discover devices\"."
                        } else {
                            "100% Offline LAN Bridge (SSDP/Hue, zero cloud). Say \"Alexa, discover devices\" on Echo."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = alexaBridgeEnabled, onCheckedChange = onToggleAlexaBridge)
            }
        }

        BentoGlassCard {
            Text(
                text = if (isArabic) "الأوامر الصوتية الجاهزة (الراوتر + كل Access Point + الأوضاع الأربعة)" else "Exposed Voice Switches (Main Router + APs + 4 Modes)",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            val commands = buildList {
                add("• \"Alexa / Hey Google, turn on Router Restart\"")
                add("• \"Alexa / Hey Google, turn off Home Wi-Fi\"")
                add("• \"Alexa / Hey Google, turn on Guest Wi-Fi\"")
                add("• \"Alexa / Hey Google, turn on Game Mode\"")
                add("• \"Alexa / Hey Google, turn on Streaming / Downloading / Browsing Mode\"")
                accessPoints.forEach { ap ->
                    add("• \"Alexa / Hey Google, turn on Restart ${ap.name}\"")
                    add("• \"Alexa / Hey Google, turn off ${ap.name} Wi-Fi\"")
                }
            }
            commands.forEach { cmd ->
                Text(cmd, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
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
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                Text(stringResource(R.string.timeline_title), style = MaterialTheme.typography.headlineMedium)
            }
        }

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

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}
