/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Newspaper
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.SlidersHorizontal
import com.routercontrol.app.R
import com.routercontrol.app.ui.theme.CalmPalette
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette

/** Soft rounded Calm Home card with gentle border, shadow & tactile press scale. */
@Composable
fun CalmCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    background: Color = LocalCalmPalette.current.card,
    borderColor: Color = LocalCalmPalette.current.border,
    contentPadding: PaddingValues = PaddingValues(15.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val animatedBg by animateColorAsState(
        targetValue = background,
        animationSpec = CalmMotion.colorTween,
        label = "cardBg"
    )
    val animatedBorder by animateColorAsState(
        targetValue = borderColor,
        animationSpec = CalmMotion.colorTween,
        label = "cardBorder"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.calmPressScale(interactionSource, targetScale = 0.98f) else Modifier)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = animatedBg,
        tonalElevation = 0.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, animatedBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/** Rounded tinted icon container (soft background + colored icon) with optional click. */
@Composable
fun CalmIconBox(
    icon: ImageVector,
    tone: CalmTone,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    corner: Dp = 14.dp,
    iconSize: Dp = 20.dp,
    onClick: (() -> Unit)? = null
) {
    val bg by animateColorAsState(tone.soft, CalmMotion.colorTween, label = "iconBoxBg")
    val fg by animateColorAsState(tone.text, CalmMotion.colorTween, label = "iconBoxFg")
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.calmPressScale(interactionSource, targetScale = 0.9f) else Modifier)
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** Small non-interactive status pill (minimum 11sp for crisp Arabic legibility). */
@Composable
fun CalmPill(
    text: String,
    tone: CalmTone,
    modifier: Modifier = Modifier,
    ltrText: Boolean = false
) {
    val bg by animateColorAsState(tone.soft, CalmMotion.colorTween, label = "pillBg")
    val fg by animateColorAsState(tone.text, CalmMotion.colorTween, label = "pillFg")
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 24.dp)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (ltrText) {
            CalmLtrText(
                text = text,
                style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1
            )
        } else {
            Text(
                text = text,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Interactive soft pill button (minimum 48dp touch target + spring press feedback). */
@Composable
fun CalmSoftButton(
    text: String,
    tone: CalmTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(14.dp)
    val alphaFactor = if (enabled) 1f else 0.5f
    val bg by animateColorAsState(tone.soft.copy(alpha = tone.soft.alpha * alphaFactor), CalmMotion.colorTween, label = "softBtnBg")
    val border by animateColorAsState(tone.border.copy(alpha = tone.border.alpha * alphaFactor), CalmMotion.colorTween, label = "softBtnBorder")
    val fg by animateColorAsState(tone.text.copy(alpha = alphaFactor), CalmMotion.colorTween, label = "softBtnFg")
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalCalmHaptics.current

    Box(
        modifier = modifier
            .calmPressScale(interactionSource, enabled = enabled, targetScale = 0.96f)
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Interactive pill chip used for filters & selectable options (48dp touch target + smooth color transition). */
@Composable
fun CalmChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: CalmTone = LocalCalmPalette.current.green,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val p = LocalCalmPalette.current
    val shape = CircleShape
    val bg by animateColorAsState(if (selected) tone.soft else p.card, CalmMotion.colorTween, label = "chipBg")
    val fg by animateColorAsState(if (selected) tone.text else p.muted, CalmMotion.colorTween, label = "chipFg")
    val border by animateColorAsState(if (selected) tone.border else p.border, CalmMotion.colorTween, label = "chipBorder")
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalCalmHaptics.current

    Box(
        modifier = modifier
            .calmPressScale(interactionSource, enabled = enabled, targetScale = 0.94f)
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptics.select()
                    onClick()
                }
            )
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Rounded animated sage progress bar. */
@Composable
fun CalmProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 9.dp,
    startColor: Color = LocalCalmPalette.current.sage,
    endColor: Color = LocalCalmPalette.current.sageDeep
) {
    val p = LocalCalmPalette.current
    val animatedFraction by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "calmProgressFill"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(p.cardSoft)
            .border(1.dp, p.border, CircleShape)
    ) {
        if (animatedFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(startColor, endColor)))
            )
        }
    }
}

/**
 * Animated APK update progress bar with smooth fill interpolation,
 * continuous diagonal shimmer sweep, pulsing tip dot, and indeterminate gliding state.
 */
@Composable
fun CalmAnimatedUpdateBar(
    progress: Float,
    modifier: Modifier = Modifier,
    label: String? = null,
    height: Dp = 10.dp
) {
    val p = LocalCalmPalette.current
    val clamped = progress.coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "updateBarFill"
    )

    val transition = rememberInfiniteTransition(label = "updateBarMotion")
    val shimmerShift by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "updateBarShimmer"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "updateBarPulse"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.sageText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                CalmLtrText(
                    text = if (clamped <= 0f) "..." else "${(animatedFill * 100).toInt()}%",
                    style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = p.sageText
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(CircleShape)
                .background(p.cardSoft)
                .border(1.dp, p.green.border.copy(alpha = 0.65f), CircleShape)
        ) {
            val w = size.width
            val h = size.height
            val corner = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f)

            if (clamped <= 0.005f) {
                val pillW = w * 0.34f
                val startX = (shimmerShift - 0.17f) * w
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            p.sage.copy(alpha = 0.18f),
                            p.sage,
                            p.sageDeep,
                            p.sage.copy(alpha = 0.18f)
                        ),
                        startX = startX,
                        endX = startX + pillW
                    ),
                    topLeft = Offset(startX, 0f),
                    size = Size(pillW, h),
                    cornerRadius = corner
                )
            } else {
                val fillW = (w * animatedFill).coerceAtLeast(h)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(p.sage, p.sageDeep),
                        startX = 0f,
                        endX = fillW
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillW, h),
                    cornerRadius = corner
                )

                val bandW = (w * 0.28f).coerceAtLeast(h * 2f)
                val bandStart = (shimmerShift * fillW) - bandW * 0.5f
                if (bandStart < fillW && bandStart + bandW > 0f) {
                    val clippedStart = bandStart.coerceAtLeast(0f)
                    val clippedEnd = (bandStart + bandW).coerceAtMost(fillW)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0f),
                                Color.White.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0f)
                            ),
                            startX = bandStart,
                            endX = bandStart + bandW
                        ),
                        topLeft = Offset(clippedStart, 0f),
                        size = Size((clippedEnd - clippedStart).coerceAtLeast(0f), h),
                        cornerRadius = corner
                    )
                }

                if (animatedFill < 0.995f) {
                    val tipX = (fillW - h / 2f).coerceIn(h / 2f, w - h / 2f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f * pulseAlpha),
                        radius = h * 0.28f,
                        center = Offset(tipX, h / 2f)
                    )
                }
            }
        }
    }
}

/** Text rendered as an isolated LTR technical value with tabular numerals. */
@Composable
fun CalmLtrText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null
) {
    Text(
        text = text,
        style = style.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = "tnum"),
        color = color,
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign
    )
}

/** Lays out children left-to-right even in RTL locales (for technical values like "85 Mbps"). */
@Composable
fun LtrRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier,
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            content = content
        )
    }
}

/**
 * Multi-layered animated circular health/score ring in Calm Home style.
 * Supports animated count-up integers and optional [displayText] (e.g. "--" before first scan).
 */
@Composable
fun CalmScoreRing(
    score: Int,
    label: String,
    modifier: Modifier = Modifier,
    displayText: String? = null,
    size: Dp = 76.dp,
    ringColor: Color = Color.White,
    ringEndColor: Color? = null,
    trackColor: Color = Color.White.copy(alpha = 0.22f),
    innerFillColor: Color = Color.White.copy(alpha = 0.08f),
    numberColor: Color = Color.White,
    labelColor: Color = Color.White.copy(alpha = 0.90f),
    strokeWidth: Dp = 6.dp,
    numberSize: Int = 22,
    labelSize: Int = 11,
    showDenominator: Boolean = false
) {
    val clamped = score.coerceIn(0, 100)
    val isPlaceholder = displayText != null
    val animatedSweep by animateFloatAsState(
        targetValue = if (isPlaceholder) 0f else (clamped / 100f) * 360f,
        animationSpec = spring(stiffness = 140f, dampingRatio = 0.78f),
        label = "calm_ring"
    )
    val animatedScore by animateIntAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "calm_ring_count"
    )
    val animatedRingColor by animateColorAsState(
        targetValue = ringColor,
        animationSpec = CalmMotion.colorTween,
        label = "calm_ring_color"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = strokeWidth.toPx()
                val inset = strokePx / 2f + 2.dp.toPx()
                val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val innerRadius = (arcSize.width / 2f) - strokePx * 0.55f

                drawCircle(
                    color = innerFillColor,
                    radius = innerRadius.coerceAtLeast(0f),
                    center = center
                )
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                if (!isPlaceholder) {
                    val endCol = ringEndColor ?: animatedRingColor.copy(alpha = 0.82f)
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to endCol,
                            0.5f to animatedRingColor,
                            1f to animatedRingColor
                        ),
                        startAngle = -90f,
                        sweepAngle = animatedSweep.coerceAtLeast(4f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    if (animatedSweep > 8f) {
                        val angleRad = Math.toRadians((-90f + animatedSweep).toDouble())
                        val r = arcSize.width / 2f
                        val tip = Offset(
                            x = center.x + (r * kotlin.math.cos(angleRad)).toFloat(),
                            y = center.y + (r * kotlin.math.sin(angleRad)).toFloat()
                        )
                        drawCircle(
                            color = animatedRingColor.copy(alpha = 0.30f),
                            radius = strokePx * 0.95f,
                            center = tip
                        )
                        drawCircle(
                            color = animatedRingColor,
                            radius = strokePx * 0.42f,
                            center = tip
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LtrRow {
                    Text(
                        text = displayText ?: "$animatedScore",
                        fontSize = numberSize.sp,
                        fontWeight = FontWeight.Bold,
                        color = numberColor,
                        lineHeight = (numberSize + 2).sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.alignByBaseline()
                    )
                    if (showDenominator && !isPlaceholder) {
                        Text(
                            text = "%",
                            fontSize = (numberSize * 0.48f).toInt().coerceAtLeast(11).sp,
                            fontWeight = FontWeight.Bold,
                            color = numberColor.copy(alpha = 0.78f),
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }
            }
        }
        if (label.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = labelSize.coerceAtLeast(11).sp,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Compact icon button with a full 48dp touch target, press scale, and optional spinning icon. */
@Composable
fun CalmIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalCalmPalette.current.sageText,
    badgeDot: Boolean = false,
    loading: Boolean = false
) {
    val p = LocalCalmPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val rotation = if (loading) {
        val transition = rememberInfiniteTransition(label = "iconSpin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "iconSpinAngle"
        ).value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .calmPressScale(interactionSource, targetScale = 0.9f)
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 24.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(p.card)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(19.dp)
                    .graphicsLayer { rotationZ = rotation }
            )
        }
        if (badgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 8.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(p.notificationDot)
                    .border(1.5.dp, p.card, CircleShape)
            )
        }
    }
}

/** Compact language toggle button (EN / ع) with 48dp touch target. */
@Composable
fun CalmLangButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCalmPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .calmPressScale(interactionSource, targetScale = 0.9f)
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(p.card)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.sageText,
                style = TextStyle(textDirection = TextDirection.Ltr)
            )
        }
    }
}

/** Fixed Calm Home header with animated titles, pulsing status dot & spinning refresh icon. */
@Composable
fun CalmTopBar(
    hi: String,
    title: String,
    subtitle: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenPreferences: () -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean,
    hasNotificationDot: Boolean,
    onNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    isOnline: Boolean = true,
    placeName: String? = null,
    isAwayFromPlace: Boolean = false,
    onOpenPlaces: (() -> Unit)? = null,
    leadingTitleIcon: ImageVector? = null
) {
    val p = LocalCalmPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (showBack) 8.dp else 16.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = showBack,
            enter = expandHorizontally() + fadeIn(),
            exit = shrinkHorizontally() + fadeOut()
        ) {
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            CalmIconButton(
                icon = if (isRtl) Lucide.ArrowRight else Lucide.ArrowLeft,
                contentDescription = stringResource(R.string.calm_cd_back),
                onClick = onBack,
                modifier = Modifier.padding(end = 2.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            if (!showBack && !placeName.isNullOrBlank() && onOpenPlaces != null) {
                val pillTone = if (isAwayFromPlace) p.orange else p.green
                Row(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillTone.soft)
                        .border(1.dp, pillTone.border, RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenPlaces)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Lucide.MapPin,
                        contentDescription = stringResource(R.string.places_cd_switch),
                        tint = pillTone.text,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = placeName,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillTone.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Lucide.ChevronDown,
                        contentDescription = null,
                        tint = pillTone.text,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = Triple(hi, title, subtitle),
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 4 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 5 })
                },
                label = "topBarCopy"
            ) { (curHi, curTitle, curSub) ->
                Column {
                    if (showBack || placeName.isNullOrBlank() || onOpenPlaces == null) {
                        Text(
                            text = curHi,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (leadingTitleIcon != null && !showBack) {
                            Icon(
                                imageVector = leadingTitleIcon,
                                contentDescription = null,
                                tint = p.text,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Text(
                            text = curTitle,
                            fontSize = 21.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 1.dp)
                    ) {
                        CalmPulseDot(
                            color = if (isOnline) p.sage else p.orange.text,
                            size = 6.dp,
                            active = isOnline
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = curSub,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy((-4).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconButton(
                icon = Lucide.Newspaper,
                contentDescription = stringResource(R.string.calm_cd_activity_news),
                onClick = onNotifications,
                badgeDot = hasNotificationDot
            )
            CalmIconButton(
                icon = Lucide.RefreshCw,
                contentDescription = stringResource(R.string.calm_cd_refresh),
                onClick = onRefresh,
                loading = isRefreshing
            )
            CalmIconButton(
                icon = Lucide.SlidersHorizontal,
                contentDescription = stringResource(R.string.calm_cd_preferences),
                onClick = onOpenPreferences
            )
        }
    }
}

/** Floating Frosted-Glass bottom navigation bar with luminous sliding pill & haptic feedback. */
@Composable
fun CalmFloatingNavBar(
    items: List<PillNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCalmPalette.current
    val haptics = LocalCalmHaptics.current
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val isDark = p.bg.luminance() < 0.5f
    val outerShape = RoundedCornerShape(20.dp)
    val highlightShape = RoundedCornerShape(12.dp)

    // Layered frosted-glass surface (translucent gradient + specular glass rim + soft ambient elevation)
    val glassFill = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(
                p.cardSoft.copy(alpha = 0.80f),
                p.card.copy(alpha = 0.72f),
                p.bg.copy(alpha = 0.78f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.84f),
                p.card.copy(alpha = 0.72f),
                p.cardSoft.copy(alpha = 0.80f)
            )
        }
    )
    val glassBorder = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.05f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.92f),
                p.sageDeep.copy(alpha = 0.16f),
                p.sageDeep.copy(alpha = 0.10f)
            )
        }
    )
    val activePillBrush = Brush.verticalGradient(
        colors = listOf(p.sage, p.sageDeep)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .shadow(
                elevation = if (isDark) 16.dp else 12.dp,
                shape = outerShape,
                ambientColor = p.sageDeep.copy(alpha = if (isDark) 0.35f else 0.18f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.16f)
            )
            .clip(outerShape)
            .background(glassFill)
            .border(1.25.dp, glassBorder, outerShape)
    ) {
        // Subtle frosted specular sheen along the upper curve
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.12f else 0.45f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.48f
                )
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val itemCount = items.size.coerceAtLeast(1)
            val slotWidth = maxWidth / itemCount
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 420f
                ),
                label = "navPillOffset"
            )

            // Crisp rounded-square active glass highlight (no oval clipping on label edges)
            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(slotWidth)
                    .height(54.dp)
                    .padding(horizontal = 2.dp, vertical = 1.dp)
                    .shadow(
                        elevation = 6.dp,
                        shape = highlightShape,
                        ambientColor = p.sageDeep.copy(alpha = 0.40f),
                        spotColor = p.sageDeep.copy(alpha = 0.35f)
                    )
                    .clip(highlightShape)
                    .background(activePillBrush)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0.08f)
                            )
                        ),
                        shape = highlightShape
                    )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { idx, item ->
                    val selected = idx == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = when {
                            selected -> Color.White
                            isDark -> Color.White.copy(alpha = 0.88f)
                            else -> p.text.copy(alpha = 0.86f)
                        },
                        animationSpec = CalmMotion.colorTween,
                        label = "navTint_${item.route}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 0.96f,
                        animationSpec = CalmMotion.snappySpring,
                        label = "navScale_${item.route}"
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    val needsBlackOutline = selected || isDark

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(highlightShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = {
                                    if (!selected) {
                                        haptics.select()
                                    }
                                    onSelect(item.route)
                                }
                            )
                            .padding(horizontal = 2.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(contentAlignment = Alignment.Center) {
                            if (needsBlackOutline) {
                                Text(
                                    text = item.label,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = Color.Black.copy(alpha = 0.82f),
                                    style = TextStyle(
                                        drawStyle = Stroke(
                                            width = 2.6f,
                                            join = StrokeJoin.Round
                                        )
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = item.label,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = tint,
                                style = if (needsBlackOutline) {
                                    TextStyle(
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.65f),
                                            offset = Offset(0f, 1f),
                                            blurRadius = 2.5f
                                        )
                                    )
                                } else {
                                    TextStyle.Default
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Calm Home hero gradient container with slow drifting ambient highlights. */
@Composable
fun CalmHeroContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalCalmPalette.current
    // Static ambient highlights: the previous 9s infinite drift was visually imperceptible (~3% shift)
    // but forced a redraw every frame while Home was visible (needless GPU/battery use).
    val drift = 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd)))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.width * 0.31f,
                center = Offset(
                    x = size.width * (0.06f + drift * 0.03f),
                    y = size.height * (-0.04f + drift * 0.02f)
                )
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = size.width * 0.23f,
                center = Offset(
                    x = size.width * (0.92f - drift * 0.03f),
                    y = size.height * (0.14f + drift * 0.03f)
                )
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = size.width * 0.19f,
                center = Offset(
                    x = size.width * (0.62f + drift * 0.04f),
                    y = size.height * 1.05f
                )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            content = content
        )
    }
}

/** Static themed ambient aura mesh for the upper viewport (zero continuous animation cost). */
@Composable
fun CalmAmbientAuraBackdrop(
    modifier: Modifier = Modifier
) {
    val p = LocalCalmPalette.current
    val isDark = p.bg.luminance() < 0.5f
    Canvas(modifier = modifier.fillMaxSize()) {
        val primaryGlow = if (isDark) p.heroStart else p.sage
        val secondaryGlow = if (isDark) p.sage else p.heroStart

        // Upper-right sweeping radial bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = if (isDark) 0.34f else 0.14f),
                    primaryGlow.copy(alpha = if (isDark) 0.11f else 0.04f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.82f, size.height * 0.08f),
                radius = size.width * 0.88f
            ),
            radius = size.width * 0.88f,
            center = Offset(size.width * 0.82f, size.height * 0.08f)
        )
        // Upper-left softer counter-glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryGlow.copy(alpha = if (isDark) 0.18f else 0.08f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.14f, size.height * 0.16f),
                radius = size.width * 0.65f
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * 0.14f, size.height * 0.16f)
        )
        // Subtle bottom-center ambient lift behind floating nav bar
        if (isDark) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        p.heroEnd.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.50f, size.height * 0.96f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.50f, size.height * 0.96f)
            )
        }
    }
}

/** Helper to expose the current palette as `val p = calm()`. */
@Composable
fun calm(): CalmPalette = LocalCalmPalette.current

/** Helper to keep pressed/disabled states readable. */
@Composable
fun Modifier.calmAlpha(enabled: Boolean): Modifier = this.alpha(if (enabled) 1f else 0.55f)
