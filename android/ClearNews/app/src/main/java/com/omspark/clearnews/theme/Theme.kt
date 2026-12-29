package com.omspark.clearnews.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Every role is set. One left out falls back to Android's lavender, which used to show on selected items.
 * ThemeTest checks that, and that text is readable on its background.
 */
val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E40AF),
    inversePrimary = Color(0xFF93C5FD),
    secondary = Color(0xFF4B5563),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1D4ED8),
    tertiary = Color(0xFF15803D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF166534),
    background = Color(0xFFF9FAFB),
    onBackground = Color(0xFF1A1A1A),
    surface = Color.White,
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF4B5563),
    surfaceTint = Color(0xFF2563EB),
    inverseSurface = Color(0xFF1F2937),
    inverseOnSurface = Color(0xFFF9FAFB),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
    outline = Color(0xFF9CA3AF),
    outlineVariant = Color(0xFFD1D5DB),
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE5E7EB),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFB),
    surfaceContainer = Color(0xFFF3F4F6),
    surfaceContainerHigh = Color(0xFFF3F4F6),
    surfaceContainerHighest = Color(0xFFE5E7EB),
    primaryFixed = Color(0xFFDBEAFE),
    primaryFixedDim = Color(0xFFBFDBFE),
    onPrimaryFixed = Color(0xFF1E3A8A),
    onPrimaryFixedVariant = Color(0xFF1D4ED8),
    secondaryFixed = Color(0xFFE5E7EB),
    secondaryFixedDim = Color(0xFFD1D5DB),
    onSecondaryFixed = Color(0xFF111827),
    onSecondaryFixedVariant = Color(0xFF374151),
    tertiaryFixed = Color(0xFFDCFCE7),
    tertiaryFixedDim = Color(0xFFBBF7D0),
    onTertiaryFixed = Color(0xFF14532D),
    onTertiaryFixedVariant = Color(0xFF166534),
)

val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF001A41),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFBFDBFE),
    inversePrimary = Color(0xFF1D4ED8),
    secondary = Color(0xFF9CA3AF),
    onSecondary = Color(0xFF1A1A1A),
    secondaryContainer = Color(0xFF1E3A8A),
    onSecondaryContainer = Color(0xFFBFDBFE),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = Color(0xFF111111),
    onBackground = Color(0xFFE5E5E5),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xFFE5E5E5),
    surfaceVariant = Color(0xFF1F2937),
    onSurfaceVariant = Color(0xFF9CA3AF),
    surfaceTint = Color(0xFF60A5FA),
    inverseSurface = Color(0xFFE5E7EB),
    inverseOnSurface = Color(0xFF111827),
    error = Color(0xFFF87171),
    onError = Color(0xFF1A1A1A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA),
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0xFF374151),
    scrim = Color.Black,
    surfaceBright = Color(0xFF374151),
    surfaceDim = Color(0xFF111111),
    surfaceContainerLowest = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFF1F2937),
    surfaceContainerHigh = Color(0xFF1F2937),
    surfaceContainerHighest = Color(0xFF374151),
    primaryFixed = Color(0xFFDBEAFE),
    primaryFixedDim = Color(0xFFBFDBFE),
    onPrimaryFixed = Color(0xFF1E3A8A),
    onPrimaryFixedVariant = Color(0xFF1D4ED8),
    secondaryFixed = Color(0xFFE5E7EB),
    secondaryFixedDim = Color(0xFFD1D5DB),
    onSecondaryFixed = Color(0xFF111827),
    onSecondaryFixedVariant = Color(0xFF374151),
    tertiaryFixed = Color(0xFFDCFCE7),
    tertiaryFixedDim = Color(0xFFBBF7D0),
    onTertiaryFixed = Color(0xFF14532D),
    onTertiaryFixedVariant = Color(0xFF166534),
)

/** Colors that Material has no role for, as the iPhone app and the website use them. */
data class NewsColors(
    /** "Covered by N outlets" and other links in the lists. */
    val link: Color,
    val caughtUp: Color,
    val fox: Color,
    val npr: Color,
    val newMark: Color,
    val onNewMark: Color,
)

val LightNewsColors = NewsColors(
    link = Color(0xFF1D4ED8),
    caughtUp = Color(0xFF15803D),
    fox = Color(0xFFDC2626),
    npr = Color(0xFF1D4ED8),
    newMark = Color(0xFF2563EB),
    onNewMark = Color.White,
)

val DarkNewsColors = NewsColors(
    link = Color(0xFF60A5FA),
    caughtUp = Color(0xFF4ADE80),
    fox = Color(0xFFF87171),
    npr = Color(0xFF60A5FA),
    newMark = Color(0xFF2563EB),
    onNewMark = Color.White,
)

val LocalNewsColors = staticCompositionLocalOf { LightNewsColors }

/** Whether the app shows dark: the reader's choice, else the system's. */
@Composable
fun isAppDark(appearance: String): Boolean = when (appearance) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun ClearNewsTheme(appearance: String = "system", content: @Composable () -> Unit) {
    val dark = isAppDark(appearance)
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(dark, activity) {
        // The clock and battery follow the app's theme, not the system's.
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
    CompositionLocalProvider(LocalNewsColors provides if (dark) DarkNewsColors else LightNewsColors) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors) {
            // Text and icons that name no color. Android's own answer is black, in the dark theme too.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
        }
    }
}
