package app.tonetrainer.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.tonetrainer.App

// Material 3 schemes generated from the seed #B3261E (every role set, so nothing falls back
// to the default purple baseline or to white surfaces in dark mode).
private val Light = lightColorScheme(
    primary = Color(0xFFB3261E), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6), onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF775652), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD6), onSecondaryContainer = Color(0xFF2C1512),
    tertiary = Color(0xFF705C2E), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFBDFA6), onTertiaryContainer = Color(0xFF251A00),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8F7), onBackground = Color(0xFF231918),
    surface = Color(0xFFFFF8F7), onSurface = Color(0xFF231918),
    surfaceVariant = Color(0xFFF5DDDA), onSurfaceVariant = Color(0xFF534341),
    outline = Color(0xFF857371), outlineVariant = Color(0xFFD8C2BF),
    inverseSurface = Color(0xFF392E2D), inverseOnSurface = Color(0xFFFFEDEA), inversePrimary = Color(0xFFFFB4AB),
    surfaceTint = Color(0xFFB3261E), scrim = Color.Black,
    surfaceBright = Color(0xFFFFF8F7), surfaceDim = Color(0xFFE8D6D3),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF0EE),
    surfaceContainer = Color(0xFFFCEAE7), surfaceContainerHigh = Color(0xFFF6E4E2),
    surfaceContainerHighest = Color(0xFFF1DEDC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4AB), onPrimary = Color(0xFF690005),
    primaryContainer = Color(0xFF93000A), onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFE7BDB8), onSecondary = Color(0xFF442926),
    secondaryContainer = Color(0xFF5D3F3C), onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = Color(0xFFDEC48C), onTertiary = Color(0xFF3E2E04),
    tertiaryContainer = Color(0xFF574419), onTertiaryContainer = Color(0xFFFBDFA6),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A1110), onBackground = Color(0xFFF1DEDC),
    surface = Color(0xFF1A1110), onSurface = Color(0xFFF1DEDC),
    surfaceVariant = Color(0xFF534341), onSurfaceVariant = Color(0xFFD8C2BF),
    outline = Color(0xFFA08C8A), outlineVariant = Color(0xFF534341),
    inverseSurface = Color(0xFFF1DEDC), inverseOnSurface = Color(0xFF392E2D), inversePrimary = Color(0xFFB3261E),
    surfaceTint = Color(0xFFFFB4AB), scrim = Color.Black,
    surfaceBright = Color(0xFF423735), surfaceDim = Color(0xFF1A1110),
    surfaceContainerLowest = Color(0xFF140C0B), surfaceContainerLow = Color(0xFF231918),
    surfaceContainer = Color(0xFF271D1C), surfaceContainerHigh = Color(0xFF322827),
    surfaceContainerHighest = Color(0xFF3D3231),
)

private val base = Typography()

/** Bolder headings and slightly roomier body text than the Material defaults. */
val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 26.sp),
    bodyMedium = base.bodyMedium.copy(lineHeight = 22.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Colours for right/wrong feedback, readable on both light and dark surfaces. */
data class FeedbackColors(val correct: Color, val wrong: Color)

private val LightFeedback = FeedbackColors(Color(0xFF2E7D32), Color(0xFFC62828))
private val DarkFeedback = FeedbackColors(Color(0xFF81C784), Color(0xFFFF8A80))

private val LocalDark = staticCompositionLocalOf { false }

/** 0 = follow the system, 1 = light, 2 = dark. */
@Composable
fun useDarkTheme(): Boolean {
    val prefs = App.instance.prefs
    prefs.version // observe changes
    return when (prefs.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = useDarkTheme()
    val scheme = if (dark) Dark else Light
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            // Bars take the app's surface colour so there is no bright band or flash.
            window.statusBarColor = scheme.surface.toArgb()
            window.navigationBarColor = scheme.surface.toArgb()
            window.decorView.setBackgroundColor(scheme.background.toArgb())
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

/** Tone colours (same convention as Pleco/MDBG: 1 red, 2 green, 3 blue, 4 purple, neutral grey). */
object ToneColors {
    val light = listOf(Color(0xFF757575), Color(0xFFD32F2F), Color(0xFF2E7D32), Color(0xFF1565C0), Color(0xFF7B1FA2), Color(0xFF757575))
    val dark = listOf(Color(0xFFBDBDBD), Color(0xFFFF6F61), Color(0xFF66BB6A), Color(0xFF64B5F6), Color(0xFFCE93D8), Color(0xFFBDBDBD))

    @Composable
    @ReadOnlyComposable
    fun of(tone: Int): Color = (if (LocalDark.current) dark else light)[tone.coerceIn(0, 5)]
}

val CorrectGreen: Color
    @Composable @ReadOnlyComposable get() = if (LocalDark.current) DarkFeedback.correct else LightFeedback.correct

val WrongRed: Color
    @Composable @ReadOnlyComposable get() = if (LocalDark.current) DarkFeedback.wrong else LightFeedback.wrong
