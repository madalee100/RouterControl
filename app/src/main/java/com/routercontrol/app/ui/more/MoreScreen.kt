/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.CalmTone
import java.util.Locale

@Composable
fun MoreScreen(
    quota: QuotaState,
    status: NetworkStatusSummary,
    availableUpdate: GitHubReleaseInfo?,
    onOpenSchedules: () -> Unit,
    onOpenSmartHome: () -> Unit,
    onOpenToolkit: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val p = calm()

    val consumedText = String.format(Locale.US, "%.0f", quota.consumedGb)
    val capText = String.format(Locale.US, "%.0f", quota.monthlyCapGb)
    val leftGb = (quota.monthlyCapGb - quota.consumedGb).coerceAtLeast(0.0)
    val leftText = String.format(Locale.US, "%.0f", leftGb)
    val dailyAvgText = String.format(Locale.US, "%.1f", quota.dailyAverageGb)
    val isOffline = status.connectionMode == "OFFLINE"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Monthly quota card
        CalmCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.more_plan_title),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.text
                )
                CalmLtrText(
                    text = stringResource(R.string.more_quota_value, consumedText, capText),
                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold),
                    color = p.sageText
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
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (leftGb <= 0.0) p.orange.text else p.text
                )
                Text(
                    text = stringResource(R.string.more_quota_days_left, quota.estimatedDaysRemaining),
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
                modifier = Modifier.padding(top = 5.dp)
            )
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
                    icon = Icons.Rounded.Schedule,
                    tone = p.blue,
                    label = stringResource(R.string.more_tool_schedules),
                    onClick = onOpenSchedules,
                    modifier = Modifier.weight(1f)
                )
                ToolTile(
                    icon = Icons.Rounded.SmartToy,
                    tone = p.purple,
                    label = stringResource(R.string.more_tool_smarthome),
                    onClick = onOpenSmartHome,
                    modifier = Modifier.weight(1f)
                )
                ToolTile(
                    icon = Icons.Rounded.Build,
                    tone = p.orange,
                    label = stringResource(R.string.more_tool_toolkit),
                    onClick = onOpenToolkit,
                    modifier = Modifier.weight(1f)
                )
                ToolTile(
                    icon = Icons.Rounded.History,
                    tone = p.green,
                    label = stringResource(R.string.more_tool_timeline),
                    onClick = onOpenTimeline,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Settings rows card
        CalmCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.more_settings_title),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.text,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
            SettingsRow(
                icon = Icons.Rounded.Router,
                tone = p.green,
                title = stringResource(R.string.more_row_router),
                subtitle = stringResource(
                    if (isOffline) R.string.more_row_router_sub_off else R.string.more_row_router_sub,
                    status.routerModel
                ),
                onClick = onOpenSettings,
                showDivider = false
            )
            SettingsRow(
                icon = Icons.Rounded.SystemUpdate,
                tone = p.blue,
                title = stringResource(R.string.more_row_updates),
                subtitle = if (availableUpdate != null) {
                    stringResource(R.string.more_row_updates_available, availableUpdate.tagName)
                } else {
                    stringResource(R.string.more_row_updates_uptodate)
                },
                onClick = onOpenSettings,
                showDivider = true
            )
            SettingsRow(
                icon = Icons.Rounded.Settings,
                tone = p.sand,
                title = stringResource(R.string.more_row_general),
                subtitle = stringResource(R.string.more_row_general_sub),
                onClick = onOpenSettings,
                showDivider = true
            )
        }

        Spacer(modifier = Modifier.height(88.dp))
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
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = p.faint,
            modifier = Modifier.size(18.dp)
        )
    }
}
