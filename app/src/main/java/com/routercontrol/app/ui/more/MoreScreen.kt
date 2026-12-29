/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CloudDownload
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Wrench
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.IspAuthUiState
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import com.routercontrol.app.ui.theme.CalmTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    quota: QuotaState,
    status: NetworkStatusSummary,
    availableUpdate: GitHubReleaseInfo?,
    ispAuthState: IspAuthUiState = IspAuthUiState(),
    savedWeLandline: String = "",
    hasSavedWePassword: Boolean = false,
    quotaSaverEnabled: Boolean = false,
    onOpenQuotaHub: () -> Unit = {},
    onSaveQuota: (Double, Int, Double?) -> Unit = { _, _, _ -> },
    onSyncQuotaFromRouter: () -> Unit = {},
    onSyncQuotaFromIsp: () -> Unit = {},
    onConnectWeAccount: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onSubmitWeCaptcha: (String) -> Unit = {},
    onRefreshWeCaptcha: () -> Unit = {},
    onDisconnectIsp: () -> Unit = {},
    onClearIspAuthState: () -> Unit = {},
    onResetQuota: () -> Unit = {},
    onOpenSchedules: () -> Unit,
    onOpenSmartHome: () -> Unit,
    onOpenToolkit: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRouterSettings: () -> Unit = onOpenSettings,
    onOpenUpdatesSettings: () -> Unit = onOpenSettings
) {
    val p = calm()
    var showQuotaSheet by remember { mutableStateOf(false) }
    var showWeSheet by remember { mutableStateOf(false) }
    var lastSyncedSeenInSheet by remember { mutableLongStateOf(quota.ispLastSyncedMillis) }

    // Auto-open the WE Account sheet whenever a sync requires human CAPTCHA or re-login
    LaunchedEffect(ispAuthState.awaitingCaptcha, ispAuthState.requiresReauth) {
        if (ispAuthState.awaitingCaptcha || ispAuthState.requiresReauth) {
            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
            showWeSheet = true
        }
    }

    // Auto-dismiss the WE Account sheet right after a fresh successful ISP sync
    LaunchedEffect(quota.ispLastSyncedMillis, showWeSheet) {
        if (showWeSheet && quota.ispLastSyncedMillis > lastSyncedSeenInSheet) {
            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
            showWeSheet = false
        }
    }

    val consumedText = String.format(Locale.US, "%.1f", quota.consumedGb)
    val capText = String.format(Locale.US, "%.0f", quota.monthlyCapGb)
    val leftGb = (quota.monthlyCapGb - quota.consumedGb).coerceAtLeast(0.0)
    val leftText = String.format(Locale.US, "%.1f", leftGb)
    val dailyAvgText = String.format(Locale.US, "%.1f", quota.dailyAverageGb)
    val safeBudgetText = String.format(Locale.US, "%.1f", quota.dailySafeBudgetGb)
    val isOffline = status.connectionMode == "OFFLINE"

    val sourceLabelRes = when (quota.usageSource) {
        QuotaUsageSource.ISP_ACCOUNT -> R.string.quota_source_isp
        QuotaUsageSource.ROUTER_WAN -> R.string.quota_source_router
        QuotaUsageSource.ROUTER_PLUS_BASELINE -> R.string.quota_source_hybrid
        QuotaUsageSource.MANUAL -> R.string.quota_source_manual
    }
    val currentLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dateFmt = remember(currentLocale) { SimpleDateFormat("MMM d", currentLocale) }
    val nextDateText = if (quota.nextRenewalMillis > 0L) {
        dateFmt.format(Date(quota.nextRenewalMillis))
    } else {
        stringResource(R.string.quota_day_badge, quota.renewalDayOfMonth)
    }
    val cardTitle = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispPlanName.isNotBlank()) {
        quota.ispPlanName
    } else {
        stringResource(R.string.more_plan_title)
    }
    val sourceSubtitle = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispMaskedNumber.isNotBlank()) {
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
        // 1. Calm Monthly Plan summary card (taps straight into dedicated QuotaHubScreen)
        CalmStaggeredEntrance(index = 0) {
            CalmCard(
                onClick = onOpenQuotaHub,
                borderColor = if (quota.usagePercent >= 0.85f) p.orange.border else p.border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        CalmIconBox(
                            icon = Lucide.ChartPie,
                            tone = when {
                                quota.usagePercent >= 0.85f -> p.orange
                                quota.usageSource == QuotaUsageSource.ISP_ACCOUNT -> p.purple
                                else -> p.green
                            },
                            size = 38.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cardTitle,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sourceSubtitle,
                                fontSize = 11.sp,
                                color = p.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmLtrText(
                            text = stringResource(R.string.more_quota_value, consumedText, capText),
                            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                            color = if (quota.usagePercent >= 0.85f) p.orange.text else p.sageText
                        )
                        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        Icon(
                            imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                            contentDescription = stringResource(R.string.quota_hub_open_details),
                            tint = p.faint,
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(18.dp)
                        )
                    }
                }

                // Compact live status pills (max 3 calm pills, zero clutter)
                if (quota.ispConnected || quotaSaverEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (quota.ispConnected) {
                            CalmPill(
                                text = stringResource(
                                    if (quota.ispSessionValid) R.string.quota_we_connected_pill
                                    else R.string.quota_we_session_expired_pill
                                ),
                                tone = if (quota.ispSessionValid) p.purple else p.orange
                            )
                        }
                        if (quotaSaverEnabled) {
                            CalmPill(
                                text = stringResource(R.string.quota_hub_saver_title),
                                tone = p.green
                            )
                        }
                        quota.ispBalanceEgp?.let { bal ->
                            CalmPill(
                                text = stringResource(
                                    R.string.quota_we_balance_pill,
                                    String.format(Locale.US, "%.2f", bal)
                                ),
                                tone = p.blue
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                CalmProgressBar(progress = quota.usagePercent)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (leftGb <= 0.0) stringResource(R.string.more_quota_over)
                        else stringResource(R.string.more_quota_left, leftText),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (leftGb <= 0.0) p.orange.text else p.text
                    )
                    Text(
                        text = stringResource(R.string.more_quota_renews_date, nextDateText, quota.daysUntilRenewal),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.muted
                    )
                }
                Text(
                    text = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT) {
                        stringResource(R.string.quota_we_daily_budget, safeBudgetText, dailyAvgText)
                    } else {
                        stringResource(R.string.more_quota_daily_avg, dailyAvgText, quota.renewalDayOfMonth)
                    },
                    fontSize = 11.sp,
                    color = p.faint,
                    modifier = Modifier.padding(top = 4.dp)
                )

                // Multi-bundle breakdown when WE returns extra add-on quota alongside the main plan
                if (quota.ispBundles.size > 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.cardSoft)
                            .border(1.dp, p.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.quota_we_bundles_title),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.muted
                        )
                        quota.ispBundles.forEach { b ->
                            Text(
                                text = stringResource(
                                    R.string.quota_we_bundle_line,
                                    b.name,
                                    String.format(Locale.US, "%.1f", b.remainingGb),
                                    String.format(Locale.US, "%.0f", b.totalGb)
                                ),
                                fontSize = 11.sp,
                                color = p.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (quota.archivedLastCycleGb > 0.0) {
                    Text(
                        text = stringResource(
                            R.string.quota_last_cycle,
                            String.format(Locale.US, "%.1f", quota.archivedLastCycleGb)
                        ),
                        fontSize = 11.sp,
                        color = p.faint,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (quota.ispConnected) {
                        CalmSoftButton(
                            text = stringResource(
                                if (ispAuthState.isSyncing) R.string.quota_syncing_we else R.string.quota_sync_we
                            ),
                            tone = p.purple,
                            icon = Lucide.RefreshCw,
                            enabled = !ispAuthState.isSyncing,
                            onClick = onSyncQuotaFromIsp,
                            modifier = Modifier.weight(1.25f)
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.quota_sync_now),
                            tone = p.green,
                            icon = Lucide.Router,
                            onClick = onSyncQuotaFromRouter,
                            modifier = Modifier.weight(1f)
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
                            modifier = Modifier.weight(1.25f)
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.quota_sync_now),
                            tone = p.green,
                            icon = Lucide.RefreshCw,
                            onClick = onSyncQuotaFromRouter,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Quick tools card
        CalmStaggeredEntrance(index = 1) {
            CalmCard {
                Text(
                    text = stringResource(R.string.more_tools_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Spacer(modifier = Modifier.height(11.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolTile(
                        icon = Lucide.Clock,
                        tone = p.blue,
                        label = stringResource(R.string.more_tool_schedules),
                        onClick = onOpenSchedules,
                        modifier = Modifier.weight(1f)
                    )
                    ToolTile(
                        icon = Lucide.Bot,
                        tone = p.purple,
                        label = stringResource(R.string.more_tool_smarthome),
                        onClick = onOpenSmartHome,
                        modifier = Modifier.weight(1f)
                    )
                    ToolTile(
                        icon = Lucide.Wrench,
                        tone = p.orange,
                        label = stringResource(R.string.more_tool_toolkit),
                        onClick = onOpenToolkit,
                        modifier = Modifier.weight(1f)
                    )
                    ToolTile(
                        icon = Lucide.History,
                        tone = p.green,
                        label = stringResource(R.string.more_tool_timeline),
                        onClick = onOpenTimeline,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Settings rows card
        CalmStaggeredEntrance(index = 2) {
            CalmCard(contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.more_settings_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )
                SettingsRow(
                    icon = Lucide.Router,
                    tone = p.green,
                    title = stringResource(R.string.more_row_router),
                    subtitle = stringResource(
                        if (isOffline) R.string.more_row_router_sub_off else R.string.more_row_router_sub,
                        status.routerModel
                    ),
                    onClick = onOpenRouterSettings,
                    showDivider = false
                )
                SettingsRow(
                    icon = Lucide.CloudDownload,
                    tone = p.blue,
                    title = stringResource(R.string.more_row_updates),
                    subtitle = if (availableUpdate != null) {
                        stringResource(R.string.more_row_updates_available, availableUpdate.tagName)
                    } else {
                        stringResource(R.string.more_row_updates_uptodate)
                    },
                    onClick = onOpenUpdatesSettings,
                    showDivider = true
                )
                SettingsRow(
                    icon = Lucide.Settings,
                    tone = p.sand,
                    title = stringResource(R.string.more_row_general),
                    subtitle = stringResource(R.string.more_row_general_sub),
                    onClick = onOpenSettings,
                    showDivider = true
                )
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
    }

    if (showQuotaSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var capInput by remember(quota.monthlyCapGb) { mutableStateOf(quota.monthlyCapGb.toInt().toString()) }
        var renewalDay by remember(quota.renewalDayOfMonth) { mutableIntStateOf(quota.renewalDayOfMonth) }
        var usedInput by remember(quota.consumedGb) {
            mutableStateOf(String.format(Locale.US, "%.1f", quota.consumedGb))
        }

        ModalBottomSheet(
            onDismissRequest = { showQuotaSheet = false },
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

                // Direct WE Account Sync Shortcut
                CalmSoftButton(
                    text = stringResource(
                        if (quota.ispConnected) R.string.quota_we_sheet_title else R.string.quota_connect_we
                    ),
                    tone = p.purple,
                    icon = Lucide.Globe,
                    onClick = {
                        showQuotaSheet = false
                        lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                        showWeSheet = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // Package Quota Presets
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

                // Sleek Renewal Day Stepper + Quick Presets (replaces 31-chip scroll!)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1, 5, 10, 15, 20, 25, 28).forEach { day ->
                        CalmChip(
                            text = "$day",
                            selected = renewalDay == day,
                            onClick = { renewalDay = day },
                            tone = p.blue
                        )
                    }
                }

                // Current Used GB (manual sync baseline)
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
                        onClick = {
                            onResetQuota()
                            showQuotaSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val cap = capInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: quota.monthlyCapGb
                            val used = usedInput.toDoubleOrNull()
                            onSaveQuota(cap, renewalDay, used)
                            showQuotaSheet = false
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
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    tone: CalmTone,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val shape = RoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .calmPressScale(interactionSource, targetScale = 0.94f)
            .defaultMinSize(minHeight = 86.dp)
            .clip(shape)
            .background(p.cardSoft)
            .border(1.dp, p.border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 38.dp,
            corner = 12.dp,
            iconSize = 19.dp
        )
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            color = p.text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean
) {
    val p = calm()
    if (showDivider) {
        HorizontalDivider(color = p.border)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 40.dp,
            corner = 13.dp,
            iconSize = 19.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
            contentDescription = null,
            tint = p.faint,
            modifier = Modifier.size(18.dp)
        )
    }
}
