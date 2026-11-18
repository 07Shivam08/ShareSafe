package com.sharesafe.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sharesafe.app.domain.model.Category

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C4D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA6F2DC),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635C),
    secondaryContainer = Color(0xFFCCE8DF),
    onSecondaryContainer = Color(0xFF06201A),
    tertiary = Color(0xFF416277),
    tertiaryContainer = Color(0xFFC5E7FF),
    background = Color(0xFFF7F9F8),
    surface = Color(0xFFF7F9F8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F4F2),
    surfaceContainer = Color(0xFFEBEFED),
    surfaceContainerHigh = Color(0xFFE5E9E7),
    surfaceContainerHighest = Color(0xFFDFE4E1),
    error = Color(0xFFBA1A1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AD6C0),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF005142),
    onPrimaryContainer = Color(0xFFA6F2DC),
    secondary = Color(0xFFB1CCC3),
    secondaryContainer = Color(0xFF334B45),
    onSecondaryContainer = Color(0xFFCCE8DF),
    tertiary = Color(0xFFA9CBE3),
    tertiaryContainer = Color(0xFF284A5E),
    background = Color(0xFF0E1413),
    surface = Color(0xFF0E1413),
    surfaceContainerLowest = Color(0xFF090F0E),
    surfaceContainerLow = Color(0xFF161D1B),
    surfaceContainer = Color(0xFF1A211F),
    surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF2F3634),
)

/**
 * One type scale for the whole app. Each text role has its own size/weight so roles never blend:
 *  - headline*: screen hero text          - titleMedium: section titles (shown in primary colour)
 *  - titleSmall: item titles in a list     - bodyMedium: normal sentences
 *  - bodySmall: hints under an item title  - label*: buttons, chips, status pills
 * Material's default body letter-spacing (0.25–0.5 sp) looks loose on small phones; tightened here.
 */
private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp, lineHeight = 34.sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleSmall = titleSmall.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.1.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.1.sp, lineHeight = 20.sp),
        bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    )
}

/** One spacing scale: every screen edge and every card uses these, so left edges line up. */
object Spacing {
    /** Distance from the screen edge to cards/content. */
    val Gutter = 16.dp
    /** Inner padding of every card. */
    val Card = 20.dp
    /** Gap between cards / sections. */
    val Section = 16.dp
    /** Width reserved for a leading colour dot in a list row (dot + gap). */
    val DotLead = 22.dp
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun ShareSafeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    // Material You colours on Android 12+, our own teal everywhere else.
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes) {
        // Text outside a Surface/Scaffold (e.g. onboarding) would otherwise default to black,
        // which is invisible in dark mode. Give every screen the theme's text colour.
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

/** Fixed, distinguishable colours per category (same in light and dark, readable on photos). */
fun Category.color(): Color = when (this) {
    Category.CARD -> Color(0xFFE53935)
    Category.ACCOUNT -> Color(0xFFFB8C00)
    Category.ID -> Color(0xFF8E24AA)
    Category.NAME -> Color(0xFF6D4C41)
    Category.OTP -> Color(0xFFD81B60)
    Category.CONTACT -> Color(0xFF1E88E5)
    Category.ADDRESS -> Color(0xFF00897B)
    Category.FACE -> Color(0xFFFDD835)
    Category.QR -> Color(0xFF43A047)
    Category.OTHER -> Color(0xFF757575)
}

val MonoNumbers = TextStyle(fontFeatureSettings = "tnum")
