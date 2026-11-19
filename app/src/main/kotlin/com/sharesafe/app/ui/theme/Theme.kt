package com.sharesafe.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sharesafe.app.R
import com.sharesafe.app.domain.model.Category

/*
 * ShareSafe's identity: "the redaction desk" (see .claude/skills/sharesafe-ui).
 * Paper-like surfaces, ink text, one deep "safe" green used sparingly, ink-black masks.
 * A fixed scheme on purpose: a privacy tool should look the same every time, and the category
 * colours must keep their meaning, so wallpaper (dynamic) colour is not used.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C4D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9EADF),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4E605A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E5E0),
    onSecondaryContainer = Color(0xFF0B1F1A),
    tertiary = Color(0xFF3F5F73),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD3E6F2),
    onTertiaryContainer = Color(0xFF0A1E2A),
    // Paper: neutral with a touch of warmth, in clear tonal steps.
    background = Color(0xFFFAF8F3),
    onBackground = Color(0xFF1B1C19),
    surface = Color(0xFFFAF8F3),
    onSurface = Color(0xFF1B1C19),
    onSurfaceVariant = Color(0xFF4A4F4B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F1EA),
    surfaceContainer = Color(0xFFEDEBE3),
    surfaceContainerHigh = Color(0xFFE7E4DC),
    surfaceContainerHighest = Color(0xFFE0DED5),
    surfaceVariant = Color(0xFFE0DED5),
    outline = Color(0xFF777C77),
    outlineVariant = Color(0xFFCBC8BF),
    inverseSurface = Color(0xFF2F302C),
    inverseOnSurface = Color(0xFFF2F0EA),
    inversePrimary = Color(0xFF8AD6C0),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AD6C0),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF14513F),
    onPrimaryContainer = Color(0xFFB8F0DD),
    secondary = Color(0xFFB5C9C2),
    onSecondary = Color(0xFF20352F),
    secondaryContainer = Color(0xFF364A44),
    onSecondaryContainer = Color(0xFFD1E5DE),
    tertiary = Color(0xFFA9CBE3),
    onTertiary = Color(0xFF0F3447),
    tertiaryContainer = Color(0xFF284A5E),
    onTertiaryContainer = Color(0xFFCDE7FA),
    // Ink: near-neutral darks in clear tonal steps.
    background = Color(0xFF121413),
    onBackground = Color(0xFFE4E3DE),
    surface = Color(0xFF121413),
    onSurface = Color(0xFFE4E3DE),
    onSurfaceVariant = Color(0xFFBFC4BF),
    surfaceContainerLowest = Color(0xFF0C0E0D),
    surfaceContainerLow = Color(0xFF1A1C1B),
    surfaceContainer = Color(0xFF1F2220),
    surfaceContainerHigh = Color(0xFF292C2A),
    surfaceContainerHighest = Color(0xFF343735),
    surfaceVariant = Color(0xFF343735),
    outline = Color(0xFF8A8F8B),
    outlineVariant = Color(0xFF414642),
    inverseSurface = Color(0xFFE4E3DE),
    inverseOnSurface = Color(0xFF2F312F),
    inversePrimary = Color(0xFF0F5C4D),
)

/** Colours the Material roles do not cover. */
@Immutable
data class ExtendedColors(
    /** Soft light behind the Home hero; used at low alpha. Derived from primary. */
    val glow: Color,
    /** The scan line over a screenshot: bright enough on both light and dark screenshots. */
    val scan: Color,
    /** Paper and ink of the small "document" illustrations. */
    val paper: Color,
    val ink: Color,
    /** The Home hero: an ink panel on the paper page (the redaction desk), with a mint action. */
    val heroPanel: Color,
    val onHeroPanel: Color,
    val onHeroPanelVariant: Color,
    val heroAction: Color,
    val onHeroAction: Color,
)

private val LightExtended = ExtendedColors(
    glow = Color(0xFF5FE3BC), scan = Color(0xFF19B48C), paper = Color.White, ink = Color(0xFF1B1C19),
    heroPanel = Color(0xFF1E2421), onHeroPanel = Color(0xFFF2F0EA), onHeroPanelVariant = Color(0xFFC3C8C2),
    heroAction = Color(0xFF8AD6C0), onHeroAction = Color(0xFF00382D),
)
private val DarkExtended = ExtendedColors(
    glow = Color(0xFF8AD6C0), scan = Color(0xFF5FE3BC), paper = Color(0xFF3A3E3B), ink = Color(0xFF050605),
    heroPanel = Color(0xFF1B2F29), onHeroPanel = Color(0xFFE4E3DE), onHeroPanelVariant = Color(0xFFB7C6BF),
    heroAction = Color(0xFF8AD6C0), onHeroAction = Color(0xFF00382D),
)

val LocalExtendedColors = staticCompositionLocalOf<ExtendedColors> { error("ShareSafeTheme not applied") }

object AppTheme {
    val colors: ExtendedColors
        @Composable @ReadOnlyComposable get() = LocalExtendedColors.current
}

/*
 * Two typeface roles, as Material defines them:
 *  - brand (display, headline, the hidden-count number): Schibsted Grotesk, a news-press grotesk
 *    (one variable font file, OFL; licence in assets/licenses);
 *  - plain (title, body, label): Roboto, the system font.
 */
private val Brand = FontFamily(
    Font(R.font.schibsted_grotesk, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.schibsted_grotesk, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Brand, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        displayMedium = displayMedium.copy(fontFamily = Brand, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        displaySmall = displaySmall.copy(fontFamily = Brand, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineLarge = headlineLarge.copy(fontFamily = Brand, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontFamily = Brand, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp, lineHeight = 34.sp),
        headlineSmall = headlineSmall.copy(fontFamily = Brand, fontWeight = FontWeight.Medium),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Medium),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
        titleSmall = titleSmall.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.1.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.1.sp, lineHeight = 20.sp),
        bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    )
}

/** The hidden-count number: brand role, tabular so digits never jitter while counting. */
val Typography.heroNumber: TextStyle get() = headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

/** Emphasis on a plain role (selected items, the count next to a label). */
fun TextStyle.emphasis(): TextStyle = copy(fontWeight = FontWeight.Bold)

/** Tabular figures for numbers in plain text. */
val MonoNumbers = TextStyle(fontFeatureSettings = "tnum")

/** Spacing scale (4dp grid): tight inside groups, airy between them. */
object Spacing {
    /** Distance from the screen edge to content (compact width). */
    val Gutter = 16.dp
    /** Inner padding of grouped sections. */
    val Card = 16.dp
    /** Inner padding of the hero. */
    val Hero = 24.dp
    /** Gap between sections. */
    val Section = 24.dp
    /** Width reserved for a leading colour dot in a list row (dot + gap). */
    val DotLead = 24.dp
}

/*
 * Corner sizes come only from the Material scale and are assigned by role:
 * buttons and pills full · chips in a set 8 · thumbnails 12 · grouped sections 16 ·
 * the hero (Home hero, Review image frame) 28, with the image inside it at 20 (28 minus 8 padding).
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object AppShape {
    /** The hero container: Home hero, Review image frame. */
    val Hero = RoundedCornerShape(28.dp)
    /** Content inside the hero frame (28 minus its 8dp padding). */
    val HeroInner = RoundedCornerShape(20.dp)
    /** Sheets and bottom bars: rounded on their open edge only. */
    val SheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SheetStart = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
}

@Composable
fun ShareSafeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = if (dark) Dark else Light
    // The system "Remove animations" setting, re-read whenever the app comes back to the front.
    var reducedMotion by remember { mutableStateOf(context.isReducedMotion()) }
    LifecycleResumeEffect(context) {
        reducedMotion = context.isReducedMotion()
        onPauseOrDispose { }
    }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes) {
        // Text outside a Surface/Scaffold (e.g. onboarding) would otherwise default to black,
        // which is invisible in dark mode. Give every screen the theme's text colour.
        CompositionLocalProvider(
            LocalContentColor provides scheme.onSurface,
            LocalExtendedColors provides if (dark) DarkExtended else LightExtended,
            LocalReducedMotion provides reducedMotion,
            content = content,
        )
    }
}

/**
 * One colour per category, all at a similar tone and strength so none shouts. The same in light
 * and dark: they are drawn on screenshots, which can be either. Always shown with a label.
 */
fun Category.color(): Color = when (this) {
    Category.CARD -> Color(0xFFC2453A)
    Category.ACCOUNT -> Color(0xFFC46A1F)
    Category.ID -> Color(0xFF8A4FB0)
    Category.NAME -> Color(0xFF8A6A4E)
    Category.OTP -> Color(0xFFB8457A)
    Category.CONTACT -> Color(0xFF3A6FB8)
    Category.ADDRESS -> Color(0xFF1F8577)
    Category.FACE -> Color(0xFFA88A1E)
    Category.QR -> Color(0xFF4A8A3A)
    Category.OTHER -> Color(0xFF6F7470)
}
