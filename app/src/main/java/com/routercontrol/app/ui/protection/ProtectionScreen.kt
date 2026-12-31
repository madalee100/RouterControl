/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.protection

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.History
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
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
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmFailureBadge
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.CalmSwitch
import com.routercontrol.app.ui.components.CalmTabHero
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmSwitchColors
import com.routercontrol.app.ui.components.ltrIsolate
import com.routercontrol.app.ui.theme.CalmTone
import java.util.Calendar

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
    val isArabic = LocalConfiguration.current.locales[0]?.language?.startsWith("ar") == true
    var showProviderDialog by remember { mutableStateOf(false) }

    val hasAudit = auditReport != null
    val healthScore = auditReport?.healthScore ?: 0

    val passwordOk = !routerConfig.usingDefaultAdminPassword
    val portsOk = auditReport?.openGatewayPorts?.none { it == 21 || it == 23 } ?: true
    val dnsOk = auditReport?.recommendations?.none {
        it.category.contains("DNS", ignoreCase = true) && it.severity != AuditSeverity.PASS
    } ?: adultShield.isEnabled
    val passedChecks = listOf(passwordOk, portsOk, dnsOk).count { it }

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
    val isFailure = hasAudit && (healthScore < 80 || actionableIssues.isNotEmpty())

    val heroStatus = when {
        isAuditing -> stringResource(R.string.calm_prot_checking)
        !hasAudit -> stringResource(R.string.calm_prot_status_unscanned)
        isFailure -> stringResource(R.string.calm_prot_status_attention)
        else -> stringResource(R.string.calm_prot_status_safe)
    }
    val heroTitle = when {
        !hasAudit -> stringResource(R.string.calm_prot_hero_unscanned)
        isFailure -> stringResource(R.string.calm_prot_hero_attention)
        else -> stringResource(R.string.calm_prot_hero_safe)
    }
    val heroSummary = when {
        !hasAudit -> stringResource(R.string.calm_prot_unscanned_summary)
        actionableIssues.isEmpty() -> stringResource(R.string.calm_prot_all_good_summary)
        else -> stringResource(
            R.string.calm_prot_checks_summary,
            passedChecks,
            actionableIssues.size
        )
    }

    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val blockedToday = remember(timeline, todayStart) {
        timeline.count { ev ->
            ev.timestampMillis >= todayStart && (
                ev.category.contains("SHIELD", true) ||
                    ev.category.contains("BLOCK", true) ||
                    ev.category.contains("ADULT", true) ||
                    ev.category.contains("DNS", true) ||
                    ev.titleEn.contains("block", true) ||
                    ev.titleAr.contains("حظر")
                )
        }
    }
    val recentEvents = remember(timeline) {
        timeline.sortedByDescending { it.timestampMillis }.take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Hero with 3D shield, status pill, score pill and failure badge
        CalmStaggeredEntrance(index = 0) {
            CalmTabHero(
                title = heroTitle,
                statusText = heroStatus,
                drawableRes = R.drawable.img_hero_shield_3d,
                contentDescription = stringResource(R.string.nav_protection),
                danger = isFailure,
                isDown = isFailure,
                isLoading = isAuditing,
                minHeight = 172.dp,
                stageWidth = 124.dp,
                assetWidth = 106.dp,
                assetHeight = 112.dp,
                onTapVisual = if (!isAuditing) onRunAudit else null,
                overlayBadge = if (isFailure) {
                    {
                        CalmFailureBadge(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 2.dp, bottom = 2.dp)
                        )
                    }
                } else null
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CalmLtrText(
                        text = if (hasAudit) healthScore.toString() else "--",
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Black),
                        color = Color.White
                    )
                    Text(
                        text = if (hasAudit) {
                            "${ltrIsolate("/100")} ${stringResource(R.string.calm_prot_score_label)}"
                        } else {
                            stringResource(R.string.calm_prot_score_label)
                        },
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
                Text(
                    text = heroSummary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.80f)
                )
                if (!hasAudit && !isAuditing) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onRunAudit)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.protection_run_scan),
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 2. Three quick checks strip
        CalmStaggeredEntrance(index = 1) {
            CalmCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CheckColumn(
                        icon = Lucide.KeyRound,
                        tone = if (passwordOk) p.green else p.danger,
                        title = stringResource(R.string.calm_prot_check_password_label),
                        status = stringResource(
                            if (passwordOk) R.string.calm_prot_check_password_ok
                            else R.string.calm_prot_check_password_bad
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    CheckColumn(
                        icon = Lucide.Lock,
                        tone = if (portsOk) p.blue else p.orange,
                        title = stringResource(R.string.calm_prot_check_ports_label),
                        status = stringResource(
                            if (portsOk) R.string.calm_prot_check_ports_ok
                            else R.string.calm_prot_check_ports_bad
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    CheckColumn(
                        icon = Lucide.Globe,
                        tone = if (dnsOk) p.purple else p.orange,
                        title = stringResource(R.string.calm_prot_check_dns_label),
                        status = stringResource(
                            if (dnsOk) R.string.calm_prot_check_dns_ok
                            else R.string.calm_prot_check_dns_bad
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Main issue card (or all-clear card)
        if (actionableIssues.isNotEmpty()) {
            val issue = actionableIssues.first()
            CalmStaggeredEntrance(index = 2) {
                IssueCard(
                    issue = issue,
                    issueCount = actionableIssues.size,
                    isArabic = isArabic,
                    showFixAll = autoFixableCount > 1,
                    onFixIssue = { onFixIssue(issue) },
                    onFixAll = onFixAllSafe
                )
            }
        } else if (hasAudit) {
            CalmStaggeredEntrance(index = 2) {
                CalmCard(borderColor = p.green.border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.CircleCheck,
                            tone = p.green,
                            size = 38.dp,
                            corner = 13.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.protection_all_resolved),
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 4. Family protection card
        CalmStaggeredEntrance(index = 3) {
            CalmCard(borderColor = if (adultShield.isEnabled) p.green.border else p.border) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Lucide.Shield,
                        tone = p.purple,
                        size = 42.dp,
                        corner = 14.dp,
                        iconSize = 21.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.protection_family_title),
                            fontSize = 13.5.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(
                                if (adultShield.isEnabled) R.string.protection_family_on_sub
                                else R.string.protection_family_off_sub
                            ),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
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
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.purple.soft)
                        .border(1.dp, p.purple.border, RoundedCornerShape(14.dp))
                        .clickable { showProviderDialog = true }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Lucide.ShieldCheck,
                        contentDescription = null,
                        tint = p.purple.text,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = if (isArabic) adultShield.provider.displayNameAr
                        else adultShield.provider.displayNameEn,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.purple.text,
                        modifier = Modifier.weight(1f)
                    )
                    CalmLtrText(
                        text = adultShield.activePrimaryDns,
                        style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                        color = p.purple.text
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.calm_prot_family_blocked_today, blockedToday),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.muted,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenTimeline),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.calm_prot_family_history),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }
            }
        }

        // 5. Recent activity card
        CalmStaggeredEntrance(index = 4) {
            CalmCard(contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.protection_activity_title),
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenTimeline),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.calm_prot_activity_show_all),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                val showSyntheticScan = hasAudit && recentEvents.isEmpty()
                if (!hasAudit && recentEvents.isEmpty()) {
                    Text(
                        text = stringResource(R.string.protection_no_activity),
                        fontSize = 12.sp,
                        color = p.muted,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    if (showSyntheticScan && auditReport != null) {
                        ActivityRow(
                            icon = Lucide.ShieldCheck,
                            tone = if (isFailure) p.orange else p.green,
                            title = stringResource(R.string.calm_prot_activity_scan_title),
                            subtitle = stringResource(
                                R.string.calm_prot_activity_scan_sub,
                                auditReport.healthScore,
                                passedChecks
                            ),
                            time = relativeTime(auditReport.timestampMillis),
                            onClick = null
                        )
                    }
                    recentEvents.forEachIndexed { index, event ->
                        if (index > 0 || showSyntheticScan) {
                            HorizontalDivider(color = p.border)
                        }
                        val tone = when (event.severity) {
                            AuditSeverity.CRITICAL -> p.danger
                            AuditSeverity.WARNING -> p.orange
                            AuditSeverity.PASS -> p.green
                            else -> p.blue
                        }
                        ActivityRow(
                            icon = if (event.category.contains("SCAN", true)) Lucide.ShieldCheck
                            else if (event.category.contains("DEVICE", true)) Lucide.Activity
                            else Lucide.History,
                            tone = tone,
                            title = if (isArabic) event.titleAr else event.titleEn,
                            subtitle = (if (isArabic) event.detailAr else event.detailEn)
                                .takeIf { it.isNotBlank() }
                                ?: event.category.takeIf { it.isNotBlank() }.orEmpty(),
                            time = relativeTime(event.timestampMillis),
                            onClick = if (event.category.contains("DEVICE", true)) onOpenDevices else null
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
                                    lineHeight = 17.sp,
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
private fun CheckColumn(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    status: String,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 34.dp,
            corner = 12.dp,
            iconSize = 16.dp
        )
        Text(
            text = title,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            color = p.text,
            textAlign = TextAlign.Center
        )
        Text(
            text = status,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = tone.text,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun IssueCard(
    issue: AuditRecommendation,
    issueCount: Int,
    isArabic: Boolean,
    showFixAll: Boolean,
    onFixIssue: () -> Unit,
    onFixAll: () -> Unit
) {
    val p = calm()
    CalmCard(
        borderColor = p.orange.border,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            CalmIconBox(
                icon = Lucide.TriangleAlert,
                tone = p.orange,
                size = 42.dp,
                corner = 14.dp,
                iconSize = 21.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isArabic) issue.titleAr else issue.titleEn,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                val detail = if (isArabic) issue.detailAr else issue.detailEn
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = p.muted,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(p.orange.text)
                )
                Text(
                    text = if (issueCount == 1) {
                        stringResource(R.string.calm_prot_issue_one_left)
                    } else {
                        stringResource(R.string.calm_prot_issue_many_left, issueCount)
                    },
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.orange.text
                )
            }
            if (showFixAll) {
                CalmSoftButton(
                    text = stringResource(R.string.protection_fix_all),
                    tone = p.orange,
                    onClick = onFixAll
                )
            }
            if (issue.fixType != AuditFixType.NONE) {
                CalmSoftButton(
                    text = stringResource(R.string.calm_prot_fix_now),
                    tone = p.green,
                    icon = if (issue.fixType == AuditFixType.CHECK_VDSL_LINE) Lucide.Wrench
                    else Lucide.WandSparkles,
                    onClick = onFixIssue
                )
            }
        }
    }
}

@Composable
private fun ActivityRow(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    time: String,
    onClick: (() -> Unit)?
) {
    val p = calm()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick)
                else Modifier
            )
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 34.dp,
            corner = 12.dp,
            iconSize = 16.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = p.muted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        CalmLtrText(
            text = time,
            style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
            color = p.faint
        )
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
