/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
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
import com.composables.icons.lucide.Power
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.routercontrol.app.domain.guest.GuestPasswordStrength
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.RouterSchedule
import com.routercontrol.app.domain.model.ScheduleType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmSwitchColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var ssid by remember(guestState.ssid) { mutableStateOf(guestState.ssid) }
    var password by remember(guestState.password) { mutableStateOf(guestState.password) }
    var isolation by remember(guestState.clientIsolation) { mutableStateOf(guestState.clientIsolation) }
    var showInputPassword by remember { mutableStateOf(false) }
    var showCardPassword by remember { mutableStateOf(false) }
    var copiedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(2000L)
            copiedRecently = false
        }
    }

    val cleanSsid = ssid.trim()
    val cleanPassword = password.trim()
    val passwordTooShort = cleanPassword.length < 8
    val hasUnsavedChanges = cleanSsid != guestState.ssid ||
        cleanPassword != guestState.password ||
        isolation != guestState.clientIsolation

    val heroBorder by animateColorAsState(
        targetValue = if (guestState.isEnabled) p.green.border else p.border,
        label = "guestHeroBorder"
    )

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Status & Quick Toggle Card
        CalmCard(borderColor = heroBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = if (guestState.isEnabled) Lucide.Wifi else Lucide.WifiOff,
                    tone = if (guestState.isEnabled) p.green else p.sand,
                    size = 50.dp,
                    corner = 16.dp,
                    iconSize = 24.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (guestState.isEnabled) {
                        CalmLtrText(
                            text = guestState.ssid,
                            style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Black),
                            color = p.text,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.guest_wifi_title),
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Black,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            when {
                                isUpdating -> R.string.guest_applying
                                guestState.isEnabled && guestState.clientIsolation -> R.string.network_guest_active_sub
                                guestState.isEnabled -> R.string.network_guest_active_sub_noiso
                                else -> R.string.guest_hero_off_sub
                            }
                        ),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (guestState.isEnabled || isUpdating) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (guestState.isEnabled || isUpdating) p.sageText else p.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                if (isUpdating) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = p.sageDeep
                        )
                    }
                } else {
                    Switch(
                        checked = guestState.isEnabled,
                        onCheckedChange = { turnOn ->
                            if (turnOn) {
                                if (!passwordTooShort) {
                                    onStartGuest(cleanSsid, cleanPassword, isolation)
                                }
                            } else {
                                onDisableGuest()
                            }
                        },
                        enabled = guestState.isEnabled || !passwordTooShort,
                        colors = switchColors
                    )
                }
            }

            AnimatedVisibility(
                visible = guestState.isEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmPill(
                        text = stringResource(R.string.home_card_active),
                        tone = p.green
                    )
                    CalmPill(
                        text = stringResource(R.string.guest_connected_count, guestDevices.size),
                        tone = if (guestDevices.isNotEmpty()) p.blue else p.sand
                    )
                    CalmPill(
                        text = stringResource(R.string.guest_badge_band),
                        tone = p.blue
                    )
                    CalmPill(
                        text = stringResource(R.string.guest_badge_security),
                        tone = p.sand
                    )
                    if (guestState.clientIsolation) {
                        CalmPill(
                            text = stringResource(R.string.guest_badge_isolated),
                            tone = p.green
                        )
                    }
                }
            }
        }

        // 2. Active QR Code, Instant Share & Turn Off Card (ONLY visible when Guest Wi-Fi is ON)
        AnimatedVisibility(
            visible = guestState.isEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CalmCard(borderColor = p.green.border) {
                qrBitmap?.let { bmp ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.White)
                                .border(1.dp, p.border, RoundedCornerShape(22.dp))
                                .padding(14.dp)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.guest_qr_cd),
                                modifier = Modifier.size(196.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Text(
                    text = stringResource(R.string.guest_qr_hint),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = p.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Compact Credentials Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.cardSoft)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.guest_network_label),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.muted
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        CalmLtrText(
                            text = guestState.ssid,
                            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
                            color = p.text,
                            maxLines = 1
                        )
                    }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.password),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.muted
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CalmLtrText(
                                text = if (showCardPassword) {
                                    guestState.password
                                } else {
                                    "•".repeat(guestState.password.length.coerceIn(8, 14))
                                },
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
                                color = p.text,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { showCardPassword = !showCardPassword },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (showCardPassword) Lucide.EyeOff else Lucide.Eye,
                                    contentDescription = stringResource(R.string.guest_toggle_password_visibility),
                                    tint = p.muted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Quick Copy & Share Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmSoftButton(
                        text = stringResource(if (copiedRecently) R.string.guest_copied else R.string.guest_copy_password),
                        tone = if (copiedRecently) p.green else p.blue,
                        icon = if (copiedRecently) Lucide.Check else Lucide.Copy,
                        onClick = {
                            clipboard.setText(AnnotatedString(guestState.password))
                            copiedRecently = true
                        },
                        modifier = Modifier.weight(1f)
                    )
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
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Turn Off button — ONLY rendered when Guest Wi-Fi is active
                CalmSoftButton(
                    text = stringResource(R.string.guest_disable),
                    tone = p.danger,
                    icon = Lucide.Power,
                    enabled = !isUpdating,
                    onClick = { if (!isUpdating) onDisableGuest() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 3. Network Settings Card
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
                    fontWeight = FontWeight.ExtraBold,
                    color = p.text
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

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

            Spacer(modifier = Modifier.height(10.dp))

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
                        enabled = !isUpdating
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

            // Password Strength Pill + 1-Tap Complex Password Generator
            val strength = remember(password) { guestManager.evaluatePasswordStrength(password) }
            val (strengthLabelRes, strengthTone) = when (strength) {
                GuestPasswordStrength.STRONG -> R.string.guest_password_strength_strong to p.green
                GuestPasswordStrength.MEDIUM -> R.string.guest_password_strength_medium to p.orange
                GuestPasswordStrength.WEAK -> R.string.guest_password_strength_weak to p.danger
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmPill(
                    text = stringResource(strengthLabelRes),
                    tone = strengthTone
                )
                CalmSoftButton(
                    text = stringResource(R.string.guest_generate_password),
                    tone = p.green,
                    icon = Lucide.RefreshCw,
                    enabled = !isUpdating,
                    onClick = {
                        password = guestManager.generateStrongPassword()
                        showInputPassword = true
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Client Isolation Toggle Tile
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
                Switch(
                    checked = isolation,
                    onCheckedChange = { isolation = it },
                    enabled = !isUpdating,
                    colors = switchColors
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val canSubmit = !isUpdating && !passwordTooShort && (!guestState.isEnabled || hasUnsavedChanges)
            Button(
                onClick = { onStartGuest(cleanSsid, cleanPassword, isolation) },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White,
                    disabledContainerColor = p.cardSoft,
                    disabledContentColor = p.muted
                )
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = if (guestState.isEnabled) Lucide.Check else Lucide.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(
                        when {
                            !guestState.isEnabled -> R.string.guest_enable
                            hasUnsavedChanges -> R.string.guest_update_settings
                            else -> R.string.guest_saved_no_changes
                        }
                    ),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // 4. Connected Guest Devices Card
        CalmCard(borderColor = if (guestDevices.isNotEmpty()) p.blue.border else p.border) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    CalmIconBox(
                        icon = Lucide.Users,
                        tone = if (guestDevices.isNotEmpty()) p.blue else p.sand,
                        size = 36.dp,
                        corner = 12.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.guest_devices_title),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                if (guestState.isEnabled) R.string.guest_devices_live_sub
                                else R.string.guest_devices_off_sub
                            ),
                            fontSize = 11.sp,
                            color = p.muted
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmPill(
                        text = "${guestDevices.size}",
                        tone = if (guestDevices.isNotEmpty()) p.blue else p.sand
                    )
                    IconButton(
                        onClick = onRefreshGuest,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.RefreshCw,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!guestState.isEnabled) {
                Text(
                    text = stringResource(R.string.guest_devices_enable_hint),
                    fontSize = 11.5.sp,
                    color = p.muted
                )
            } else if (guestDevices.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.cardSoft)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    guestDevices.forEachIndexed { idx, dev ->
                        val devIcon = com.routercontrol.app.ui.devices.resolveDeviceIcon(dev)
                        if (idx > 0) HorizontalDivider(color = p.border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalmIconBox(
                                icon = devIcon,
                                tone = p.blue,
                                size = 36.dp,
                                corner = 12.dp,
                                iconSize = 18.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dev.displayLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CalmLtrText(
                                    text = buildString {
                                        append(dev.ip)
                                        dev.signalDbm?.let { append(" • ${it} dBm") }
                                    },
                                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                    color = p.muted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            CalmSoftButton(
                                text = stringResource(R.string.guest_block_btn),
                                tone = p.danger,
                                icon = Lucide.Ban,
                                onClick = { onBlockDevice(dev.mac) }
                            )
                        }
                    }
                }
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
                                text = "${sched.type.name.replace("_", " ")} • $timeRange",
                                style = TextStyle(fontSize = 11.5.sp),
                                color = p.muted
                            )
                        }
                        Switch(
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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

@Composable
fun TimelineScreen(
    events: List<TimelineEvent>,
    onBack: () -> Unit
) {
    val p = calm()
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val fmt = remember(locale) { SimpleDateFormat("MMM dd, HH:mm:ss", locale) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (events.isEmpty()) {
            item(key = "empty_timeline") {
                com.routercontrol.app.ui.components.CalmEmptyState(
                    icon = Lucide.History,
                    title = stringResource(R.string.timeline_empty_title),
                    subtitle = stringResource(R.string.timeline_empty_sub),
                    tone = p.sand
                )
            }
        } else {
            items(events, key = { it.id }) { ev ->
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
                    CalmLtrText(
                        text = fmt.format(Date(ev.timestampMillis)),
                        style = TextStyle(fontSize = 11.sp),
                        color = p.faint
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }
}
