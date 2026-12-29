/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.quota

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.DailyQuotaBar
import com.routercontrol.app.domain.model.IspAuthUiState
import com.routercontrol.app.domain.model.QuotaHistoryPoint
import com.routercontrol.app.domain.model.QuotaSaverState
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmScoreRing
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.more.WeIspAccountSheet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotaHubScreen(
    quota: QuotaState,
    quotaHistory: List<QuotaHistoryPoint>,
    quotaSaver: QuotaSaverState,
    ispAuthState: IspAuthUiState,
    savedWeLandline: String,
    hasSavedWePassword: Boolean,
    onSaveQuota: (Double, Int, Double?) -> Unit,
    onSyncQuotaFromRouter: () -> Unit,
    onSyncQuotaFromIsp: () -> Unit,
    onConnectWeAccount: (String, String, Boolean) -> Unit,
    onSubmitWeCaptcha: (String) -> Unit,
    onRefreshWeCaptcha: () -> Unit,
    onDisconnectIsp: () -> Unit,
    onClearIspAuthState: () -> Unit,
    onResetQuota: () -> Unit,
    onToggleQuotaSaver: (Boolean) -> Unit,
    onUpdateQuotaSaverAuto: (Boolean, Int) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit
) {
    val p = calm()
    val tracker = remember { MonthlyQuotaTracker() }
    val currentLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dateFmt = remember(currentLocale) { SimpleDateFormat("MMM d", currentLocale) }

    var showWeSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var lastSyncedSeenInSheet by remember { mutableLongStateOf(quota.ispLastSyncedMillis) }

    LaunchedEffect(ispAuthState.awaitingCaptcha, ispAuthState.requiresReauth) {
        if (ispAuthState.awaitingCaptcha || ispAuthState.requiresReauth) {
            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
            showWeSheet = true
        }
    }
    LaunchedEffect(quota.ispLastSyncedMillis, showWeSheet) {
        if (showWeSheet && quota.ispLastSyncedMillis > lastSyncedSeenInSheet) {
            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
            showWeSheet = false
        }
    }

    val dailyBars = remember(quotaHistory, currentLocale) {
        tracker.buildDailyUsageBars(quotaHistory, days = 7, locale = currentLocale)
    }
    val forecast = remember(quota, dailyBars) {
        tracker.computeBurnRateForecast(quota, dailyBars)
    }
    val readiness = remember(quota.ispBalanceEgp, quota.ispRenewalCostEgp) {
        tracker.evaluateRenewalReadiness(quota.ispBalanceEgp, quota.ispRenewalCostEgp)
    }

    val leftGb = quota.remainingGb
    val remainingPct = quota.remainingPercent
    val ringColor = when {
        remainingPct <= 10 -> p.danger.text
        remainingPct <= 25 -> p.orange.text
        quota.usageSource == QuotaUsageSource.ISP_ACCOUNT -> p.purple.text
        else -> p.sageDeep
    }
    val nextDateText = if (quota.nextRenewalMillis > 0L) {
        dateFmt.format(Date(quota.nextRenewalMillis))
    } else {
        stringResource(R.string.quota_day_badge, quota.renewalDayOfMonth)
    }
    val sourceLabelRes = when (quota.usageSource) {
        QuotaUsageSource.ISP_ACCOUNT -> R.string.quota_source_isp
        QuotaUsageSource.ROUTER_WAN -> R.string.quota_source_router
        QuotaUsageSource.ROUTER_PLUS_BASELINE -> R.string.quota_source_hybrid
        QuotaUsageSource.MANUAL -> R.string.quota_source_manual
    }
    val planTitle = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispPlanName.isNotBlank()) {
        quota.ispPlanName
    } else {
        stringResource(R.string.more_plan_title)
    }
    val subtitle = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispMaskedNumber.isNotBlank()) {
        "${stringResource(sourceLabelRes)} • ${quota.ispMaskedNumber}"
    } else {
        stringResource(sourceLabelRes)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Serene Hero Quota Card (Ring + 3 Bento Mini-Tiles)
        CalmStaggeredEntrance(index = 0) {
            CalmCard(
                borderColor = if (quota.usagePercent >= 0.85f) p.orange.border else p.border,
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = planTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            fontSize = 11.5.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmLtrText(
                            text = stringResource(
                                R.string.more_quota_value,
                                String.format(Locale.US, "%.1f", quota.consumedGb),
                                String.format(Locale.US, "%.0f", quota.monthlyCapGb)
                            ),
                            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = p.text
                        )
                        if (quota.ispConnected) {
                            Spacer(modifier = Modifier.height(8.dp))
                            CalmPill(
                                text = stringResource(
                                    if (quota.ispSessionValid) R.string.quota_we_connected_pill
                                    else R.string.quota_we_session_expired_pill
                                ),
                                tone = if (quota.ispSessionValid) p.purple else p.orange,
                                modifier = Modifier.clickable {
                                    lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                                    showWeSheet = true
                                }
                            )
                        }
                    }

                    CalmScoreRing(
                        score = remainingPct,
                        displayText = String.format(Locale.US, "%.1f", leftGb),
                        label = stringResource(R.string.quota_hub_gb_left_ring),
                        size = 104.dp,
                        ringColor = ringColor,
                        ringEndColor = ringColor.copy(alpha = 0.65f),
                        trackColor = p.border.copy(alpha = 0.55f),
                        innerFillColor = p.cardSoft,
                        numberColor = p.text,
                        labelColor = p.muted,
                        strokeWidth = 7.5.dp,
                        numberSize = 21,
                        labelSize = 10,
                        showDenominator = false
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3 Calm Bento Mini-Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuotaMiniTile(
                        label = stringResource(R.string.quota_hub_tile_budget),
                        value = "${String.format(Locale.US, "%.1f", quota.dailySafeBudgetGb)} GB",
                        accent = p.sageText,
                        modifier = Modifier.weight(1f)
                    )
                    QuotaMiniTile(
                        label = stringResource(R.string.quota_hub_tile_forecast),
                        value = if (forecast.willLastUntilRenewal) {
                            stringResource(R.string.quota_hub_forecast_ok)
                        } else {
                            stringResource(R.string.quota_hub_forecast_short, forecast.daysShortOfRenewal)
                        },
                        accent = if (forecast.willLastUntilRenewal) p.green.text else p.orange.text,
                        modifier = Modifier.weight(1f)
                    )
                    QuotaMiniTile(
                        label = stringResource(R.string.quota_hub_tile_renewal),
                        value = "$nextDateText (${quota.daysUntilRenewal}d)",
                        accent = p.blue.text,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Multi-bundle chips (progressive disclosure: only shown when >1 active bundle)
                if (quota.ispBundles.size > 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quota.ispBundles.forEach { b ->
                            CalmPill(
                                text = "${b.name}: ${String.format(Locale.US, "%.1f", b.remainingGb)}/${String.format(Locale.US, "%.0f", b.totalGb)} GB",
                                tone = if (b.isMain) p.purple else p.blue
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (quota.ispConnected) {
                    CalmSoftButton(
                        text = stringResource(
                            if (ispAuthState.isSyncing) R.string.quota_syncing_we else R.string.quota_sync_we
                        ),
                        tone = p.purple,
                        icon = Lucide.RefreshCw,
                        enabled = !ispAuthState.isSyncing,
                        onClick = onSyncQuotaFromIsp,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    CalmSoftButton(
                        text = stringResource(R.string.quota_connect_we),
                        tone = p.purple,
                        icon = Lucide.Globe,
                        onClick = {
                            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                            showWeSheet = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Daily Usage Burn Chart Card (Compose Canvas)
        CalmStaggeredEntrance(index = 1) {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.Activity,
                            tone = p.blue,
                            size = 36.dp,
                            corner = 11.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.quota_hub_burn_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(
                                text = stringResource(
                                    R.string.quota_hub_burn_sub,
                                    String.format(Locale.US, "%.1f", quota.dailySafeBudgetGb)
                                ),
                                fontSize = 11.sp,
                                color = p.muted
                            )
                        }
                    }
                    if (forecast.recentDailyAvgGb > 0.05) {
                        CalmPill(
                            text = "${String.format(Locale.US, "%.1f", forecast.recentDailyAvgGb)} GB/d",
                            tone = if (forecast.willLastUntilRenewal) p.green else p.orange
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                val hasChartData = dailyBars.any { it.usedGb > 0.05 }
                if (hasChartData) {
                    DailyBurnBarChart(
                        bars = dailyBars,
                        safeBudgetGb = quota.dailySafeBudgetGb,
                        underColor = p.sageDeep,
                        overColor = p.orange.text,
                        budgetLineColor = p.blue.text.copy(alpha = 0.65f),
                        trackColor = p.cardSoft,
                        labelColor = p.muted,
                        todayLabelColor = p.text
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.cardSoft)
                            .border(1.dp, p.border, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.quota_hub_burn_empty),
                            fontSize = 12.sp,
                            color = p.muted,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }

        // 3. Unified Renewal Readiness & WE Ardy Landline Card (only when WE data is present)
        val hasBillingOrLandline = quota.ispConnected &&
            (quota.ispBalanceEgp != null || readiness.renewalCostIncVatEgp != null || quota.ispLandlineStatus.isNotBlank())
        if (hasBillingOrLandline) {
            CalmStaggeredEntrance(index = 2) {
                CalmCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.CalendarDays,
                            tone = if (readiness.isReady && !quota.ispLandlineHasDueBill) p.green else p.orange,
                            size = 36.dp,
                            corner = 11.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.quota_hub_billing_title),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                    }

                    if (quota.ispBalanceEgp != null || readiness.renewalCostIncVatEgp != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                quota.ispBalanceEgp?.let { bal ->
                                    Text(
                                        text = "${stringResource(R.string.quota_hub_balance_label)}: ${String.format(Locale.US, "%.2f", bal)} EGP",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.text
                                    )
                                }
                                readiness.renewalCostIncVatEgp?.let { incVat ->
                                    Text(
                                        text = "${stringResource(R.string.quota_hub_renewal_cost_label)}: ~${String.format(Locale.US, "%.0f", incVat)} EGP",
                                        fontSize = 11.sp,
                                        color = p.muted,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            if (readiness.renewalCostIncVatEgp != null && quota.ispBalanceEgp != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                CalmPill(
                                    text = if (readiness.isReady) {
                                        stringResource(R.string.quota_hub_renewal_ready)
                                    } else {
                                        stringResource(
                                            R.string.quota_hub_renewal_shortfall,
                                            String.format(Locale.US, "%.0f", readiness.shortfallEgp),
                                            nextDateText
                                        )
                                    },
                                    tone = if (readiness.isReady) p.green else p.orange
                                )
                            }
                        }
                    }

                    if (quota.ispLandlineStatus.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.quota_hub_landline_label),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                if (quota.ispLandlineMaskedNumber.isNotBlank()) {
                                    Text(
                                        text = quota.ispLandlineMaskedNumber,
                                        fontSize = 11.sp,
                                        color = p.muted
                                    )
                                }
                            }
                            CalmPill(
                                text = stringResource(
                                    if (quota.ispLandlineHasDueBill) R.string.quota_hub_landline_due
                                    else R.string.quota_hub_landline_active
                                ),
                                tone = if (quota.ispLandlineHasDueBill) p.danger else p.green
                            )
                        }
                    }
                }
            }
        }

        // 4. Quota Saver & Quiet Background Sync Card
        CalmStaggeredEntrance(index = 3) {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        CalmIconBox(
                            icon = Lucide.Sparkles,
                            tone = if (quotaSaver.isEnabled) p.green else p.orange,
                            size = 36.dp,
                            corner = 11.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.quota_hub_saver_title),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                if (quotaSaver.isEnabled) {
                                    CalmPill(
                                        text = stringResource(R.string.quota_hub_saver_active_pill),
                                        tone = p.green
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.quota_hub_saver_sub),
                                fontSize = 11.sp,
                                color = p.muted,
                                lineHeight = 15.sp
                            )
                        }
                    }
                    Switch(
                        checked = quotaSaver.isEnabled,
                        onCheckedChange = onToggleQuotaSaver
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmChip(
                        text = stringResource(
                            R.string.quota_hub_saver_auto_label,
                            quotaSaver.autoEnableThresholdPercent
                        ),
                        selected = quotaSaver.autoEnableEnabled,
                        tone = p.orange,
                        onClick = {
                            onUpdateQuotaSaverAuto(
                                !quotaSaver.autoEnableEnabled,
                                quotaSaver.autoEnableThresholdPercent
                            )
                        }
                    )
                    if (quotaSaver.autoEnableEnabled) {
                        listOf(10, 15, 20, 25).forEach { pct ->
                            CalmChip(
                                text = "$pct%",
                                selected = quotaSaver.autoEnableThresholdPercent == pct,
                                tone = p.blue,
                                onClick = { onUpdateQuotaSaverAuto(true, pct) }
                            )
                        }
                    }
                }

                if (quota.ispConnected) {
                    HorizontalDivider(
                        color = p.border.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            CalmIconBox(
                                icon = Lucide.ShieldCheck,
                                tone = p.purple,
                                size = 34.dp,
                                corner = 11.dp,
                                iconSize = 17.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.quota_hub_autosync_title),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                Text(
                                    text = stringResource(R.string.quota_hub_autosync_sub),
                                    fontSize = 10.5.sp,
                                    color = p.muted,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                        Switch(
                            checked = quota.ispAutoSyncEnabled,
                            onCheckedChange = onToggleAutoSync
                        )
                    }
                }
            }
        }

        // 5. Quiet Bottom Utilities (Manage WE Account / Edit Plan / Sync Router)
        CalmStaggeredEntrance(index = 4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.quota_hub_manage_we),
                    tone = p.purple,
                    icon = Lucide.Globe,
                    onClick = {
                        lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                        showWeSheet = true
                    },
                    modifier = Modifier.weight(1f)
                )
                CalmSoftButton(
                    text = stringResource(R.string.quota_configure),
                    tone = p.blue,
                    icon = Lucide.SlidersHorizontal,
                    onClick = { showEditSheet = true },
                    modifier = Modifier.weight(1f)
                )
                CalmSoftButton(
                    text = stringResource(R.string.quota_sync_now),
                    tone = p.green,
                    icon = Lucide.Router,
                    onClick = onSyncQuotaFromRouter,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
    }

    if (showWeSheet) {
        WeIspAccountSheet(
            quota = quota,
            authState = ispAuthState,
            initialLandline = savedWeLandline,
            hasSavedPassword = hasSavedWePassword,
            onConnect = onConnectWeAccount,
            onSubmitCaptcha = onSubmitWeCaptcha,
            onRefreshCaptcha = onRefreshWeCaptcha,
            onDisconnect = onDisconnectIsp,
            onDismiss = {
                showWeSheet = false
                onClearIspAuthState()
            }
        )
    }

    if (showEditSheet) {
        QuotaManualEditSheet(
            quota = quota,
            onSave = { cap, day, used ->
                onSaveQuota(cap, day, used)
                showEditSheet = false
            },
            onReset = {
                onResetQuota()
                showEditSheet = false
            },
            onDismiss = { showEditSheet = false }
        )
    }
}

@Composable
private fun QuotaMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(p.cardSoft)
            .border(1.dp, p.border, RoundedCornerShape(15.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DailyBurnBarChart(
    bars: List<DailyQuotaBar>,
    safeBudgetGb: Double,
    underColor: Color,
    overColor: Color,
    budgetLineColor: Color,
    trackColor: Color,
    labelColor: Color,
    todayLabelColor: Color
) {
    val maxVal = maxOf(
        bars.maxOfOrNull { it.usedGb } ?: 1.0,
        safeBudgetGb.coerceAtLeast(1.0) * 1.15,
        1.0
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // Top GB labels row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            bars.forEach { bar ->
                Text(
                    text = if (bar.usedGb > 0.05) String.format(Locale.US, "%.1f", bar.usedGb) else "",
                    fontSize = 9.5.sp,
                    fontWeight = if (bar.isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (bar.usedGb > safeBudgetGb && safeBudgetGb > 0.0) overColor else labelColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
        ) {
            val count = bars.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.46f).coerceIn(14f, 44f)
            val radius = CornerRadius(barW / 2.2f, barW / 2.2f)

            bars.forEachIndexed { idx, bar ->
                val cx = slotW * idx + slotW / 2f
                val left = cx - barW / 2f
                // Subtle background track pill
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = radius
                )
                if (bar.usedGb > 0.01) {
                    val frac = (bar.usedGb / maxVal).toFloat().coerceIn(0.06f, 1f)
                    val h = size.height * frac
                    val color = if (safeBudgetGb > 0.0 && bar.usedGb > safeBudgetGb) overColor else underColor
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = radius
                    )
                }
            }

            // Dashed horizontal Safe Daily Budget guide line
            if (safeBudgetGb > 0.0 && safeBudgetGb <= maxVal) {
                val y = size.height * (1f - (safeBudgetGb / maxVal).toFloat().coerceIn(0.05f, 0.95f))
                drawLine(
                    color = budgetLineColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            bars.forEach { bar ->
                Text(
                    text = if (bar.isToday) stringResource(R.string.quota_hub_burn_today) else bar.shortLabel,
                    fontSize = 10.sp,
                    fontWeight = if (bar.isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (bar.isToday) todayLabelColor else labelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuotaManualEditSheet(
    quota: QuotaState,
    onSave: (Double, Int, Double?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var capInput by remember(quota.monthlyCapGb) { mutableStateOf(quota.monthlyCapGb.toInt().toString()) }
    var renewalDay by remember(quota.renewalDayOfMonth) { mutableIntStateOf(quota.renewalDayOfMonth) }
    var usedInput by remember(quota.consumedGb) {
        mutableStateOf(String.format(Locale.US, "%.1f", quota.consumedGb))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Lucide.CalendarDays,
                        tone = p.green,
                        size = 40.dp,
                        corner = 13.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.quota_sheet_title),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.quota_sheet_subtitle),
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                    }
                }
                CalmPill(
                    text = stringResource(R.string.quota_day_badge, renewalDay),
                    tone = p.blue
                )
            }

            Text(
                text = stringResource(R.string.quota_cap_label),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(140, 200, 250, 400, 600, 1000).forEach { gb ->
                    CalmChip(
                        text = "$gb GB",
                        selected = capInput.toIntOrNull() == gb,
                        onClick = { capInput = gb.toString() }
                    )
                }
            }
            OutlinedTextField(
                value = capInput,
                onValueChange = { capInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(stringResource(R.string.quota_cap_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text(
                text = stringResource(R.string.quota_renewal_day_label),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.cardSoft)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Minus,
                    tone = p.blue,
                    size = 44.dp,
                    corner = 13.dp,
                    iconSize = 18.dp,
                    onClick = { if (renewalDay > 1) renewalDay-- }
                )
                Text(
                    text = stringResource(R.string.quota_day_badge, renewalDay),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                CalmIconBox(
                    icon = Lucide.Plus,
                    tone = p.blue,
                    size = 44.dp,
                    corner = 13.dp,
                    iconSize = 18.dp,
                    onClick = { if (renewalDay < 31) renewalDay++ }
                )
            }

            OutlinedTextField(
                value = usedInput,
                onValueChange = { usedInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(stringResource(R.string.quota_used_label)) },
                supportingText = { Text(stringResource(R.string.quota_used_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.quota_reset_now),
                    tone = p.danger,
                    icon = Lucide.RefreshCw,
                    onClick = onReset,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val cap = capInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: quota.monthlyCapGb
                        val used = usedInput.toDoubleOrNull()
                        onSave(cap, renewalDay, used)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.sageDeep,
                        contentColor = Color.White
                    )
                ) {
                    Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
