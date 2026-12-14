package com.lifetrack.app.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifetrack.app.R
import com.lifetrack.app.data.AppSettings
import com.lifetrack.app.ui.components.LocalUiPreferences
import com.lifetrack.app.ui.components.UiPreferences

// ---------------------------------------------------------------------------
// LifeTrack — Spatial Liquid Glass palette (Figma v3 redesign):
// OLED Dark Liquid Glass (primary) & Porcelain Light Glass (secondary).
// ---------------------------------------------------------------------------

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B8A5B), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDEF7EC), onPrimaryContainer = Color(0xFF064E35),
    secondary = Color(0xFF0B8A5B), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6F5E8), onSecondaryContainer = Color(0xFF064E35),
    tertiary = Color(0xFFC97A10), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7), onTertiaryContainer = Color(0xFF784204),
    background = Color(0xFFEEF2F7), onBackground = Color(0xFF0F141B),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF0F141B),
    surfaceVariant = Color(0xFFE4EAF2), onSurfaceVariant = Color(0xFF526072),
    surfaceDim = Color(0xFFD9E1EC),
    surfaceBright = Color(0xFFF8FAFC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9FC),
    surfaceContainer = Color(0xFFEEF2F7),
    surfaceContainerHigh = Color(0xFFE5EBF3),
    surfaceContainerHighest = Color(0xFFDCE4EF),
    outline = Color(0xFF8290A3),
    outlineVariant = Color(0xFFD2DCE8),
    inverseSurface = Color(0xFF141821), inverseOnSurface = Color(0xFFF5F7FA), inversePrimary = Color(0xFF24E59C),
    error = Color(0xFFDC2626), errorContainer = Color(0xFFFEE2E2), onError = Color(0xFFFFFFFF), onErrorContainer = Color(0xFF991B1B)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF24E59C), onPrimary = Color(0xFF041F15),
    primaryContainer = Color(0xFF0D3D2D), onPrimaryContainer = Color(0xFFB5FFE0),
    secondary = Color(0xFF24E59C), onSecondary = Color(0xFF041F15),
    secondaryContainer = Color(0xFF10382B), onSecondaryContainer = Color(0xFFB5FFE0),
    tertiary = Color(0xFFFFB547), onTertiary = Color(0xFF261702),
    tertiaryContainer = Color(0xFF33240D), onTertiaryContainer = Color(0xFFFFE0A6),
    background = Color(0xFF06080B), onBackground = Color(0xFFF5F7FA),
    surface = Color(0xFF11151D), onSurface = Color(0xFFF5F7FA),
    surfaceVariant = Color(0xFF181D27), onSurfaceVariant = Color(0xFF96A0B0),
    surfaceDim = Color(0xFF06080B),
    surfaceBright = Color(0xFF222836),
    surfaceContainerLowest = Color(0xFF090C11),
    surfaceContainerLow = Color(0xFF0E1219),
    surfaceContainer = Color(0xFF141822),
    surfaceContainerHigh = Color(0xFF1A202C),
    surfaceContainerHighest = Color(0xFF222938),
    outline = Color(0xFF5C6676),
    outlineVariant = Color(0xFF252D3B),
    inverseSurface = Color(0xFFF5F7FA), inverseOnSurface = Color(0xFF06080B), inversePrimary = Color(0xFF0B8A5B),
    error = Color(0xFFFF6B57), errorContainer = Color(0xFF3B1814), onError = Color(0xFF1A0705), onErrorContainer = Color(0xFFFFB8AE)
)

/** Liquid Glass & Spatial 3D semantic accents + frosted surface tokens. */
data class AlmanacColors(
    val terracotta: Color,
    val terracottaWash: Color,
    val rule: Color,
    val grid: Color,
    val faded: Color,
    val indigo: Color = Color(0xFF4F9BFF),
    val indigoWash: Color = Color(0xFF112442),
    val heroForest: Color = Color(0xFF0F241D),
    val isDark: Boolean = true,
    val emerald: Color = Color(0xFF24E59C),
    val sapphire: Color = Color(0xFF4F9BFF),
    val gold: Color = Color(0xFFFFB547),
    val amethyst: Color = Color(0xFFA370FF),
    val coral: Color = Color(0xFFFF6B57),
    val glassSurface: Color = Color(0x12FFFFFF),
    val glassSurfaceElevated: Color = Color(0x1CFFFFFF),
    val glassDock: Color = Color(0xEB12161F),
    val glassRimTop: Color = Color(0x3DFFFFFF),
    val glassRimBottom: Color = Color(0x0AFFFFFF)
)

private val LightAlmanac = AlmanacColors(
    terracotta = Color(0xFFDC2626), terracottaWash = Color(0xFFFEE2E2),
    rule = Color(0xFFD2DCE8), grid = Color(0xFFE2E8F0), faded = Color(0xFF7B8798),
    indigo = Color(0xFF2563EB), indigoWash = Color(0xFFDBEAFE), heroForest = Color(0xFF0B8A5B),
    isDark = false,
    emerald = Color(0xFF0B8A5B), sapphire = Color(0xFF2563EB), gold = Color(0xFFC97A10),
    amethyst = Color(0xFF7C3AED), coral = Color(0xFFDC2626),
    glassSurface = Color(0xD9FFFFFF),
    glassSurfaceElevated = Color(0xEBFFFFFF),
    glassDock = Color(0xEBFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassRimBottom = Color(0x99CBD5E1)
)
private val DarkAlmanac = AlmanacColors(
    terracotta = Color(0xFFFF6B57), terracottaWash = Color(0xFF2D1412),
    rule = Color(0xFF232B38), grid = Color(0xFF181E28), faded = Color(0xFF646F82),
    indigo = Color(0xFF4F9BFF), indigoWash = Color(0xFF111E36), heroForest = Color(0xFF0F201B),
    isDark = true,
    emerald = Color(0xFF24E59C), sapphire = Color(0xFF4F9BFF), gold = Color(0xFFFFB547),
    amethyst = Color(0xFFA370FF), coral = Color(0xFFFF6B57),
    glassSurface = Color(0x12FFFFFF),
    glassSurfaceElevated = Color(0x1AFFFFFF),
    glassDock = Color(0xEB12161F),
    glassRimTop = Color(0x3BFFFFFF),
    glassRimBottom = Color(0x08FFFFFF)
)

/** Defaults to the light Daybook accents so previews and plain-MaterialTheme test harnesses render. */
val LocalAlmanac = staticCompositionLocalOf { LightAlmanac }

@Composable
fun almanacColors(): AlmanacColors = LocalAlmanac.current

// ---------------------------------------------------------------------------
// Bundled variable fonts (res/font, OFL). minSdk 26 + Compose BOM 2025.05.01
// allow FontVariation.Settings; each weight is declared as its own instance.
// Newsreader ships upright only — the frames' italic sublines render upright.
// ---------------------------------------------------------------------------

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
object AlmanacFonts {
    private fun newsreader(weight: FontWeight) = Font(
        R.font.newsreader_variable, weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
    )
    private fun jakarta(weight: FontWeight) = Font(
        R.font.plusjakartasans_variable, weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
    )
    private fun jetbrains(weight: FontWeight) = Font(
        R.font.jetbrainsmono_variable, weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
    )

    val display: FontFamily = FontFamily(
        newsreader(FontWeight.Normal), newsreader(FontWeight.Medium),
        newsreader(FontWeight.SemiBold), newsreader(FontWeight.Bold)
    )
    val body: FontFamily = FontFamily(
        jakarta(FontWeight.Normal), jakarta(FontWeight.Medium),
        jakarta(FontWeight.SemiBold), jakarta(FontWeight.Bold)
    )
    val mono: FontFamily = FontFamily(
        jetbrains(FontWeight.Normal), jetbrains(FontWeight.Medium), jetbrains(FontWeight.SemiBold)
    )
}

/** Extra roles beyond the Material slots: label-caps running headers and mono numerals. */
object AlmanacType {
    /** Eyebrow / section headers. Strings keep their existing casing (no visual-only uppercasing). */
    val labelCaps = TextStyle(
        fontFamily = AlmanacFonts.body, fontWeight = FontWeight.Bold,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.9.sp
    )

    /** Big figures: day summary, streak wells, metric tiles. Tabular by design. */
    val monoMetric = TextStyle(
        fontFamily = AlmanacFonts.mono, fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    )

    /** Row numerals: counts, dates, quantities. */
    val monoData = TextStyle(
        fontFamily = AlmanacFonts.mono, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    )

    /** Decorative stamps and seals only — never functional copy. */
    val monoCaption = TextStyle(
        fontFamily = AlmanacFonts.mono, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
}

private val AlmanacTypography = Typography(
    displayLarge = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.9).sp),
    displayMedium = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    displaySmall = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = AlmanacFonts.display, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = (-0.1).sp),
    bodyMedium = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    bodySmall = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = AlmanacFonts.body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
)

/** Sunken parchment inputs: 1dp hairline border, ink focus rule, sage cursor ring. */
@Composable
fun almanacFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    cursorColor = MaterialTheme.colorScheme.secondary,
    focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Almanac Refined: soft modern radii — 8/12/16/18/20dp for elevated cards and pills. */
private val AlmanacShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun LifeTrackTheme(settings: AppSettings, content: @Composable () -> Unit) {
    // OLED Dark Liquid Glass is the flagship atmosphere; LIGHT switches to Porcelain Light Glass.
    val dark = when (settings.theme) { "LIGHT" -> false; "DARK" -> true; else -> true }
    val context = LocalContext.current
    val view = LocalView.current
    val baseColors = if (dark) DarkColors else LightColors
    // When Wallpaper colors are opted-in on Android 12+, harmonize primary accent only while
    // preserving the OLED obsidian / Porcelain pearl Liquid Glass surfaces so colors never clash.
    val colors = if (settings.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        val dyn = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        baseColors.copy(primary = dyn.primary, onPrimary = dyn.onPrimary)
    } else baseColors
    SideEffect {
        runCatching {
            val window = (view.context as? Activity)?.window ?: return@runCatching
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalUiPreferences provides UiPreferences(settings.hapticsEnabled, settings.animationsEnabled),
        LocalAlmanac provides if (dark) DarkAlmanac else LightAlmanac
    ) {
        MaterialTheme(colorScheme = colors, typography = AlmanacTypography, shapes = AlmanacShapes, content = content)
    }
}
