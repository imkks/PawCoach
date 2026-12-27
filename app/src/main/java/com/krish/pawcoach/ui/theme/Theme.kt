package com.krish.pawcoach.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// PawCoach design tokens — cycle 2, unslop pass.
//
// Direction: offline dog training, a trainer in the owner's pocket for
// 5-10 minute sessions. Calm, exact, warm-handed; copy stays short enough
// that a trainer would actually read it.
// World: a trainer's field notebook and treat pouch, kitchen-floor
// morning light.
// Moments: the dog illustration/video hero and the training path progress.
// Signature: the lead line — one thin berry line that connects path and
// next step, ending in a small clip dot, used consistently and sparingly.
//
// Rules that follow from that (unslop skill, references/tokens.md):
//   * Surfaces are NEUTRAL. Each theme is a very-low-saturation tinted ramp
//     (warm for Clay/Biscuit, ink for Midnight); no surface reads orange,
//     brown or blue. The world shows in the accent and the moments only.
//   * Three text roles: ink (primary), inkSoft (secondary), quiet (muted).
//   * Hairline = primary text at 8% opacity, pre-blended over paper so it
//     stays visible on the always-dark deep surface too. Outline = 22%.
//   * One accent (signal) per theme, spent on progress, the clip dot and
//     stamps — not on chrome. Primary button is ink fill on light and
//     off-white (the ink role) on dark, with the accent as its clip dot.
//     Accent fills would pass contrast (5.4-7.9:1) but would spend the one
//     accent on every screen's biggest block; ink keeps chrome quiet.
//   * NO green, NO teal. Success is ink + a check, never a hue.
//   * Type: serif partner for headlines only, weights 400/500 in the type
//     scale (screens must not set 600 inline), no italic anywhere,
//     sentence case, tabular figures on sans styles.
//   * Motion: one easing, cubic-bezier(0.22, 1, 0.36, 1) — see PawMotion.
//   * Icons: 18dp, 1.5dp stroke, text-role colour — see PawIcons.
//
//   (a) BiscuitAndBerry — warm neutral ramp, berry accent from the treat
//                         pouch. THE DEFAULT (Krish's pick, 2026-12-26).
//   (b) ClayAndInk      — warm neutral ramp, clay accent from the lead.
//   (c) MidnightKennel  — ink ramp, brass accent. Dark-first by character,
//                         but PawTheme never overrides light/dark choice.
//
// HOW SETTINGS SWITCHES THEME (the whole API, unchanged):
//   PawThemeChoice.entries                       // the three choices
//   choice.displayName / choice.tagline          // row copy
//   PawThemeState.currentChoice                  // read current selection
//   PawThemeState.select(choice)                 // apply immediately
//   tokensFor(choice, dark)                      // preview swatches for a row
// Selection persists across restarts (see PawTheme below). If the app later
// stores the choice in UserState/DataStore instead, pass it explicitly:
//   PawTheme(theme = PawThemeChoice.fromStorageKey(user.themeKey), dark = dark)
// and persist `choice.storageKey`. An explicit `theme` always wins over the
// built-in persisted selection, so the two can never fight.
// ---------------------------------------------------------------------------

/** The three PawCoach themes. [storageKey] is the stable persisted value. */
enum class PawThemeChoice(
    val storageKey: String,
    val displayName: String,
    val tagline: String
) {
    BiscuitAndBerry("biscuit_berry", "Biscuit & Berry", "Berry from the treat pouch, on biscuit cream"),
    ClayAndInk("clay_ink", "Clay & Ink", "Clay accent on a warm neutral"),
    MidnightKennel("midnight_kennel", "Midnight Kennel", "Brass accent on ink");

    companion object {
        /** Default theme when nothing has been chosen yet. */
        val Default: PawThemeChoice = BiscuitAndBerry

        /** SharedPreferences / DataStore key for [storageKey]. */
        const val STORAGE_KEY: String = "paw_theme_choice"

        /** Parse a persisted [storageKey]; unknown/null falls back to [Default]. */
        fun fromStorageKey(key: String?): PawThemeChoice =
            entries.firstOrNull { it.storageKey == key } ?: Default
    }
}

/**
 * The full token set for one theme in one mode. Components and art read
 * [LocalPawTokens]; screens may too, but MaterialTheme.colorScheme already
 * carries the same values for the standard roles.
 *
 * [signal] is the single accent: progress, clip dot and stamps only.
 * [success] is deliberately ink — pair it with a check icon, not a hue.
 * Text roles: [ink] primary, [inkSoft] secondary, [quiet] muted.
 */
data class PawTokens(
    val choice: PawThemeChoice,
    val dark: Boolean,
    val paper: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val ink: Color,
    val inkSoft: Color,
    val signal: Color,
    val onSignal: Color,
    val signalBright: Color,
    val signalSoft: Color,
    val onSignalSoft: Color,
    val quiet: Color,
    val quietSoft: Color,
    val onQuietSoft: Color,
    val hairline: Color,
    val outline: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val errorSoft: Color,
    /** Always-dark surface (heroes, video, splash) in both modes. */
    val deepSurface: Color,
    val deepSurfaceRaised: Color,
    val onDeepSurface: Color,
    val radiusSmall: Dp,
    val radiusMedium: Dp,
    val radiusLarge: Dp
) {
    /** Primary button fill: ink on light, off-white (the ink role) on dark. */
    val primaryFill: Color get() = ink

    /** Label colour on [primaryFill]: paper in both modes. */
    val onPrimaryFill: Color get() = paper

    /**
     * Accent clip dot on [primaryFill]. The dark-mode signal is too light
     * for an off-white fill (brass is 2.0:1 there), so dark uses the
     * light-mode accent value; light uses [signalBright] on ink.
     */
    val accentOnPrimaryFill: Color
        get() = if (!dark) signalBright else when (choice) {
            PawThemeChoice.ClayAndInk -> Color(0xFFA84A28)
            PawThemeChoice.MidnightKennel -> Color(0xFF7E5A0D)
            PawThemeChoice.BiscuitAndBerry -> Color(0xFF9E2A52)
        }

    /**
     * Hero surface + its text/accent roles. Heroes must use these, never
     * a hardcoded light accent/soft pair: the old fixed Berry
     * (0xFF9E2A52) on a dark surface is 2.4:1 and fixed BerrySoft
     * (0xFFF7E8EE) under dark-mode ink is ~1:1. Token pairs, all themes,
     * both modes (WCAG contrast):
     *  - [heroAccent] on paper/surface: 5.2:1 or better.
     *  - [onHeroSurface] on [heroSurface]: 8.9:1 or better.
     *  - ink / inkSoft on [heroSurface]: 5.8:1 or better (headline + meta).
     * Accent text ON the hero surface uses [onHeroSurface], not
     * [heroAccent] (signal on signalSoft is only ~4.5:1).
     */
    val heroSurface: Color get() = signalSoft
    val onHeroSurface: Color get() = onSignalSoft
    val heroAccent: Color get() = signal

}

/**
 * Spacing rhythm: the 4dp grid. A 2dp nudge is allowed inside small
 * controls only.
 */
object PawSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    /** Screen side gutter. */
    val gutter: Dp = 20.dp
    /** Gap between sections on a screen. */
    val section: Dp = 32.dp
    /** Primary action height: full-width, thumb zone. */
    val actionHeight: Dp = 48.dp
}

/**
 * Motion: one easing curve for everything, no springs, no bounce.
 * Press/toggle 140ms, menus and selection colour 200ms, entrances and
 * progress 400ms, stagger 48ms for at most six items. Press scale 0.98.
 */
object PawMotion {
    val easing: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val PRESS_MS: Int = 140
    const val MENU_MS: Int = 200
    const val ENTRANCE_MS: Int = 400
    const val STAGGER_MS: Int = 48
    const val PRESS_SCALE: Float = 0.98f

    fun <T> press(): TweenSpec<T> = tween(durationMillis = PRESS_MS, easing = easing)
    fun <T> menu(): TweenSpec<T> = tween(durationMillis = MENU_MS, easing = easing)
    fun <T> entrance(): TweenSpec<T> = tween(durationMillis = ENTRANCE_MS, easing = easing)
}

/** Icons: one size, one stroke, text-role colour, fixed gap to the label. */
object PawIcons {
    val size: Dp = 18.dp
    val stroke: Dp = 1.5.dp
    val gap: Dp = 8.dp
}

/**
 * One radius system: controls 10dp, cards 16dp, sheets 20dp. Pills are not
 * a radius in this app — chips and badges use [control]. Circles stay for
 * avatars, dots and the clip dot only.
 */
object PawRadius {
    val control: Dp = 10.dp
    val card: Dp = 16.dp
    val sheet: Dp = 20.dp
}

/**
 * Sentence case for labels. An all-caps label ("PREMIUM") becomes
 * "Premium"; anything already mixed-case is returned untouched, so proper
 * names and codes survive. Screens should write sentence case directly —
 * this is the safety net for content strings that arrive shouted.
 */
fun String.toSentenceCase(): String {
    val letters = filter { it.isLetter() }
    if (letters.isEmpty() || letters.any { it.isLowerCase() }) return this
    return lowercase().replaceFirstChar { it.uppercaseChar() }
}

// ---------------------------------------------------------------------------
// The three token sets, light + dark each. Surfaces are the neutral ramps
// from unslop tokens.md (warm / ink), saturation kept very low; the accent
// and the moment colour (signalSoft, for stamps) carries the
// world. hairline = ink at 8% over paper, outline = ink at 22% over paper,
// pre-blended to solid hex. Radius: one system — controls 10,
// cards 16, sheets 20 (see PawRadius).
// ---------------------------------------------------------------------------

private fun clayTokens(dark: Boolean): PawTokens = if (!dark) PawTokens(
    choice = PawThemeChoice.ClayAndInk, dark = false,
    paper = Color(0xFFF7F4EE), surface = Color(0xFFFDFBF7),
    surfaceRaised = Color(0xFFFFFFFF), surfaceSunken = Color(0xFFF0EBE3),
    ink = Color(0xFF1F1B16), inkSoft = Color(0xFF5E554A),
    signal = Color(0xFFA84A28), onSignal = Color(0xFFFFF7EC),
    signalBright = Color(0xFFC96A3E),
    signalSoft = Color(0xFFF0E2D6), onSignalSoft = Color(0xFF5E2A14),
    quiet = Color(0xFF6F665A), quietSoft = Color(0xFFF0EBE3),
    onQuietSoft = Color(0xFF3A332B),
    hairline = Color(0xFFE6E3DD), outline = Color(0xFFC7C4BE),
    success = Color(0xFF1F1B16),
    warning = Color(0xFF8A5A10),
    error = Color(0xFF96221C), errorSoft = Color(0xFFF3E0DA),
    deepSurface = Color(0xFF1C1917), deepSurfaceRaised = Color(0xFF26221F),
    onDeepSurface = Color(0xFFEFE9DE),
    radiusSmall = 10.dp, radiusMedium = 16.dp, radiusLarge = 20.dp
) else PawTokens(
    choice = PawThemeChoice.ClayAndInk, dark = true,
    paper = Color(0xFF161513), surface = Color(0xFF1C1A18),
    surfaceRaised = Color(0xFF262421), surfaceSunken = Color(0xFF12110F),
    ink = Color(0xFFEFE9DE), inkSoft = Color(0xFFAAA398),
    signal = Color(0xFFD97B4A), onSignal = Color(0xFF2A1407),
    signalBright = Color(0xFFE89A68),
    signalSoft = Color(0xFF2E2620), onSignalSoft = Color(0xFFF0C9A8),
    quiet = Color(0xFF8A847A), quietSoft = Color(0xFF262421),
    onQuietSoft = Color(0xFFD8D0C2),
    hairline = Color(0xFF272623), outline = Color(0xFF464440),
    success = Color(0xFFEFE9DE),
    warning = Color(0xFFE3B45E),
    error = Color(0xFFF0A196), errorSoft = Color(0xFF332222),
    deepSurface = Color(0xFF12110F), deepSurfaceRaised = Color(0xFF1C1A18),
    onDeepSurface = Color(0xFFEFE9DE),
    radiusSmall = 10.dp, radiusMedium = 16.dp, radiusLarge = 20.dp
)

private fun midnightTokens(dark: Boolean): PawTokens = if (!dark) PawTokens(
    choice = PawThemeChoice.MidnightKennel, dark = false,
    paper = Color(0xFFF5F7FA), surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFFFFFFF), surfaceSunken = Color(0xFFECEFF4),
    ink = Color(0xFF111827), inkSoft = Color(0xFF4B5565),
    signal = Color(0xFF7E5A0D), onSignal = Color(0xFFFFF8E6),
    signalBright = Color(0xFFB07D2B),
    signalSoft = Color(0xFFEFE8D8), onSignalSoft = Color(0xFF4F3A08),
    quiet = Color(0xFF626B7D), quietSoft = Color(0xFFECEFF4),
    onQuietSoft = Color(0xFF2C3542),
    hairline = Color(0xFFE3E5E9), outline = Color(0xFFC3C6CC),
    success = Color(0xFF111827),
    warning = Color(0xFF8A5410),
    error = Color(0xFF9E2B25), errorSoft = Color(0xFFF3E0DA),
    deepSurface = Color(0xFF0B0D14), deepSurfaceRaised = Color(0xFF11141C),
    onDeepSurface = Color(0xFFEEF0F5),
    radiusSmall = 10.dp, radiusMedium = 16.dp, radiusLarge = 20.dp
) else PawTokens(
    choice = PawThemeChoice.MidnightKennel, dark = true,
    paper = Color(0xFF0B0D14), surface = Color(0xFF11141C),
    surfaceRaised = Color(0xFF1A1E28), surfaceSunken = Color(0xFF07080D),
    ink = Color(0xFFEEF0F5), inkSoft = Color(0xFFA3A9B8),
    signal = Color(0xFFD9A441), onSignal = Color(0xFF211604),
    signalBright = Color(0xFFEBC078),
    signalSoft = Color(0xFF2A261C), onSignalSoft = Color(0xFFF0D9A0),
    quiet = Color(0xFF7A8296), quietSoft = Color(0xFF1A1E28),
    onQuietSoft = Color(0xFFD5DAE4),
    hairline = Color(0xFF1D1F26), outline = Color(0xFF3D3F46),
    success = Color(0xFFEEF0F5),
    warning = Color(0xFFE8BC66),
    error = Color(0xFFF0A196), errorSoft = Color(0xFF332222),
    deepSurface = Color(0xFF07080D), deepSurfaceRaised = Color(0xFF11141C),
    onDeepSurface = Color(0xFFEEF0F5),
    radiusSmall = 10.dp, radiusMedium = 16.dp, radiusLarge = 20.dp
)

private fun berryTokens(dark: Boolean): PawTokens = if (!dark) PawTokens(
    choice = PawThemeChoice.BiscuitAndBerry, dark = false,
    paper = Color(0xFFF8F5F0), surface = Color(0xFFFEFCF8),
    surfaceRaised = Color(0xFFFFFFFF), surfaceSunken = Color(0xFFF1ECE4),
    ink = Color(0xFF201A1C), inkSoft = Color(0xFF5C5257),
    signal = Color(0xFF9E2A52), onSignal = Color(0xFFFFF5F7),
    signalBright = Color(0xFFBC4A72),
    signalSoft = Color(0xFFF3E3E8), onSignalSoft = Color(0xFF5C1830),
    quiet = Color(0xFF6E6268), quietSoft = Color(0xFFF1ECE4),
    onQuietSoft = Color(0xFF3B3136),
    hairline = Color(0xFFE7E3DF), outline = Color(0xFFC8C5C1),
    success = Color(0xFF201A1C),
    warning = Color(0xFF8A5A10),
    error = Color(0xFFA11F1F), errorSoft = Color(0xFFF3E0DA),
    deepSurface = Color(0xFF1D191B), deepSurfaceRaised = Color(0xFF282224),
    onDeepSurface = Color(0xFFF3ECE6),
    radiusSmall = 10.dp, radiusMedium = 16.dp, radiusLarge = 20.dp
) else PawTokens(
    choice = PawThemeChoice.BiscuitAndBerry, dark = true,
    paper = Color(0xFF171415), surface = Color(0xFF1E1A1C),
    surfaceRaised = Color(0xFF282326), surfaceSunken = Color(0xFF121011),
    ink = Color(0xFFF3ECE6), inkSoft = Color(0xFFB3A6AB),
    signal = Color(0xFFE0658F), onSignal = Color(0xFF2E0D1A),
    signalBright = Color(0xFFEE93AF),
    signalSoft = Color(0xFF33242B), onSignalSoft = Color(0xFFF4C3D2),
    quiet = Color(0xFF94868C), quietSoft = Color(0xFF282326),
    onQuietSoft = Color(0xFFE2D6DA),
    hairline = Color(0xFF292526), outline = Color(0xFF474443),
    success = Color(0xFFF3ECE6),
    warning = Color(0xFFE3B45E),
    error = Color(0xFFF0A196), errorSoft = Color(0xFF332222),
    deepSurface = Color(0xFF121011), deepSurfaceRaised = Color(0xFF1E1A1C),
    onDeepSurface = Color(0xFFF3ECE6),
    radiusSmall = 10.dp, radiusMedium = 16.dp, radiusLarge = 20.dp
)

/** Token set for [choice] in the given mode. Also used for Settings previews. */
fun tokensFor(choice: PawThemeChoice, dark: Boolean): PawTokens = when (choice) {
    PawThemeChoice.ClayAndInk -> clayTokens(dark)
    PawThemeChoice.MidnightKennel -> midnightTokens(dark)
    PawThemeChoice.BiscuitAndBerry -> berryTokens(dark)
}

// ---------------------------------------------------------------------------
// Selection state. One process-wide observable so Settings can switch the
// theme with a single call and every screen follows; PawTheme hydrates it
// from storage on first composition and writes it back on every change.
// ---------------------------------------------------------------------------

object PawThemeState {
    private var choiceState: PawThemeChoice by mutableStateOf(PawThemeChoice.Default)
    private var tokensState: PawTokens by mutableStateOf(berryTokens(dark = false))
    private var hydrated: Boolean = false

    /** Currently selected theme. Reading this in composition subscribes. */
    val currentChoice: PawThemeChoice get() = choiceState

    /** Tokens currently on screen; backs [PawColors.Ink]. */
    val currentTokens: PawTokens get() = tokensState

    /** Apply [choice] everywhere, immediately. PawTheme persists it. */
    fun select(choice: PawThemeChoice) {
        choiceState = choice
    }

    internal fun hydrate(choice: PawThemeChoice) {
        if (!hydrated) {
            hydrated = true
            choiceState = choice
        }
    }

    internal fun publish(tokens: PawTokens) {
        if (tokensState != tokens) tokensState = tokens
    }
}

/** Current theme choice inside [PawTheme]. */
val LocalPawThemeChoice = staticCompositionLocalOf { PawThemeChoice.Default }

/** Current token set inside [PawTheme]. Prefer this over [PawColors] in new code. */
val LocalPawTokens = compositionLocalOf { berryTokens(dark = false) }

// ---------------------------------------------------------------------------
// PawColors — the names screens already use, resolved onto the new tokens.
//
// New code reads LocalPawTokens / MaterialTheme. These getters exist so the
// branch screens keep compiling while their lanes migrate: every old name
// still resolves, but none of them is green or teal any more. Teal names
// land on ink / deep surface / berry, amber names on berry, success on ink
// (pair it with a check, never a hue), category tints on quiet neutrals,
// and the gradient tokens are flat brushes — same type, no hue sweep.
// Getters read the live token set, so they follow theme and dark mode.
// ---------------------------------------------------------------------------

object PawColors {
    private val t: PawTokens get() = PawThemeState.currentTokens

    // Current names — safe to use in new code where a token read is awkward
    // (default parameters, Canvas draw scopes).
    val Ink: Color get() = t.ink
    val InkSoft: Color get() = t.inkSoft
    val Quiet: Color get() = t.quiet
    val Paper: Color get() = t.paper
    val Hairline: Color get() = t.hairline
    val Berry: Color get() = t.signal
    val BerryBright: Color get() = t.signalBright
    val BerrySoft: Color get() = t.signalSoft
    val OnBerry: Color get() = t.onSignal
    val OnBerrySoft: Color get() = t.onSignalSoft
    val DeepSurface: Color get() = t.deepSurface
    val OnDeepSurface: Color get() = t.onDeepSurface
    /** Success is ink plus a check icon, never a hue. */
    val Success: Color get() = t.success
    val Error: Color get() = t.error

    // Legacy names, kept compiling. Migrate to tokens when touching a screen.
    @Deprecated("Teal is gone; use Ink, Berry or LocalPawTokens")
    val Teal: Color get() = t.ink
    @Deprecated("Teal is gone; use DeepSurface")
    val TealDeep: Color get() = t.deepSurface
    @Deprecated("Teal is gone; use DeepSurface")
    val TealDark: Color get() = t.deepSurface
    @Deprecated("Teal is gone; use BerryBright")
    val TealBright: Color get() = t.signalBright
    @Deprecated("Teal is gone; use BerrySoft")
    val TealSoft: Color get() = t.signalSoft
    @Deprecated("Teal is gone; use BerryBright")
    val TealOnDark: Color get() = t.signalBright
    @Deprecated("Use BerrySoft")
    val Mint: Color get() = t.signalSoft
    @Deprecated("Use Quiet")
    val Sage: Color get() = t.quiet
    @Deprecated("Use LocalPawTokens quietSoft")
    val SageSoft: Color get() = t.quietSoft
    @Deprecated("Use BerryBright")
    val Amber: Color get() = t.signalBright
    @Deprecated("Use BerryBright")
    val AmberBright: Color get() = t.signalBright
    @Deprecated("Use OnBerrySoft")
    val AmberDeep: Color get() = t.onSignalSoft
    @Deprecated("Use BerrySoft")
    val AmberSoft: Color get() = t.signalSoft
    @Deprecated("Use BerryBright")
    val AmberOnDark: Color get() = t.signalBright
    @Deprecated("Use BerrySoft")
    val Peach: Color get() = t.signalSoft
    @Deprecated("Use Paper")
    val Cream: Color get() = t.paper
    @Deprecated("Use LocalPawTokens surfaceSunken")
    val CreamDeep: Color get() = t.surfaceSunken
    @Deprecated("Use LocalPawTokens quietSoft")
    val Sand: Color get() = t.quietSoft
    @Deprecated("Use OnDeepSurface")
    val CreamOnDark: Color get() = t.onDeepSurface
    @Deprecated("Use DeepSurface")
    val SurfaceDark: Color get() = t.deepSurface
    @Deprecated("Use LocalPawTokens deepSurfaceRaised")
    val SurfaceDarkRaised: Color get() = t.deepSurfaceRaised
    @Deprecated("Use BerryBright")
    val Coral: Color get() = t.signalBright
    @Deprecated("Use LocalPawTokens errorSoft")
    val CoralSoft: Color get() = t.errorSoft
    @Deprecated("Use Quiet")
    val Sky: Color get() = t.quiet
    @Deprecated("Use LocalPawTokens quietSoft")
    val SkySoft: Color get() = t.quietSoft
    @Deprecated("Use Quiet")
    val Lavender: Color get() = t.quiet
    @Deprecated("Use LocalPawTokens quietSoft")
    val LavenderSoft: Color get() = t.quietSoft
    @Deprecated("Use BerryBright")
    val Rose: Color get() = t.signalBright
    @Deprecated("Use BerrySoft")
    val RoseSoft: Color get() = t.signalSoft

    /**
     * Quiet per-category backgrounds, cycled by index. Mostly neutrals with
     * one berry soft — categories are told apart by label and icon, not by
     * a pastel rainbow.
     */
    val categoryTints: List<Color>
        get() = listOf(
            t.quietSoft, t.signalSoft, t.surfaceSunken, t.quietSoft,
            t.surfaceSunken, t.quietSoft, t.signalSoft, t.surfaceSunken
        )

    /** Foreground companions to [categoryTints] (same order). */
    val categoryAccents: List<Color>
        get() = listOf(
            t.inkSoft, t.onSignalSoft, t.inkSoft, t.quiet,
            t.inkSoft, t.quiet, t.onSignalSoft, t.inkSoft
        )

    fun tintFor(index: Int): Color = categoryTints[index.mod(categoryTints.size)]
    fun accentFor(index: Int): Color = categoryAccents[index.mod(categoryAccents.size)]

    /** Flat deep surface. Was the teal hero gradient; heroes are flat now. */
    val heroGradient: Brush
        get() = Brush.linearGradient(listOf(t.deepSurface, t.deepSurface))

    /** Flat berry soft. Was the amber reward gradient; pair with Ink text. */
    val amberGradient: Brush
        get() = Brush.linearGradient(listOf(t.signalSoft, t.signalSoft))

    /** Flat ink. Was the teal CTA gradient. */
    val tealGradient: Brush
        get() = Brush.linearGradient(listOf(t.ink, t.ink))

    /** Flat paper. Was the sunrise wash. */
    val sunriseGradient: Brush
        get() = Brush.verticalGradient(listOf(t.paper, t.paper))
}

// ---------------------------------------------------------------------------
// Material colour scheme, derived from tokens so the two never drift.
// primary = ink fill (off-white on dark), secondary/tertiary = quiet
// neutrals. The accent lives in primaryContainer/inversePrimary and in
// explicit signal use (progress, clip dot, stamps), not in chrome.
// ---------------------------------------------------------------------------

private fun schemeFor(t: PawTokens): ColorScheme {
    val base = if (t.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = t.primaryFill,
        onPrimary = t.onPrimaryFill,
        primaryContainer = t.signalSoft,
        onPrimaryContainer = t.onSignalSoft,
        inversePrimary = t.signalBright,
        secondary = t.quiet,
        onSecondary = t.surface,
        secondaryContainer = t.quietSoft,
        onSecondaryContainer = t.onQuietSoft,
        tertiary = t.quiet,
        onTertiary = t.surface,
        tertiaryContainer = t.quietSoft,
        onTertiaryContainer = t.onQuietSoft,
        background = t.paper,
        onBackground = t.ink,
        surface = t.surface,
        onSurface = t.ink,
        surfaceVariant = t.surfaceSunken,
        onSurfaceVariant = t.inkSoft,
        surfaceTint = Color.Transparent,
        inverseSurface = t.deepSurface,
        inverseOnSurface = t.onDeepSurface,
        error = t.error,
        onError = if (t.dark) Color(0xFF3A120E) else Color.White,
        errorContainer = t.errorSoft,
        onErrorContainer = t.error,
        outline = t.outline,
        outlineVariant = t.hairline,
        scrim = Color.Black,
        surfaceBright = t.surfaceRaised,
        surfaceDim = t.surfaceSunken,
        surfaceContainerLowest = t.surfaceRaised,
        surfaceContainerLow = t.surface,
        surfaceContainer = t.surfaceSunken,
        surfaceContainerHigh = t.quietSoft,
        surfaceContainerHighest = t.quietSoft
    )
}

// ---------------------------------------------------------------------------
// Type. Serif partner for headlines only (the notebook hand), sans for the
// interface. This scale uses weights 400/500 only; hierarchy is size and
// colour, and screens must not set 600 inline. No italic in any theme.
// Sentence case: label styles carry no tracking, so nothing invites
// uppercase. Letter spacing is 0 under 16sp; tight tracking only on display.
// Sans styles carry tabular figures so numbers align in columns.
// ---------------------------------------------------------------------------

private fun typographyFor(): Typography {
    // One type system for all three themes; themes differ in colour/radius.
    val serif = FontFamily.Serif
    val sans = FontFamily.SansSerif
    return Typography(
        displayLarge = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp
        ),
        displayMedium = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp
        ),
        displaySmall = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        headlineSmall = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = 0.sp
        ),
        titleLarge = TextStyle(
            fontFamily = serif, fontWeight = FontWeight.Medium,
            fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        titleMedium = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Medium,
            fontSize = 16.sp, lineHeight = 20.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        titleSmall = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Medium,
            fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        bodyLarge = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Normal,
            fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        bodyMedium = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Normal,
            fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        bodySmall = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Normal,
            fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        labelLarge = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Medium,
            fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        labelMedium = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Medium,
            fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = sans, fontWeight = FontWeight.Normal,
            fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        )
    )
}

/**
 * One radius system: controls 10, cards 16, sheets 20. Nested radius:
 * inner = outer - padding, never below 4dp.
 */
private fun shapesFor(t: PawTokens): Shapes = Shapes(
    extraSmall = RoundedCornerShape(PawRadius.control),
    small = RoundedCornerShape(PawRadius.control),
    medium = RoundedCornerShape(PawRadius.card),
    large = RoundedCornerShape(PawRadius.card),
    extraLarge = RoundedCornerShape(PawRadius.sheet)
)

private const val PREFS_NAME = "pawcoach_theme"

/**
 * App theme. Existing call sites keep working: `PawTheme(dark = dark) { ... }`
 * uses the persisted selection (default [PawThemeChoice.BiscuitAndBerry],
 * Krish's pick 2026-12-26).
 *
 * Pass [theme] explicitly only if the choice is stored elsewhere
 * (UserState/DataStore); it overrides the built-in persisted selection.
 * [dark] is the light/dark decision and stays with the caller, exactly as
 * before — Midnight Kennel is designed dark-first, but PawTheme never
 * overrides the user's light/dark preference on its own.
 */
@Composable
fun PawTheme(
    dark: Boolean = isSystemInDarkTheme(),
    theme: PawThemeChoice? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    // Hydrate the persisted selection once, before content reads it.
    remember(prefs) {
        PawThemeState.hydrate(
            PawThemeChoice.fromStorageKey(prefs.getString(PawThemeChoice.STORAGE_KEY, null))
        )
        true
    }
    val selected = PawThemeState.currentChoice
    val choice = theme ?: selected
    val tokens = remember(choice, dark) { tokensFor(choice, dark) }

    // Persist every change so a Settings switch survives restart, and keep
    // PawColors.Ink pointed at the tokens on screen.
    LaunchedEffect(choice) {
        prefs.edit().putString(PawThemeChoice.STORAGE_KEY, choice.storageKey).apply()
    }
    SideEffect { PawThemeState.publish(tokens) }

    CompositionLocalProvider(
        LocalPawThemeChoice provides choice,
        LocalPawTokens provides tokens
    ) {
        MaterialTheme(
            colorScheme = remember(tokens) { schemeFor(tokens) },
            typography = remember { typographyFor() },
            shapes = remember(tokens) { shapesFor(tokens) },
            content = content
        )
    }
}
