/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CloudDownload
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Wrench
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.GitHubReleaseInfo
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
import com.routercontrol.app.ui.components.calm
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
    onSaveQuota: (Double, Int, Double?) -> Unit = { _, _, _ -> },
    onSyncQuotaFromRouter: () -> Unit = {},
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

    val consumedText = String.format(Locale.US, "%.1f", quota.consumedGb)
    val capText = String.format(Locale.US, "%.0f", quota.monthlyCapGb)
    val leftGb = (quota.monthlyCapGb - quota.consumedGb).coerceAtLeast(0.0)
    val leftText = String.format(Locale.US, "%.1f", leftGb)
    val dailyAvgText = String.format(Locale.US, "%.1f", quota.dailyAverageGb)
    val isOffline = status.connectionMode == "OFFLINE"

    val sourceLabelRes = when (quota.usageSource) {
        QuotaUsageSource.ROUTER_WAN -> R.string.quota_source_router
        QuotaUsageSource.ROUTER_PLUS_BASELINE -> R.string.quota_source_hybrid
        QuotaUsageSource.MANUAL -> R.string.quota_source_manual
    }
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val nextDateText = if (quota.nextRenewalMillis > 0L) {
        dateFmt.format(Date(quota.nextRenewalMillis))
    } else {
        "Day ${quota.renewalDayOfMonth}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Interactive Monthly Plan card
        CalmCard(
            onClick = { showQuotaSheet = true },
            borderColor = if (quota.usagePercent >= 0.85f) p.orange.border else p.border
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(
                        icon = Lucide.ChartPie,
                        tone = if (quota.usagePercent >= 0.85f) p.orange else p.green,
                        size = 36.dp,
                        corner = 12.dp,
                        iconSize = 19.dp
                    )
                    Spacer(modifier = Modifier.width(9.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.more_plan_title),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(sourceLabelRes),
                            fontSize = 10.sp,
                            color = p.muted
                        )
                    }
                }
                CalmLtrText(
                    text = stringResource(R.string.more_quota_value, consumedText, capText),
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Black),
                    color = if (quota.usagePercent >= 0.85f) p.orange.text else p.sageText
                )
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
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (leftGb <= 0.0) p.orange.text else p.text
                )
                Text(
                    text = stringResource(R.string.more_quota_renews_date, nextDateText, quota.daysUntilRenewal),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.muted
                )
            }
            Text(
                text = stringResource(
                    R.string.more_quota_daily_avg,
                    dailyAvgText,
                    quota.renewalDayOfMonth
                ),
                fontSize = 10.sp,
                color = p.faint,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (quota.archivedLastCycleGb > 0.0) {
                Text(
                    text = stringResource(
                        R.string.quota_last_cycle,
                        String.format(Locale.US, "%.1f", quota.archivedLastCycleGb)
                    ),
                    fontSize = 10.sp,
                    color = p.faint,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.quota_sync_now),
                    tone = p.green,
                    icon = Lucide.RefreshCw,
                    onClick = onSyncQuotaFromRouter,
                    modifier = Modifier.weight(1f)
                )
                CalmSoftButton(
                    text = stringResource(R.string.quota_configure),
                    tone = p.blue,
                    icon = Lucide.Pencil,
                    onClick = { showQuotaSheet = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. Quick tools card
        CalmCard {
            Text(
                text = stringResource(R.string.more_tools_title),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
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

        // 3. Settings rows card
        CalmCard(contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.more_settings_title),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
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

        Spacer(modifier = Modifier.height(88.dp))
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
                                fontWeight = FontWeight.Black,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.quota_sheet_subtitle),
                                fontSize = 11.sp,
                                color = p.muted
                            )
                        }
                    }
                    CalmPill(
                        text = stringResource(R.string.quota_day_badge, renewalDay),
                        tone = p.blue
                    )
                }

                // Package Quota Presets
                Text(
                    text = stringResource(R.string.quota_cap_label),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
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

                // Renewal Day Picker (1..31)
                Text(
                    text = stringResource(R.string.quota_renewal_day_label),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.text
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..31).forEach { day ->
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
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep)
                    ) {
                        Text(stringResource(R.string.save), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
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
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 82.dp)
            .clip(shape)
            .background(p.cardSoft)
            .border(1.dp, p.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CalmIconBox(
            icon = icon,
            tone = tone,
            size = 36.dp,
            corner = 12.dp,
            iconSize = 18.dp
        )
        Text(
            text = label,
            fontSize = 9.5.sp,
            lineHeight = 13.sp,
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
            size = 38.dp,
            corner = 13.dp,
            iconSize = 19.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 9.5.sp,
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
