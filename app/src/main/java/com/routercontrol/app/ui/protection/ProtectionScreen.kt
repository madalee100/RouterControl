/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.protection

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmScoreRing
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import java.util.Locale

@Composable
fun ProtectionScreen(
    auditReport: AuditReport?,
    routerConfig: RouterConfigSnapshot,
    adultShield: AdultContentShieldState,
    timeline: List<TimelineEvent>,
    isAuditing: Boolean,
    onRunAudit: () -> Unit,
    onSetAdultShield: (Boolean, FamilyShieldProvider) -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenDevices: () -> Unit
) {
    val p = calm()
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var showProviderDialog by remember { mutableStateOf(false) }

    val healthScore = auditReport?.healthScore ?: 85
    val verdictRes = when {
        healthScore >= 85 -> R.string.protection_excellent
        healthScore >= 60 -> R.string.protection_good
        else -> R.string.protection_needs_attention
    }

    val passwordOk = !routerConfig.usingDefaultAdminPassword
    val portsOk = auditReport?.openGatewayPorts?.isEmpty() ?: true
    val dnsOk = auditReport?.recommendations?.none {
        it.category.contains("DNS", ignoreCase = true) && it.severity != AuditSeverity.PASS
    } ?: adultShield.isEnabled

    val recentEvents = remember(timeline) {
        timeline.sortedByDescending { it.timestampMillis }.take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Network health card
        CalmCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmScoreRing(
                    score = healthScore,
                    label = "",
                    size = 76.dp,
                    ringColor = if (healthScore >= 60) p.sageDeep else p.orange.text,
                    trackColor = p.sageSoft,
                    numberColor = p.text,
                    strokeWidth = 6.dp,
                    numberSize = 24
                )
                Spacer(modifier = Modifier.width(13.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.protection_health_label),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.muted
                    )
                    Text(
                        text = stringResource(verdictRes),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = if (healthScore >= 60) p.text else p.orange.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            if (auditReport != null) R.string.protection_last_scan_today
                            else R.string.protection_last_scan_never
                        ),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.faint,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column {
                CheckRow(
                    title = stringResource(R.string.protection_check_password),
                    ok = passwordOk,
                    showDivider = false
                )
                CheckRow(
                    title = stringResource(R.string.protection_check_ports),
                    ok = portsOk,
                    showDivider = true
                )
                CheckRow(
                    title = stringResource(R.string.protection_check_dns),
                    ok = dnsOk,
                    showDivider = true
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            CalmSoftButton(
                text = stringResource(
                    if (isAuditing) R.string.protection_scanning else R.string.protection_run_scan
                ),
                tone = p.green,
                icon = Icons.Rounded.Speed,
                onClick = onRunAudit,
                enabled = !isAuditing,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 2. Family protection card
        CalmCard(borderColor = if (adultShield.isEnabled) p.green.border else p.border) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(
                    icon = Icons.Rounded.Shield,
                    tone = p.green,
                    size = 40.dp,
                    corner = 14.dp,
                    iconSize = 21.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.protection_family_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(
                            if (adultShield.isEnabled) R.string.protection_family_on_sub
                            else R.string.protection_family_off_sub
                        ),
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = p.muted,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = adultShield.isEnabled,
                    onCheckedChange = { enabled ->
                        onSetAdultShield(enabled, adultShield.provider)
                    }
                )
            }
            Spacer(modifier = Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (adultShield.isEnabled) {
                    CalmPill(
                        text = stringResource(
                            if (adultShield.provider.enforcesSafeSearch) R.string.protection_safe_search_on
                            else R.string.protection_safe_search_off
                        ),
                        tone = if (adultShield.provider.enforcesSafeSearch) p.green else p.sand
                    )
                }
                CalmPill(
                    text = stringResource(
                        R.string.protection_dns_prefix,
                        "${adultShield.activePrimaryDns} / ${adultShield.activeSecondaryDns}"
                    ),
                    tone = p.blue
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(CircleShape)
                        .clickable { showProviderDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    CalmPill(
                        text = if (isArabic) adultShield.provider.displayNameAr
                        else adultShield.provider.displayNameEn,
                        tone = p.green
                    )
                }
            }
            val shieldNote = if (isArabic) adultShield.statusNoteAr else adultShield.statusNoteEn
            if (shieldNote.isNotBlank()) {
                Text(
                    text = shieldNote,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 3. Recent activity card
        CalmCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Icons.Rounded.History,
                        tone = p.sand,
                        size = 34.dp,
                        corner = 12.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.protection_activity_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenTimeline)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.protection_full_history),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.sageText
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            if (recentEvents.isEmpty()) {
                Text(
                    text = stringResource(R.string.protection_no_activity),
                    fontSize = 11.5.sp,
                    color = p.muted,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            } else {
                recentEvents.forEachIndexed { index, event ->
                    if (index > 0) {
                        HorizontalDivider(color = p.border)
                    }
                    ActivityRow(
                        event = event,
                        isArabic = isArabic,
                        showReview = index == 0 && (
                            event.severity == AuditSeverity.WARNING ||
                                event.severity == AuditSeverity.CRITICAL ||
                                event.category.contains("DEVICE", ignoreCase = true)
                            ),
                        onReview = onOpenDevices
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(88.dp))
    }

    if (showProviderDialog) {
        AlertDialog(
            onDismissRequest = { showProviderDialog = false },
            title = { Text(stringResource(R.string.protection_provider_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FamilyShieldProvider.entries.forEachIndexed { idx, provider ->
                        if (idx > 0) HorizontalDivider(color = p.border)
                        val selected = provider == adultShield.provider
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    showProviderDialog = false
                                    onSetAdultShield(adultShield.isEnabled, provider)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isArabic) provider.displayNameAr else provider.displayNameEn,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) p.sageText else p.text
                                )
                                CalmLtrText(
                                    text = "${provider.primaryDns} • ${provider.secondaryDns}",
                                    style = TextStyle(fontSize = 10.5.sp),
                                    color = p.muted,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = p.sageText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(onClick = { showProviderDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun CheckRow(
    title: String,
    ok: Boolean,
    showDivider: Boolean
) {
    val p = calm()
    if (showDivider) {
        HorizontalDivider(color = p.border)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (ok) p.sageSoft else p.orange.soft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.Check else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) p.sageText else p.orange.text,
                modifier = Modifier.size(13.dp)
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = p.text,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(if (ok) R.string.protection_ok else R.string.protection_review),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (ok) p.sageText else p.orange.text
        )
    }
}

@Composable
private fun ActivityRow(
    event: TimelineEvent,
    isArabic: Boolean,
    showReview: Boolean,
    onReview: () -> Unit
) {
    val p = calm()
    val dotColor = when (event.severity) {
        AuditSeverity.CRITICAL -> p.danger.text
        AuditSeverity.WARNING -> p.orange.text
        AuditSeverity.PASS -> p.sage
        else -> p.blue.text
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isArabic) event.titleAr else event.titleEn,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${relativeTime(event.timestampMillis)}${if (event.category.isNotBlank()) " • ${event.category}" else ""}",
                fontSize = 9.5.sp,
                color = p.faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (showReview) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onReview),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.protection_activity_review),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.orange.text,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.orange.soft)
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun relativeTime(timestampMillis: Long): String {
    val diff = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> stringResource(R.string.protection_activity_time_now)
        minutes < 60L -> stringResource(R.string.protection_activity_time_minutes, minutes.toInt())
        hours < 24L -> stringResource(R.string.protection_activity_time_hours, hours.toInt())
        else -> stringResource(R.string.protection_activity_time_days, days.toInt())
    }
}
