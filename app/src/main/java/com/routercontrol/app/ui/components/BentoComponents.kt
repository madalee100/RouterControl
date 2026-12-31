/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue

val CompactButtonPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)

@Composable
fun BentoGlassCard(
    modifier: Modifier = Modifier,
    accentGlow: Color? = null,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val palette = com.routercontrol.app.ui.theme.LocalCalmPalette.current
    val surfaceColor = palette.card
    val borderColor = accentGlow?.copy(alpha = 0.38f) ?: palette.border

    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = surfaceColor,
        tonalElevation = 0.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (accentGlow != null) {
                        Modifier.background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentGlow.copy(alpha = 0.07f),
                                    Color.Transparent
                                )
                            )
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Standardized 2027 squircle icon container — keeps every icon proportional,
 * crisp, and visually balanced across all screens and screen densities.
 */
@Composable
fun BentoIconBadge(
    icon: ImageVector,
    tint: Color,
    containerSize: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(containerSize)
            .clip(RoundedCornerShape(13.dp))
            .background(tint.copy(alpha = 0.15f))
            .border(1.dp, tint.copy(alpha = 0.30f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Tactile 2027 Quick Action Grid Tile — replaces cramped OutlinedButtons
 * so icons and Arabic/English labels always fit cleanly with zero clipping.
 */
@Composable
fun BentoQuickTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BentoIconBadge(
                icon = icon,
                tint = tint,
                containerSize = 36.dp,
                iconSize = 18.dp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LiveSpeedWaveform(
    samples: List<Double>,
    accentColor: Color = BrandCyanGlow,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(68.dp)
) {
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val maxVal = (samples.maxOrNull() ?: 10.0).coerceAtLeast(10.0)
        val stepX = size.width / (samples.size - 1).coerceAtLeast(1)

        val strokePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { idx, value ->
            val x = idx * stepX
            val normalized = (value / maxVal).toFloat().coerceIn(0.05f, 1f)
            val y = size.height - (normalized * (size.height - 10f)) - 4f
            if (idx == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val ctrlX = (prevX + x) / 2f
                val prevY = size.height - (((samples[idx - 1] / maxVal).toFloat().coerceIn(0.05f, 1f)) * (size.height - 10f)) - 4f
                strokePath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
                fillPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(accentColor.copy(alpha = 0.34f), Color.Transparent)
            )
        )
        drawPath(
            path = strokePath,
            color = accentColor,
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun HealthScoreRing(
    score: Int,
    size: Dp = 80.dp,
    label: String = ""
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = spring(stiffness = 180f),
        label = "health_ring"
    )
    val ringColor = when {
        score >= 80 -> AuraEmeraldSafe
        score >= 55 -> AuraAmberWarn
        else -> AuraCoralDanger
    }
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                color = ringColor
            )
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WifiChannelGraph(
    channelCounts: Map<Int, Int>,
    recommendedChannel: Int,
    modifier: Modifier = Modifier
) {
    val p = com.routercontrol.app.ui.theme.LocalCalmPalette.current
    val channels = (1..13).toList()
    val maxCount = (channelCounts.values.maxOrNull() ?: 4).coerceAtLeast(4)

    LtrRow(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        channels.forEach { ch ->
            val count = channelCounts[ch] ?: 0
            val barColor = when {
                ch == recommendedChannel -> p.sageDeep
                count >= 4 -> p.danger.text
                count >= 2 -> p.orange.text
                else -> p.blue.text.copy(alpha = 0.65f)
            }
            val barRatio = (count.toFloat() / maxCount.toFloat()).coerceIn(0.14f, 1f)
            val animatedHeight by androidx.compose.animation.core.animateDpAsState(
                targetValue = (68f * barRatio).dp,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
                label = "chBar_$ch"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .height(animatedHeight)
                        .fillMaxWidth(0.62f)
                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                        .background(barColor)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "$ch",
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (ch == recommendedChannel) FontWeight.Bold else FontWeight.Medium,
                    color = if (ch == recommendedChannel) p.sageText else p.muted,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun Channel5GhzBarChart(
    channelCounts5: Map<Int, Int>,
    recommendedChannel: Int,
    modifier: Modifier = Modifier
) {
    val p = com.routercontrol.app.ui.theme.LocalCalmPalette.current
    val channels = com.routercontrol.app.domain.audit.RouterAuditorEngine.CHANNELS_5_NON_DFS
    val maxCount = (channelCounts5.values.maxOrNull() ?: 3).coerceAtLeast(3)

    LtrRow(
        modifier = modifier
            .fillMaxWidth()
            .height(98.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.cardSoft)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        channels.forEach { ch ->
            val count = channelCounts5[ch] ?: 0
            val targetRatio = ((count.toFloat() / maxCount.toFloat()) * 0.78f).coerceAtLeast(0.10f)
            val animatedHeight by androidx.compose.animation.core.animateDpAsState(
                targetValue = (56f * targetRatio).dp.coerceAtLeast(6.dp),
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
                label = "ch5Bar_$ch"
            )
            val isRec = ch == recommendedChannel
            val barColor = when {
                isRec -> p.green.text
                count >= 3 -> p.danger.text
                count >= 2 -> p.orange.text
                else -> p.blue.text
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                if (count > 0) {
                    Text(
                        text = "$count",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.muted
                    )
                }
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(animatedHeight)
                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        .background(barColor.copy(alpha = if (isRec) 0.95f else 0.72f))
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$ch",
                    fontSize = 9.5.sp,
                    fontWeight = if (isRec) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (isRec) p.green.text else p.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

data class PillNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun FloatingPillNavBar(
    items: List<PillNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.route == selectedRoute
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelect(item.route) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SignalBadgePill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.42f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
