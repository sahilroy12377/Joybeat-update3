package com.joybeat.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.joybeat.app.AudioLogDb
import com.joybeat.app.ThemeMode

@Immutable
data class DeviceAccent(
    val primary: Color,
    val glow: Color,
    val softBg: Color,
    val onPrimary: Color,
    val label: String
)

/**
 * Single source of truth for per-device accent colors across under-image glows,
 * status badges, borders, Done buttons, logs, and 24-hour stacked charts:
 * - Makpower: Sky-Blue / Cyan
 * - OnePlus Buds Pro 3 (and Nord Buds 3r alias): Green
 * - Zebronics Zeb-Thunder: Teal / Mint
 */
fun deviceAccentFor(deviceKey: String, isDark: Boolean): DeviceAccent {
    return when (deviceKey) {
        AudioLogDb.KEY_MAKPOWER -> if (isDark) {
            DeviceAccent(
                primary = Color(0xFF38BDF8),
                glow = Color(0xFF0EA5E9),
                softBg = Color(0xFF0C2A3B),
                onPrimary = Color(0xFF04141F),
                label = "Makpower"
            )
        } else {
            DeviceAccent(
                primary = Color(0xFF0284C7),
                glow = Color(0xFF38BDF8),
                softBg = Color(0xFFE0F2FE),
                onPrimary = Color.White,
                label = "Makpower"
            )
        }

        AudioLogDb.KEY_NORD_BUDS -> if (isDark) {
            DeviceAccent(
                primary = Color(0xFF4ADE80),
                glow = Color(0xFF22C55E),
                softBg = Color(0xFF0B2D1A),
                onPrimary = Color(0xFF051A0D),
                label = "OnePlus Buds Pro 3"
            )
        } else {
            DeviceAccent(
                primary = Color(0xFF16A34A),
                glow = Color(0xFF4ADE80),
                softBg = Color(0xFFDCFCE7),
                onPrimary = Color.White,
                label = "OnePlus Buds Pro 3"
            )
        }

        AudioLogDb.KEY_ZEB_THUNDER -> if (isDark) {
            DeviceAccent(
                primary = Color(0xFF2DD4BF),
                glow = Color(0xFF14B8A6),
                softBg = Color(0xFF0C2E2B),
                onPrimary = Color(0xFF041E1C),
                label = "Zebronics Zeb-Thunder"
            )
        } else {
            DeviceAccent(
                primary = Color(0xFF0D9488),
                glow = Color(0xFF2DD4BF),
                softBg = Color(0xFFCCFBF1),
                onPrimary = Color.White,
                label = "Zebronics Zeb-Thunder"
            )
        }

        else -> if (isDark) {
            DeviceAccent(
                primary = Color.White,
                glow = Color(0xFFE4E4E7),
                softBg = Color(0xFF1A1A1F),
                onPrimary = Color.Black,
                label = "Unknown"
            )
        } else {
            DeviceAccent(
                primary = Color.Black,
                glow = Color(0xFF52525B),
                softBg = Color(0xFFF2F2F5),
                onPrimary = Color.White,
                label = "Unknown"
            )
        }
    }
}

@Immutable
data class JoybeatColors(
    val canvas: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val sunGold: Color,
    val nightIndigo: Color,
    val isDarkSurface: Boolean
)

val LocalJoybeatColors = staticCompositionLocalOf {
    JoybeatColors(
        canvas = Color(0xFFF3F6F8),
        surface = Color(0xFFFFFFFF),
        surfaceAlt = Color(0xFFEDF2F5),
        border = Color(0xFFDDE5EC),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        textMuted = Color(0xFF64748B),
        accent = Color(0xFF0D9488),
        accentSoft = Color(0xFFCCFBF1),
        warning = Color(0xFFB45309),
        warningSoft = Color(0xFFFEF3C7),
        danger = Color(0xFFB91C1C),
        dangerSoft = Color(0xFFFEE2E2),
        sunGold = Color(0xFFD97706),
        nightIndigo = Color(0xFF334155),
        isDarkSurface = false
    )
}

private val DayPalette = JoybeatColors(
    canvas = Color(0xFFF3F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEDF2F5),
    border = Color(0xFFDDE5EC),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF0D9488),
    accentSoft = Color(0xFFCCFBF1),
    warning = Color(0xFFB45309),
    warningSoft = Color(0xFFFEF3C7),
    danger = Color(0xFF0F172A),
    dangerSoft = Color(0xFFF1F5F9),
    sunGold = Color(0xFFD97706),
    nightIndigo = Color(0xFF475569),
    isDarkSurface = false
)

private val NightPalette = JoybeatColors(
    canvas = Color(0xFF0F172A),
    surface = Color(0xFF172136),
    surfaceAlt = Color(0xFF1F2B44),
    border = Color(0xFF2B3A57),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    accent = Color(0xFF2DD4BF),
    accentSoft = Color(0xFF0C2E2B),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF3B2A10),
    danger = Color(0xFFF8FAFC),
    dangerSoft = Color(0xFF1E293B),
    sunGold = Color(0xFFF59E0B),
    nightIndigo = Color(0xFF818CF8),
    isDarkSurface = true
)

private val DarkPalette = JoybeatColors(
    canvas = Color(0xFF05070A),
    surface = Color(0xFF0E1218),
    surfaceAlt = Color(0xFF161B24),
    border = Color(0xFF232A36),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF8B95A5),
    accent = Color(0xFF2DD4BF),
    accentSoft = Color(0xFF0C2E2B),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF2F230D),
    danger = Color(0xFFF8FAFC),
    dangerSoft = Color(0xFF1A1A1F),
    sunGold = Color(0xFFF59E0B),
    nightIndigo = Color(0xFF94A3B8),
    isDarkSurface = true
)

private val JoybeatFontFamily = FontFamily.SansSerif

private val JoybeatTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JoybeatFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun JoybeatTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val palette = when (themeMode) {
        ThemeMode.DAY -> DayPalette
        ThemeMode.NIGHT -> NightPalette
        ThemeMode.DARK -> DarkPalette
    }

    val colorScheme: ColorScheme = if (palette.isDarkSurface) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF042F2E),
            secondary = palette.textSecondary,
            background = palette.canvas,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            secondary = palette.textSecondary,
            background = palette.canvas,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalJoybeatColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JoybeatTypography,
            content = content
        )
    }
}
