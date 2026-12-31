/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AppThemeMode

/** Unified Arabic + Latin font family bundled locally (zero network dependency). */
val IbmPlexArabicFontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.ExtraBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Black)
)

// Calm Home Palette — warm sage + cream, soft and WCAG AA compliant
val CalmSage = Color(0xFF4F8A78)
val CalmSageDeep = Color(0xFF386F5E)
val CalmSageSoft = Color(0xFFE7F1EB)
val CalmOrange = Color(0xFFC06E2E)
val CalmBlue = Color(0xFF346FA6)
val CalmPurple = Color(0xFF6B50A8)
val CalmSand = Color(0xFF8C6E3B)
val CalmDanger = Color(0xFFA93E28)

// Legacy accent tokens kept for compatibility — mapped to Calm Home tones
val BrandElectricBlue = Color(0xFF386F5E)
val BrandCyanGlow = Color(0xFF4F8A78)
val BrandDeepCobalt = Color(0xFF295E4B)

val AuraEmeraldSafe = Color(0xFF2F7A5E)
val AuraAmberWarn = Color(0xFF9A4306)
val AuraCoralDanger = Color(0xFFA93E28)
val AuraVioletGaming = Color(0xFF9A5226)

// Calm Home surfaces — tuned for >= 4.5:1 text contrast
val CalmBgLight = Color(0xFFF3F1E8)
val CalmCardLight = Color(0xFFFFFFFF)
val CalmCardSoftLight = Color(0xFFFAF9F4)
val CalmTextLight = Color(0xFF232C28)
val CalmMutedLight = Color(0xFF52605A)
val CalmFaintLight = Color(0xFF63706A)
val CalmBorderLight = Color(0x18232C28)

val CalmBgDark = Color(0xFF181F1B)
val CalmCardDark = Color(0xFF222B26)
val CalmCardSoftDark = Color(0xFF28322C)
val CalmTextDark = Color(0xFFF0EEE6)
val CalmMutedDark = Color(0xFFA3B2A9)
val CalmFaintDark = Color(0xFF8C9B92)
val CalmBorderDark = Color(0x16FFFFFF)

enum class AppAccentPreset(val hexArgb: Long, val labelEn: String, val labelAr: String) {
    SAGE(0xFF386F5EL, "Sage", "أخضر هادئ"),
    OCEAN(0xFF256D9FL, "Ocean", "أزرق محيطي"),
    INDIGO(0xFF4C5BC0L, "Indigo", "نيلي"),
    VIOLET(0xFF7955B5L, "Violet", "بنفسجي"),
    TEAL(0xFF1F878AL, "Teal", "فيروزي"),
    CORAL(0xFFC45F47L, "Coral", "مرجاني"),
    EMERALD(0xFF2B8A61L, "Emerald", "زمردي"),
    AMBER(0xFFB87826L, "Amber", "كهرماني")
}

const val DEFAULT_ACCENT_SEED_ARGB: Long = 0xFF386F5EL
private const val LEGACY_DEFAULT_ACCENT_SEED_ARGB: Long = 0xFF4F8A78L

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
    val heroRingSafe: Color,
    val heroRingWarn: Color,
    val heroRingDanger: Color,
    val heroStatusOnline: Color,
    val heroStatusOffline: Color,
    val notificationDot: Color,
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
    sage = Color(0xFF4F8A78),
    sageDeep = Color(0xFF386F5E),
    sageSoft = Color(0xFFE7F1EB),
    sageText = Color(0xFF295E4B),
    sageBorder = Color(0x3D386F5E),
    orange = CalmTone(Color(0xFFFCEADB), Color(0xFF9A4306), Color(0x389A4306)),
    blue = CalmTone(Color(0xFFE3EDF7), Color(0xFF275F96), Color(0x38275F96)),
    purple = CalmTone(Color(0xFFEEE8F8), Color(0xFF56388A), Color(0x3856388A)),
    sand = CalmTone(Color(0xFFF1EBDD), Color(0xFF6B5328), Color(0x386B5328)),
    danger = CalmTone(Color(0xFFFBE7E3), Color(0xFF9A3722), Color(0x389A3722)),
    heroStart = Color(0xFF467E6D),
    heroMid = Color(0xFF386B5C),
    heroEnd = Color(0xFF2D594C),
    heroInner = Color(0xFF356456),
    heroRingSafe = Color(0xFFD8FDE9),
    heroRingWarn = Color(0xFFFFE5B4),
    heroRingDanger = Color(0xFFFFC5BC),
    heroStatusOnline = Color(0xFF9DF7C9),
    heroStatusOffline = Color(0xFFFFB4A6),
    notificationDot = Color(0xFFE07A3A),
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
    sageDeep = Color(0xFF4E8D76),
    sageSoft = Color(0xFF24382F),
    sageText = Color(0xFFADDACA),
    sageBorder = Color(0x4D7FB39B),
    orange = CalmTone(Color(0xFF3A2C1E), Color(0xFFF2B882), Color(0x42F2B882)),
    blue = CalmTone(Color(0xFF1F3140), Color(0xFF97C6EC), Color(0x4097C6EC)),
    purple = CalmTone(Color(0xFF2F2942), Color(0xFFCBB8F0), Color(0x40CBB8F0)),
    sand = CalmTone(Color(0xFF342F22), Color(0xFFDCC496), Color(0x40DCC496)),
    danger = CalmTone(Color(0xFF3B2421), Color(0xFFF5A996), Color(0x42F5A996)),
    heroStart = Color(0xFF376959),
    heroMid = Color(0xFF2B5447),
    heroEnd = Color(0xFF23453A),
    heroInner = Color(0xFF2B5246),
    heroRingSafe = Color(0xFFD8FDE9),
    heroRingWarn = Color(0xFFFFE5B4),
    heroRingDanger = Color(0xFFFFC5BC),
    heroStatusOnline = Color(0xFF9DF7C9),
    heroStatusOffline = Color(0xFFFFB4A6),
    notificationDot = Color(0xFFF29B5E),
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
    val seedLong = seedArgb.toLong() and 0xFFFFFFFFL
    if (seedLong == DEFAULT_ACCENT_SEED_ARGB || seedLong == LEGACY_DEFAULT_ACCENT_SEED_ARGB) {
        return if (isDark) CalmPaletteDark else CalmPaletteLight
    }
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedArgb, hsl)
    val clampedSat = hsl[1].coerceIn(0.24f, 0.72f)
    val baseDeep = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat, if (isDark) 0.46f else 0.34f)))
    val baseMid = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.92f, if (isDark) 0.62f else 0.44f)))

    return if (isDark) {
        val bg = lerp(Color(0xFF15191C), baseDeep, 0.09f)
        val card = lerp(Color(0xFF1F2428), baseDeep, 0.11f)
        val cardSoft = lerp(Color(0xFF262D32), baseDeep, 0.12f)
        val soft = lerp(card, baseMid, 0.25f)
        val accentText = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.85f, 0.78f)))
        CalmPaletteDark.copy(
            sage = baseMid,
            sageDeep = baseDeep,
            sageSoft = soft,
            sageText = accentText,
            sageBorder = baseMid.copy(alpha = 0.34f),
            heroStart = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.90f, 0.34f))),
            heroMid = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.95f, 0.26f))),
            heroEnd = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat, 0.20f))),
            heroInner = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.92f, 0.27f))),
            heroRingSafe = lerp(baseMid, Color.White, 0.78f),
            heroStatusOnline = lerp(baseMid, Color.White, 0.62f),
            bg = bg,
            card = card,
            cardSoft = cardSoft
        )
    } else {
        val bg = lerp(Color(0xFFF5F4F0), baseDeep, 0.055f)
        val cardSoft = lerp(Color(0xFFFAF9F7), baseDeep, 0.035f)
        val soft = lerp(Color.White, baseMid, 0.13f)
        val accentText = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat.coerceAtLeast(0.32f), 0.27f)))
        CalmPaletteLight.copy(
            sage = baseMid,
            sageDeep = baseDeep,
            sageSoft = soft,
            sageText = accentText,
            sageBorder = baseDeep.copy(alpha = 0.26f),
            heroStart = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.92f, 0.36f))),
            heroMid = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.95f, 0.30f))),
            heroEnd = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat, 0.24f))),
            heroInner = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], clampedSat * 0.94f, 0.29f))),
            heroRingSafe = lerp(baseMid, Color.White, 0.78f),
            heroStatusOnline = lerp(baseMid, Color.White, 0.62f),
            bg = bg,
            cardSoft = cardSoft
        )
    }
}

private val DefaultDarkColors = darkColorScheme(
    primary = Color(0xFF7FB39B),
    onPrimary = Color(0xFF10201A),
    primaryContainer = Color(0xFF24382F),
    onPrimaryContainer = Color(0xFFADDACA),
    secondary = Color(0xFF8FC3AD),
    onSecondary = Color(0xFF10201A),
    secondaryContainer = Color(0xFF24382F),
    onSecondaryContainer = Color(0xFFADDACA),
    tertiary = Color(0xFFF2B882),
    onTertiary = Color(0xFF2E1B0A),
    tertiaryContainer = Color(0xFF3A2C1E),
    onTertiaryContainer = Color(0xFFF2B882),
    error = Color(0xFFF5A996),
    onError = Color(0xFF3B1210),
    background = CalmBgDark,
    onBackground = CalmTextDark,
    surface = CalmCardDark,
    onSurface = CalmTextDark,
    surfaceVariant = CalmCardSoftDark,
    onSurfaceVariant = CalmMutedDark,
    outline = Color(0xFF5D6C64),
    outlineVariant = CalmBorderDark
)

private val DefaultLightColors = lightColorScheme(
    primary = CalmSageDeep,
    onPrimary = Color.White,
    primaryContainer = CalmSageSoft,
    onPrimaryContainer = Color(0xFF295E4B),
    secondary = CalmSage,
    onSecondary = Color.White,
    secondaryContainer = CalmSageSoft,
    onSecondaryContainer = Color(0xFF295E4B),
    tertiary = Color(0xFF9A4306),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCEADB),
    onTertiaryContainer = Color(0xFF7A3504),
    error = CalmDanger,
    onError = Color.White,
    background = CalmBgLight,
    onBackground = CalmTextLight,
    surface = CalmCardLight,
    onSurface = CalmTextLight,
    surfaceVariant = CalmCardSoftLight,
    onSurfaceVariant = CalmMutedLight,
    outline = Color(0xFF8B9891),
    outlineVariant = CalmBorderLight
)

private val CalmShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

private val ExpressiveTypography = Typography(
    headlineLarge = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 15.sp),
    labelSmall = TextStyle(fontFamily = IbmPlexArabicFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp)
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
        val seedLong = accentSeedArgb and 0xFFFFFFFFL
        if (seedLong == DEFAULT_ACCENT_SEED_ARGB || seedLong == LEGACY_DEFAULT_ACCENT_SEED_ARGB) {
            if (isDark) DefaultDarkColors else DefaultLightColors
        } else {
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
