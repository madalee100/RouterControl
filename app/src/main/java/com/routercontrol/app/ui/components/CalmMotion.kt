/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette
import kotlinx.coroutines.delay

/** Shared Calm Home motion curves & durations for consistent tactile feel. */
object CalmMotion {
    const val FAST_MS = 160
    const val STANDARD_MS = 260
    const val SLOW_MS = 420

    val pressSpring = spring<Float>(
        dampingRatio = 0.65f,
        stiffness = 520f
    )

    val snappySpring = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = 380f
    )

    val smoothTween = tween<Float>(
        durationMillis = STANDARD_MS,
        easing = FastOutSlowInEasing
    )

    val colorTween = tween<Color>(
        durationMillis = 220,
        easing = FastOutSlowInEasing
    )
}

/** Tactile spring press scale tied to an existing [interactionSource]. */
fun Modifier.calmPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    targetScale: Float = 0.965f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) targetScale else 1f,
        animationSpec = CalmMotion.pressSpring,
        label = "calmPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Gentle continuous pulsing status dot with soft outer halo. */
@Composable
fun CalmPulseDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp,
    active: Boolean = true
) {
    val haloSize = size * 2.2f
    if (!active) {
        Box(
            modifier = modifier.size(haloSize),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "calmPulseDot")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "calmPulsePhase"
    )

    Box(
        modifier = modifier.size(haloSize),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    val s = 1f + (pulse * 1.25f)
                    scaleX = s
                    scaleY = s
                    alpha = (1f - pulse) * 0.55f
                }
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/** Subtle fade + slide-up entrance animation staggered by [index]. */
@Composable
fun CalmStaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, 8) * 45L)
        if (delayMs > 0L) delay(delayMs)
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "staggerAlpha_$index"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 18f,
        animationSpec = CalmMotion.snappySpring,
        label = "staggerOffset_$index"
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY * density
        }
    ) {
        content()
    }
}

/** Unified Calm Home Switch colors across every screen. */
@Composable
fun calmSwitchColors(): SwitchColors {
    val p = LocalCalmPalette.current
    return SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = p.sageDeep,
        checkedBorderColor = p.sageDeep,
        uncheckedThumbColor = p.muted,
        uncheckedTrackColor = p.cardSoft,
        uncheckedBorderColor = p.border
    )
}

/** Live concentric pulsing radar visualization for AP signal placement. */
@Composable
fun CalmRadarPulse(
    signalDbm: Int,
    color: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val duration = when {
        signalDbm >= -67 -> 1600
        signalDbm >= -78 -> 2200
        else -> 2800
    }
    // Only run the infinite animation while active; idle radar costs zero frames.
    val phase = if (active) {
        val transition = rememberInfiniteTransition(label = "radarPulse")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "radarWave"
        )
        animated
    } else {
        0f
    }
    val strength = ((signalDbm + 95f) / 60f).coerceIn(0.12f, 1f)

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = (size.minDimension / 2f) - 2.dp.toPx()

        // Base guide rings
        listOf(0.35f, 0.68f, 1f).forEach { ratio ->
            drawCircle(
                color = color.copy(alpha = 0.14f),
                radius = maxR * ratio,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        if (active) {
            // 3 staggered expanding wave rings
            listOf(0f, 0.33f, 0.66f).forEach { offset ->
                val p = (phase + offset) % 1f
                val r = maxR * (0.18f + p * 0.82f)
                drawCircle(
                    color = color.copy(alpha = (1f - p) * 0.55f),
                    radius = r,
                    center = center,
                    style = Stroke(width = (2.5f - p * 1.5f).dp.toPx())
                )
            }
        }

        // Filled core reflecting signal strength
        drawCircle(
            color = color.copy(alpha = 0.22f),
            radius = maxR * (0.22f + strength * 0.26f),
            center = center
        )
        drawCircle(
            color = color,
            radius = maxR * 0.13f,
            center = center
        )
    }
}

/** Reusable calm empty state card for lists with no items yet. */
@Composable
fun CalmEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    tone: CalmTone = LocalCalmPalette.current.green,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val p = LocalCalmPalette.current
    CalmCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CalmIconBox(
                icon = icon,
                tone = tone,
                size = 56.dp,
                corner = 18.dp,
                iconSize = 26.dp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = p.muted,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                CalmSoftButton(
                    text = actionLabel,
                    tone = tone,
                    onClick = onAction
                )
            }
        }
    }
}
