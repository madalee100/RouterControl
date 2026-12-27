/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.domain.model.AppThemeMode

// Brand Palette derived directly from assets/brand/logo.png
val BrandElectricBlue = Color(0xFF0066FF)
val BrandCyanGlow = Color(0xFF18B8FF)
val BrandDeepCobalt = Color(0xFF0038D8)

// Adaptive Status Aura Colors (2027 Spatial Tactile Glass)
val AuraEmeraldSafe = Color(0xFF00E5B0)
val AuraAmberWarn = Color(0xFFF59E0B)
val AuraCoralDanger = Color(0xFFF43F5E)
val AuraVioletGaming = Color(0xFF8B5CF6)

// True OLED Obsidian Dark Surfaces
val ObsidianBg = Color(0xFF070B14)
val ObsidianSurface = Color(0xFF0E1525)
val ObsidianCard = Color(0xFF131C31)
val ObsidianBorder = Color(0x26FFFFFF)

// Warm Porcelain Light Surfaces
val PorcelainBg = Color(0xFFF4F7FC)
val PorcelainSurface = Color(0xFFFFFFFF)
val PorcelainCard = Color(0xFFFFFFFF)
val PorcelainBorder = Color(0x180038D8)

private val DarkColors = darkColorScheme(
    primary = BrandCyanGlow,
    onPrimary = Color(0xFF001A33),
    primaryContainer = Color(0xFF0A2A5E),
    onPrimaryContainer = Color(0xFFD6EAFF),
    secondary = AuraEmeraldSafe,
    onSecondary = Color(0xFF002117),
    secondaryContainer = Color(0xFF093228),
    onSecondaryContainer = Color(0xFFC2FFE9),
    tertiary = AuraVioletGaming,
    error = AuraCoralDanger,
    background = ObsidianBg,
    onBackground = Color(0xFFF1F5F9),
    surface = ObsidianSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0x3364748B),
    outlineVariant = ObsidianBorder
)

private val LightColors = lightColorScheme(
    primary = BrandElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = BrandDeepCobalt,
    secondary = Color(0xFF009B76),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2FAF0),
    onSecondaryContainer = Color(0xFF004D3B),
    tertiary = AuraVioletGaming,
    error = Color(0xFFE11D48),
    background = PorcelainBg,
    onBackground = Color(0xFF0F172A),
    surface = PorcelainSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEAF0FA),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0x400038D8),
    outlineVariant = PorcelainBorder
)

private val BentoShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val ExpressiveTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun RouterControlTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColors else LightColors,
        typography = ExpressiveTypography,
        shapes = BentoShapes,
        content = content
    )
}
