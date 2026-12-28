/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.routercontrol.app.MainActivity
import com.routercontrol.app.R
import com.routercontrol.app.RouterControlApp
import java.util.Locale

class RouterGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as? RouterControlApp)?.container?.repository
        val downMbps = repo?.bandwidth?.value?.downloadMbps ?: 0.0
        val deviceCount = repo?.devices?.value?.count { it.isOnline && !it.isBlocked } ?: 0
        val activeMode = repo?.smartMode?.value?.activeMode?.name ?: "NORMAL"
        val quotaPct = ((repo?.quota?.value?.usagePercent ?: 0f) * 100).toInt()

        val title = context.getString(R.string.app_name)
        val speedText = if (downMbps > 0.0) {
            String.format(Locale.US, "%.1f Mbps", downMbps)
        } else {
            "-- Mbps"
        }
        val onlineText = context.getString(R.string.widget_online_count, deviceCount)
        val quotaText = context.getString(R.string.widget_quota_pct, quotaPct)

        provideContent {
            CalmWidgetContent(title, speedText, activeMode, onlineText, quotaText)
        }
    }
}

@Composable
private fun CalmWidgetContent(
    title: String,
    speedText: String,
    activeMode: String,
    onlineText: String,
    quotaText: String
) {
    val bgColor = ColorProvider(day = Color(0xFFF3F1E8), night = Color(0xFF181F1B))
    val titleColor = ColorProvider(day = Color(0xFF295E4B), night = Color(0xFFADDACA))
    val badgeColor = ColorProvider(day = Color(0xFF386F5E), night = Color(0xFF7FB39B))
    val valueColor = ColorProvider(day = Color(0xFF232C28), night = Color(0xFFF0EEE6))
    val mutedColor = ColorProvider(day = Color(0xFF52605A), night = Color(0xFFA3B2A9))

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
            Text(
                text = title,
                style = TextStyle(
                    color = titleColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = activeMode,
                style = TextStyle(
                    color = badgeColor,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
            )
        }
        Spacer(modifier = GlanceModifier.height(8.dp))
        Text(
            text = speedText,
            style = TextStyle(
                color = valueColor,
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp
            )
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = onlineText,
                style = TextStyle(color = mutedColor, fontSize = 12.sp)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = quotaText,
                style = TextStyle(color = mutedColor, fontSize = 12.sp)
            )
        }
    }
}

class RouterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RouterGlanceWidget()
}
