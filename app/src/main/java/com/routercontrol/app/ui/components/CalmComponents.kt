/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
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
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.routercontrol.app.R
import com.routercontrol.app.ui.theme.CalmPalette
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette

/** Soft rounded Calm Home card with gentle border & shadow. */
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
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = background,
        tonalElevation = 0.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/** Rounded tinted icon container (soft background + colored icon). */
@Composable
fun CalmIconBox(
    icon: ImageVector,
    tone: CalmTone,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    corner: Dp = 14.dp,
    iconSize: Dp = 20.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(tone.soft),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tone.text,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** Small non-interactive status pill. */
@Composable
fun CalmPill(
    text: String,
    tone: CalmTone,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(tone.soft)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tone.text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Interactive soft pill button (minimum 48dp touch target). */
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
    val alpha = if (enabled) 1f else 0.5f
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(tone.soft.copy(alpha = tone.soft.alpha * alpha))
            .border(1.dp, tone.border.copy(alpha = tone.border.alpha * alpha), shape)
            .clickable(enabled = enabled, onClick = onClick)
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
                    tint = tone.text.copy(alpha = alpha),
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tone.text.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Interactive pill chip used for filters and selectable options (minimum 48dp touch target). */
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
    val bg = if (selected) tone.soft else p.card
    val fg = if (selected) tone.text else p.muted
    val border = if (selected) tone.border else p.border
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Rounded sage progress bar. */
@Composable
fun CalmProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 9.dp
) {
    val p = LocalCalmPalette.current
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(p.cardSoft)
            .border(1.dp, p.border, CircleShape)
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(p.sage, p.sageDeep)))
            )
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

/** Circular health/score ring in Calm Home style. */
@Composable
fun CalmScoreRing(
    score: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    ringColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.25f),
    numberColor: Color = Color.White,
    labelColor: Color = Color.White.copy(alpha = 0.86f),
    strokeWidth: Dp = 5.dp,
    numberSize: Int = 19,
    labelSize: Int = 8
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = spring(stiffness = 180f),
        label = "calm_ring"
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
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
                fontSize = numberSize.sp,
                fontWeight = FontWeight.Black,
                color = numberColor,
                lineHeight = (numberSize + 1).sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    fontSize = labelSize.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Compact icon button with a full 48dp touch target and a 38dp visual circle. */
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
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(39.dp)
                .clip(CircleShape)
                .background(p.card)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (badgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 7.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE08B4C))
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
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(39.dp)
                .clip(CircleShape)
                .background(p.card)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.sageText,
                style = TextStyle(textDirection = TextDirection.Ltr)
            )
        }
    }
}

/** Fixed Calm Home header used across all tabs & sub-screens. */
@Composable
fun CalmTopBar(
    hi: String,
    title: String,
    subtitle: String,
    showBack: Boolean,
    onBack: () -> Unit,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    isArabic: Boolean,
    onToggleLanguage: () -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean,
    hasNotificationDot: Boolean,
    onNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCalmPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBack) {
            CalmIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.calm_cd_back),
                onClick = onBack,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hi,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                fontSize = 22.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Black,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(p.sage)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconButton(
                icon = Icons.Rounded.Notifications,
                contentDescription = stringResource(R.string.calm_cd_notifications),
                onClick = onNotifications,
                badgeDot = hasNotificationDot
            )
            CalmIconButton(
                icon = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = stringResource(
                    if (isDark) R.string.calm_cd_switch_light else R.string.calm_cd_switch_dark
                ),
                onClick = onToggleTheme
            )
            CalmLangButton(
                label = if (isArabic) stringResource(R.string.calm_lang_en) else stringResource(R.string.calm_lang_ar),
                contentDescription = stringResource(R.string.calm_cd_switch_language),
                onClick = onToggleLanguage
            )
            CalmIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.calm_cd_refresh),
                onClick = onRefresh,
                loading = isRefreshing
            )
        }
    }
}

/** Small decorative soft gradient background card helper (Calm hero card). */
@Composable
fun CalmHeroContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalCalmPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd)))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.09f),
                radius = size.width * 0.24f,
                center = Offset(size.width * 0.06f, size.height * 0.02f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = size.width * 0.15f,
                center = Offset(size.width * 0.68f, size.height * 0.98f)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(17.dp),
            content = content
        )
    }
}

/** Helper to expose the current palette as `val p = calm()`. */
@Composable
fun calm(): CalmPalette = LocalCalmPalette.current

/** Helper to keep pressed/disabled states readable. */
@Composable
fun Modifier.calmAlpha(enabled: Boolean): Modifier = this.alpha(if (enabled) 1f else 0.55f)
