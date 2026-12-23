package app.tonetrainer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tonetrainer.App
import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Syl
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.ToneColors
import app.tonetrainer.ui.theme.WrongRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") }
        },
        actions = { actions() },
    )
}

@Composable
fun HskBadge(level: Int, modifier: Modifier = Modifier) {
    val name = App.instance.prefs.hskName(level)
    val (bg, fg) = if (name != null) MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    else MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        name ?: "fora do HSK",
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp),
        color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun toneColor(t: Int): Color = if (App.instance.prefs.toneColors) ToneColors.of(t) else MaterialTheme.colorScheme.onSurface

/** Pinyin with tone marks, coloured per tone. */
@Composable
fun pinyinText(syls: List<Syl>, sep: String = " "): AnnotatedString {
    val colors = syls.map { toneColor(it.tone) }
    return buildAnnotatedString {
        syls.forEachIndexed { i, s ->
            if (i > 0) append(sep)
            withStyle(SpanStyle(color = colors[i])) { append(s.marked) }
        }
    }
}

/** Hanzi coloured per syllable tone. */
@Composable
fun hanziText(word: String, syls: List<Syl>): AnnotatedString {
    val chars = Pinyin.charsPerSyl(word, syls)
    val colors = syls.map { toneColor(it.tone) }
    return buildAnnotatedString {
        chars.forEachIndexed { i, c -> withStyle(SpanStyle(color = colors[i])) { append(c) } }
        val used = chars.sumOf { it.length }
        if (used < word.length) append(word.substring(used))
    }
}

@Composable
fun BigPlayButton(onClick: () -> Unit, enabled: Boolean = true, label: String = "Ouvir") =
    PlayCircle(onClick = onClick, playing = !enabled, label = label)

@Composable
fun SmallPlay(onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)) {
        Icon(Icons.Filled.PlayArrow, "Ouvir")
    }
}

enum class Mark { NONE, CORRECT, WRONG, ANSWER }

/**
 * One column of five tone buttons for one syllable.
 * [labels] are the 5 button texts (tones 1,2,3,4,5). [marks] colours buttons after checking.
 */
@Composable
fun ToneColumn(
    header: String?,
    labels: List<String>,
    selected: Int?,
    marks: Map<Int, Mark>,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (header != null) Text(header, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (t in 1..5) {
            val mark = marks[t] ?: Mark.NONE
            val sel = selected == t
            val tc = toneColor(t)
            val accent = when (mark) {
                Mark.CORRECT, Mark.ANSWER -> CorrectGreen
                Mark.WRONG -> WrongRed
                Mark.NONE -> if (sel) tc.takeIf { App.instance.prefs.toneColors } ?: MaterialTheme.colorScheme.primary else null
            }
            val bg = when {
                accent != null -> accent.copy(alpha = if (sel || mark != Mark.NONE) 0.18f else 0.1f)
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            Surface(
                onClick = { onSelect(t) }, enabled = enabled,
                shape = MaterialTheme.shapes.small, color = bg,
                border = if (accent != null) BorderStroke(2.dp, accent) else null,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("tone-$t"),
            ) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    ToneGlyph(t, tc, Modifier.size(20.dp, 14.dp), stroke = 2.5.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(labels[t - 1], color = if (App.instance.prefs.toneColors) tc else MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

fun toneLabels(): List<String> = (1..5).map { t -> if (t == 5) "neutro" else "$t" }
fun syllableLabels(base: String): List<String> = (1..5).map { t -> Pinyin.mark(base, t) }

@Composable
fun ToneSlot(tone: Int?, selected: Boolean, mark: Mark, hintBase: String?, hintChar: String?, onClick: () -> Unit) {
    val border = when (mark) {
        Mark.CORRECT -> CorrectGreen; Mark.WRONG -> WrongRed; else -> if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(2.dp)) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).border(if (selected || mark != Mark.NONE) 3.dp else 1.dp, border, RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    tone == null -> ""
                    hintBase != null -> Pinyin.mark(hintBase, tone)
                    else -> if (tone == 5) "·" else "${Pinyin.toneSymbol(tone)}$tone"
                },
                color = if (tone != null) toneColor(tone) else Color.Unspecified, fontSize = if (hintBase != null) 13.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
        }
        if (hintBase != null && tone == null) Text(hintBase.replace('v', 'ü'), fontSize = 11.sp)
        if (hintChar != null) Text(hintChar, fontSize = 16.sp)
    }
}

@Composable
fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(color))

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))

@Composable
fun HGap(w: Int = 8) = Spacer(Modifier.width(w.dp))

@Composable
fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
fun RowCenter(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { content() }
}
