/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.guest

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.defaultMinSize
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
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Laptop
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.routercontrol.app.ui.components.CalmSwitch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.core.smarthome.GoogleHomeShortcutPublisher
import com.routercontrol.app.core.smarthome.VirtualSmartSwitch
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.RouterSchedule
import com.routercontrol.app.domain.model.ScheduleType
import com.routercontrol.app.domain.model.TimelineEvent
import androidx.compose.foundation.shape.CircleShape
import com.routercontrol.app.ui.components.BentoHero3DCard
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmEmptyCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmTabHero
import com.routercontrol.app.ui.components.ltrIsolate
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmSwitchColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun GuestWifiScreen(
    guestState: GuestWifiState,
    guestManager: TimedGuestWifiManager,
    guestDevices: List<ClientDevice> = emptyList(),
    isUpdating: Boolean = false,
    bottomSpacerDp: Int = 32,
    onRefreshGuest: () -> Unit = {},
    onStartGuest: (String, String, Boolean) -> Unit,
    onDisableGuest: () -> Unit,
    onBlockDevice: (String) -> Unit = {},
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefreshGuest()
    }
    val p = calm()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var ssid by remember(guestState.ssid) { mutableStateOf(guestState.ssid) }
    var password by remember(guestState.password) { mutableStateOf(guestState.password) }
    var isolation by remember(guestState.clientIsolation) { mutableStateOf(guestState.clientIsolation) }
    var showInputPassword by remember { mutableStateOf(false) }
    var showCardPassword by remember { mutableStateOf(false) }
    var copiedField by remember { mutableStateOf<String?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(guestState.isEnabled) {
        while (guestState.isEnabled) {
            nowMillis = System.currentTimeMillis()
            delay(30_000L)
        }
        nowMillis = System.currentTimeMillis()
    }

    LaunchedEffect(copiedField) {
        if (copiedField != null) {
            delay(1600L)
            copiedField = null
        }
    }

    val cleanSsid = ssid.trim()
    val cleanPassword = password.trim()
    val passwordTooShort = cleanPassword.length < 8
    val isExpired = !guestState.isEnabled &&
        guestState.expiresAtMillis > 0L &&
        guestState.expiresAtMillis <= nowMillis
    val remainingMinutes = if (guestState.isEnabled) guestState.remainingMinutes(nowMillis) else 0

    val qrBitmap = remember(guestState.isEnabled, guestState.ssid, guestState.password) {
        if (guestState.isEnabled) guestManager.generateQrBitmap(guestState.wifiQrPayload(), 440) else null
    }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = p.sageDeep,
        uncheckedThumbColor = p.muted,
        uncheckedTrackColor = p.cardSoft,
        uncheckedBorderColor = p.border
    )

    val statusText = stringResource(
        when {
            isUpdating -> R.string.guest_applying
            guestState.isEnabled -> R.string.calm_net_guest_active
            isExpired -> R.string.calm_net_guest_expired
            else -> R.string.calm_net_guest_off
        }
    )
    val heroSub = when {
        isExpired -> stringResource(R.string.calm_net_guest_expired_sub)
        guestState.isEnabled && remainingMinutes > 0 ->
            stringResource(R.string.calm_net_guest_on_sub, remainingMinutes)
        guestState.isEnabled -> stringResource(R.string.calm_net_guest_on_notimer)
        else -> stringResource(R.string.calm_net_guest_off_subtitle)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Hero
        CalmTabHero(
            title = stringResource(R.string.guest_wifi_title),
            statusText = statusText,
            drawableRes = R.drawable.img_hero_guest_3d,
            contentDescription = stringResource(R.string.guest_wifi_title),
            subtitle = heroSub,
            danger = isExpired,
            isDown = isExpired,
            isLoading = isUpdating,
            mirrorInRtl = true,
            minHeight = 142.dp,
            stageWidth = 124.dp,
            assetWidth = 110.dp,
            assetHeight = 86.dp
        ) {
            val actionLabel = when {
                guestState.isEnabled -> stringResource(R.string.calm_net_guest_extend)
                isExpired -> stringResource(R.string.calm_net_guest_reactivate)
                else -> stringResource(R.string.calm_net_guest_off_action)
            }
            val actionEnabled = !isUpdating && (guestState.isEnabled || isExpired || !passwordTooShort)
            Row(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = if (actionEnabled) 0.18f else 0.08f))
                    .border(
                        1.dp,
                        Color.White.copy(alpha = if (actionEnabled) 0.30f else 0.14f),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = actionEnabled) {
                        if (guestState.isEnabled) {
                            onStartGuest(guestState.ssid, guestState.password, guestState.clientIsolation)
                        } else {
                            onStartGuest(cleanSsid, cleanPassword, isolation)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = if (actionEnabled) 1f else 0.5f)
                )
            }
        }

        if (guestState.isEnabled) {
            // 2. Credentials card
            CalmCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 13.dp, vertical = 4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calm_net_guest_ssid_label),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = p.muted
                        )
                        CalmLtrText(
                            text = guestState.ssid,
                            style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold),
                            color = p.text,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(guestState.ssid))
                            copiedField = "ssid"
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedField == "ssid") Lucide.Check else Lucide.Copy,
                            contentDescription = stringResource(R.string.settings_copy),
                            tint = if (copiedField == "ssid") p.sageText else p.muted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                HorizontalDivider(color = p.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calm_net_guest_pass_label),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = p.muted
                        )
                        CalmLtrText(
                            text = if (showCardPassword) guestState.password
                            else "•".repeat(guestState.password.length.coerceIn(8, 14)),
                            style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold),
                            color = p.text,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                    IconButton(
                        onClick = { showCardPassword = !showCardPassword },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (showCardPassword) Lucide.EyeOff else Lucide.Eye,
                            contentDescription = stringResource(R.string.guest_toggle_password_visibility),
                            tint = p.muted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(guestState.password))
                            copiedField = "pass"
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedField == "pass") Lucide.Check else Lucide.Copy,
                            contentDescription = stringResource(R.string.settings_copy),
                            tint = if (copiedField == "pass") p.sageText else p.muted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // 3. QR card
            CalmCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 13.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    qrBitmap?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.guest_qr_cd),
                                modifier = Modifier.size(86.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calm_net_guest_qr_title),
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.calm_net_guest_qr_sub),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = p.muted,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmSoftButton(
                            text = stringResource(R.string.guest_share),
                            tone = p.blue,
                            icon = Lucide.Share2,
                            onClick = {
                                val shareText = context.getString(
                                    R.string.guest_share_body,
                                    guestState.ssid,
                                    guestState.password
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        )
                    }
                }
            }

            // 4. Connected guests
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.calm_net_connected_guests, guestDevices.size),
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isUpdating, onClick = onDisableGuest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.calm_net_disconnect_all),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.danger.text,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
            CalmCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                if (guestDevices.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.guest_devices_empty),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.muted,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    guestDevices.forEachIndexed { idx, dev ->
                        if (idx > 0) HorizontalDivider(color = p.border)
                        val devIcon = com.routercontrol.app.ui.devices.resolveDeviceIcon(dev)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalmIconBox(
                                icon = devIcon,
                                tone = p.blue,
                                size = 34.dp,
                                corner = 12.dp,
                                iconSize = 16.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dev.displayLabel,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                CalmLtrText(
                                    text = "${ltrIsolate(dev.band)} • ${stringResource(R.string.calm_net_guest_connected_now)}",
                                    style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                                    color = p.muted,
                                    modifier = Modifier.padding(top = 1.dp)
                                )
                            }
                            IconButton(
                                onClick = { onBlockDevice(dev.mac) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Lucide.Ban,
                                    contentDescription = stringResource(R.string.guest_block_btn),
                                    tint = p.danger.text,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            CalmSoftButton(
                text = stringResource(R.string.calm_net_guest_stop),
                tone = p.danger,
                icon = Lucide.WifiOff,
                enabled = !isUpdating,
                onClick = onDisableGuest,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (isExpired) {
            // Expired state: red ring hero already shown, plus session ended empty card
            CalmEmptyCard(
                icon = Lucide.WifiOff,
                title = stringResource(R.string.calm_net_guest_session_ended),
                subtitle = stringResource(R.string.calm_net_guest_session_ended_sub),
                actionLabel = stringResource(R.string.calm_net_guest_start),
                onAction = { onStartGuest(cleanSsid, cleanPassword, isolation) },
                tone = p.orange
            )
        } else {
            // Off state: settings + primary turn-on CTA
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(
                        icon = Lucide.SlidersHorizontal,
                        tone = p.blue,
                        size = 34.dp,
                        corner = 11.dp,
                        iconSize = 17.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.guest_settings_title),
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = { Text(stringResource(R.string.guest_ssid_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Lucide.Wifi,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isUpdating
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Lucide.Lock,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { showInputPassword = !showInputPassword },
                            enabled = !isUpdating,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (showInputPassword) Lucide.EyeOff else Lucide.Eye,
                                contentDescription = stringResource(R.string.guest_toggle_password_visibility),
                                tint = p.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    visualTransformation = if (showInputPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    supportingText = if (passwordTooShort) {
                        { Text(stringResource(R.string.guest_password_min_8)) }
                    } else null,
                    isError = passwordTooShort,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isUpdating
                )

                Spacer(modifier = Modifier.height(8.dp))

                CalmSoftButton(
                    text = stringResource(R.string.guest_generate_password),
                    tone = p.green,
                    icon = Lucide.RefreshCw,
                    enabled = !isUpdating,
                    onClick = {
                        password = guestManager.generateStrongPassword()
                        showInputPassword = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.cardSoft)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .clickable(enabled = !isUpdating) { isolation = !isolation }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(
                        icon = Lucide.Shield,
                        tone = if (isolation) p.green else p.sand,
                        size = 36.dp,
                        corner = 12.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.guest_isolation_title),
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.guest_isolation_sub),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = p.muted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    CalmSwitch(
                        checked = isolation,
                        onCheckedChange = { isolation = it },
                        enabled = !isUpdating,
                        colors = switchColors
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                CalmSoftButton(
                    text = stringResource(R.string.calm_net_guest_start),
                    tone = p.green,
                    icon = Lucide.Wifi,
                    enabled = !isUpdating && !passwordTooShort,
                    onClick = { onStartGuest(cleanSsid, cleanPassword, isolation) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(bottomSpacerDp.dp))
    }
}


@Composable
fun SchedulesScreen(
    schedules: List<RouterSchedule>,
    onUpsert: (RouterSchedule) -> Unit,
    onDelete: (RouterSchedule) -> Unit,
    onBack: () -> Unit
) {
    val p = calm()
    var newTitle by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ScheduleType.WIFI_SLEEP) }
    var startHour by remember { mutableIntStateOf(1) }
    var endHour by remember { mutableIntStateOf(7) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "schedule_hero") {
            val activeCount = schedules.count { it.enabled }
            val schedGlow = if (activeCount > 0) Color(0xFF34F5A5) else Color(0xFFC084FC)
            BentoHero3DCard(
                drawableRes = R.drawable.img_hero_schedule_3d,
                visualDescription = stringResource(R.string.header_title_schedules),
                glowColor = schedGlow,
                endCaption = {
                    CalmLtrText(
                        text = "$activeCount / ${schedules.size}",
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, schedGlow.copy(alpha = 0.42f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CalmPulseDot(color = schedGlow, size = 6.dp, active = activeCount > 0)
                    Text(
                        text = stringResource(R.string.header_sub_schedules, activeCount),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                Text(
                    text = stringResource(R.string.header_title_schedules),
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                )
                Text(
                    text = stringResource(R.string.schedule_add_title),
                    fontSize = 11.sp,
                    lineHeight = 14.5.sp,
                    color = Color.White.copy(alpha = 0.84f),
                )
            }
        }

        item(key = "add_schedule") {
            CalmCard(borderColor = p.green.border) {
                Text(
                    text = stringResource(R.string.schedule_add_title),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text(stringResource(R.string.schedule_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScheduleType.entries.forEach { t ->
                        val typeLabel = when (t) {
                            ScheduleType.WIFI_SLEEP -> R.string.schedule_type_wifi_sleep
                            ScheduleType.DEVICE_BEDTIME -> R.string.schedule_type_bedtime
                            ScheduleType.AUTO_REBOOT -> R.string.schedule_type_reboot
                        }
                        CalmChip(
                            text = stringResource(typeLabel),
                            selected = selectedType == t,
                            onClick = { selectedType = t }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Hour Pickers (fixes previously hardcoded 01:00 -> 07:00!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScheduleHourStepper(
                        label = stringResource(R.string.schedule_start_hour),
                        hour = startHour,
                        onChange = { startHour = it },
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedType != ScheduleType.AUTO_REBOOT) {
                        ScheduleHourStepper(
                            label = stringResource(R.string.schedule_end_hour),
                            hour = endHour,
                            onChange = { endHour = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.sageDeep,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.schedule_save_btn), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (schedules.isEmpty()) {
            item(key = "empty_schedules") {
                com.routercontrol.app.ui.components.CalmEmptyState(
                    icon = Lucide.Clock,
                    title = stringResource(R.string.schedule_empty_title),
                    subtitle = stringResource(R.string.schedule_empty_sub),
                    tone = p.blue
                )
            }
        } else {
            items(schedules, key = { it.id }) { sched ->
                CalmCard(
                    modifier = Modifier.animateItem(),
                    borderColor = if (sched.enabled) p.green.border else p.border
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sched.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            val timeRange = if (sched.endHour != null) {
                                "%02d:%02d → %02d:%02d".format(Locale.US, sched.startHour, sched.startMinute, sched.endHour, sched.endMinute ?: 0)
                            } else {
                                "%02d:%02d".format(Locale.US, sched.startHour, sched.startMinute)
                            }
                            CalmLtrText(
                                text = "${stringResource(
                                    when (sched.type) {
                                        ScheduleType.WIFI_SLEEP -> R.string.schedule_type_wifi_sleep
                                        ScheduleType.DEVICE_BEDTIME -> R.string.schedule_type_bedtime
                                        ScheduleType.AUTO_REBOOT -> R.string.schedule_type_reboot
                                    }
                                )} • $timeRange",
                                style = TextStyle(fontSize = 11.5.sp),
                                color = p.muted
                            )
                        }
                        CalmSwitch(
                            checked = sched.enabled,
                            onCheckedChange = { onUpsert(sched.copy(enabled = it)) },
                            colors = com.routercontrol.app.ui.components.calmSwitchColors()
                        )
                        IconButton(
                            onClick = { onDelete(sched) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Lucide.Trash2,
                                contentDescription = stringResource(R.string.schedule_delete_cd),
                                tint = p.danger.text,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }
}

@Composable
private fun ScheduleHourStepper(
    label: String,
    hour: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(p.cardSoft)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = p.muted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconBox(
                icon = Lucide.Minus,
                tone = p.blue,
                size = 36.dp,
                corner = 11.dp,
                iconSize = 16.dp,
                onClick = { onChange((hour + 23) % 24) }
            )
            CalmLtrText(
                text = "%02d:00".format(Locale.US, hour),
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = p.text
            )
            CalmIconBox(
                icon = Lucide.Plus,
                tone = p.blue,
                size = 36.dp,
                corner = 11.dp,
                iconSize = 16.dp,
                onClick = { onChange((hour + 1) % 24) }
            )
        }
    }
}

private enum class TimelineDateFilter {
    TODAY,
    YESTERDAY,
    LAST_7_DAYS,
    CUSTOM_DATE,
    ALL
}

private fun startOfLocalDayMillis(epochMillis: Long, dayOffset: Int = 0): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = epochMillis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    if (dayOffset != 0) cal.add(Calendar.DAY_OF_YEAR, dayOffset)
    return cal.timeInMillis
}

private fun utcPickerMillisToLocalDayBounds(utcMillis: Long): Pair<Long, Long> {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    val localStart = Calendar.getInstance().apply {
        set(
            utcCal.get(Calendar.YEAR),
            utcCal.get(Calendar.MONTH),
            utcCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }
    val startMs = localStart.timeInMillis
    localStart.add(Calendar.DAY_OF_YEAR, 1)
    return startMs to localStart.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    events: List<TimelineEvent>,
    onBack: () -> Unit
) {
    val p = calm()
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language.startsWith("ar")
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val fullFmt = remember(locale) { SimpleDateFormat("MMM dd, HH:mm:ss", locale) }
    val timeOnlyFmt = remember(locale) { SimpleDateFormat("HH:mm:ss", locale) }
    val dayLabelFmt = remember(locale) { SimpleDateFormat("MMM dd, yyyy", locale) }

    var selectedFilter by remember { mutableStateOf(TimelineDateFilter.TODAY) }
    var customDateUtcMillis by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val nowMillis = remember(events.size) { System.currentTimeMillis() }
    val todayStart = remember(nowMillis) { startOfLocalDayMillis(nowMillis, 0) }
    val tomorrowStart = remember(nowMillis) { startOfLocalDayMillis(nowMillis, 1) }
    val yesterdayStart = remember(nowMillis) { startOfLocalDayMillis(nowMillis, -1) }
    val last7Start = remember(nowMillis) { startOfLocalDayMillis(nowMillis, -6) }

    val sortedEvents = remember(events) { events.sortedByDescending { it.timestampMillis } }
    val todayCount = remember(sortedEvents, todayStart, tomorrowStart) {
        sortedEvents.count { it.timestampMillis in todayStart until tomorrowStart }
    }
    val filteredEvents = remember(sortedEvents, selectedFilter, customDateUtcMillis, todayStart, tomorrowStart, yesterdayStart, last7Start) {
        when (selectedFilter) {
            TimelineDateFilter.TODAY -> sortedEvents.filter { it.timestampMillis in todayStart until tomorrowStart }
            TimelineDateFilter.YESTERDAY -> sortedEvents.filter { it.timestampMillis in yesterdayStart until todayStart }
            TimelineDateFilter.LAST_7_DAYS -> sortedEvents.filter { it.timestampMillis >= last7Start }
            TimelineDateFilter.CUSTOM_DATE -> {
                val utc = customDateUtcMillis
                if (utc == null) {
                    sortedEvents
                } else {
                    val (startMs, endMs) = utcPickerMillisToLocalDayBounds(utc)
                    sortedEvents.filter { it.timestampMillis in startMs until endMs }
                }
            }
            TimelineDateFilter.ALL -> sortedEvents
        }
    }

    val customDateChipText = customDateUtcMillis?.let { utc ->
        val (localStart, _) = utcPickerMillisToLocalDayBounds(utc)
        dayLabelFmt.format(Date(localStart))
    } ?: stringResource(R.string.timeline_filter_pick_date)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Date Filter Strip (Default: Today)
        item(key = "timeline_date_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmChip(
                        text = if (todayCount > 0) {
                            "${stringResource(R.string.timeline_filter_today)} ($todayCount)"
                        } else {
                            stringResource(R.string.timeline_filter_today)
                        },
                        selected = selectedFilter == TimelineDateFilter.TODAY,
                        onClick = { selectedFilter = TimelineDateFilter.TODAY },
                        tone = p.green
                    )
                    CalmChip(
                        text = stringResource(R.string.timeline_filter_yesterday),
                        selected = selectedFilter == TimelineDateFilter.YESTERDAY,
                        onClick = { selectedFilter = TimelineDateFilter.YESTERDAY },
                        tone = p.blue
                    )
                    CalmChip(
                        text = stringResource(R.string.timeline_filter_7d),
                        selected = selectedFilter == TimelineDateFilter.LAST_7_DAYS,
                        onClick = { selectedFilter = TimelineDateFilter.LAST_7_DAYS },
                        tone = p.blue
                    )
                    CalmChip(
                        text = customDateChipText,
                        selected = selectedFilter == TimelineDateFilter.CUSTOM_DATE,
                        leadingIcon = Lucide.CalendarDays,
                        onClick = { showDatePicker = true },
                        tone = p.purple
                    )
                    CalmChip(
                        text = stringResource(R.string.timeline_filter_all),
                        selected = selectedFilter == TimelineDateFilter.ALL,
                        onClick = { selectedFilter = TimelineDateFilter.ALL },
                        tone = p.sand
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeLabel = when (selectedFilter) {
                        TimelineDateFilter.TODAY -> stringResource(R.string.timeline_showing_today)
                        TimelineDateFilter.YESTERDAY -> stringResource(R.string.timeline_filter_yesterday)
                        TimelineDateFilter.LAST_7_DAYS -> stringResource(R.string.timeline_filter_7d)
                        TimelineDateFilter.CUSTOM_DATE -> customDateChipText
                        TimelineDateFilter.ALL -> stringResource(R.string.timeline_filter_all)
                    }
                    Text(
                        text = activeLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.muted
                    )
                    CalmPill(
                        text = stringResource(R.string.timeline_events_count, filteredEvents.size),
                        tone = if (filteredEvents.isNotEmpty()) p.green else p.sand
                    )
                }
            }
        }

        if (filteredEvents.isEmpty()) {
            item(key = "empty_timeline") {
                val hasOlderEvents = sortedEvents.isNotEmpty() && selectedFilter != TimelineDateFilter.ALL
                com.routercontrol.app.ui.components.CalmEmptyState(
                    icon = Lucide.History,
                    title = stringResource(
                        if (hasOlderEvents) R.string.timeline_empty_date_title else R.string.timeline_empty_title
                    ),
                    subtitle = stringResource(
                        if (hasOlderEvents) R.string.timeline_empty_date_sub else R.string.timeline_empty_sub
                    ),
                    tone = p.sand,
                    actionLabel = if (hasOlderEvents) stringResource(R.string.timeline_filter_all) else null,
                    onAction = if (hasOlderEvents) ({ selectedFilter = TimelineDateFilter.ALL }) else null
                )
            }
        } else {
            items(filteredEvents, key = { it.id }) { ev ->
                val tone = when (ev.severity) {
                    AuditSeverity.CRITICAL -> p.danger
                    AuditSeverity.WARNING -> p.orange
                    AuditSeverity.PASS -> p.green
                    AuditSeverity.INFO -> p.blue
                }
                CalmCard(
                    modifier = Modifier.animateItem(),
                    borderColor = tone.border
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) ev.titleAr else ev.titleEn,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        CalmPill(ev.category, tone)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isArabic) ev.detailAr else ev.detailEn,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = p.muted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val formattedTime = if (selectedFilter == TimelineDateFilter.TODAY) {
                        timeOnlyFmt.format(Date(ev.timestampMillis))
                    } else {
                        fullFmt.format(Date(ev.timestampMillis))
                    }
                    CalmLtrText(
                        text = formattedTime,
                        style = TextStyle(fontSize = 11.sp),
                        color = p.faint
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = customDateUtcMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = pickerState.selectedDateMillis
                    if (picked != null) {
                        customDateUtcMillis = picked
                        selectedFilter = TimelineDateFilter.CUSTOM_DATE
                    }
                    showDatePicker = false
                }) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
