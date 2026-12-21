package app.tonetrainer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tonetrainer.practice.Mode
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.ToneColors
import app.tonetrainer.ui.theme.WrongRed

/**
 * The pitch contour of a tone on Chao's 1–5 scale: 1 = 55, 2 = 35, 3 = 214, 4 = 51.
 * The neutral tone is drawn as a short dot at mid height.
 */
@Composable
fun ToneGlyph(tone: Int, color: Color, modifier: Modifier = Modifier.size(28.dp, 18.dp), stroke: Dp = 3.dp) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = stroke.toPx()
        fun y(level: Float) = sw / 2 + (h - sw) * (5f - level) / 4f
        val pad = sw / 2
        val style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tone) {
            1 -> drawLine(color, Offset(pad, y(5f)), Offset(w - pad, y(5f)), sw, StrokeCap.Round)
            2 -> drawLine(color, Offset(pad, y(3f)), Offset(w - pad, y(5f)), sw, StrokeCap.Round)
            3 -> drawPath(Path().apply {
                moveTo(pad, y(2f))
                quadraticBezierTo(w * 0.38f, y(0.2f), w * 0.55f, y(1.2f))
                quadraticBezierTo(w * 0.8f, y(2.6f), w - pad, y(4f))
            }, color, style = style)
            4 -> drawLine(color, Offset(pad, y(5f)), Offset(w - pad, y(1f)), sw, StrokeCap.Round)
            else -> drawCircle(color, radius = sw * 0.9f, center = Offset(w / 2, y(2.5f)))
        }
    }
}

/** Character icon and accent colour for each practice mode. */
fun modeIcon(mode: Mode): Pair<String, Int> = when (mode) {
    Mode.WORD_TONES -> "词" to 1
    Mode.SYLLABLE_CHOICE -> "音" to 3
    Mode.SENTENCE -> "句" to 2
    Mode.MINIMAL_PAIRS -> "对" to 4
    Mode.NEUTRAL -> "轻" to 0
    Mode.TYPING -> "拼" to 3
    Mode.SRS -> "记" to 1
}

@Composable
fun ModeBadge(mode: Mode, size: Dp = 48.dp) {
    val (ch, tone) = modeIcon(mode)
    val c = if (tone == 0) MaterialTheme.colorScheme.onSurfaceVariant else ToneColors.of(tone)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(c.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) { Text(ch, color = c, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier = modifier.padding(top = 20.dp, bottom = 8.dp, start = 4.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.2.sp,
    )
}

/** Progress bar and counters at the top of every session. */
@Composable
fun SessionHeader(index: Int, total: Int, correct: Int, extra: String? = null) {
    val progress by animateFloatAsState(if (total == 0) 0f else index.toFloat() / total, tween(400), label = "progress")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${minOf(index + 1, total)} / $total", style = MaterialTheme.typography.labelLarge)
            if (extra != null) Text("  ·  $extra", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f))
            Surface(shape = CircleShape, color = CorrectGreen.copy(alpha = 0.15f)) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = CorrectGreen, modifier = Modifier.size(14.dp))
                    Text(" $correct", style = MaterialTheme.typography.labelLarge, color = CorrectGreen)
                }
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
        )
    }
}

/** Round play button with a gradient; pulses while audio is playing. */
@Composable
fun PlayCircle(onClick: () -> Unit, playing: Boolean, size: Dp = 104.dp, label: String = "Ouvir") {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val ring by pulse.animateFloat(1f, 1.18f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "ring")
    val primary = MaterialTheme.colorScheme.primary
    val deep = MaterialTheme.colorScheme.tertiary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size * 1.25f), contentAlignment = Alignment.Center) {
            if (playing) Box(Modifier.size(size).scale(ring).clip(CircleShape).background(primary.copy(alpha = 0.18f)))
            Box(
                Modifier.size(size).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(primary, lerpColor(primary, deep, 0.55f))))
                    .clickable(enabled = !playing, role = Role.Button, onClick = onClick)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.55f))
            }
        }
        Text(if (playing) "Tocando…" else label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f,
)

/** Result card after an answer: tinted green or red with a round icon. */
@Composable
fun FeedbackCard(ok: Boolean, title: String = if (ok) "Correto! 对了！" else "Não foi dessa vez", content: @Composable ColumnScope.() -> Unit) {
    val c = if (ok) CorrectGreen else WrongRed
    Surface(
        shape = MaterialTheme.shapes.large, color = c.copy(alpha = 0.08f),
        border = androidx.compose.foundation.BorderStroke(1.dp, c.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                    Icon(if (ok) Icons.Filled.Check else Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Text("  $title", color = c, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            content()
        }
    }
}

/** Clickable tile used for secondary destinations on the home screen. */
@Composable
fun QuickTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
        }
    }
}
