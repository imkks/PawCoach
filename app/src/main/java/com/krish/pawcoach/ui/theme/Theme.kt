package com.krish.pawcoach.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * PawCoach brand tokens.
 *
 * Warm, calm, expert: deep teal carries trust, amber is the "go / reward"
 * colour, cream keeps long training sessions easy on the eyes. Tokens are
 * plain [Color]s so they work in both light and dark mode; screens should
 * prefer MaterialTheme.colorScheme for surfaces/text and reach for these
 * only for brand moments (heroes, badges, illustration, category tints).
 */
object PawColors {
    // Core brand
    val Teal = Color(0xFF1B5E5A)
    val TealDeep = Color(0xFF123F3C)
    val TealDark = TealDeep
    val TealBright = Color(0xFF2A7F78)
    val TealSoft = Color(0xFFD9ECE8)
    val Mint = Color(0xFFDFF2EC)
    val Amber = Color(0xFFF59E0B)
    val AmberBright = Color(0xFFFBBF24)
    val AmberDeep = Color(0xFFB45309)
    val AmberSoft = Color(0xFFFDEBD2)
    val Peach = Color(0xFFFDE8D7)
    val Cream = Color(0xFFFCF9F4)
    val CreamDeep = Color(0xFFF5EFE4)
    val Sand = Color(0xFFF1E7D7)
    val Ink = Color(0xFF1C2422)
    val InkSoft = Color(0xFF4A5754)
    val Sage = Color(0xFF8FAE9B)
    val SageSoft = Color(0xFFE3EDE4)
    val Coral = Color(0xFFF0765C)
    val CoralSoft = Color(0xFFFDE3DC)
    val Sky = Color(0xFF7FB3C8)
    val SkySoft = Color(0xFFE1EEF4)
    val Lavender = Color(0xFFA79BC8)
    val LavenderSoft = Color(0xFFECE8F6)
    val Rose = Color(0xFFE58AA5)
    val RoseSoft = Color(0xFFFBE7EE)
    val Success = Color(0xFF2E7D5B)
    val Error = Color(0xFFB3261E)

    // Dark-mode companions (same hues, lifted for contrast on dark surfaces)
    val TealOnDark = Color(0xFF7FC8BC)
    val AmberOnDark = Color(0xFFFBBF24)
    val CreamOnDark = Color(0xFFF3EDE2)
    val SurfaceDark = Color(0xFF14201E)
    val SurfaceDarkRaised = Color(0xFF1D2C29)

    /**
     * Soft per-category background tints, cycled by index. Pair with [Ink]
     * text in light mode; in dark mode use them at low alpha over the
     * surface, or use [categoryAccents] for the foreground instead.
     */
    val categoryTints: List<Color> = listOf(
        Mint, AmberSoft, SkySoft, LavenderSoft, RoseSoft, SageSoft, Peach, CoralSoft
    )

    /** Saturated companions to [categoryTints] (same order) for icons/text. */
    val categoryAccents: List<Color> = listOf(
        Teal, AmberDeep, Color(0xFF3E7C99), Color(0xFF6E5FA3),
        Color(0xFFB04E71), Color(0xFF4E7A5E), Color(0xFFC26A2D), Color(0xFFC24E38)
    )

    fun tintFor(index: Int): Color = categoryTints[index.mod(categoryTints.size)]
    fun accentFor(index: Int): Color = categoryAccents[index.mod(categoryAccents.size)]

    /** Deep-teal hero gradient (Today session card, paywall, programme hero). */
    val heroGradient: Brush
        get() = Brush.linearGradient(listOf(TealBright, Teal, TealDeep))

    /** Amber reward gradient (primary CTA on teal, celebration, premium). */
    val amberGradient: Brush
        get() = Brush.linearGradient(listOf(AmberBright, Amber, Color(0xFFEA8A04)))

    /** Teal CTA gradient for primary actions on cream. */
    val tealGradient: Brush
        get() = Brush.linearGradient(listOf(TealBright, Teal, Color(0xFF17514D)))

    /** Warm sunrise wash for onboarding / empty-state backdrops. */
    val sunriseGradient: Brush
        get() = Brush.verticalGradient(listOf(Mint, Cream, Peach))
}

private val PawLightScheme = lightColorScheme(
    primary = PawColors.Teal,
    onPrimary = Color.White,
    primaryContainer = PawColors.TealSoft,
    onPrimaryContainer = PawColors.TealDeep,
    inversePrimary = PawColors.TealOnDark,
    secondary = PawColors.AmberDeep,
    onSecondary = Color.White,
    secondaryContainer = PawColors.AmberSoft,
    onSecondaryContainer = Color(0xFF5C3203),
    tertiary = Color(0xFF4E7A5E),
    onTertiary = Color.White,
    tertiaryContainer = PawColors.SageSoft,
    onTertiaryContainer = Color(0xFF24402F),
    background = PawColors.Cream,
    onBackground = PawColors.Ink,
    surface = Color(0xFFFFFDF9),
    onSurface = PawColors.Ink,
    surfaceVariant = PawColors.CreamDeep,
    onSurfaceVariant = PawColors.InkSoft,
    surfaceTint = PawColors.Teal,
    inverseSurface = PawColors.Ink,
    inverseOnSurface = PawColors.Cream,
    error = PawColors.Error,
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFFC9C2B4),
    outlineVariant = Color(0xFFE6DFD2),
    scrim = Color(0xFF0E1514),
    surfaceBright = Color(0xFFFFFDF9),
    surfaceDim = Color(0xFFF0E9DB),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF6EC),
    surfaceContainer = Color(0xFFF7F0E2),
    surfaceContainerHigh = Color(0xFFF2E9D8),
    surfaceContainerHighest = Color(0xFFECE1CE)
)

private val PawDarkScheme = darkColorScheme(
    primary = PawColors.TealOnDark,
    onPrimary = Color(0xFF07302B),
    primaryContainer = Color(0xFF1E4A45),
    onPrimaryContainer = Color(0xFFC9EDE4),
    inversePrimary = PawColors.Teal,
    secondary = PawColors.AmberOnDark,
    onSecondary = Color(0xFF3A2403),
    secondaryContainer = Color(0xFF5C3D08),
    onSecondaryContainer = PawColors.AmberSoft,
    tertiary = Color(0xFFA9CBB2),
    onTertiary = Color(0xFF1E3527),
    tertiaryContainer = Color(0xFF2E4A38),
    onTertiaryContainer = PawColors.SageSoft,
    background = Color(0xFF0F1917),
    onBackground = PawColors.CreamOnDark,
    surface = PawColors.SurfaceDark,
    onSurface = PawColors.CreamOnDark,
    surfaceVariant = Color(0xFF24332F),
    onSurfaceVariant = Color(0xFFB9C4BE),
    surfaceTint = PawColors.TealOnDark,
    inverseSurface = PawColors.CreamOnDark,
    inverseOnSurface = PawColors.Ink,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF5A6B64),
    outlineVariant = Color(0xFF33413C),
    scrim = Color.Black,
    surfaceBright = Color(0xFF2A3B36),
    surfaceDim = Color(0xFF0F1917),
    surfaceContainerLowest = Color(0xFF0A1210),
    surfaceContainerLow = Color(0xFF16221F),
    surfaceContainer = PawColors.SurfaceDarkRaised,
    surfaceContainerHigh = Color(0xFF243631),
    surfaceContainerHighest = Color(0xFF2D423C)
)

/**
 * Large, friendly type scale. Body text never drops below 16sp — owners read
 * this one-handed, outdoors, mid-walk. Headlines are tight and heavy for the
 * premium editorial feel of the Stitch direction.
 */
private val PawTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.8).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.4).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 17.sp, lineHeight = 25.sp, letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 16.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.8.sp
    )
)

/** Soft, generous corners everywhere — nothing in PawCoach is sharp. */
private val PawShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PawTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (dark) PawDarkScheme else PawLightScheme,
        typography = PawTypography,
        shapes = PawShapes,
        content = content
    )
}
