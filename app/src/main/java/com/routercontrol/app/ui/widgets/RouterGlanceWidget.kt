/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.routercontrol.app.MainActivity
import com.routercontrol.app.R
import com.routercontrol.app.RouterControlApp
import com.routercontrol.app.domain.model.QuotaUsageSource
import java.util.Locale

class RouterGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as? RouterControlApp)?.container?.repository
        runCatching { repo?.ensureInitializedForWorker() }

        val downMbps = repo?.bandwidth?.value?.downloadMbps ?: 0.0
        val deviceCount = repo?.devices?.value?.count { it.isOnline && !it.isBlocked } ?: 0
        val activeMode = repo?.smartMode?.value?.activeMode?.name ?: "NORMAL"
        val quota = repo?.quota?.value
        val usagePct = quota?.usagePercent ?: 0f
        val quotaPctInt = (usagePct * 100).toInt().coerceIn(0, 100)
        val hasLiveQuota = quota != null &&
            (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT || quota.consumedGb > 0.0)

        val title = if (quota != null && quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispPlanName.isNotBlank()) {
            quota.ispPlanName
        } else {
            context.getString(R.string.app_name)
        }
        val primaryHeadline = if (hasLiveQuota && quota != null) {
            String.format(Locale.US, "%.1f GB", quota.remainingGb)
        } else if (downMbps > 0.0) {
            String.format(Locale.US, "%.1f Mbps", downMbps)
        } else {
            "-- Mbps"
        }
        val onlineText = context.getString(R.string.widget_online_count, deviceCount)
        val quotaSubText = if (hasLiveQuota && quota != null) {
            context.getString(
                R.string.widget_quota_gb_left,
                String.format(Locale.US, "%.1f", quota.remainingGb),
                quota.daysUntilRenewal
            )
        } else {
            context.getString(R.string.widget_quota_pct, quotaPctInt)
        }

        provideContent {
            CalmWidgetContent(
                title = title,
                primaryHeadline = primaryHeadline,
                activeMode = activeMode,
                onlineText = onlineText,
                quotaSubText = quotaSubText,
                usageProgress = usagePct
            )
        }
    }
}

@Composable
private fun CalmWidgetContent(
    title: String,
    primaryHeadline: String,
    activeMode: String,
    onlineText: String,
    quotaSubText: String,
    usageProgress: Float
) {
    val bgColor = ColorProvider(day = Color(0xFFF3F1E8), night = Color(0xFF1A2521))
    val titleColor = ColorProvider(day = Color(0xFF295E4B), night = Color(0xFFADDACA))
    val badgeColor = ColorProvider(day = Color(0xFF386F5E), night = Color(0xFF7FB39B))
    val valueColor = ColorProvider(day = Color(0xFF232C28), night = Color(0xFFF5F4EE))
    val mutedColor = ColorProvider(day = Color(0xFF52605A), night = Color(0xFFB3C4BA))
    val trackColor = ColorProvider(day = Color(0xFFDDD8C8), night = Color(0xFF2E3D36))
    val progressColor = when {
        usageProgress >= 0.90f -> ColorProvider(day = Color(0xFFC84336), night = Color(0xFFFF6B8A))
        usageProgress >= 0.75f -> ColorProvider(day = Color(0xFFD07A28), night = Color(0xFFFFB84D))
        else -> ColorProvider(day = Color(0xFF295E4B), night = Color(0xFF34F5A5))
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgColor)
            .cornerRadius(24.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Horizontal.Start,
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = titleColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = activeMode,
                        maxLines = 1,
                        style = TextStyle(
                            color = badgeColor,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = primaryHeadline,
                    maxLines = 1,
                    style = TextStyle(
                        color = valueColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp
                    )
                )
            }
            Spacer(modifier = GlanceModifier.width(8.dp))
            Image(
                provider = ImageProvider(R.drawable.img_hero_router_3d),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.size(width = 56.dp, height = 48.dp)
            )
        }
        Spacer(modifier = GlanceModifier.height(8.dp))
        LinearProgressIndicator(
            progress = usageProgress.coerceIn(0f, 1f),
            modifier = GlanceModifier.fillMaxWidth().height(6.dp),
            color = progressColor,
            backgroundColor = trackColor
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = onlineText,
                style = TextStyle(color = mutedColor, fontSize = 11.5.sp)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = quotaSubText,
                style = TextStyle(color = progressColor, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            )
        }
    }
}

class RouterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RouterGlanceWidget()
}
