/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.SunMoon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.skydoves.colorpicker.compose.BrightnessSlider
import com.github.skydoves.colorpicker.compose.HsvColorPicker
import com.github.skydoves.colorpicker.compose.rememberColorPickerController
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.ui.theme.AppAccentPreset
import com.routercontrol.app.ui.theme.DEFAULT_ACCENT_SEED_ARGB
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreferencesBottomSheet(
    themeMode: AppThemeMode,
    accentSeedArgb: Long,
    isArabic: Boolean,
    hapticsEnabled: Boolean = true,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectAccentColor: (Long) -> Unit,
    onToggleHaptics: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val p = calm()
    val haptics = LocalCalmHaptics.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCustomPicker by remember { mutableStateOf(false) }
    val pickerController = rememberColorPickerController()
    var pickedColor by remember(accentSeedArgb) {
        mutableStateOf(Color(accentSeedArgb.toInt() or (0xFF shl 24)))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        AnimatedContent(
            targetState = showCustomPicker,
            label = "prefsPickerToggle"
        ) { pickingCustom ->
            if (pickingCustom) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header with Back button + Hex pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = { showCustomPicker = false },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(p.cardSoft)
                            ) {
                                Icon(
                                    imageVector = Lucide.ArrowLeft,
                                    contentDescription = stringResource(R.string.cancel),
                                    tint = p.text,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.prefs_custom_color),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.prefs_preview_banner),
                                    fontSize = 11.5.sp,
                                    color = p.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        CalmPill(
                            text = String.format(Locale.US, "#%06X", (pickedColor.toArgb() and 0xFFFFFF)),
                            tone = p.green,
                            ltrText = true
                        )
                    }

                    // Live swatch strip of the currently dragged color
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(pickedColor)
                            .border(1.dp, p.border, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.prefs_preview_banner),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.prefs_live_badge),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Compact Color Wheel + Brightness Slider
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(p.cardSoft)
                            .border(1.dp, p.border, RoundedCornerShape(20.dp))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HsvColorPicker(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            controller = pickerController,
                            initialColor = pickedColor,
                            onColorChanged = { envelope ->
                                if (envelope.fromUser) {
                                    pickedColor = envelope.color
                                }
                            }
                        )
                        BrightnessSlider(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(CircleShape),
                            controller = pickerController
                        )
                    }

                    // Always-visible confirm action row (no scrolling needed!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showCustomPicker = false },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                val argb = (pickedColor.toArgb().toLong() and 0xFFFFFFFFL) or 0xFF000000L
                                onSelectAccentColor(argb)
                                showCustomPicker = false
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Lucide.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.prefs_apply_color),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Sheet Header
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.Palette,
                            tone = p.green,
                            size = 42.dp,
                            corner = 14.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.prefs_title),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.prefs_subtitle),
                                fontSize = 11.5.sp,
                                color = p.muted
                            )
                        }
                    }

                    HorizontalDivider(color = p.border)

                    // 1. Theme Mode (Light / Dark / System)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.appearance),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val modes = listOf(
                                Triple(AppThemeMode.LIGHT, R.string.theme_light, Lucide.Sun),
                                Triple(AppThemeMode.DARK, R.string.theme_dark, Lucide.Moon),
                                Triple(AppThemeMode.SYSTEM, R.string.theme_system, Lucide.SunMoon)
                            )
                            modes.forEach { (mode, labelRes, icon) ->
                                val selected = themeMode == mode
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 66.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (selected) p.sageSoft else p.cardSoft)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) p.sageDeep else p.border,
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable { onSelectTheme(mode) }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) p.sageText else p.muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(labelRes),
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) p.sageText else p.text,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 2. Language (US English / Egyptian Arabic with crisp vector flags)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Lucide.Globe,
                                contentDescription = null,
                                tint = p.sageText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.language),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = p.text
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LanguageChoiceChip(
                                title = "English",
                                flag = { UsFlagBadge(modifier = Modifier.size(26.dp)) },
                                selected = !isArabic,
                                onClick = { onSelectLanguage("en") },
                                modifier = Modifier.weight(1f)
                            )
                            LanguageChoiceChip(
                                title = "العربية",
                                flag = { EgyptFlagBadge(modifier = Modifier.size(26.dp)) },
                                selected = isArabic,
                                onClick = { onSelectLanguage("ar") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 3. App Accent Color (MaterialKolor Presets + Custom Color Wheel)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Lucide.Palette,
                                    contentDescription = null,
                                    tint = p.sageText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.prefs_accent_color),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            CalmPill(
                                text = String.format(Locale.US, "#%06X", (accentSeedArgb.toInt() and 0xFFFFFF)),
                                tone = p.green,
                                ltrText = true
                            )
                        }

                        // Live Preview Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd)))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.prefs_preview_banner),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.prefs_live_badge),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Curated Color Swatches
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppAccentPreset.entries.forEach { preset ->
                                val isSelected = maskArgb(accentSeedArgb) == maskArgb(preset.hexArgb)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .width(60.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onSelectAccentColor(preset.hexArgb) }
                                        .padding(vertical = 4.dp, horizontal = 2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.hexArgb))
                                            .border(
                                                width = if (isSelected) 3.dp else 1.5.dp,
                                                color = if (isSelected) p.text else Color.White.copy(alpha = 0.6f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Lucide.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (isArabic) preset.labelAr else preset.labelEn,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isSelected) p.sageText else p.muted,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showCustomPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Lucide.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.prefs_custom_color),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (maskArgb(accentSeedArgb) != DEFAULT_ACCENT_SEED_ARGB) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.select()
                                        onSelectAccentColor(DEFAULT_ACCENT_SEED_ARGB)
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.prefs_reset_color),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = p.border)

                    // 4. Tactile Vibration / Haptic Feedback toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(p.cardSoft)
                            .border(1.dp, if (hapticsEnabled) p.green.border else p.border, RoundedCornerShape(18.dp))
                            .clickable {
                                val next = !hapticsEnabled
                                onToggleHaptics(next)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = Lucide.Smartphone,
                            tone = if (hapticsEnabled) p.green else p.sand,
                            size = 38.dp,
                            corner = 12.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.prefs_haptics_title),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(
                                text = stringResource(R.string.prefs_haptics_desc),
                                fontSize = 11.sp,
                                color = p.muted,
                                lineHeight = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        CalmSwitch(
                            checked = hapticsEnabled,
                            onCheckedChange = onToggleHaptics
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageChoiceChip(
    title: String,
    flag: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) p.sageSoft else p.cardSoft)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) p.sageDeep else p.border,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            flag()
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (selected) p.sageText else p.text
        )
        if (selected) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Lucide.Check,
                contentDescription = null,
                tint = p.sageText,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun EgyptFlagBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.clip(CircleShape)) {
        val w = size.width
        val h = size.height
        val band = h / 3f
        // Red, White, Black horizontal stripes
        drawRect(color = Color(0xFFCE1126), topLeft = Offset.Zero, size = Size(w, band + 0.5f))
        drawRect(color = Color.White, topLeft = Offset(0f, band), size = Size(w, band + 0.5f))
        drawRect(color = Color(0xFF111111), topLeft = Offset(0f, band * 2f), size = Size(w, band + 0.5f))
        // Minimal golden Eagle of Saladin emblem
        val cx = w / 2f
        val cy = h / 2f
        drawRect(
            color = Color(0xFFC09300),
            topLeft = Offset(cx - w * 0.08f, cy - h * 0.09f),
            size = Size(w * 0.16f, h * 0.18f)
        )
        drawRect(
            color = Color(0xFFD4AF37),
            topLeft = Offset(cx - w * 0.13f, cy - h * 0.05f),
            size = Size(w * 0.26f, h * 0.07f)
        )
    }
}

@Composable
private fun UsFlagBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.clip(CircleShape)) {
        val w = size.width
        val h = size.height
        val stripeH = h / 13f
        // 13 alternating red/white stripes
        for (i in 0 until 13) {
            drawRect(
                color = if (i % 2 == 0) Color(0xFFB22234) else Color.White,
                topLeft = Offset(0f, i * stripeH),
                size = Size(w, stripeH + 0.6f)
            )
        }
        // Navy blue canton
        val cantonW = w * 0.46f
        val cantonH = stripeH * 7f
        drawRect(
            color = Color(0xFF3C3B6E),
            topLeft = Offset.Zero,
            size = Size(cantonW, cantonH)
        )
        // Tiny crisp white star dots inside canton
        val cols = 4
        val rows = 3
        val starR = (w * 0.025f).coerceAtLeast(1f)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val sx = cantonW * ((c + 0.85f) / (cols + 0.7f))
                val sy = cantonH * ((r + 0.8f) / (rows + 0.6f))
                drawCircle(color = Color.White, radius = starR, center = Offset(sx, sy))
            }
        }
    }
}

private fun maskArgb(value: Long): Long = value and 0xFFFFFFFFL
