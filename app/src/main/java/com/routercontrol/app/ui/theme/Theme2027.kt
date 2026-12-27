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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.routercontrol.app.domain.model.AppThemeMode

// Calm Home Palette — warm sage + cream, soft and friendly
val CalmSage = Color(0xFF6BA292)
val CalmSageDeep = Color(0xFF4F8A78)
val CalmSageSoft = Color(0xFFE7F1EB)
val CalmOrange = Color(0xFFC97B3C)
val CalmBlue = Color(0xFF4F8FBF)
val CalmPurple = Color(0xFF8B6FC9)
val CalmSand = Color(0xFFA8854C)
val CalmDanger = Color(0xFFC2553D)

// Legacy accent tokens kept for screen compatibility — mapped to Calm Home tones
val BrandElectricBlue = Color(0xFF4F8A78)
val BrandCyanGlow = Color(0xFF6BA292)
val BrandDeepCobalt = Color(0xFF3F7D66)

val AuraEmeraldSafe = Color(0xFF3F8A6F)
val AuraAmberWarn = Color(0xFFC4842C)
val AuraCoralDanger = Color(0xFFC2553D)
val AuraVioletGaming = Color(0xFFC2673A)

// Calm Home surfaces
val CalmBgLight = Color(0xFFF3F1E8)
val CalmCardLight = Color(0xFFFFFFFF)
val CalmCardSoftLight = Color(0xFFFAF9F4)
val CalmTextLight = Color(0xFF2F3A35)
val CalmMutedLight = Color(0xFF7A8881)
val CalmFaintLight = Color(0xFF98A49E)
val CalmBorderLight = Color(0x142F3A35)

val CalmBgDark = Color(0xFF1A211D)
val CalmCardDark = Color(0xFF232C27)
val CalmCardSoftDark = Color(0xFF29332D)
val CalmTextDark = Color(0xFFF0EEE6)
val CalmMutedDark = Color(0xFF9AA8A0)
val CalmFaintDark = Color(0xFF7C8A82)
val CalmBorderDark = Color(0x12FFFFFF)

enum class AppAccentPreset(val hexArgb: Long, val labelEn: String, val labelAr: String) {
    SAGE(0xFF4F8A78L, "Sage", "أخضر هادئ"),
    OCEAN(0xFF256D9FL, "Ocean", "أزرق محيطي"),
    INDIGO(0xFF4C5BC0L, "Indigo", "نيلي"),
    VIOLET(0xFF7955B5L, "Violet", "بنفسجي"),
    TEAL(0xFF1F878AL, "Teal", "فيروزي"),
    CORAL(0xFFC45F47L, "Coral", "مرجاني"),
    EMERALD(0xFF2B8A61L, "Emerald", "زمردي"),
    AMBER(0xFFB87826L, "Amber", "كهرماني")
}

const val DEFAULT_ACCENT_SEED_ARGB: Long = 0xFF4F8A78L

@Immutable
data class CalmTone(
    val soft: Color,
    val text: Color,
    val border: Color
)

@Immutable
data class CalmPalette(
    val sage: Color,
    val sageDeep: Color,
    val sageSoft: Color,
    val sageText: Color,
    val sageBorder: Color,
    val orange: CalmTone,
    val blue: CalmTone,
    val purple: CalmTone,
    val sand: CalmTone,
    val danger: CalmTone,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val heroInner: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val card: Color,
    val cardSoft: Color,
    val bg: Color,
    val border: Color
) {
    val green: CalmTone
        get() = CalmTone(soft = sageSoft, text = sageText, border = sageBorder)
}

val CalmPaletteLight = CalmPalette(
    sage = Color(0xFF6BA292),
    sageDeep = Color(0xFF4F8A78),
    sageSoft = Color(0xFFE7F1EB),
    sageText = Color(0xFF3F7D66),
    sageBorder = Color(0x384F8A78),
    orange = CalmTone(Color(0xFFFCEADB), Color(0xFFB45309), Color(0x33B45309)),
    blue = CalmTone(Color(0xFFE3EDF7), Color(0xFF3B7BB8), Color(0x333B7BB8)),
    purple = CalmTone(Color(0xFFEEE8F8), Color(0xFF6D4BA8), Color(0x336D4BA8)),
    sand = CalmTone(Color(0xFFF1EBDD), Color(0xFF8A6D3B), Color(0x338A6D3B)),
    danger = CalmTone(Color(0xFFFBE7E3), Color(0xFFB4472F), Color(0x33B4472F)),
    heroStart = Color(0xFF6FA998),
    heroMid = Color(0xFF558F7C),
    heroEnd = Color(0xFF4A8371),
    heroInner = Color(0xFF4F8A78),
    text = CalmTextLight,
    muted = CalmMutedLight,
    faint = CalmFaintLight,
    card = CalmCardLight,
    cardSoft = CalmCardSoftLight,
    bg = CalmBgLight,
    border = CalmBorderLight
)

val CalmPaletteDark = CalmPalette(
    sage = Color(0xFF7FB39B),
    sageDeep = Color(0xFF5E9C84),
    sageSoft = Color(0xFF263A31),
    sageText = Color(0xFFA7D6C2),
    sageBorder = Color(0x477FB39B),
    orange = CalmTone(Color(0xFF3A2C1E), Color(0xFFF2B37C), Color(0x40F2B37C)),
    blue = CalmTone(Color(0xFF1F3140), Color(0xFF8FC1EA), Color(0x3D8FC1EA)),
    purple = CalmTone(Color(0xFF2F2942), Color(0xFFC5B1EE), Color(0x3DC5B1EE)),
    sand = CalmTone(Color(0xFF342F22), Color(0xFFD9C08F), Color(0x3DD9C08F)),
    danger = CalmTone(Color(0xFF3B2421), Color(0xFFF4A28F), Color(0x40F4A28F)),
    heroStart = Color(0xFF3F7262),
    heroMid = Color(0xFF315B4D),
    heroEnd = Color(0xFF2B5145),
    heroInner = Color(0xFF325D4F),
    text = CalmTextDark,
    muted = CalmMutedDark,
    faint = CalmFaintDark,
    card = CalmCardDark,
    cardSoft = CalmCardSoftDark,
    bg = CalmBgDark,
    border = CalmBorderDark
)

val LocalCalmPalette = staticCompositionLocalOf { CalmPaletteLight }

private fun buildCalmPaletteFromSeed(seedColor: Color, isDark: Boolean): CalmPalette {
    val seedArgb = seedColor.toArgb() or (0xFF shl 24)
    if (seedArgb.toLong() and 0xFFFFFFFFL == DEFAULT_ACCENT_SEED_ARGB) {
        return if (isDark) CalmPaletteDark else CalmPaletteLight
    }
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedArgb, hsl)
    val clampedSat = hsl[1].coerceIn(0.24f, 0.72f)
    val baseDeep = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat, if (isDark) 0.52f else 0.41f)))
    val baseMid = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.92f, if (isDark) 0.62f else 0.51f)))

    return if (isDark) {
        val bg = lerp(Color(0xFF15191C), baseDeep, 0.09f)
        val card = lerp(Color(0xFF1F2428), baseDeep, 0.11f)
        val cardSoft = lerp(Color(0xFF262D32), baseDeep, 0.12f)
        val soft = lerp(card, baseMid, 0.25f)
        val accentText = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.85f, 0.77f)))
        CalmPaletteDark.copy(
            sage = baseMid,
            sageDeep = baseDeep,
            sageSoft = soft,
            sageText = accentText,
            sageBorder = baseMid.copy(alpha = 0.30f),
            heroStart = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.90f, 0.36f))),
            heroMid = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.95f, 0.28f))),
            heroEnd = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat, 0.22f))),
            heroInner = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.92f, 0.29f))),
            bg = bg,
            card = card,
            cardSoft = cardSoft
        )
    } else {
        val bg = lerp(Color(0xFFF5F4F0), baseDeep, 0.055f)
        val cardSoft = lerp(Color(0xFFFAF9F7), baseDeep, 0.035f)
        val soft = lerp(Color.White, baseMid, 0.14f)
        val accentText = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat.coerceAtLeast(0.32f), 0.33f)))
        CalmPaletteLight.copy(
            sage = baseMid,
            sageDeep = baseDeep,
            sageSoft = soft,
            sageText = accentText,
            sageBorder = baseDeep.copy(alpha = 0.24f),
            heroStart = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.92f, 0.50f))),
            heroMid = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.95f, 0.41f))),
            heroEnd = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat, 0.34f))),
            heroInner = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.94f, 0.40f))),
            bg = bg,
            cardSoft = cardSoft
        )
    }
}

private val DefaultDarkColors = darkColorScheme(
    primary = Color(0xFF7FB39B),
    onPrimary = Color(0xFF10201A),
    primaryContainer = Color(0xFF263A31),
    onPrimaryContainer = Color(0xFFA7D6C2),
    secondary = Color(0xFF8FC3AD),
    onSecondary = Color(0xFF10201A),
    secondaryContainer = Color(0xFF263A31),
    onSecondaryContainer = Color(0xFFA7D6C2),
    tertiary = Color(0xFFF2B37C),
    onTertiary = Color(0xFF2E1B0A),
    tertiaryContainer = Color(0xFF3A2C1E),
    onTertiaryContainer = Color(0xFFF2B37C),
    error = Color(0xFFF4A28F),
    onError = Color(0xFF3B1210),
    background = CalmBgDark,
    onBackground = CalmTextDark,
    surface = CalmCardDark,
    onSurface = CalmTextDark,
    surfaceVariant = CalmCardSoftDark,
    onSurfaceVariant = CalmMutedDark,
    outline = Color(0xFF56635C),
    outlineVariant = CalmBorderDark
)

private val DefaultLightColors = lightColorScheme(
    primary = CalmSageDeep,
    onPrimary = Color.White,
    primaryContainer = CalmSageSoft,
    onPrimaryContainer = Color(0xFF2F5F4E),
    secondary = CalmSage,
    onSecondary = Color.White,
    secondaryContainer = CalmSageSoft,
    onSecondaryContainer = Color(0xFF3F7D66),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCEADB),
    onTertiaryContainer = Color(0xFF8A4A0C),
    error = CalmDanger,
    onError = Color.White,
    background = CalmBgLight,
    onBackground = CalmTextLight,
    surface = CalmCardLight,
    onSurface = CalmTextLight,
    surfaceVariant = CalmCardSoftLight,
    onSurfaceVariant = CalmMutedLight,
    outline = Color(0xFFA9B3AD),
    outlineVariant = CalmBorderLight
)

private val CalmShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

private val ExpressiveTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.ExtraBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun RouterControlTheme(
    themeMode: AppThemeMode,
    accentSeedArgb: Long = DEFAULT_ACCENT_SEED_ARGB,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val seedColor = remember(accentSeedArgb) { Color(accentSeedArgb.toInt() or (0xFF shl 24)) }
    val calmPalette = remember(accentSeedArgb, isDark) { buildCalmPaletteFromSeed(seedColor, isDark) }
    val colorScheme = remember(accentSeedArgb, isDark) {
        if ((accentSeedArgb and 0xFFFFFFFFL) == DEFAULT_ACCENT_SEED_ARGB) {
            if (isDark) DefaultDarkColors else DefaultLightColors
        } else {
            // Powered by MaterialKolor (Google Material Color Utilities HCT algorithm)
            val generated = dynamicColorScheme(
                seedColor = seedColor,
                isDark = isDark,
                isAmoled = false,
                style = PaletteStyle.TonalSpot
            )
            generated.copy(
                background = calmPalette.bg,
                surface = calmPalette.card,
                surfaceVariant = calmPalette.cardSoft,
                primary = calmPalette.sageDeep,
                primaryContainer = calmPalette.sageSoft,
                onPrimaryContainer = calmPalette.sageText,
                outlineVariant = calmPalette.border
            )
        }
    }

    CompositionLocalProvider(LocalCalmPalette provides calmPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ExpressiveTypography,
            shapes = CalmShapes,
            content = content
        )
    }
}
