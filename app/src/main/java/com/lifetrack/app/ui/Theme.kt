package com.lifetrack.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
// LifeTrack v2 — Almanac Refined palette (Figma redesign: Botanical Forest,
// Warm Alabaster, Emerald progress, Burnished Amber milestones, Slate Indigo
// study sessions) for Daybook (light) and Nocturnal Ledger (dark).
// ---------------------------------------------------------------------------

private val LightColors = lightColorScheme(
    // Botanical Forest: classy rich primary for hero cards, CTAs, and active pills.
    primary = Color(0xFF164E3B), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6F3ED), onPrimaryContainer = Color(0xFF0C3527),
    // Emerald: completion fills, progress bars, positive deltas.
    secondary = Color(0xFF0E8A5F), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5F0E4), onSecondaryContainer = Color(0xFF054B34),
    // Burnished Amber / Gold: streaks, milestones, achievements, caution.
    tertiary = Color(0xFFC97A16), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFDF3E3), onTertiaryContainer = Color(0xFF734204),
    background = Color(0xFFFAF8F4), onBackground = Color(0xFF171C19),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF171C19),
    surfaceVariant = Color(0xFFF3EFE7), onSurfaceVariant = Color(0xFF555D57),
    // Warm Alabaster & Linen container ladder.
    surfaceDim = Color(0xFFE5DFD5),
    surfaceBright = Color(0xFFFAF8F4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFBF8),
    surfaceContainer = Color(0xFFF6F2EA),
    surfaceContainerHigh = Color(0xFFF0EBE1),
    surfaceContainerHighest = Color(0xFFE9E3D7),
    outline = Color(0xFF848C85),
    // Crisp warm hairline for elevated card/row/dialog borders.
    outlineVariant = Color(0xFFE6E0D6),
    inverseSurface = Color(0xFF1E2421), inverseOnSurface = Color(0xFFF5F3EE), inversePrimary = Color(0xFF8BD8B8),
    // Terracotta-adjacent red is reserved for destructive actions only.
    error = Color(0xFFBA1A1A), errorContainer = Color(0xFFFFDAD6), onError = Color(0xFFFFFFFF), onErrorContainer = Color(0xFF93000A)
)
private val DarkColors = darkColorScheme(
    // Luminous Botanical Mint on Deep Obsidian.
    primary = Color(0xFF52C99A), onPrimary = Color(0xFF08291D),
    primaryContainer = Color(0xFF1B3B2E), onPrimaryContainer = Color(0xFFC8F2E0),
    // Luminous Emerald.
    secondary = Color(0xFF6CE0B3), onSecondary = Color(0xFF072B1D),
    secondaryContainer = Color(0xFF1E4234), onSecondaryContainer = Color(0xFFC2F0DD),
    // Luminous Gold.
    tertiary = Color(0xFFF0B85A), onTertiary = Color(0xFF2B1C06),
    tertiaryContainer = Color(0xFF382B17), onTertiaryContainer = Color(0xFFFCE0AD),
    background = Color(0xFF111413), onBackground = Color(0xFFF1F3F0),
    surface = Color(0xFF1A1E1C), onSurface = Color(0xFFF1F3F0),
    surfaceVariant = Color(0xFF222724), onSurfaceVariant = Color(0xFFA7B0AA),
    surfaceDim = Color(0xFF111413),
    surfaceBright = Color(0xFF333B36),
    surfaceContainerLowest = Color(0xFF141816),
    surfaceContainerLow = Color(0xFF1A1E1C),
    surfaceContainer = Color(0xFF202522),
    surfaceContainerHigh = Color(0xFF262C29),
    surfaceContainerHighest = Color(0xFF2C332F),
    outline = Color(0xFF737C76),
    outlineVariant = Color(0xFF2E3531),
    inverseSurface = Color(0xFFF1F3F0), inverseOnSurface = Color(0xFF111413), inversePrimary = Color(0xFF164E3B),
    error = Color(0xFFFFA387), errorContainer = Color(0xFF4A2C22), onError = Color(0xFF111413), onErrorContainer = Color(0xFFFFA387)
)

/** Accents the M3 scheme cannot carry (missed terracotta, slate indigo sessions/goals,
 *  notebook rules, decorative faded ink). */
data class AlmanacColors(
    val terracotta: Color,
    val terracottaWash: Color,
    val rule: Color,
    val grid: Color,
    val faded: Color,
    val indigo: Color = Color(0xFF3B5B8C),
    val indigoWash: Color = Color(0xFFEDF2F9),
    val heroForest: Color = Color(0xFF164E3B)
)

private val LightAlmanac = AlmanacColors(
    terracotta = Color(0xFFC2410C), terracottaWash = Color(0xFFFCECE8),
    rule = Color(0xFFE6E0D6), grid = Color(0xFFEEE8DE), faded = Color(0xFF848C85),
    indigo = Color(0xFF3B5B8C), indigoWash = Color(0xFFEDF2F9), heroForest = Color(0xFF164E3B)
)
private val DarkAlmanac = AlmanacColors(
    terracotta = Color(0xFFF08C6A), terracottaWash = Color(0xFF3B221B),
    rule = Color(0xFF2E3531), grid = Color(0xFF232926), faded = Color(0xFF737C76),
    indigo = Color(0xFF8CB0E8), indigoWash = Color(0xFF1E2B40), heroForest = Color(0xFF163B2D)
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
    val dark = when (settings.theme) { "DARK" -> true; "LIGHT" -> false; else -> isSystemInDarkTheme() }
    val context = LocalContext.current
    val colors = if (settings.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) DarkColors else LightColors
    CompositionLocalProvider(
        LocalUiPreferences provides UiPreferences(settings.hapticsEnabled, settings.animationsEnabled),
        LocalAlmanac provides if (dark) DarkAlmanac else LightAlmanac
    ) {
        MaterialTheme(colorScheme = colors, typography = AlmanacTypography, shapes = AlmanacShapes, content = content)
    }
}
