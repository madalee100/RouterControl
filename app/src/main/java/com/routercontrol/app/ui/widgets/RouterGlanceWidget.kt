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
import androidx.glance.unit.ColorProvider
import com.routercontrol.app.MainActivity
import com.routercontrol.app.RouterControlApp

class RouterGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as? RouterControlApp)?.container?.repository
        val downMbps = repo?.bandwidth?.value?.downloadMbps ?: 24.6
        val deviceCount = repo?.devices?.value?.count { it.isOnline && !it.isBlocked } ?: 6
        val activeMode = repo?.smartMode?.value?.activeMode?.name ?: "NORMAL"
        val quotaPct = ((repo?.quota?.value?.usagePercent ?: 0.45f) * 100).toInt()

        provideContent {
            BentoWidgetContent(downMbps, deviceCount, activeMode, quotaPct)
        }
    }
}

@Composable
private fun BentoWidgetContent(
    downMbps: Double,
    deviceCount: Int,
    activeMode: String,
    quotaPct: Int
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Color(0xFF0B1220))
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
                text = "Router Control",
                style = TextStyle(
                    color = ColorProvider(Color(0xFF18B8FF)),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = activeMode,
                style = TextStyle(
                    color = ColorProvider(Color(0xFF00E5B0)),
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
            )
        }
        Spacer(modifier = GlanceModifier.height(8.dp))
        Text(
            text = "${"%.1f".format(downMbps)} Mbps",
            style = TextStyle(
                color = ColorProvider(Color.White),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "$deviceCount Online",
                style = TextStyle(color = ColorProvider(Color(0xFF94A3B8)), fontSize = 12.sp)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "Quota $quotaPct%",
                style = TextStyle(color = ColorProvider(Color(0xFF94A3B8)), fontSize = 12.sp)
            )
        }
    }
}

class RouterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RouterGlanceWidget()
}
