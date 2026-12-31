/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.protection

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import com.routercontrol.app.ui.components.CalmSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.WandSparkles
import com.composables.icons.lucide.Wrench
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AuditFixType
import com.routercontrol.app.domain.model.AuditRecommendation
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.routercontrol.app.ui.components.BentoHero3DCard
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmScoreRing
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmSwitchColors
import java.util.Locale

@Composable
fun ProtectionScreen(
    auditReport: AuditReport?,
    routerConfig: RouterConfigSnapshot,
    adultShield: AdultContentShieldState,
    timeline: List<TimelineEvent>,
    isAuditing: Boolean,
    onRunAudit: () -> Unit,
    onFixIssue: (AuditRecommendation) -> Unit = {},
    onFixAllSafe: () -> Unit = {},
    onSetAdultShield: (Boolean, FamilyShieldProvider) -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenDevices: () -> Unit
) {
    val p = calm()
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current
        .locales[0]?.language?.startsWith("ar") == true
    var showProviderDialog by remember { mutableStateOf(false) }

    val hasAudit = auditReport != null
    val healthScore = auditReport?.healthScore ?: 0
    val verdictRes = when {
        !hasAudit -> R.string.protection_not_scanned
        healthScore >= 85 -> R.string.protection_excellent
        healthScore >= 60 -> R.string.protection_good
        else -> R.string.protection_needs_attention
    }

    val passwordOk = !routerConfig.usingDefaultAdminPassword
    val portsOk = auditReport?.openGatewayPorts?.none { it == 21 || it == 23 } ?: true
    val dnsOk = auditReport?.recommendations?.none {
        it.category.contains("DNS", ignoreCase = true) && it.severity != AuditSeverity.PASS
    } ?: adultShield.isEnabled

    val recentEvents = remember(timeline) {
        timeline.sortedByDescending { it.timestampMillis }.take(3)
    }
    val actionableIssues = remember(auditReport) {
        auditReport?.recommendations?.filter {
            !it.isResolved && it.severity != AuditSeverity.PASS
        }.orEmpty()
    }
    val autoFixableCount = remember(actionableIssues) {
        actionableIssues.count {
            it.fixType in setOf(
                AuditFixType.APPLY_FASTEST_DNS,
                AuditFixType.DISABLE_WPS,
                AuditFixType.OPTIMIZE_WIFI_CHANNEL,
                AuditFixType.OPTIMIZE_WIFI_CHANNEL_5,
                AuditFixType.ENABLE_WEEKLY_REBOOT
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. 3D Security Shield & Network Health Hero Stage
        CalmStaggeredEntrance(index = 0) {
            val shieldGlow = when {
                isAuditing -> Color(0xFF38D9FF)
                !hasAudit -> Color(0xFF38D9FF)
                healthScore >= 80 -> Color(0xFF34F5A5)
                healthScore >= 55 -> Color(0xFFFFB84D)
                else -> Color(0xFFFF4D79)
            }
            val isSafeShield = hasAudit && healthScore >= 80
            BentoHero3DCard(
                drawableRes = R.drawable.img_hero_shield_3d,
                visualDescription = stringResource(R.string.nav_protection),
                glowColor = shieldGlow,
                isScanning = isAuditing,
                onTapVisual = if (!isAuditing) onRunAudit else null,
                visualOverlay = { breathe, _ ->
                    // Subtle live glowing checkmark (when safe) or alert emblem inside the white 3D shield
                    val cx = size.width * 0.50f
                    val cy = 6.dp.toPx() + 84.dp.toPx() * 0.48f
                    val emblemColor = lerp(shieldGlow, Color.White, 0.20f)
                    if (isSafeShield || !hasAudit) {
                        val checkPath = Path().apply {
                            moveTo(cx - 10.dp.toPx(), cy + 1.dp.toPx())
                            lineTo(cx - 3.dp.toPx(), cy + 8.dp.toPx())
                            lineTo(cx + 11.dp.toPx(), cy - 7.dp.toPx())
                        }
                        drawPath(
                            path = checkPath,
                            color = shieldGlow.copy(alpha = 0.34f + breathe * 0.22f),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = checkPath,
                            color = emblemColor,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    } else {
                        // Exclamation mark for warnings / critical findings
                        drawLine(
                            color = emblemColor,
                            start = Offset(cx, cy - 9.dp.toPx()),
                            end = Offset(cx, cy + 2.dp.toPx()),
                            strokeWidth = 3.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = emblemColor,
                            radius = 2.2.dp.toPx(),
                            center = Offset(cx, cy + 8.dp.toPx())
                        )
                    }
                },
                endCaption = {
                    CalmLtrText(
                        text = if (hasAudit) "$healthScore%" else "--",
                        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black),
                        color = lerp(shieldGlow, Color.White, 0.35f),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.protection_health_label),
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        color = Color.White.copy(alpha = 0.80f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                bottomContent = {
                    // Integrated frosted security checks + 1-tap scan CTA
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        HeroCheckRow(
                            title = stringResource(R.string.protection_check_password),
                            ok = passwordOk,
                            showDivider = false
                        )
                        HeroCheckRow(
                            title = stringResource(R.string.protection_check_ports),
                            ok = portsOk,
                            showDivider = true
                        )
                        HeroCheckRow(
                            title = stringResource(R.string.protection_check_dns),
                            ok = dnsOk,
                            showDivider = true
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.20f))
                            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                            .clickable(enabled = !isAuditing, onClick = onRunAudit)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Lucide.Gauge,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isAuditing) R.string.protection_scanning else R.string.protection_run_scan
                                ),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, shieldGlow.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CalmPulseDot(color = shieldGlow, size = 6.dp, active = true)
                    Text(
                        text = stringResource(R.string.protection_health_label),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(verdictRes),
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        if (hasAudit) R.string.protection_last_scan_today
                        else R.string.protection_last_scan_never
                    ),
                    fontSize = 11.sp,
                    lineHeight = 14.5.sp,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 1b. Actionable Scan Findings with 1-Click Fix Solutions
        AnimatedVisibility(
            visible = actionableIssues.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CalmCard(borderColor = p.orange.border) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        CalmIconBox(
                            icon = Lucide.WandSparkles,
                            tone = p.orange,
                            size = 36.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.protection_issues_found, actionableIssues.size),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.protection_issues_sub),
                                fontSize = 11.sp,
                                color = p.muted
                            )
                        }
                    }
                    if (autoFixableCount > 1) {
                        Spacer(modifier = Modifier.width(8.dp))
                        CalmSoftButton(
                            text = stringResource(R.string.protection_fix_all),
                            tone = p.green,
                            icon = Lucide.WandSparkles,
                            onClick = onFixAllSafe
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                actionableIssues.forEachIndexed { idx, rec ->
                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = p.border)
                    val sevTone = when (rec.severity) {
                        AuditSeverity.CRITICAL -> p.danger
                        AuditSeverity.WARNING -> p.orange
                        else -> p.blue
                    }
                    val fixLabel = when (rec.fixType) {
                        AuditFixType.APPLY_FASTEST_DNS -> R.string.protection_fix_apply_dns
                        AuditFixType.DISABLE_WPS -> R.string.protection_fix_disable_wps
                        AuditFixType.OPTIMIZE_WIFI_CHANNEL -> R.string.protection_fix_switch_channel
                        AuditFixType.OPTIMIZE_WIFI_CHANNEL_5 -> R.string.protection_fix_switch_channel_5
                        AuditFixType.DISABLE_UPNP -> R.string.protection_fix_disable_upnp
                        AuditFixType.DISABLE_REMOTE_MGMT -> R.string.protection_fix_disable_remote
                        AuditFixType.ENABLE_WEEKLY_REBOOT -> R.string.protection_fix_enable_reboot
                        AuditFixType.CHANGE_ADMIN_PASSWORD,
                        AuditFixType.UPGRADE_WIFI_ENCRYPTION,
                        AuditFixType.CLOSE_INSECURE_PORTS -> R.string.protection_fix_open_router
                        AuditFixType.CHECK_VDSL_LINE -> R.string.protection_fix_view_steps
                        AuditFixType.NONE -> R.string.protection_fix_now
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isArabic) rec.titleAr else rec.titleEn,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            CalmPill(text = rec.category, tone = sevTone)
                        }
                        Text(
                            text = if (isArabic) rec.detailAr else rec.detailEn,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = p.muted
                        )
                        Text(
                            text = stringResource(
                                R.string.protection_solution_prefix,
                                if (isArabic) rec.actionHintAr else rec.actionHintEn
                            ),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.sageText
                        )
                        if (rec.fixType != AuditFixType.NONE) {
                            CalmSoftButton(
                                text = stringResource(fixLabel),
                                tone = if (rec.severity == AuditSeverity.CRITICAL) p.danger else p.green,
                                icon = if (rec.fixType == AuditFixType.CHECK_VDSL_LINE) Lucide.Wrench else Lucide.WandSparkles,
                                onClick = { onFixIssue(rec) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hasAudit && actionableIssues.isEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CalmCard(borderColor = p.green.border) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Lucide.CircleCheck,
                        tone = p.green,
                        size = 36.dp,
                        corner = 12.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.protection_all_resolved),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.sageText
                    )
                }
            }
        }

        // 2. Family protection card
        CalmStaggeredEntrance(index = 1) {
            CalmCard(borderColor = if (adultShield.isEnabled) p.green.border else p.border) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Lucide.Shield,
                        tone = p.green,
                        size = 42.dp,
                        corner = 14.dp,
                        iconSize = 21.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.protection_family_title),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(
                                if (adultShield.isEnabled) R.string.protection_family_on_sub
                                else R.string.protection_family_off_sub
                            ),
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = p.muted,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    CalmSwitch(
                        checked = adultShield.isEnabled,
                        onCheckedChange = { enabled ->
                            onSetAdultShield(enabled, adultShield.provider)
                        },
                        colors = calmSwitchColors()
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
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = p.muted,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // 3. Recent activity card
        CalmStaggeredEntrance(index = 2) {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        CalmIconBox(
                            icon = Lucide.History,
                            tone = p.sand,
                            size = 34.dp,
                            corner = 12.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.protection_activity_title),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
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
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                if (recentEvents.isEmpty()) {
                    Text(
                        text = stringResource(R.string.protection_no_activity),
                        fontSize = 12.sp,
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
        }

        Spacer(modifier = Modifier.height(92.dp))
    }

    if (showProviderDialog) {
        AlertDialog(
            onDismissRequest = { showProviderDialog = false },
            containerColor = p.card,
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
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) p.sageText else p.text
                                )
                                CalmLtrText(
                                    text = "${provider.primaryDns} • ${provider.secondaryDns}",
                                    style = TextStyle(fontSize = 11.sp),
                                    color = p.muted,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Lucide.Check,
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
                OutlinedButton(
                    onClick = { showProviderDialog = false },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun HeroCheckRow(
    title: String,
    ok: Boolean,
    showDivider: Boolean
) {
    val badgeColor = if (ok) Color(0xFF34F5A5) else Color(0xFFFFB84D)
    if (showDivider) {
        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (ok) Lucide.Check else Lucide.TriangleAlert,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(if (ok) R.string.protection_ok else R.string.protection_review),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = badgeColor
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
                .padding(top = 6.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isArabic) event.titleAr else event.titleEn,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${relativeTime(event.timestampMillis)}${if (event.category.isNotBlank()) " • ${event.category}" else ""}",
                fontSize = 11.sp,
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
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.orange.text,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.orange.soft)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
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
