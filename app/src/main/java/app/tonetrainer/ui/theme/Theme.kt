package app.tonetrainer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFFB3261E), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5), onPrimaryContainer = Color(0xFF410001),
    secondary = Color(0xFF775651), secondaryContainer = Color(0xFFFFDAD5),
    tertiary = Color(0xFF705C2E), tertiaryContainer = Color(0xFFFBDFA6),
    background = Color(0xFFFFFBFF), surface = Color(0xFFFFFBFF),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4A9), onPrimary = Color(0xFF680003),
    primaryContainer = Color(0xFF930006), onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = Color(0xFFE7BDB6), secondaryContainer = Color(0xFF5D3F3B),
    tertiary = Color(0xFFDEC48C), tertiaryContainer = Color(0xFF574419),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Tone colours (same convention as Pleco/MDBG: 1 red, 2 green, 3 blue, 4 purple, neutral grey). */
object ToneColors {
    val light = listOf(Color(0xFF757575), Color(0xFFD32F2F), Color(0xFF2E7D32), Color(0xFF1565C0), Color(0xFF7B1FA2), Color(0xFF757575))
    val dark = listOf(Color(0xFFBDBDBD), Color(0xFFFF6F61), Color(0xFF66BB6A), Color(0xFF64B5F6), Color(0xFFCE93D8), Color(0xFFBDBDBD))

    @Composable
    fun of(tone: Int): Color = (if (isSystemInDarkTheme()) dark else light)[tone.coerceIn(0, 5)]
}

val CorrectGreen = Color(0xFF2E7D32)
val WrongRed = Color(0xFFC62828)
