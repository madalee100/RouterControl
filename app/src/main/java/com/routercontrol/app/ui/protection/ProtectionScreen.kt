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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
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
import com.routercontrol.app.ui.components.CalmTabHero
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.ltrIsolate
import com.routercontrol.app.ui.theme.CalmTone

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

    val hasAudit = auditReport != null
    val healthScore = auditReport?.healthScore ?: 0

    val nonSecurityFixTypes = remember {
        setOf(
            AuditFixType.APPLY_FASTEST_DNS,
            AuditFixType.OPTIMIZE_WIFI_CHANNEL,
            AuditFixType.OPTIMIZE_WIFI_CHANNEL_5,
            AuditFixType.ENABLE_WEEKLY_REBOOT,
            AuditFixType.CHECK_VDSL_LINE
        )
    }

    val passwordOk = !routerConfig.usingDefaultAdminPassword
    val portsOk = auditReport?.openGatewayPorts?.none { it == 21 || it == 23 } ?: true
    val dnsOk = auditReport?.recommendations?.none {
        !it.isResolved &&
            it.category.contains("DNS", ignoreCase = true) &&
            (it.severity == AuditSeverity.CRITICAL || it.severity == AuditSeverity.WARNING) &&
            it.fixType != AuditFixType.APPLY_FASTEST_DNS
    } ?: adultShield.isEnabled
    val passedChecks = listOf(passwordOk, portsOk, dnsOk).count { it }

    val securityIssues = remember(auditReport, nonSecurityFixTypes) {
        auditReport?.recommendations?.filter {
            !it.isResolved &&
                (it.severity == AuditSeverity.CRITICAL || it.severity == AuditSeverity.WARNING) &&
                it.fixType !in nonSecurityFixTypes
        }.orEmpty()
    }
    val optimizationTips = remember(auditReport, nonSecurityFixTypes) {
        auditReport?.recommendations?.filter {
            !it.isResolved &&
                it.severity != AuditSeverity.PASS &&
                (it.severity == AuditSeverity.INFO || it.fixType in nonSecurityFixTypes)
        }.orEmpty()
    }
    val autoFixableCount = remember(securityIssues) {
        securityIssues.count { it.fixType != AuditFixType.NONE }
    }
    val isFailure = hasAudit && securityIssues.isNotEmpty()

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
        securityIssues.isEmpty() && optimizationTips.isNotEmpty() -> stringResource(
            R.string.calm_prot_no_security_tips_summary,
            optimizationTips.size
        )
        securityIssues.isEmpty() -> stringResource(R.string.calm_prot_all_good_summary)
        else -> stringResource(
            R.string.calm_prot_checks_summary,
            passedChecks,
            securityIssues.size
        )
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

        // 3. Main security issue card (or all-clear card)
        if (securityIssues.isNotEmpty()) {
            val issue = securityIssues.first()
            CalmStaggeredEntrance(index = 2) {
                IssueCard(
                    issue = issue,
                    issueCount = securityIssues.size,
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
            optimizationTips.forEachIndexed { tipIndex, tip ->
                CalmStaggeredEntrance(index = 3 + tipIndex) {
                    CalmCard(
                        background = p.cardSoft,
                        borderColor = p.blue.border,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            CalmIconBox(
                                icon = Lucide.WandSparkles,
                                tone = p.blue,
                                size = 36.dp,
                                corner = 12.dp,
                                iconSize = 17.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isArabic) tip.titleAr else tip.titleEn,
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                val detail = if (isArabic) tip.detailAr else tip.detailEn
                                if (detail.isNotBlank()) {
                                    Text(
                                        text = detail,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        color = p.muted,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                        }
                        if (tip.fixType != AuditFixType.NONE) {
                            Spacer(modifier = Modifier.height(8.dp))
                            CalmSoftButton(
                                text = stringResource(R.string.calm_prot_fix_now),
                                tone = p.blue,
                                icon = if (tip.fixType == AuditFixType.CHECK_VDSL_LINE) Lucide.Wrench
                                else Lucide.WandSparkles,
                                onClick = { onFixIssue(tip) },
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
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
