/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.routercontrol.app.R
import com.routercontrol.app.ui.theme.CalmTone

/** Wraps a Latin / technical token in a Unicode directional isolate for clean RTL mixing. */
fun ltrIsolate(value: String): String = "\u2066$value\u2069"

/**
 * Calm Home status pill used on hero cards (connected / attention / offline).
 * Matches the mockup: translucent white fill, soft colored dot and hairline border.
 */
@Composable
fun CalmStatusPill(
    text: String,
    danger: Boolean = false,
    glowColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val accent = when {
        danger -> Color(0xFFFFB4A6)
        glowColor != null -> glowColor
        else -> lerp(calm().sage, Color.White, 0.65f)
    }
    val contentColor = if (danger) Color(0xFFFFE3DC) else lerp(accent, Color.White, 0.72f)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = if (danger) 0.16f else 0.14f))
            .border(1.dp, accent.copy(alpha = 0.38f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = text,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor,
        )
    }
}

/**
 * Shared tab hero with a 3D matte-white asset and a luminous green ring directly beneath it.
 * In failure state the ring and bloom turn red and the asset is softly desaturated.
 * Assets that face left (devices, guest, mesh) can be mirrored in RTL via [mirrorInRtl].
 */
@Composable
fun CalmTabHero(
    title: String,
    statusText: String,
    @DrawableRes drawableRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    danger: Boolean = false,
    isDown: Boolean = false,
    isLoading: Boolean = false,
    mirrorInRtl: Boolean = false,
    minHeight: Dp = 140.dp,
    stageWidth: Dp = 126.dp,
    assetWidth: Dp = 112.dp,
    assetHeight: Dp = 104.dp,
    onTapVisual: (() -> Unit)? = null,
    overlayBadge: (@Composable BoxScope.() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val p = calm()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = RoundedCornerShape(30.dp)
    val ringColor = if (isDown || danger) Color(0xFFFFA08C) else lerp(p.sage, Color.White, 0.80f)
    val glowColor = if (isDown || danger) Color(0xFFFF8E76) else lerp(p.sage, Color.White, 0.55f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                ),
                shape = shape
            )
    ) {
        // Ambient soft highlights
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = size.width * 0.30f,
                center = Offset(size.width * 0.92f, -size.height * 0.28f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = size.width * 0.22f,
                center = Offset(size.width * 0.05f, size.height * 1.05f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .padding(start = 16.dp, end = stageWidth + 6.dp, top = 13.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalmStatusPill(text = statusText, danger = danger || isDown)
            Text(
                text = title,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.76f)
                )
            }
            if (content != null) {
                content()
            }
        }

        // 3D asset stage on the end side
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .width(stageWidth)
                .fillMaxHeight()
                .heightIn(min = minHeight)
                .then(
                    if (onTapVisual != null) {
                        Modifier.clickable(onClick = onTapVisual)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            CalmHeroStage(
                drawableRes = drawableRes,
                contentDescription = contentDescription,
                glowColor = glowColor,
                ringColor = ringColor,
                isDown = isDown || danger,
                isLoading = isLoading,
                mirror = mirrorInRtl && isRtl,
                stageWidth = stageWidth - 8.dp,
                stageHeight = (assetHeight + 26.dp).coerceAtMost(minHeight - 4.dp),
                assetWidth = assetWidth,
                assetHeight = assetHeight,
                overlayBadge = overlayBadge
            )
        }
    }
}

/** Reusable 3D asset + luminous ring stage (ring sits directly beneath the asset, nothing inside). */
@Composable
fun CalmHeroStage(
    @DrawableRes drawableRes: Int,
    contentDescription: String,
    glowColor: Color,
    ringColor: Color,
    modifier: Modifier = Modifier,
    isDown: Boolean = false,
    isLoading: Boolean = false,
    mirror: Boolean = false,
    stageWidth: Dp = 118.dp,
    stageHeight: Dp = 132.dp,
    assetWidth: Dp = 108.dp,
    assetHeight: Dp = 100.dp,
    overlayBadge: (@Composable BoxScope.() -> Unit)? = null
) {
    val transition = rememberInfiniteTransition(label = "calmHeroRing")
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "calmHeroRingBreathe"
    )

    Box(
        modifier = modifier
            .width(stageWidth)
            .height(stageHeight),
        contentAlignment = Alignment.TopCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f
            val cy = size.height * 0.50f

            // Soft radial bloom behind the asset
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = 0.30f),
                        glowColor.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = Offset(cx, cy)
            )

            // Luminous ring directly beneath the asset (no icon inside)
            val ringCx = cx
            val ringCy = size.height * 0.88f
            val baseW = size.width * 0.80f
            val baseH = size.height * 0.155f
            val scale = 0.94f + breathe * 0.10f
            val rw = baseW * scale
            val rh = baseH * scale
            val tl = Offset(ringCx - rw / 2f, ringCy - rh / 2f)
            val sz = Size(rw, rh)

            // Soft fill pad
            drawOval(
                color = glowColor.copy(alpha = 0.16f + breathe * 0.05f),
                topLeft = tl,
                size = sz
            )
            // Outer glow stroke
            drawOval(
                color = glowColor.copy(alpha = 0.24f + breathe * 0.12f),
                topLeft = Offset(tl.x - 1.2.dp.toPx(), tl.y - 0.6.dp.toPx()),
                size = Size(sz.width + 2.4.dp.toPx(), sz.height + 1.2.dp.toPx()),
                style = Stroke(width = 4.5.dp.toPx())
            )
            // Crisp ring
            drawOval(
                color = ringColor.copy(alpha = 0.82f + breathe * 0.16f),
                topLeft = tl,
                size = sz,
                style = Stroke(width = 1.8.dp.toPx())
            )
            // Inner specular hairline
            drawOval(
                color = Color.White.copy(alpha = 0.30f + breathe * 0.18f),
                topLeft = Offset(tl.x + 2.dp.toPx(), tl.y + 1.5.dp.toPx()),
                size = Size((sz.width - 4.dp.toPx()).coerceAtLeast(1f), (sz.height - 3.dp.toPx()).coerceAtLeast(1f)),
                style = Stroke(width = 0.7.dp.toPx())
            )
        }

        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = if (isDown) {
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.45f) })
            } else {
                null
            },
            modifier = Modifier
                .padding(top = 4.dp)
                .size(assetWidth, assetHeight)
                .graphicsLayer {
                    scaleX = if (mirror) -1f else 1f
                    alpha = if (isDown) 0.86f else 1f
                }
        )

        if (isLoading) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .width(assetWidth * 0.62f)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.20f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f + breathe * 0.35f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.82f))
                )
            }
        }

        if (overlayBadge != null) {
            overlayBadge()
        }
    }
}

/** Red circular X badge used on the Protection hero when an issue is found. */
@Composable
fun CalmFailureBadge(
    modifier: Modifier = Modifier,
    icon: ImageVector = Lucide.X
) {
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Color(0xFFD9533C))
            .border(2.dp, Color.White.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp)
        )
    }
}

/** Calm empty / failure state card with icon, message, hint and a single clear action. */
@Composable
fun CalmEmptyCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    tone: CalmTone = calm().orange,
    iconTint: CalmTone = tone
) {
    val p = calm()
    CalmCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CalmIconBox(
                icon = icon,
                tone = iconTint,
                size = 52.dp,
                corner = 18.dp,
                iconSize = 24.dp
            )
            Text(
                text = title,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = p.muted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            CalmSoftButton(
                text = actionLabel,
                tone = tone,
                onClick = onAction,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            )
        }
    }
}
