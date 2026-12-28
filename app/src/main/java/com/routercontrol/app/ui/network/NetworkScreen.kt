/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.network

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.QrCode
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.WifiOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.CalmTone

@Composable
fun NetworkScreen(
    guestWifi: GuestWifiState,
    accessPoints: List<AccessPointNode>,
    mainRouterName: String,
    mainRouterIp: String,
    isUpdatingGuestWifi: Boolean = false,
    onOpenGuestWifi: () -> Unit,
    onDisableGuestWifi: () -> Unit,
    onOpenAccessPoints: () -> Unit
) {
    val p = calm()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Guest Wi-Fi card
        CalmCard(
            onClick = onOpenGuestWifi,
            borderColor = if (guestWifi.isEnabled) p.green.border else p.border
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(
                    icon = if (guestWifi.isEnabled) Lucide.Wifi else Lucide.WifiOff,
                    tone = if (guestWifi.isEnabled) p.green else p.sand,
                    size = 42.dp,
                    corner = 15.dp,
                    iconSize = 22.dp
                )
                Spacer(modifier = Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (guestWifi.isEnabled) {
                        CalmLtrText(
                            text = guestWifi.ssid,
                            style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold),
                            color = p.text,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.network_guest_off_title),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(
                            when {
                                isUpdatingGuestWifi -> R.string.guest_applying
                                !guestWifi.isEnabled -> R.string.network_guest_off_sub
                                guestWifi.clientIsolation -> R.string.network_guest_active_sub
                                else -> R.string.network_guest_active_sub_noiso
                            }
                        ),
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = if (guestWifi.isEnabled || isUpdatingGuestWifi) p.sageText else p.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }
                if (guestWifi.isEnabled) {
                    Spacer(modifier = Modifier.width(8.dp))
                    CalmPill(
                        text = stringResource(R.string.home_card_active),
                        tone = p.green
                    )
                }
            }
            Spacer(modifier = Modifier.height(11.dp))
            if (guestWifi.isEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmSoftButton(
                        text = stringResource(R.string.guest_disable),
                        tone = p.danger,
                        icon = Lucide.Power,
                        enabled = !isUpdatingGuestWifi,
                        onClick = { if (!isUpdatingGuestWifi) onDisableGuestWifi() },
                        modifier = Modifier.weight(1f)
                    )
                    CalmSoftButton(
                        text = stringResource(R.string.network_qr_code),
                        tone = p.blue,
                        icon = Lucide.QrCode,
                        onClick = onOpenGuestWifi,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                CalmSoftButton(
                    text = stringResource(R.string.guest_enable),
                    tone = p.blue,
                    icon = Lucide.Wifi,
                    enabled = !isUpdatingGuestWifi,
                    onClick = onOpenGuestWifi,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Access points card
        CalmCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.network_aps_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.sageSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${accessPoints.size + 1}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.sageText,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAccessPoints)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.network_manage),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.sageText
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            // Main router row
            ApListRow(
                icon = Lucide.Router,
                iconTone = p.green,
                title = stringResource(R.string.network_main_router),
                subtitle = stringResource(R.string.network_main_sub, mainRouterName),
                pillText = stringResource(R.string.network_main_badge),
                pillTone = p.green,
                pillLtr = false,
                onClick = onOpenAccessPoints
            )

            accessPoints.forEach { ap ->
                val (tone, signalTextRes, badgeTextRes) = when {
                    !ap.isOnline || ap.rssiDbm <= -80 -> Triple(p.danger, R.string.network_ap_signal_weak, R.string.network_ap_badge_weak)
                    ap.rssiDbm >= -60 -> Triple(p.green, R.string.network_ap_signal_excellent, R.string.network_ap_badge_excellent)
                    else -> Triple(p.sand, R.string.network_ap_signal_good, R.string.network_ap_badge_good)
                }
                val iconTone = if (ap.rssiDbm >= -60) p.blue else p.sand
                ApListRow(
                    icon = Lucide.Wifi,
                    iconTone = iconTone,
                    title = ap.name.ifBlank { ap.ssid.ifBlank { ap.ipAddress } },
                    subtitle = stringResource(R.string.network_ap_signal_line, stringResource(signalTextRes), ap.rssiDbm),
                    pillText = if (!ap.isOnline) stringResource(R.string.network_ap_badge_offline)
                    else stringResource(badgeTextRes),
                    pillTone = tone,
                    pillLtr = true,
                    onClick = onOpenAccessPoints
                )
            }

            if (accessPoints.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.network_aps_empty_hint),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        if (mainRouterIp.isNotBlank()) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.network_router_ip_label),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.faint
                )
                Spacer(modifier = Modifier.width(4.dp))
                CalmLtrText(
                    text = mainRouterIp,
                    style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = p.faint
                )
            }
        }

        Spacer(modifier = Modifier.height(88.dp))
    }
}

@Composable
private fun ApListRow(
    icon: ImageVector,
    iconTone: CalmTone,
    title: String,
    subtitle: String,
    pillText: String,
    pillTone: CalmTone,
    pillLtr: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = iconTone,
            size = 38.dp,
            corner = 19.dp,
            iconSize = 19.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        CalmPill(text = pillText, tone = pillTone)
    }
}
